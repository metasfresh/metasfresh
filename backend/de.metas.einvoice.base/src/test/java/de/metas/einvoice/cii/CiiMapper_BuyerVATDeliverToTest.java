package de.metas.einvoice.cii;

import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.einvoice.EInvoiceFormat;
import de.metas.einvoice.EInvoiceRecipientConfig;
import de.metas.einvoice.cii.model.CrossIndustryInvoiceType;
import de.metas.einvoice.cii.model.ObjectFactory;
import lombok.NonNull;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Org;
import org.compiere.model.I_AD_OrgInfo;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Currency;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_InvoiceTax;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xmlunit.assertj.XmlAssert;

import javax.xml.bind.JAXBContext;
import javax.xml.bind.Marshaller;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * BT-48 (buyer VAT id) and the deliver-to party (BT-70, BG-15, BT-80) of a tax-free intra-Community
 * invoice (VAT category K) must come from the invoice snapshot only (EN 16931 BR-IC-02 / BR-IC-12).
 * All identifiers below are synthetic.
 */
public class CiiMapper_BuyerVATDeliverToTest
{
	private static final String SNAPSHOT_NL_VAT_ID = "NL000000000B01";
	private static final String HEADER_VAT_ID = "DE000000000";
	private static final String SELLER_VAT_ID = "DE999999999";

	private static final String TRADE_TRANSACTION = "//rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction";
	private static final String BUYER = TRADE_TRANSACTION + "/ram:ApplicableHeaderTradeAgreement/ram:BuyerTradeParty";
	private static final String DELIVERY = TRADE_TRANSACTION + "/ram:ApplicableHeaderTradeDelivery";
	private static final String SHIP_TO = DELIVERY + "/ram:ShipToTradeParty";
	private static final String SETTLEMENT = TRADE_TRANSACTION + "/ram:ApplicableHeaderTradeSettlement";

	@BeforeEach
	void setUp()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	void kInvoiceWithSnapshot_emitsSnapshotBuyerVatId_andDeliverToParty() throws Exception
	{
		final I_C_Location deliverToLocation = newLocation("NL", "Zwischenstraat 1", "Amsterdam", "1011AA");
		final I_C_Invoice invoice = newKInvoice();
		invoice.setBuyerVATaxID(SNAPSHOT_NL_VAT_ID);
		invoice.setDeliverToName("Lagerhuis NL B.V.");
		invoice.setDeliverTo_Location_ID(deliverToLocation.getC_Location_ID());
		saveRecord(invoice);

		final CrossIndustryInvoiceType cii = map(invoice);
		final XmlAssert xml = toXmlAssert(cii);

		// EN 16931 schematron (bundled CiiValidator): BR-IC-02 / BR-IC-12 satisfied, no fatal/error rule at all
		final CiiValidationResult validation = new CiiValidator().validate(toXml(cii));
		assertThat(validation.getFatalAndErrorRuleIds()).isEmpty();

		// BT-48 = snapshot (BR-IC-02), not the partner's header VAT id
		xml.valueByXPath(BUYER + "/ram:SpecifiedTaxRegistration/ram:ID").isEqualTo(SNAPSHOT_NL_VAT_ID);
		xml.valueByXPath(BUYER + "/ram:SpecifiedTaxRegistration/ram:ID/@schemeID").isEqualTo("VA");
		xml.valueByXPath("count(" + BUYER + "/ram:SpecifiedTaxRegistration)").isEqualTo("1");

		// deliver-to party (BT-70, BG-15) incl. BT-80 country (BR-IC-12)
		xml.valueByXPath(SHIP_TO + "/ram:Name").isEqualTo("Lagerhuis NL B.V.");
		xml.valueByXPath(SHIP_TO + "/ram:PostalTradeAddress/ram:LineOne").isEqualTo("Zwischenstraat 1");
		xml.valueByXPath(SHIP_TO + "/ram:PostalTradeAddress/ram:CityName").isEqualTo("Amsterdam");
		xml.valueByXPath(SHIP_TO + "/ram:PostalTradeAddress/ram:PostcodeCode").isEqualTo("1011AA");
		xml.valueByXPath(SHIP_TO + "/ram:PostalTradeAddress/ram:CountryID").isEqualTo("NL");

		// BR-IC-02: seller VAT id present; BT-72 still emitted
		xml.valueByXPath(TRADE_TRANSACTION + "/ram:ApplicableHeaderTradeAgreement/ram:SellerTradeParty/ram:SpecifiedTaxRegistration[ram:ID/@schemeID='VA']/ram:ID")
				.isEqualTo(SELLER_VAT_ID);
		xml.valueByXPath(DELIVERY + "/ram:ActualDeliverySupplyChainEvent/ram:OccurrenceDateTime/udt:DateTimeString").isEqualTo("20240615");

		// BT-120 exemption reason unchanged (generic default)
		xml.valueByXPath(SETTLEMENT + "/ram:ApplicableTradeTax[ram:CategoryCode='K']/ram:ExemptionReason")
				.isEqualTo("Intra-community supply");
	}

