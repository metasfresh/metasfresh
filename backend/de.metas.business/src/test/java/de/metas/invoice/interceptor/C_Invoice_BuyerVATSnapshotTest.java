/*
 * #%L
 * de.metas.business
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

package de.metas.invoice.interceptor;

import com.google.common.collect.ImmutableList;
import de.metas.adempiere.model.I_C_Invoice;
import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.allocation.api.IAllocationBL;
import de.metas.allocation.api.IAllocationDAO;
import de.metas.business.BusinessTestHelper;
import de.metas.document.location.impl.DocumentLocationBL;
import de.metas.greeting.GreetingRepository;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.due_date.InvoiceDueDateProviderService;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.order.IOrderBL;
import de.metas.organization.IOrgDAO;
import de.metas.payment.api.IPaymentBL;
import de.metas.payment.api.IPaymentDAO;
import de.metas.payment.paymentterm.repository.IPaymentTermRepository;
import de.metas.payment.reservation.PaymentReservationService;
import de.metas.pricing.service.IPriceListDAO;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * BEFORE_COMPLETE snapshot of the buyer's own VAT ID and the final destination onto a sales invoice, and the
 * no-fallback guard for tax-free intra-Community (EN16931 category K) lines.
 */
class C_Invoice_BuyerVATSnapshotTest
{
	private static final String NL_VAT_ID = "NL000000000B01";
	private static final String NL_VAT_ID_2 = "NL000000001B01";
	private static final String DE_VAT_ID = "DE000000000";

	private IInvoiceBL invoiceBL;
	private C_Invoice interceptor;

	private I_C_BPartner billToPartner;
	private I_C_BPartner warehousePartner;
	private int nextLineNo;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		SpringContextHolder.registerJUnitBean(new GreetingRepository()); // required by the address renderer

		Services.registerService(IOrgDAO.class, Mockito.mock(IOrgDAO.class));
		Services.registerService(IPriceListDAO.class, Mockito.mock(IPriceListDAO.class));
		Services.registerService(IPaymentDAO.class, Mockito.mock(IPaymentDAO.class));
		Services.registerService(IPaymentBL.class, Mockito.mock(IPaymentBL.class));
		Services.registerService(IAllocationBL.class, Mockito.mock(IAllocationBL.class));
		Services.registerService(IAllocationDAO.class, Mockito.mock(IAllocationDAO.class));
		Services.registerService(IOrderBL.class, Mockito.mock(IOrderBL.class));
		Services.registerService(IPaymentTermRepository.class, Mockito.mock(IPaymentTermRepository.class));

		invoiceBL = Mockito.mock(IInvoiceBL.class);
		Services.registerService(IInvoiceBL.class, invoiceBL);

		interceptor = new C_Invoice(
				Mockito.mock(PaymentReservationService.class),
				DocumentLocationBL.newInstanceForUnitTesting(),
				Mockito.mock(InvoiceDueDateProviderService.class));

