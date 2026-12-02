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

package de.metas.invoice.buyervat;

import de.metas.adempiere.model.I_C_Invoice;
import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.business.BusinessTestHelper;
import de.metas.greeting.GreetingRepository;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Org;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.I_M_MatchInv;
import org.compiere.model.X_M_MatchInv;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * BEFORE_COMPLETE snapshot of the buyer's own VAT ID and the final destination onto a sales invoice, and the
 * no-fallback guard for tax-free intra-Community (EN16931 category K) lines.
 */
class InvoiceBuyerVATSnapshotServiceTest
{
	private static final String NL_VAT_ID = "NL000000000B01";
	private static final String NL_VAT_ID_2 = "NL000000001B01";
	private static final String DE_VAT_ID = "DE000000000";

	private InvoiceBuyerVATSnapshotService service;

	private I_AD_Org org;
	private I_C_BPartner billToPartner;
	private I_C_BPartner warehousePartner;
	private int nextLineNo;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		BusinessTestHelper.registerPostingServiceStandIn(); // MatchInvoiceService builds an invoice BL, which looks up IPostingService eagerly
		SpringContextHolder.registerJUnitBean(new GreetingRepository()); // required by the address renderer

		service = InvoiceBuyerVATSnapshotService.newInstanceForUnitTesting();