	@Test
	void invoiceWithoutSnapshot_isUnchanged_headerVatId_noDeliverTo() throws Exception
	{
		final I_C_Invoice invoice = newKInvoice();

		final CrossIndustryInvoiceType cii = map(invoice);
		final XmlAssert xml = toXmlAssert(cii);

		// negative control: without the deliver-to party BR-IC-12 fires (proves the validator sees the difference)
		assertThat(new CiiValidator().validate(toXml(cii)).getFatalAndErrorRuleIds()).contains("BR-IC-12");

		xml.valueByXPath(BUYER + "/ram:SpecifiedTaxRegistration/ram:ID").isEqualTo(HEADER_VAT_ID);
		xml.valueByXPath("count(" + SHIP_TO + ")").isEqualTo("0");
	}

	/** Out of scope = blank snapshot VAT id: stray deliver-to columns must not change a single byte of the output. */
	@Test
	void blankSnapshotVatId_outputIsByteIdenticalToPlainInvoice() throws Exception
	{
		final I_C_Invoice invoice = newKInvoice();
		final String before = toXml(map(invoice));

		final I_C_Location stray = newLocation("NL", "Zwischenstraat 1", "Amsterdam", "1011AA");
		invoice.setBuyerVATaxID("  ");
		invoice.setDeliverToName("Lagerhuis NL B.V.");
		invoice.setDeliverTo_Location_ID(stray.getC_Location_ID());
		saveRecord(invoice);

		assertThat(toXml(map(invoice))).isEqualTo(before);
	}

	// ===== fixtures =====

	private CrossIndustryInvoiceType map(final I_C_Invoice invoice)
	{
		return new CiiMapper().map(invoice, EInvoiceRecipientConfig.builder().format(EInvoiceFormat.ZUGFeRD).build());
	}

	private I_C_Location newLocation(final String countryCode, final String address1, final String city, final String postal)
	{
		final I_C_Country country = newInstance(I_C_Country.class);
		country.setCountryCode(countryCode);
		saveRecord(country);
		final I_C_Location location = newInstance(I_C_Location.class);
		location.setC_Country_ID(country.getC_Country_ID());
		location.setAddress1(address1);
		location.setCity(city);
		location.setPostal(postal);
		saveRecord(location);
		return location;
	}