		billToPartner = bpartner("Bill-to DE", DE_VAT_ID);
		warehousePartner = bpartner("Warehouse operator", DE_VAT_ID);
		nextLineNo = 10;
	}

	@Test
	void kLine_locationHasOwnVatId_snapshotsVatIdDestinationAndCapturedLocation()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_Invoice invoice = salesInvoice();
		final I_M_InOut shipment = shipmentTo(warehousePartner, nlLocation);
		kLine(invoice, shipment);

		interceptor.snapshotBuyerVATaxID(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(nlLocation.getC_Location_ID());
		assertThat(invoice.getDeliverToName()).isEqualTo(warehousePartner.getName());
		assertThat(invoice.getDeliverToAddress()).contains(warehousePartner.getName());
	}

	@Test
	void kLine_locationVatIdBlank_headerVatIdIsNoFallback_blocksCompletion()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		assertThatThrownBy(() -> interceptor.snapshotBuyerVATaxID(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(C_Invoice.MSG_BuyerVATaxIDMissing.toAD_Message());
		assertThat(invoice.getBuyerVATaxID()).isNull();
	}

	@Test
	void nonKLine_locationVatIdBlank_noGuard_noSnapshot()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		line(invoice, shipmentTo(warehousePartner, nlLocation), "S");

		interceptor.snapshotBuyerVATaxID(invoice);

		assertSnapshotEmpty(invoice);
	}

	@Test
	void noKLine_clearsStaleSnapshotFromACopiedInvoice()
	{
		final I_C_Invoice invoice = salesInvoice();
		invoice.setBuyerVATaxID(NL_VAT_ID);
		invoice.setDeliverTo_Location_ID(123);
		invoice.setDeliverToName("stale");
		invoice.setDeliverToAddress("stale address");
		line(invoice, null, "S");

		interceptor.snapshotBuyerVATaxID(invoice);

		assertSnapshotEmpty(invoice);
	}

	@Test
	void kLine_recomputesSnapshotOverStaleCopiedValues()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_Invoice invoice = salesInvoice();
		invoice.setBuyerVATaxID("NL999999999B99");
		invoice.setDeliverToName("stale");
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		interceptor.snapshotBuyerVATaxID(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverToName()).isEqualTo(warehousePartner.getName());
	}

	@Test
	void reversal_copiesOriginalsSnapshot_andNeverRunsTheGuard()
	{
		final I_C_Invoice original = salesInvoice();
		original.setBuyerVATaxID(NL_VAT_ID);
		original.setDeliverTo_Location_ID(4711);
		original.setDeliverToName("Original destination");
		original.setDeliverToAddress("Original address");
		InterfaceWrapperHelper.saveRecord(original);

		// the location lost its VAT ID since the original was completed: a guard run would throw
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice reversal = salesInvoice();
		reversal.setReversal_ID(original.getC_Invoice_ID());
		kLine(reversal, shipmentTo(warehousePartner, nlLocation));
		Mockito.when(invoiceBL.isReversal(reversal)).thenReturn(true);

		interceptor.snapshotBuyerVATaxID(reversal);

		assertThat(reversal.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(reversal.getDeliverTo_Location_ID()).isEqualTo(4711);
		assertThat(reversal.getDeliverToName()).isEqualTo("Original destination");
		assertThat(reversal.getDeliverToAddress()).isEqualTo("Original address");
	}

	@Test
	void creditMemoFromSourceInvoice_kLineWithoutShipment_takesSourcesSnapshot()
	{
		final I_C_Invoice source = salesInvoice();
		source.setBuyerVATaxID(NL_VAT_ID);
		source.setDeliverTo_Location_ID(4711);
		source.setDeliverToName("Source destination");
		source.setDeliverToAddress("Source address");
		InterfaceWrapperHelper.saveRecord(source);

		final I_C_Invoice creditMemo = salesInvoice();
		creditMemo.setRef_Invoice_ID(source.getC_Invoice_ID());
		kLine(creditMemo, null);

		interceptor.snapshotBuyerVATaxID(creditMemo);

		assertThat(creditMemo.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(creditMemo.getDeliverTo_Location_ID()).isEqualTo(4711);
		assertThat(creditMemo.getDeliverToName()).isEqualTo("Source destination");
		assertThat(creditMemo.getDeliverToAddress()).isEqualTo("Source address");
	}

	@Test
	void sourceInvoiceReferenced_butKLineHasShipment_ownShipToWinsAndGuardApplies()
	{
		final I_C_Invoice source = salesInvoice();
		source.setBuyerVATaxID(NL_VAT_ID);
		InterfaceWrapperHelper.saveRecord(source);

		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		invoice.setRef_Invoice_ID(source.getC_Invoice_ID());
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		assertThatThrownBy(() -> interceptor.snapshotBuyerVATaxID(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(C_Invoice.MSG_BuyerVATaxIDMissing.toAD_Message());
	}

	@Test
	void manualInvoice_kLineWithoutShipmentAndWithoutSourceInvoice_noSnapshot_noGuard()
	{
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, null);

		interceptor.snapshotBuyerVATaxID(invoice);

		assertSnapshotEmpty(invoice);
	}

	@Test
	void severalKLinesWithDifferentShipTo_firstLineNumberWins()
	{
		final I_C_BPartner_Location nlLocation1 = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_BPartner_Location nlLocation2 = location(warehousePartner, "NL", NL_VAT_ID_2);
		final I_C_Invoice invoice = salesInvoice();
		final I_C_InvoiceLine lineB = kLine(invoice, shipmentTo(warehousePartner, nlLocation2), 20);
		final I_C_InvoiceLine lineA = kLine(invoice, shipmentTo(warehousePartner, nlLocation1), 10);
		Mockito.when(invoiceBL.getLines(InvoiceId.ofRepoId(invoice.getC_Invoice_ID())))
				.thenReturn(ImmutableList.of(lineB, lineA)); // deliberately not in line order

		interceptor.snapshotBuyerVATaxID(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(nlLocation1.getC_Location_ID());
	}

	@Test
	void purchaseInvoice_isLeftUntouched()
	{
		final I_C_Invoice invoice = salesInvoice();
		invoice.setIsSOTrx(false);
		invoice.setBuyerVATaxID("untouched");
		line(invoice, null, "S");

		interceptor.snapshotBuyerVATaxID(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo("untouched");
	}

	// ---------------------------------------------------------------------------------------------

	private static void assertSnapshotEmpty(final I_C_Invoice invoice)
	{
		assertThat(invoice.getBuyerVATaxID()).isNull();
		assertThat(invoice.getDeliverTo_Location_ID()).isLessThanOrEqualTo(0);
		assertThat(invoice.getDeliverToName()).isNull();
		assertThat(invoice.getDeliverToAddress()).isNull();
	}

	private I_C_BPartner bpartner(final String name, @Nullable final String vatId)
	{
		final I_C_BPartner bpartner = BusinessTestHelper.createBPartner(name);
		bpartner.setVATaxID(vatId);
		InterfaceWrapperHelper.saveRecord(bpartner);
		return bpartner;
	}

	private I_C_BPartner_Location location(final I_C_BPartner bpartner, final String countryCode, @Nullable final String vatId)
	{
		final I_C_Location cLocation = InterfaceWrapperHelper.newInstance(I_C_Location.class);
		final I_C_Country country = InterfaceWrapperHelper.newInstance(I_C_Country.class);
		country.setCountryCode(countryCode);
		country.setName(countryCode);
		country.setDisplaySequence("@BP@ @A1@ @C@ @CO@");
		country.setDisplaySequenceLocal("@BP@ @A1@ @C@ @CO@");
		InterfaceWrapperHelper.saveRecord(country);
		cLocation.setC_Country_ID(country.getC_Country_ID());
		cLocation.setCity("Rotterdam");
		cLocation.setAddress1("Warehouse street 1");
		InterfaceWrapperHelper.saveRecord(cLocation);

		final I_C_BPartner_Location location = BusinessTestHelper.createBPartnerLocation(bpartner);
		location.setC_Location_ID(cLocation.getC_Location_ID());
		location.setVATaxID(vatId);
		InterfaceWrapperHelper.saveRecord(location);
		return location;
	}

	private I_C_Invoice salesInvoice()
	{
		final I_C_Invoice invoice = InterfaceWrapperHelper.newInstance(I_C_Invoice.class);
		invoice.setIsSOTrx(true);
		invoice.setC_BPartner_ID(billToPartner.getC_BPartner_ID());
		InterfaceWrapperHelper.saveRecord(invoice);
		Mockito.when(invoiceBL.getLines(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()))).thenAnswer(inv -> invoiceLines(invoice));
		return invoice;
	}

	private final Map<Integer, List<I_C_InvoiceLine>> linesByInvoiceId = new HashMap<>();

	private List<I_C_InvoiceLine> invoiceLines(final I_C_Invoice invoice)
	{
		return linesByInvoiceId.getOrDefault(invoice.getC_Invoice_ID(), Collections.emptyList());
	}

	private I_M_InOut shipmentTo(final I_C_BPartner partner, final I_C_BPartner_Location location)
	{
		final I_M_InOut shipment = InterfaceWrapperHelper.newInstance(I_M_InOut.class);
		shipment.setIsSOTrx(true);
		shipment.setC_BPartner_ID(partner.getC_BPartner_ID());
		shipment.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		InterfaceWrapperHelper.saveRecord(shipment);
		return shipment;
	}

	private I_C_InvoiceLine kLine(final I_C_Invoice invoice, @Nullable final I_M_InOut shipment)
	{
		return kLine(invoice, shipment, nextLineNo += 10);
	}

	private I_C_InvoiceLine kLine(final I_C_Invoice invoice, @Nullable final I_M_InOut shipment, final int lineNo)
	{
		return line(invoice, shipment, "K", lineNo);
	}

	private I_C_InvoiceLine line(final I_C_Invoice invoice, @Nullable final I_M_InOut shipment, final String en16931Category)
	{
		return line(invoice, shipment, en16931Category, nextLineNo += 10);
	}

	private I_C_InvoiceLine line(final I_C_Invoice invoice, @Nullable final I_M_InOut shipment, final String en16931Category, final int lineNo)
	{
		final I_C_Tax tax = InterfaceWrapperHelper.newInstance(I_C_Tax.class);
		tax.setEN16931VATCategory(en16931Category);
		InterfaceWrapperHelper.saveRecord(tax);

		final I_C_InvoiceLine line = InterfaceWrapperHelper.newInstance(I_C_InvoiceLine.class);
		line.setC_Invoice_ID(invoice.getC_Invoice_ID());
		line.setLine(lineNo);
		line.setC_Tax_ID(tax.getC_Tax_ID());
		if (shipment != null)
		{
			final I_M_InOutLine shipmentLine = InterfaceWrapperHelper.newInstance(I_M_InOutLine.class);
			shipmentLine.setM_InOut_ID(shipment.getM_InOut_ID());
			InterfaceWrapperHelper.saveRecord(shipmentLine);
			line.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		}
		InterfaceWrapperHelper.saveRecord(line);

		linesByInvoiceId.computeIfAbsent(invoice.getC_Invoice_ID(), k -> new ArrayList<>()).add(line);
		return line;
	}
}
