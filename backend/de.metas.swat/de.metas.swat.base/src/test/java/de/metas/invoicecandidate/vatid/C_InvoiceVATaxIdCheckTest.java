/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.invoicecandidate.vatid;

import de.metas.invoice.detail.InvoiceWithDetailsService;
import de.metas.invoice.vatid.InvoiceVATaxIdService;
import de.metas.invoicecandidate.model.I_C_Invoice_Line_Alloc;
import de.metas.location.ICountryAreaBL;
import de.metas.pricing.tax.ProductTaxCategoryRepository;
import de.metas.pricing.tax.ProductTaxCategoryService;
import de.metas.tax.api.ITaxDAO;
import de.metas.tax.api.SOPOType;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BP_Group;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_CountryArea;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_InvoiceLine;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_C_DocType;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The VAT IDs of a sales invoice at completion: the check of a prepared candidate invoice (lines with invoice candidate allocations) to which lines were added by hand,
 * including lines that reference an order line and the re-tax a doc type that overwrites the invoice date causes at completion,
 * and which documents are not resolved as manual invoices.
 */
class C_InvoiceVATaxIdCheckTest
{
	private static final Timestamp DATE = TimeUtil.parseTimestamp("2026-09-02");
	private static final String DE_VAT = "DE123456788";
	private static final String NL_VAT = "NL123456782B01";
	private static final String OTHER_DE_VAT = "DE136695976";
	private static final String AT_VAT = "ATU13585627";
	private static final String SELLER_VAT = "EL094259216";
	private static final int FISCAL_REPRESENTATION_ID = 540001;
	private static final int TAX_CATEGORY_ID = 44;

	private InvoiceVATaxIdStamper stamper;

	private int orgId;

	private I_C_BP_Group group;
	private I_C_BPartner_Location billToDE;
	private I_C_BPartner_Location deliveryNL;
	private int deId;
	private int atId;
	private int warehouseDEId;
	private int productId;
	private I_C_Tax taxDENL0Exempt;
	private I_C_Tax taxDEDE19;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		// needed by the invoice line BL, which the stamper uses to predict a re-tax
		SpringContextHolder.registerJUnitBean(new ProductTaxCategoryService(new ProductTaxCategoryRepository()));
		stamper = InvoiceVATaxIdStamper.newInstanceForUnitTesting();

		// the re-tax inputs and the tax query look up the org and its info
		orgId = AdempiereTestHelper.createOrgWithTimeZone().getRepoId();

		deId = createCountry("DE");
		final int nlId = createCountry("NL");
		atId = createCountry("AT");
		// the tax query asks whether the destination is in the EU; the taxes here do not depend on it (no TypeOfDestCountry)
		final I_C_CountryArea countryAreaEU = newInstance(I_C_CountryArea.class);
		countryAreaEU.setValue(ICountryAreaBL.COUNTRYAREAKEY_EU);
		save(countryAreaEU);

		group = newInstance(I_C_BP_Group.class);
		group.setIsDeviatingBillBPartner(false);
		save(group);

		final I_C_BPartner customer = createBPartner(DE_VAT);

		billToDE = createLocation(customer, deId, DE_VAT);
		deliveryNL = createLocation(customer, nlId, NL_VAT);

		warehouseDEId = createWarehouse(createLocation(createBPartner(null), deId, null));

		final I_M_Product product = newInstance(I_M_Product.class);
		product.setAD_Org_ID(orgId);
		save(product);
		productId = product.getM_Product_ID();