	/** A 0% tax-free (category K) invoice; the buyer's header VAT id is {@link #HEADER_VAT_ID}. No snapshot set. */
	private I_C_Invoice newKInvoice()
	{
		final I_AD_Org org = newInstance(I_AD_Org.class);
		saveRecord(org);
		final I_C_Location sellerLocation = newLocation("DE", "Verkaufsweg 2", "Berlin", "10115");
		final I_C_BPartner sellerBP = newInstance(I_C_BPartner.class);
		sellerBP.setName("Seller GmbH");
		sellerBP.setVATaxID(SELLER_VAT_ID);
		sellerBP.setAD_OrgBP_ID(org.getAD_Org_ID());
		saveRecord(sellerBP);
		final I_C_BPartner_Location sellerBPLoc = newInstance(I_C_BPartner_Location.class);
		sellerBPLoc.setC_BPartner_ID(sellerBP.getC_BPartner_ID());
		sellerBPLoc.setC_Location_ID(sellerLocation.getC_Location_ID());
		saveRecord(sellerBPLoc);
		final I_AD_OrgInfo orgInfo = newInstance(I_AD_OrgInfo.class);
		orgInfo.setAD_Org_ID(org.getAD_Org_ID());
		orgInfo.setOrg_BPartner_ID(sellerBP.getC_BPartner_ID());
		saveRecord(orgInfo);

		final I_C_Location buyerLocation = newLocation("DE", "Kaufstrasse 3", "Hamburg", "20095");
		final I_C_BPartner buyerBP = newInstance(I_C_BPartner.class);
		buyerBP.setName("Buyer AG");
		buyerBP.setVATaxID(HEADER_VAT_ID);
		saveRecord(buyerBP);
		final I_C_BPartner_Location buyerBPLoc = newInstance(I_C_BPartner_Location.class);
		buyerBPLoc.setC_BPartner_ID(buyerBP.getC_BPartner_ID());
		buyerBPLoc.setC_Location_ID(buyerLocation.getC_Location_ID());
		saveRecord(buyerBPLoc);

		final I_C_Currency currency = newInstance(I_C_Currency.class);
		currency.setISO_Code("EUR");
		currency.setDescription("EUR");
		currency.setStdPrecision(2);
		saveRecord(currency);
		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setDocBaseType("ARI");
		saveRecord(docType);

		final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
		invoice.setAD_Org_ID(org.getAD_Org_ID());
		invoice.setDocumentNo("RE-2024-K001");
		invoice.setDateInvoiced(Timestamp.valueOf(LocalDate.of(2024, 6, 15).atStartOfDay()));
		invoice.setC_Currency_ID(currency.getC_Currency_ID());
		invoice.setC_DocType_ID(docType.getC_DocType_ID());
		invoice.setC_BPartner_ID(buyerBP.getC_BPartner_ID());
		invoice.setC_BPartner_Location_ID(buyerBPLoc.getC_BPartner_Location_ID());
		invoice.setTotalLines(new BigDecimal("500.00"));
		invoice.setGrandTotal(new BigDecimal("500.00"));
		invoice.setPaymentRule("T");
		saveRecord(invoice);

		final I_C_Tax taxK = newInstance(I_C_Tax.class);
		taxK.setName("Innergemeinschaftliche Lieferung 0%");
		taxK.setEN16931VATCategory("K");
		taxK.setRate(BigDecimal.ZERO);
		saveRecord(taxK);
		final I_C_InvoiceTax invoiceTax = newInstance(I_C_InvoiceTax.class);
		invoiceTax.setC_Invoice_ID(invoice.getC_Invoice_ID());
		invoiceTax.setC_Tax_ID(taxK.getC_Tax_ID());
		invoiceTax.setTaxBaseAmt(new BigDecimal("500.00"));
		invoiceTax.setTaxAmt(BigDecimal.ZERO);
		saveRecord(invoiceTax);

		final I_C_UOM uom = newInstance(I_C_UOM.class);
		uom.setName("Stück");
		uom.setX12DE355("PCE");
		saveRecord(uom);
		final I_M_Product product = newInstance(I_M_Product.class);
		product.setName("Testprodukt");
		product.setValue("TP-K1");
		saveRecord(product);
		final I_C_InvoiceLine line = newInstance(I_C_InvoiceLine.class);
		line.setC_Invoice_ID(invoice.getC_Invoice_ID());
		line.setLine(10);
		line.setM_Product_ID(product.getM_Product_ID());
		line.setC_UOM_ID(uom.getC_UOM_ID());
		line.setC_Tax_ID(taxK.getC_Tax_ID());
		line.setQtyInvoiced(BigDecimal.ONE);
		line.setPriceActual(new BigDecimal("500.00"));
		line.setLineNetAmt(new BigDecimal("500.00"));
		saveRecord(line);

		return invoice;
	}

	private String toXml(@NonNull final CrossIndustryInvoiceType cii) throws Exception
	{
		final Marshaller marshaller = JAXBContext.newInstance(CrossIndustryInvoiceType.class, ObjectFactory.class).createMarshaller();
		marshaller.setProperty(Marshaller.JAXB_FORMATTED_OUTPUT, true);
		final StringWriter sw = new StringWriter();
		marshaller.marshal(new ObjectFactory().createCrossIndustryInvoice(cii), sw);
		return sw.toString();
	}

	private XmlAssert toXmlAssert(@NonNull final CrossIndustryInvoiceType cii) throws Exception
	{
		final Map<String, String> ns = new HashMap<>();
		ns.put("rsm", "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100");
		ns.put("ram", "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100");
		ns.put("udt", "urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100");
		return XmlAssert.assertThat(toXml(cii)).withNamespaceContext(ns);
	}
}