		org = org(true);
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

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(nlLocation.getC_Location_ID());
		assertThat(invoice.getDeliverToName()).isEqualTo(warehousePartner.getName());
		assertThat(invoice.getDeliverToAddress()).contains("Warehouse street 1").contains("Rotterdam");
		assertThat(invoice.getDeliverToAddress()).doesNotContain(warehousePartner.getName()); // fixture names do not occur in the street or city
	}

	@Test
	void kLine_locationHasOwnName_deliverToNameIsTheLocationsNameAndTheAddressHasNoPartnerBlock()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", NL_VAT_ID);
		nlLocation.setBPartnerName("Warehouse NL B.V.");
		nlLocation.setBPartnerName2("Dock 3");
		InterfaceWrapperHelper.saveRecord(nlLocation);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getDeliverToName()).isEqualTo("Warehouse NL B.V. Dock 3");
		assertThat(invoice.getDeliverToAddress())
				.contains("Warehouse street 1")
				.doesNotContain("Warehouse NL B.V.")
				.doesNotContain("Dock 3")
				.doesNotContain(warehousePartner.getName());
	}

	@Test
	void kLine_locationVatIdBlank_headerVatIdIsNoFallback_blocksCompletion()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		assertThatThrownBy(() -> service.snapshotAndGuard(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(InvoiceBuyerVATSnapshotService.MSG_BuyerVATaxIDMissing.toAD_Message());
		assertThat(invoice.getBuyerVATaxID()).isNull();
	}

	@Test
	void orgSwitchOff_kLine_locationVatIdBlank_completesWithoutSnapshot()
	{
		org = org(false);
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		service.snapshotAndGuard(invoice);

		assertSnapshotEmpty(invoice);
	}

	@Test
	void orgSwitchOff_kLine_locationHasOwnVatId_snapshotsAsWithSwitchOn()
	{
		org = org(false);
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(nlLocation.getC_Location_ID());
		assertThat(invoice.getDeliverToName()).isEqualTo(warehousePartner.getName());
	}

	@Test
	void orgSwitchOff_clearsStaleSnapshotWhenLocationHasNoVatId()
	{
		org = org(false);
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		invoice.setBuyerVATaxID("NL999999999B99");
		invoice.setDeliverToName("stale");
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		service.snapshotAndGuard(invoice);

		assertSnapshotEmpty(invoice);
	}

	@Test
	void orgSwitchOff_severalKLines_firstLocationWithoutVatId_snapshotsFirstLocationWithOwnVatId()
	{
		org = org(false);
		final I_C_BPartner_Location withoutVat = location(warehousePartner, "NL", null);
		final I_C_BPartner_Location withVat = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, withoutVat), 10);
		kLine(invoice, shipmentTo(warehousePartner, withVat), 20);

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(withVat.getC_Location_ID());
	}

	@Test
	void nonKLine_locationVatIdBlank_noGuard_noSnapshot()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		line(invoice, shipmentTo(warehousePartner, nlLocation), "S");

		service.snapshotAndGuard(invoice);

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

		service.snapshotAndGuard(invoice);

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

		service.snapshotAndGuard(invoice);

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

		service.snapshotAndGuard(reversal);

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

		service.snapshotAndGuard(creditMemo);

		assertThat(creditMemo.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(creditMemo.getDeliverTo_Location_ID()).isEqualTo(4711);
		assertThat(creditMemo.getDeliverToName()).isEqualTo("Source destination");
		assertThat(creditMemo.getDeliverToAddress()).isEqualTo("Source address");
	}

	@Test
	void creditMemoFromSourceInvoice_kLineHasShipment_takesSourcesSnapshot_andNeverRunsTheGuard()
	{
		final I_C_Invoice source = salesInvoice();
		source.setBuyerVATaxID(NL_VAT_ID);
		source.setDeliverTo_Location_ID(4711);
		source.setDeliverToName("Source destination");
		source.setDeliverToAddress("Source address");
		InterfaceWrapperHelper.saveRecord(source);

		// the location lost its VAT ID since the source invoice was completed: a guard run would throw
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice creditMemo = salesInvoice();
		creditMemo.setRef_Invoice_ID(source.getC_Invoice_ID());
		kLine(creditMemo, shipmentTo(warehousePartner, nlLocation));

		service.snapshotAndGuard(creditMemo);

		assertThat(creditMemo.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(creditMemo.getDeliverTo_Location_ID()).isEqualTo(4711);
		assertThat(creditMemo.getDeliverToName()).isEqualTo("Source destination");
		assertThat(creditMemo.getDeliverToAddress()).isEqualTo("Source address");
	}

	@Test
	void sourceInvoiceWithoutSnapshot_kLineHasShipment_ownShipToWinsAndGuardApplies()
	{
		final I_C_Invoice source = salesInvoice();
		source.setDeliverToName("Source destination without a buyer VAT ID");
		InterfaceWrapperHelper.saveRecord(source);

		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		invoice.setRef_Invoice_ID(source.getC_Invoice_ID());
		kLine(invoice, shipmentTo(warehousePartner, nlLocation));

		assertThatThrownBy(() -> service.snapshotAndGuard(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(InvoiceBuyerVATSnapshotService.MSG_BuyerVATaxIDMissing.toAD_Message());
	}

	@Test
	void kLineCombiningTwoShipments_resolvesTheShipToThroughTheMaterialMatches_snapshots()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_Invoice invoice = salesInvoice();
		kLineMatchedTo(invoice, 10, shipmentTo(warehousePartner, nlLocation), shipmentTo(warehousePartner, nlLocation));

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(nlLocation.getC_Location_ID());
		assertThat(invoice.getDeliverToName()).isEqualTo(warehousePartner.getName());
	}

	@Test
	void kLineCombiningTwoShipments_secondShipToWithoutOwnVatId_blocksCompletion()
	{
		final I_C_BPartner_Location withVat = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_BPartner_Location withoutVat = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		kLineMatchedTo(invoice, 10, shipmentTo(warehousePartner, withVat), shipmentTo(warehousePartner, withoutVat));

		assertThatThrownBy(() -> service.snapshotAndGuard(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(InvoiceBuyerVATSnapshotService.MSG_BuyerVATaxIDMissing.toAD_Message());
	}

	@Test
	void kLineMatchedToAShipment_costMatchesAreIgnored_onlyMaterialMatchesCount()
	{
		final I_C_BPartner_Location withVat = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_BPartner_Location withoutVat = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		final I_C_InvoiceLine line = kLineMatchedTo(invoice, 10, shipmentTo(warehousePartner, withVat));
		matchInv(line, shipmentTo(warehousePartner, withoutVat), X_M_MatchInv.TYPE_Cost);

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
	}

	@Test
	void manualInvoice_kLineWithoutShipmentAndWithoutSourceInvoice_noSnapshot_noGuard()
	{
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, null);

		service.snapshotAndGuard(invoice);

		assertSnapshotEmpty(invoice);
	}

	@Test
	void severalKLinesWithDifferentShipTo_firstLineNumberWins()
	{
		final I_C_BPartner_Location nlLocation1 = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_BPartner_Location nlLocation2 = location(warehousePartner, "NL", NL_VAT_ID_2);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocation2), 20); // deliberately created before the lower line number
		kLine(invoice, shipmentTo(warehousePartner, nlLocation1), 10);

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
		assertThat(invoice.getDeliverTo_Location_ID()).isEqualTo(nlLocation1.getC_Location_ID());
	}

	@Test
	void severalKLines_laterLineShippedToLocationWithoutOwnVatId_blocksCompletion()
	{
		final I_C_BPartner_Location nlLocationWithVat = location(warehousePartner, "NL", NL_VAT_ID);
		final I_C_BPartner_Location nlLocationWithoutVat = location(warehousePartner, "NL", null);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipmentTo(warehousePartner, nlLocationWithVat), 10);
		kLine(invoice, shipmentTo(warehousePartner, nlLocationWithoutVat), 20);

		assertThatThrownBy(() -> service.snapshotAndGuard(invoice))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(InvoiceBuyerVATSnapshotService.MSG_BuyerVATaxIDMissing.toAD_Message());
		// the message names the offending line and its delivery address
		assertThatThrownBy(() -> service.snapshotAndGuard(invoice))
				.hasMessageContaining("20")
				.hasMessageContaining(warehousePartner.getName());
	}

	@Test
	void kLine_shipmentIsInactive_stillSnapshots()
	{
		final I_C_BPartner_Location nlLocation = location(warehousePartner, "NL", NL_VAT_ID);
		final I_M_InOut shipment = shipmentTo(warehousePartner, nlLocation);
		shipment.setIsActive(false);
		InterfaceWrapperHelper.saveRecord(shipment);
		final I_C_Invoice invoice = salesInvoice();
		kLine(invoice, shipment);

		service.snapshotAndGuard(invoice);

		assertThat(invoice.getBuyerVATaxID()).isEqualTo(NL_VAT_ID);
	}

	@Test
	void purchaseInvoice_isLeftUntouched()
	{
		final I_C_Invoice invoice = salesInvoice();
		invoice.setIsSOTrx(false);
		invoice.setBuyerVATaxID("untouched");
		line(invoice, null, "S");

		service.snapshotAndGuard(invoice);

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

	private static I_AD_Org org(final boolean buyerVATaxIDRequiredOnDelivery)
	{
		final I_AD_Org org = InterfaceWrapperHelper.newInstance(I_AD_Org.class);
		org.setName("Org");
		org.setIsBuyerVATaxIDRequiredOnDelivery(buyerVATaxIDRequiredOnDelivery);
		InterfaceWrapperHelper.saveRecord(org);
		return org;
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
		invoice.setAD_Org_ID(org.getAD_Org_ID());
		invoice.setC_BPartner_ID(billToPartner.getC_BPartner_ID());
		InterfaceWrapperHelper.saveRecord(invoice);
		return invoice;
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

		return line;
	}

	/**
	 * A K line that combines several shipment lines, as invoice-candidate processing creates it for one order line delivered in
	 * several shipments: no M_InOutLine_ID of its own, one material match per shipment line.
	 */
	private I_C_InvoiceLine kLineMatchedTo(final I_C_Invoice invoice, final int lineNo, final I_M_InOut... shipments)
	{
		final I_C_InvoiceLine line = kLine(invoice, null, lineNo);
		for (final I_M_InOut shipment : shipments)
		{
			matchInv(line, shipment, X_M_MatchInv.TYPE_Material);
		}
		return line;
	}

	private static void matchInv(final I_C_InvoiceLine invoiceLine, final I_M_InOut shipment, final String type)
	{
		final I_M_InOutLine shipmentLine = InterfaceWrapperHelper.newInstance(I_M_InOutLine.class);
		shipmentLine.setM_InOut_ID(shipment.getM_InOut_ID());
		InterfaceWrapperHelper.saveRecord(shipmentLine);

		final I_M_MatchInv matchInv = InterfaceWrapperHelper.newInstance(I_M_MatchInv.class);
		matchInv.setType(type);
		matchInv.setC_Invoice_ID(invoiceLine.getC_Invoice_ID());
		matchInv.setC_InvoiceLine_ID(invoiceLine.getC_InvoiceLine_ID());
		matchInv.setM_InOut_ID(shipment.getM_InOut_ID());
		matchInv.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		InterfaceWrapperHelper.saveRecord(matchInv);
	}
}