		taxDENL0Exempt = createTax(true, deId, nlId);
		taxDEDE19 = createTax(false, deId, deId);
	}

	/**
	 * A hand-added line with an order line and the order line's tax (as "create from order" copies it) was taxed from the order line's (Dutch) location.
	 */
	@Test
	void handAddedLineWithOrderLine_taxFromOrderLine_usesOrderLineLocation()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);

		final I_C_InvoiceLine handAddedLine = createLine(invoice, taxDENL0Exempt);
		handAddedLine.setC_OrderLine_ID(createOrderLine(deliveryNL, taxDENL0Exempt).getC_OrderLine_ID());
		save(handAddedLine);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
	}

	/**
	 * A hand-added line with an order line whose tax is the one the re-tax gives from the order line's location (i.e. it was re-taxed after a date change)
	 * was taxed from the order line's (Dutch) location, even though the order line itself has another tax.
	 */
	@Test
	void handAddedLineWithOrderLine_reTaxedTax_usesOrderLineLocation()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);

		final I_C_InvoiceLine handAddedLine = createProductLine(invoice, taxDENL0Exempt);
		handAddedLine.setC_OrderLine_ID(createOrderLine(deliveryNL, taxDEDE19).getC_OrderLine_ID());
		save(handAddedLine);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
	}

	/**
	 * A hand-added line with an order line but another tax than the order line's and the re-tax's was taxed by {@code MInvoiceLine.setTax}, i.e. from the German bill-to.
	 */
	@Test
	void handAddedLineWithOrderLine_otherTax_usesBillTo()
	{
		final I_C_Tax taxDEDE0Exempt = createTax(true, deId, deId);
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);

		final I_C_InvoiceLine handAddedLine = createProductLine(invoice, taxDEDE0Exempt);
		handAddedLine.setC_OrderLine_ID(createOrderLine(deliveryNL, taxDENL0Exempt).getC_OrderLine_ID());
		save(handAddedLine);

		assertThatThrownBy(() -> stamper.stampOrCheck(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_ExemptLineVATaxIdMismatch");
	}

	/**
	 * A doc type that overwrites the invoice date on completion re-taxes the lines after the check: a hand-added line with the Austrian standard rate
	 * becomes exempt on the Austrian VAT ID of the bill-to, which is not the stored Dutch one. Without that doc type flag the line is not exempt and not checked.
	 */
	@Test
	void overwriteDateDocType_predictsReTax()
	{
		final I_C_BPartner_Location billToAT = createLocation(createBPartner(AT_VAT), atId, AT_VAT);
		createTax(true, deId, atId);
		final I_C_Tax taxDEAT19 = createTax(false, deId, atId);

		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setDocBaseType(X_C_DocType.DOCBASETYPE_ARInvoice);
		docType.setIsOverwriteDateOnComplete(false);
		save(docType);

		final I_C_Invoice invoice = createInvoice(billToAT, NL_VAT);
		invoice.setC_DocType_ID(docType.getC_DocType_ID());
		invoice.setC_DocTypeTarget_ID(docType.getC_DocType_ID());
		invoice.setM_Warehouse_ID(warehouseDEId);
		save(invoice);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);
		createProductLine(invoice, taxDEAT19);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();

		docType.setIsOverwriteDateOnComplete(true);
		save(docType);

		assertThatThrownBy(() -> stamper.stampOrCheck(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_ExemptLineVATaxIdMismatch");
	}

	/**
	 * A hand-added line with a shipment line was taxed from the shipment's location (here the Dutch one), not from the bill-to.
	 */
	@Test
	void handAddedLineWithShipment_usesShipmentLocation()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);

		final I_C_InvoiceLine handAddedLine = createLine(invoice, taxDENL0Exempt);
		handAddedLine.setM_InOutLine_ID(createShipmentLine(deliveryNL).getM_InOutLine_ID());
		save(handAddedLine);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
	}

	/**
	 * Counterpart of {@link #handAddedLineWithShipment_usesShipmentLocation()}: without a shipment line, the same line is resolved from the German bill-to.
	 */
	@Test
	void handAddedExemptLineWithoutShipment_otherVATaxId_fails()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);
		createLine(invoice, taxDENL0Exempt);

		assertThatThrownBy(() -> stamper.stampOrCheck(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_ExemptLineVATaxIdMismatch");
	}

	/**
	 * The stored values follow the candidate lines' final taxes: here the invoice was prepared without values (e.g. its date was changed by hand and its line re-taxed),
	 * and its line shipped to the Dutch address resolves the Dutch VAT ID at completion.
	 */
	@Test
	void candidateLine_storedValuesFollowTheLine()
	{
		final I_C_Invoice invoice = createInvoice(null);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);

		stamper.stampOrCheck(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT);
	}

	/**
	 * Candidate lines that resolve different VAT IDs at completion (e.g. after a re-tax) block the completion, like the lines of a manual invoice.
	 */
	@Test
	void candidateLines_differentVATaxIds_fail()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);
		createCandidateLine(invoice, taxDENL0Exempt, createLocation(createBPartner(AT_VAT), atId, AT_VAT));

		assertThatThrownBy(() -> stamper.stampOrCheck(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_MixedVATaxIds");
	}

	/**
	 * A customer without a fiscal representation and without any partner location that carries a VAT ID cannot use VAT IDs by delivery for lines that are not exempt on a VAT ID:
	 * the invoice stores none, and its lines are not resolved (only their cached taxes are looked at).
	 */
	@Test
	void noFiscalRepresentationAndNoLocationWithVATaxId_notExemptLines_storesNoneWithoutResolving()
	{
		deliveryNL.setVATaxID(null);
		save(deliveryNL);
		billToDE.setVATaxID(null);
		save(billToDE);
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		invoice.setSellerVATaxID(SELLER_VAT);
		invoice.setC_Fiscal_Representation_ID(FISCAL_REPRESENTATION_ID);
		save(invoice);
		createCandidateLine(invoice, taxDEDE19, deliveryNL);
		createLine(invoice, taxDEDE19);

		final ITaxDAO taxDAO = Mockito.spy(Services.get(ITaxDAO.class));
		Services.registerService(ITaxDAO.class, taxDAO);
		final InvoiceVATaxIdService service = Mockito.spy(new InvoiceVATaxIdService());
		final InvoiceVATaxIdStamper stamperWithSpies = new InvoiceVATaxIdStamper(service);

		stamperWithSpies.stampOrCheck(invoice);

		assertThat(invoice.getBuyerVATaxID()).isNull();
		assertThat(invoice.getSellerVATaxID()).isNull();
		assertThat(invoice.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
		Mockito.verify(service, Mockito.never()).resolveIfByDelivery(Mockito.any(), Mockito.any(), Mockito.any());
		Mockito.verify(taxDAO, Mockito.never()).getBy(Mockito.any());
	}

	/**
	 * Without fiscal representations and location VAT IDs, exempt lines are still resolved: their tax was found with a VAT ID, which the invoice must show if it is not the bill partner's.
	 * Here it is the bill partner's own VAT ID (the Dutch address has none), so the invoice stores none; no tax is determined anew.
	 */
	@Test
	void noFiscalRepresentationAndNoLocationWithVATaxId_exemptLinesOnBillPartnerVATaxId_storesNone()
	{
		deliveryNL.setVATaxID(null);
		save(deliveryNL);
		billToDE.setVATaxID(null);
		save(billToDE);
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		invoice.setSellerVATaxID(SELLER_VAT);
		invoice.setC_Fiscal_Representation_ID(FISCAL_REPRESENTATION_ID);
		save(invoice);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);
		createLine(invoice, taxDENL0Exempt);

		final ITaxDAO taxDAO = Mockito.spy(Services.get(ITaxDAO.class));
		Services.registerService(ITaxDAO.class, taxDAO);
		final InvoiceVATaxIdStamper stamperWithSpy = new InvoiceVATaxIdStamper(new InvoiceVATaxIdService());

		stamperWithSpy.stampOrCheck(invoice);

		assertThat(invoice.getBuyerVATaxID()).isNull();
		assertThat(invoice.getSellerVATaxID()).isNull();
		assertThat(invoice.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
		Mockito.verify(taxDAO, Mockito.never()).getBy(Mockito.any());
	}

	/**
	 * Without fiscal representations and location VAT IDs: a line shipped to a third party whose VAT ID is on its partner only and exempt on it stores that VAT ID.
	 */
	@Test
	void noFiscalRepresentationAndNoLocationWithVATaxId_exemptLineOnThirdPartyHeaderVATaxId_storesIt()
	{
		deliveryNL.setVATaxID(null);
		save(deliveryNL);
		billToDE.setVATaxID(null);
		save(billToDE);
		final I_C_BPartner_Location thirdPartyNL = createLocation(createBPartner("NL112233442B01"), load(deliveryNL.getC_Location_ID(), I_C_Location.class).getC_Country_ID(), null);
		final I_C_Invoice invoice = createInvoice(null);
		createCandidateLine(invoice, taxDENL0Exempt, thirdPartyNL);

		stamper.stampOrCheck(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo("NL112233442B01");
	}

	@Test
	void lineWithoutCertificateTax_isNotChecked()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);
		createLine(invoice, taxDEDE19);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
	}

	/**
	 * A candidate invoice prepared before the VAT IDs were stored, whose lines do not use VAT IDs by delivery, completes as before.
	 */
	@Test
	void notStampedInvoice_isNotChecked()
	{
		final I_C_Invoice invoice = createInvoice(null);
		createCandidateLine(invoice, taxDENL0Exempt, billToDE);
		createLine(invoice, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
	}

	/**
	 * A reversal is completed right after its lines were copied; it is not resolved again (which could block it, its lines resolve to different VAT IDs),
	 * it gets the stored values of the reversed invoice.
	 */
	@Test
	void reversal_getsOriginalVATaxIds()
	{
		final I_C_Invoice original = createStampedInvoice();
		final I_C_Invoice reversal = createInvoice(OTHER_DE_VAT);
		reversal.setReversal_ID(original.getC_Invoice_ID());
		save(reversal);
		createLineForShipment(reversal, billToDE);
		createLineForShipment(reversal, deliveryNL);

		assertThatCode(() -> stamper.stampOrCheck(reversal)).doesNotThrowAnyException();
		assertOriginalVATaxIds(reversal);
	}

	/**
	 * A credit memo copied from an invoice gets the invoice's stored values; it is not resolved again either.
	 */
	@Test
	void creditMemo_getsOriginalVATaxIds()
	{
		final I_C_Invoice original = createStampedInvoice();
		final I_C_InvoiceLine originalLine = createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		// the credited line's tax: the line was taxed where the credited line was, whatever its own references resolve today
		createCreditMemoLine(creditMemo, originalLine, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(creditMemo)).doesNotThrowAnyException();
		assertOriginalVATaxIds(creditMemo);
	}

	/**
	 * A credit memo with a line added by hand that credits no line (e.g. a restocking fee, taxed from the German bill-to) next to a credited line:
	 * the added line is checked like one added by hand to a candidate invoice - not exempt, so accepted - and the credit memo keeps the credited invoice's values.
	 */
	@Test
	void creditMemo_handAddedNotExemptLine_isAccepted()
	{
		final I_C_Invoice original = createStampedInvoice();
		final I_C_InvoiceLine originalLine = createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		createCreditMemoLine(creditMemo, originalLine, taxDENL0Exempt);
		createLine(creditMemo, taxDEDE19);

		assertThatCode(() -> stamper.stampOrCheck(creditMemo)).doesNotThrowAnyException();
		assertOriginalVATaxIds(creditMemo);
	}

	/**
	 * A line added by hand to a credit memo that is exempt on a VAT ID other than the stored one (here the German bill-to's) is rejected, as on a candidate invoice.
	 */
	@Test
	void creditMemo_handAddedExemptLineOnOtherVATaxId_fails()
	{
		final I_C_Tax taxDEDE0Exempt = createTax(true, deId, deId);
		final I_C_Invoice original = createStampedInvoice();
		final I_C_InvoiceLine originalLine = createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		createCreditMemoLine(creditMemo, originalLine, taxDENL0Exempt);
		final I_C_InvoiceLine handAddedLine = createLine(creditMemo, taxDEDE0Exempt);
		handAddedLine.setM_InOutLine_ID(createShipmentLine(createLocation(createBPartner(OTHER_DE_VAT), deId, null)).getM_InOutLine_ID());
		save(handAddedLine);

		assertThatThrownBy(() -> stamper.stampOrCheck(creditMemo))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_ExemptLineVATaxIdMismatch");
	}

	/**
	 * A credit memo whose line was re-taxed (e.g. its completion overwrote the date after the registration ended) gets the values of its own line's tax, like any invoice.
	 */
	@Test
	void creditMemo_reTaxedLine_getsItsOwnVATaxIds()
	{
		final I_C_Invoice original = createStampedInvoice();
		final I_C_InvoiceLine originalLine = createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		final I_C_InvoiceLine creditMemoLine = createCreditMemoLine(creditMemo, originalLine, taxDENL0Exempt);
		creditMemoLine.setC_Tax_ID(taxDEDE19.getC_Tax_ID());
		creditMemoLine.setM_InOutLine_ID(createShipmentLine(deliveryNL).getM_InOutLine_ID());
		save(creditMemoLine);

		stamper.stampOrCheck(creditMemo);

		assertThat(creditMemo.getBuyerVATaxID()).isEqualTo(NL_VAT);
		assertThat(creditMemo.getSellerVATaxID()).isNull();
		assertThat(creditMemo.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * The stored values of the credited invoice are copied as they are, also when they are empty (e.g. the invoice was completed before they were stored),
	 * although the credit memo's line would resolve the Dutch VAT ID of its delivery address.
	 */
	@Test
	void creditMemoOfNotStampedInvoice_staysEmpty()
	{
		final I_C_Invoice original = createInvoice(null);
		final I_C_InvoiceLine originalLine = createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		final I_C_InvoiceLine creditMemoLine = createCreditMemoLine(creditMemo, originalLine, taxDENL0Exempt);
		creditMemoLine.setM_InOutLine_ID(createShipmentLine(deliveryNL).getM_InOutLine_ID());
		save(creditMemoLine);

		stamper.stampOrCheck(creditMemo);

		assertThat(creditMemo.getBuyerVATaxID()).isNull();
		assertThat(creditMemo.getSellerVATaxID()).isNull();
		assertThat(creditMemo.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * The sales counter document of a purchase credit memo references that purchase document, whose VAT IDs are never stored:
	 * it is not a copy of a sales invoice, so it gets the values of its own lines.
	 */
	@Test
	void salesCounterCreditMemoOfPurchaseCreditMemo_isResolved()
	{
		final I_C_Invoice purchaseCreditMemo = createInvoice(null);
		purchaseCreditMemo.setIsSOTrx(false);
		save(purchaseCreditMemo);
		final I_C_Invoice counterCreditMemo = createCreditMemo(purchaseCreditMemo);
		createLineForShipment(counterCreditMemo, deliveryNL);

		stamper.stampOrCheck(counterCreditMemo);

		assertThat(counterCreditMemo.getBuyerVATaxID()).isEqualTo(NL_VAT);
	}

	/**
	 * An adjustment charge references the invoice it was copied from, but is no credit memo: it gets the values of its own lines.
	 */
	@Test
	void adjustmentCharge_isResolved()
	{
		final I_C_Invoice original = createStampedInvoice();
		final I_C_Invoice adjustmentCharge = createInvoice(null);
		adjustmentCharge.setC_DocTypeTarget_ID(createDocType(X_C_DocType.DOCBASETYPE_ARInvoice));
		adjustmentCharge.setRef_Invoice_ID(original.getC_Invoice_ID());
		save(adjustmentCharge);
		createLineForShipment(adjustmentCharge, deliveryNL);

		stamper.stampOrCheck(adjustmentCharge);

		assertThat(adjustmentCharge.getBuyerVATaxID()).isEqualTo(NL_VAT);
		assertThat(adjustmentCharge.getSellerVATaxID()).isNull();
		assertThat(adjustmentCharge.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * A line added by hand to a credit memo that is exempt on the same buyer VAT ID, but without the credited invoice's fiscal representation:
	 * the seller VAT ID differs, which the seller message says (not the buyer one).
	 */
	@Test
	void creditMemo_handAddedExemptLineWithOtherSellerVATaxId_failsWithSellerMessage()
	{
		final I_C_Invoice original = createStampedInvoice();
		final I_C_InvoiceLine originalLine = createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		createCreditMemoLine(creditMemo, originalLine, taxDENL0Exempt);
		createLineForShipment(creditMemo, deliveryNL);

		assertThatThrownBy(() -> stamper.stampOrCheck(creditMemo))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_SellerVATaxIdMismatch");
	}

	/**
	 * The mismatch error shows the VAT ID the line's exemption rests on: here the bill partner's (the line resolves to none), not "-".
	 */
	@Test
	void handAddedExemptLineOnBillPartnerVATaxId_errorShowsIt()
	{
		final I_C_Invoice invoice = createInvoice(NL_VAT);
		createCandidateLine(invoice, taxDENL0Exempt, deliveryNL);
		createLine(invoice, createTax(true, deId, deId));

		assertThatThrownBy(() -> stamper.stampOrCheck(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_ExemptLineVATaxIdMismatch")
				.hasMessageContaining(DE_VAT)
				.hasMessageContaining(NL_VAT);
	}

	/**
	 * A credit memo that references the invoice in its header only (made by hand: its lines credit no line) and whose line still has the invoice's exempt tax
	 * was taxed where the invoice was: it gets the invoice's stored values, although the line itself would resolve from the German bill-to.
	 */
	@Test
	void creditMemoReferencingInvoiceInHeaderOnly_lineWithCreditedTax_getsOriginalVATaxIds()
	{
		final I_C_Invoice original = createStampedInvoice();
		createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		createLine(creditMemo, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(creditMemo)).doesNotThrowAnyException();
		assertOriginalVATaxIds(creditMemo);
	}

	/**
	 * A credit memo that references the invoice in its header only, with a line that still has the invoice's exempt tax and a not exempt line added by hand (e.g. a fee):
	 * the fee is checked like a line added by hand, i.e. not at all, and the credit memo gets the invoice's stored values.
	 */
	@Test
	void creditMemoReferencingInvoiceInHeaderOnly_handAddedNotExemptLine_isAccepted()
	{
		final I_C_Invoice original = createStampedInvoice();
		createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		createLine(creditMemo, taxDENL0Exempt);
		createLine(creditMemo, taxDEDE19);

		assertThatCode(() -> stamper.stampOrCheck(creditMemo)).doesNotThrowAnyException();
		assertOriginalVATaxIds(creditMemo);
	}

	/**
	 * A credit memo that references the invoice in its header only and none of whose lines has a tax of the invoice (its lines were re-taxed)
	 * gets the values of its own lines' taxes, like any invoice: here a line shipped to the Dutch address.
	 */
	@Test
	void creditMemoReferencingInvoiceInHeaderOnly_reTaxedLines_getItsOwnVATaxIds()
	{
		final I_C_Invoice original = createStampedInvoice();
		createLine(original, taxDENL0Exempt);
		final I_C_Invoice creditMemo = createCreditMemo(original);
		createLineForShipment(creditMemo, deliveryNL, taxDEDE19);

		stamper.stampOrCheck(creditMemo);

		assertThat(creditMemo.getBuyerVATaxID()).isEqualTo(NL_VAT);
		assertThat(creditMemo.getSellerVATaxID()).isNull();
		assertThat(creditMemo.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * A manual invoice (no source invoice, no stored values) whose line has an exempt Dutch tax but neither shipment line nor order line:
	 * the only location found for it is the German bill-to, which resolves no VAT ID by delivery, so the invoice completes as before and stores none
	 * (its outputs show the bill partner's VAT ID).
	 */
	@Test
	void manualInvoiceWithoutSource_exemptLineWithoutDeliveryToTaxDestinationCountry_storesNone()
	{
		final I_C_Invoice invoice = createInvoice(null);
		createProductLine(invoice, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
		assertThat(invoice.getBuyerVATaxID()).isNull();
		assertThat(invoice.getSellerVATaxID()).isNull();
		assertThat(invoice.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * A copy carries the source invoice's stored values (see {@code AbstractInvoiceBL.copyFrom}). Its line kept the source's exempt Dutch tax,
	 * although the copy has neither shipment line nor order line and its German bill-to would give another tax: the line was taxed where the source's was,
	 * so the copy keeps the source's values.
	 */
	@Test
	void copy_lineKeptSourceTax_keepsSourceVATaxIds()
	{
		createDomesticTaxForAnyBuyer();
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		createProductLine(copy, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(copy)).doesNotThrowAnyException();
		assertOriginalVATaxIds(copy);
	}

	/**
	 * A copy whose line was re-taxed from its German bill-to (it has the tax that location gives) is resolved like any invoice: it stores none.
	 */
	@Test
	void copy_reTaxedLine_resolvesItsOwnVATaxIds()
	{
		final I_C_Tax taxDEDE19AnyBuyer = createDomesticTaxForAnyBuyer();
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		createProductLine(copy, taxDEDE19AnyBuyer);

		stamper.stampOrCheck(copy);

		assertThat(copy.getBuyerVATaxID()).isNull();
		assertThat(copy.getSellerVATaxID()).isNull();
		assertThat(copy.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * A copy with a product line and a line without product (e.g. a charge or freight line), both with the source's exempt Dutch tax.
	 * The re-tax never changes a line without product, so that line kept its source line's tax too: the copy keeps the source's values instead of being rejected as mixed.
	 */
	@Test
	void copy_productLineAndLineWithoutProductKeptSourceTax_keepsSourceVATaxIds()
	{
		createDomesticTaxForAnyBuyer();
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		createProductLine(copy, taxDENL0Exempt);
		createLine(copy, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(copy)).doesNotThrowAnyException();
		assertOriginalVATaxIds(copy);
	}

	/**
	 * A copy whose only line has no product and kept the source's exempt Dutch tax: it keeps the source's values.
	 */
	@Test
	void copy_lineWithoutProductKeptSourceTax_keepsSourceVATaxIds()
	{
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		createLine(copy, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(copy)).doesNotThrowAnyException();
		assertOriginalVATaxIds(copy);
	}

	/**
	 * A copy whose product line kept the source's exempt Dutch tax, and for which the re-tax from the German bill-to finds no tax (there is no domestic tax):
	 * the re-tax would not change it either, so it kept its source line's tax and the copy keeps the source's values.
	 */
	@Test
	void copy_lineWhoseReTaxFindsNoTaxKeptSourceTax_keepsSourceVATaxIds()
	{
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		createProductLine(copy, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(copy)).doesNotThrowAnyException();
		assertOriginalVATaxIds(copy);
	}

	/**
	 * A copy that is switched to another customer before completion must not declare the source customer's VAT IDs:
	 * changing the bill partner drops the carried values, so its line (which kept the source's exempt Dutch tax) is resolved from the new German bill-to, i.e. to none.
	 */
	@Test
	void copy_billPartnerChangedBeforeCompletion_doesNotCarrySourceVATaxIds()
	{
		registerInvoiceInterceptor();
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		final I_C_BPartner otherCustomer = createBPartner(OTHER_DE_VAT);
		setBillTo(copy, createLocation(otherCustomer, deId, OTHER_DE_VAT));
		createLine(copy, taxDENL0Exempt);

		assertThat(copy.getBuyerVATaxID()).as("dropped when the bill partner changed").isNull();
		stamper.stampOrCheck(copy);

		assertThat(copy.getBuyerVATaxID()).isNull();
		assertThat(copy.getSellerVATaxID()).isNull();
		assertThat(copy.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * Like {@link #copy_billPartnerChangedBeforeCompletion_doesNotCarrySourceVATaxIds()}, for a copy that is switched to another bill location of the same customer.
	 */
	@Test
	void copy_billLocationChangedBeforeCompletion_doesNotCarrySourceVATaxIds()
	{
		registerInvoiceInterceptor();
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		final I_C_BPartner customer = load(billToDE.getC_BPartner_ID(), I_C_BPartner.class);
		setBillTo(copy, createLocation(customer, deId, DE_VAT));
		createLine(copy, taxDENL0Exempt);

		stamper.stampOrCheck(copy);

		assertThat(copy.getBuyerVATaxID()).isNull();
		assertThat(copy.getSellerVATaxID()).isNull();
		assertThat(copy.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * Counterpart of {@link #copy_billPartnerChangedBeforeCompletion_doesNotCarrySourceVATaxIds()}: a copy changed otherwise (here its description) keeps the carried values.
	 */
	@Test
	void copy_otherwiseChangedBeforeCompletion_keepsSourceVATaxIds()
	{
		registerInvoiceInterceptor();
		final I_C_Invoice copy = createCopyOfStampedInvoice();
		copy.setDescription("changed");
		save(copy);
		createLine(copy, taxDENL0Exempt);

		stamper.stampOrCheck(copy);

		assertOriginalVATaxIds(copy);
	}

	/**
	 * Two shipments to two Dutch addresses whose VAT IDs are the same one, written differently: the lines resolve the same VAT ID,
	 * so the invoice is not rejected as mixed and stores the VAT ID in its normalised form.
	 */
	@Test
	void manualInvoice_sameVATaxIdWrittenDifferently_isNotMixed()
	{
		final I_C_BPartner customer = load(billToDE.getC_BPartner_ID(), I_C_BPartner.class);
		final int nlId = load(deliveryNL.getC_Location_ID(), I_C_Location.class).getC_Country_ID();
		final I_C_BPartner_Location deliveryNLWrittenDifferently = createLocation(customer, nlId, " nl 1234 56782 b01 ");
		final I_C_Invoice invoice = createInvoice(null);
		createLineForShipment(invoice, deliveryNL);
		createLineForShipment(invoice, deliveryNLWrittenDifferently);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT);
	}

	/**
	 * Counterpart of {@link #manualInvoiceWithoutSource_exemptLineWithoutDeliveryToTaxDestinationCountry_storesNone()}: with the shipment to the Dutch address the line resolves the Dutch VAT ID.
	 */
	@Test
	void manualInvoice_exemptLineWithDeliveryToTaxDestinationCountry_storesItsVATaxId()
	{
		final I_C_Invoice invoice = createInvoice(null);
		createLineForShipment(invoice, deliveryNL);

		stamper.stampOrCheck(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT);
	}

	/**
	 * Without fiscal representations and location VAT IDs (VAT IDs by delivery are not used) such a line completes as before and the invoice stores none.
	 */
	@Test
	void noFiscalRepresentationAndNoLocationWithVATaxId_exemptLineWithoutDeliveryToTaxDestinationCountry_storesNone()
	{
		deliveryNL.setVATaxID(null);
		save(deliveryNL);
		billToDE.setVATaxID(null);
		save(billToDE);
		final I_C_Invoice invoice = createInvoice(null);
		createLine(invoice, taxDENL0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
		assertThat(invoice.getBuyerVATaxID()).isNull();
	}

	private I_C_Invoice createStampedInvoice()
	{
		final I_C_Invoice original = createInvoice(NL_VAT);
		original.setSellerVATaxID(SELLER_VAT);
		original.setC_Fiscal_Representation_ID(FISCAL_REPRESENTATION_ID);
		save(original);
		return original;
	}

	/**
	 * The domestic standard rate the re-tax gives a line billed to the German bill-to, whose partner has a VAT ID (empty {@code RequiresTaxCertificate}, i.e. with and without VAT ID).
	 */
	private I_C_Tax createDomesticTaxForAnyBuyer()
	{
		final I_C_Tax tax = createTax(false, deId, deId);
		tax.setRequiresTaxCertificate(null);
		save(tax);
		return tax;
	}

	/**
	 * A copy of an invoice with stored values, as {@code AbstractInvoiceBL.copyFrom} creates it: it carries them; it leaves from the German warehouse.
	 */
	private I_C_Invoice createCopyOfStampedInvoice()
	{
		final I_C_Invoice copy = createStampedInvoice();
		copy.setM_Warehouse_ID(warehouseDEId);
		save(copy);
		return copy;
	}

	private void registerInvoiceInterceptor()
	{
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new de.metas.invoicecandidate.modelvalidator.C_Invoice(Mockito.mock(InvoiceWithDetailsService.class), stamper));
	}

	private static void setBillTo(final I_C_Invoice invoice, final I_C_BPartner_Location billTo)
	{
		invoice.setC_BPartner_ID(billTo.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(billTo.getC_BPartner_Location_ID());
		invoice.setC_BPartner_Location_Value_ID(billTo.getC_Location_ID());
		save(invoice);
	}

	private I_C_Invoice createCreditMemo(final I_C_Invoice original)
	{
		final I_C_Invoice creditMemo = createInvoice(null);
		creditMemo.setC_DocTypeTarget_ID(createDocType(X_C_DocType.DOCBASETYPE_ARCreditMemo));
		creditMemo.setRef_Invoice_ID(original.getC_Invoice_ID());
		save(creditMemo);
		return creditMemo;
	}

	private I_C_InvoiceLine createCreditMemoLine(final I_C_Invoice creditMemo, final I_C_InvoiceLine creditedLine, final I_C_Tax tax)
	{
		final I_C_InvoiceLine line = createLine(creditMemo, tax);
		line.setRef_InvoiceLine_ID(creditedLine.getC_InvoiceLine_ID());
		save(line);
		return line;
	}

	private static void assertOriginalVATaxIds(final I_C_Invoice invoice)
	{
		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT);
		assertThat(invoice.getSellerVATaxID()).isEqualTo(SELLER_VAT);
		assertThat(invoice.getC_Fiscal_Representation_ID()).isEqualTo(FISCAL_REPRESENTATION_ID);
	}

	/**
	 * A manual invoice whose lines resolve no VAT ID of an address and no fiscal representation completes as before:
	 * here the two domestic shipments went to partners with different VAT IDs on the partner only (central billing); their VAT IDs did not decide the domestic tax.
	 */
	@Test
	void manualInvoiceWithoutAddressVATaxIdOrFiscalRepresentation_isNotStamped()
	{
		final I_C_BPartner_Location deliveryPartner1 = createLocation(createBPartner(DE_VAT), deId, null);
		final I_C_BPartner_Location deliveryPartner2 = createLocation(createBPartner(OTHER_DE_VAT), deId, null);
		final I_C_Invoice invoice = createInvoice(null);
		createLineForShipment(invoice, deliveryPartner1, taxDEDE19);
		createLineForShipment(invoice, deliveryPartner2, taxDEDE19);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
		assertThat(invoice.getBuyerVATaxID()).isNull();
	}

	/**
	 * A delivery address that carries the partner's own VAT ID and one without VAT ID: both resolve the value the invoice shows without stored values,
	 * so nothing is stored (as for candidates, which go on one invoice).
	 */
	@Test
	void manualInvoice_addressVATaxIdEqualsPartnerVATaxId_isNotStamped()
	{
		final I_C_BPartner customer = load(billToDE.getC_BPartner_ID(), I_C_BPartner.class);
		final I_C_BPartner_Location deliveryWithPartnerVAT = createLocation(customer, deId, DE_VAT);
		final I_C_BPartner_Location deliveryWithoutVAT = createLocation(customer, deId, null);
		// an exempt tax of the delivery country, so the exemption could rest on the addresses' VAT IDs
		final I_C_Tax taxDEDE0Exempt = createTax(true, deId, deId);
		final I_C_Invoice invoice = createInvoice(null);
		createLineForShipment(invoice, deliveryWithPartnerVAT, taxDEDE0Exempt);
		createLineForShipment(invoice, deliveryWithoutVAT, taxDEDE0Exempt);

		assertThatCode(() -> stamper.stampOrCheck(invoice)).doesNotThrowAnyException();
		assertThat(invoice.getBuyerVATaxID()).isNull();
		assertThat(invoice.getSellerVATaxID()).isNull();
		assertThat(invoice.getC_Fiscal_Representation_ID()).isLessThanOrEqualTo(0);
	}

	/**
	 * A candidate invoice without stored values (its lines do not use VAT IDs by delivery) still gets the hand-added exempt line checked
	 * when that line does use one: here it was shipped to the Dutch address with its own Dutch VAT ID.
	 */
	@Test
	void invoiceWithoutStoredValues_handAddedExemptLineByDelivery_fails()
	{
		final I_C_Invoice invoice = createInvoice(null);
		createCandidateLine(invoice, taxDEDE19, billToDE);

		final I_C_InvoiceLine handAddedLine = createLine(invoice, taxDENL0Exempt);
		handAddedLine.setM_InOutLine_ID(createShipmentLine(deliveryNL).getM_InOutLine_ID());
		save(handAddedLine);

		assertThatThrownBy(() -> stamper.stampOrCheck(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("C_Invoice_ExemptLineVATaxIdMismatch");
	}

	private I_C_Invoice createInvoice(@Nullable final String buyerVATaxId)
	{
		return createInvoice(billToDE, buyerVATaxId);
	}

	private I_C_Invoice createInvoice(final I_C_BPartner_Location billTo, @Nullable final String buyerVATaxId)
	{
		final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
		invoice.setAD_Org_ID(orgId);
		invoice.setIsSOTrx(true);
		invoice.setDateInvoiced(DATE);
		invoice.setC_BPartner_ID(billTo.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(billTo.getC_BPartner_Location_ID());
		invoice.setC_BPartner_Location_Value_ID(billTo.getC_Location_ID());
		invoice.setBuyerVATaxID(buyerVATaxId);
		save(invoice);
		return invoice;
	}

	/**
	 * A candidate line for a shipment to the given location, i.e. taxed from that location.
	 */
	private void createCandidateLine(final I_C_Invoice invoice, final I_C_Tax tax, final I_C_BPartner_Location delivery)
	{
		final I_C_InvoiceLine line = createLine(invoice, tax);
		line.setM_InOutLine_ID(createShipmentLine(delivery).getM_InOutLine_ID());
		save(line);

		final I_C_Invoice_Line_Alloc alloc = newInstance(I_C_Invoice_Line_Alloc.class);
		alloc.setAD_Org_ID(orgId);
		alloc.setC_InvoiceLine_ID(line.getC_InvoiceLine_ID());
		save(alloc);
	}

	private I_C_InvoiceLine createLine(final I_C_Invoice invoice, final I_C_Tax tax)
	{
		final I_C_InvoiceLine line = newInstance(I_C_InvoiceLine.class);
		line.setAD_Org_ID(orgId);
		line.setC_Invoice_ID(invoice.getC_Invoice_ID());
		line.setC_Tax_ID(tax.getC_Tax_ID());
		save(line);
		return line;
	}

	/**
	 * A line with product and tax category, i.e. one the re-tax recomputes.
	 */
	private I_C_InvoiceLine createProductLine(final I_C_Invoice invoice, final I_C_Tax tax)
	{
		final I_C_InvoiceLine line = createLine(invoice, tax);
		line.setM_Product_ID(productId);
		line.setC_TaxCategory_ID(TAX_CATEGORY_ID);
		save(line);
		return line;
	}

	private I_C_OrderLine createOrderLine(final I_C_BPartner_Location delivery, final I_C_Tax tax)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setAD_Org_ID(orgId);
		order.setIsSOTrx(true);
		save(order);

		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		orderLine.setAD_Org_ID(orgId);
		orderLine.setC_Order_ID(order.getC_Order_ID());
		orderLine.setC_BPartner_ID(delivery.getC_BPartner_ID());
		orderLine.setC_BPartner_Location_ID(delivery.getC_BPartner_Location_ID());
		orderLine.setC_BPartner_Location_Value_ID(delivery.getC_Location_ID());
		orderLine.setM_Warehouse_ID(warehouseDEId);
		orderLine.setDatePromised(DATE);
		orderLine.setC_Tax_ID(tax.getC_Tax_ID());
		save(orderLine);
		return orderLine;
	}

	private int createWarehouse(final I_C_BPartner_Location warehouseLocation)
	{
		final I_M_Warehouse warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setAD_Org_ID(orgId);
		warehouse.setC_BPartner_ID(warehouseLocation.getC_BPartner_ID());
		warehouse.setC_BPartner_Location_ID(warehouseLocation.getC_BPartner_Location_ID());
		save(warehouse);
		return warehouse.getM_Warehouse_ID();
	}

	private I_M_InOutLine createShipmentLine(final I_C_BPartner_Location delivery)
	{
		final I_M_InOut shipment = newInstance(I_M_InOut.class);
		shipment.setAD_Org_ID(orgId);
		shipment.setIsSOTrx(true);
		shipment.setMovementDate(DATE);
		shipment.setC_BPartner_ID(delivery.getC_BPartner_ID());
		shipment.setC_BPartner_Location_ID(delivery.getC_BPartner_Location_ID());
		shipment.setC_BPartner_Location_Value_ID(delivery.getC_Location_ID());
		save(shipment);

		final I_M_InOutLine shipmentLine = newInstance(I_M_InOutLine.class);
		shipmentLine.setAD_Org_ID(orgId);
		shipmentLine.setM_InOut_ID(shipment.getM_InOut_ID());
		save(shipmentLine);
		return shipmentLine;
	}

	private void createLineForShipment(final I_C_Invoice invoice, final I_C_BPartner_Location delivery)
	{
		createLineForShipment(invoice, delivery, taxDENL0Exempt);
	}

	private void createLineForShipment(final I_C_Invoice invoice, final I_C_BPartner_Location delivery, final I_C_Tax tax)
	{
		final I_C_InvoiceLine line = createLine(invoice, tax);
		line.setM_InOutLine_ID(createShipmentLine(delivery).getM_InOutLine_ID());
		save(line);
	}

	private I_C_BPartner createBPartner(@Nullable final String vatTaxId)
	{
		final I_C_BPartner bpartner = newInstance(I_C_BPartner.class);
		bpartner.setC_BP_Group_ID(group.getC_BP_Group_ID());
		bpartner.setVATaxID(vatTaxId);
		save(bpartner);
		return bpartner;
	}

	private static int createDocType(final String docBaseType)
	{
		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setDocBaseType(docBaseType);
		save(docType);
		return docType.getC_DocType_ID();
	}

	private static int createCountry(final String countryCode)
	{
		final I_C_Country country = newInstance(I_C_Country.class);
		country.setCountryCode(countryCode);
		save(country);
		return country.getC_Country_ID();
	}

	private I_C_BPartner_Location createLocation(final I_C_BPartner bpartner, final int countryId, @Nullable final String vatTaxId)
	{
		final I_C_Location location = newInstance(I_C_Location.class);
		location.setAD_Org_ID(orgId);
		location.setC_Country_ID(countryId);
		save(location);

		final I_C_BPartner_Location bpartnerLocation = newInstance(I_C_BPartner_Location.class);
		bpartnerLocation.setAD_Org_ID(orgId);
		bpartnerLocation.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		bpartnerLocation.setC_Location_ID(location.getC_Location_ID());
		bpartnerLocation.setVATaxID(vatTaxId);
		save(bpartnerLocation);
		return bpartnerLocation;
	}

	private I_C_Tax createTax(final boolean requiresTaxCertificate, final int fromCountryId, final int toCountryId)
	{
		final I_C_Tax tax = newInstance(I_C_Tax.class);
		tax.setAD_Org_ID(orgId);
		tax.setName(requiresTaxCertificate ? "exempt" : "standard");
		tax.setC_Country_ID(fromCountryId);
		tax.setTo_Country_ID(toCountryId);
		tax.setRequiresTaxCertificate(requiresTaxCertificate ? "Y" : "N");
		tax.setIsSmallbusiness(null);
		tax.setIsFiscalRepresentation(null);
		tax.setValidFrom(TimeUtil.parseTimestamp("2020-01-01"));
		tax.setValidTo(TimeUtil.parseTimestamp("9999-12-31"));
		tax.setSOPOType(SOPOType.SALES_TAX.getCode());
		tax.setC_TaxCategory_ID(TAX_CATEGORY_ID);
		tax.setRate(requiresTaxCertificate ? BigDecimal.ZERO : new BigDecimal("19"));
		save(tax);
		return tax;
	}
}
