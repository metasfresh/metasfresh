/*
 * #%L
 * de.metas.cucumber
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

package de.metas.cucumber.stepdefs.einvoice;

import com.google.common.collect.ImmutableMap;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.einvoice.EInvoiceCiiService;
import de.metas.einvoice.EInvoiceCiiService.GenerateAndValidateResult;
import de.metas.invoice.InvoiceId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Invoice;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Generates the EN 16931 (CII) e-invoice of a sales invoice through the production service and asserts what it carries.
 * The generated e-invoices are kept per scenario, by name.
 */
@RequiredArgsConstructor
public class EInvoiceCii_StepDef
{
	private static final String RSM = "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100";
	private static final String RAM = "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100";

	private static final String BUYER = "//rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction/ram:ApplicableHeaderTradeAgreement/ram:BuyerTradeParty";
	private static final String SHIP_TO = "//rsm:CrossIndustryInvoice/rsm:SupplyChainTradeTransaction/ram:ApplicableHeaderTradeDelivery/ram:ShipToTradeParty";

	/** the column of the assertion table and the e-invoice element (EN 16931 business term) it is read from */
	private static final Map<String, String> XPATH_BY_COLUMN = ImmutableMap.<String, String>builder()
			.put("BuyerVATaxID", BUYER + "/ram:SpecifiedTaxRegistration[ram:ID/@schemeID='VA']/ram:ID") // BT-48
			.put("DeliverToName", SHIP_TO + "/ram:Name") // BT-70
			.put("DeliverToAddress1", SHIP_TO + "/ram:PostalTradeAddress/ram:LineOne") // BT-75
			.put("DeliverToCity", SHIP_TO + "/ram:PostalTradeAddress/ram:CityName") // BT-77
			.put("DeliverToPostal", SHIP_TO + "/ram:PostalTradeAddress/ram:PostcodeCode") // BT-78
			.put("DeliverToCountry", SHIP_TO + "/ram:PostalTradeAddress/ram:CountryID") // BT-80
			.build();

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final C_Invoice_StepDefData invoiceTable;

	private final Map<String, GenerateAndValidateResult> eInvoicesByName = new HashMap<>();

	/**
	 * Generates the e-invoice the way the e-invoice recipient of the invoice would receive it, from the invoice as stored right now.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When the CII e-invoice "cii_1" is generated for invoice "invoice_1"
	 * </pre>
	 */
	@When("the CII e-invoice {string} is generated for invoice {string}")
	public void generate_cii(@NonNull final String name, @NonNull final String invoiceIdentifier)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);
		final InvoiceId invoiceId = InvoiceId.ofRepoId(invoice.getC_Invoice_ID());

		final EInvoiceCiiService eInvoiceCiiService = SpringContextHolder.instance.getBean(EInvoiceCiiService.class);
		final GenerateAndValidateResult result = trxManager.callInThreadInheritedTrx(() -> eInvoiceCiiService.generateAndValidate(invoiceId))
				.orElseThrow(() -> new AdempiereException("The partner of invoice " + invoiceIdentifier + " is not an e-invoice recipient"));
		eInvoicesByName.put(name, result);
	}

	/**
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then the CII e-invoice "cii_1" passes the EN 16931 validation
	 * </pre>
	 */
	@Then("the CII e-invoice {string} passes the EN 16931 validation")
	public void cii_is_valid(@NonNull final String name)
	{
		final GenerateAndValidateResult result = getEInvoice(name);
		assertThat(result.getValidationResult().getFatalAndErrorRuleIds())
				.as("fatal and error rules failed by the CII e-invoice %s", name)
				.isEmpty();
	}

	/**
	 * Asserts the buyer VAT ID (BT-48) and the deliver-to party (BT-70, BT-75, BT-77, BT-78, BT-80) of the e-invoice.
	 * A {@code null} cell expects the element to be absent.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>BuyerVATaxID</b> — (optional) BT-48<br>
	 *   <b>DeliverToName</b> — (optional) BT-70<br>
	 *   <b>DeliverToAddress1</b> — (optional) BT-75<br>
	 *   <b>DeliverToCity</b> — (optional) BT-77<br>
	 *   <b>DeliverToPostal</b> — (optional) BT-78<br>
	 *   <b>DeliverToCountry</b> — (optional) BT-80<br>
	 * @cucumber.example
	 * <pre>
	 * Then the CII e-invoice "cii_1" carries:
	 *   | BuyerVATaxID   | DeliverToName      | DeliverToCountry |
	 *   | NL000000000B01 | Test Warehouse NL  | NL               |
	 * </pre>
	 */
	@Then("the CII e-invoice {string} carries:")
	public void cii_carries(@NonNull final String name, @NonNull final DataTable dataTable)
	{
		final Document document = parse(getEInvoice(name).getCiiXml());
		final SoftAssertions softly = new SoftAssertions();
		DataTableRows.of(dataTable).forEach(row -> assertRow(name, document, row, softly));
		softly.assertAll();
	}

	/**
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then the CII e-invoice "cii_after_edit" is identical to the CII e-invoice "cii_before_edit"
	 * </pre>
	 */
	@Then("the CII e-invoice {string} is identical to the CII e-invoice {string}")
	public void cii_is_identical(@NonNull final String name, @NonNull final String otherName)
	{
		assertThat(getEInvoice(name).getCiiXml()).as("CII e-invoice %s vs. %s", name, otherName).isEqualTo(getEInvoice(otherName).getCiiXml());
	}

	private void assertRow(@NonNull final String name, @NonNull final Document document, @NonNull final DataTableRow row, @NonNull final SoftAssertions softly)
	{
		XPATH_BY_COLUMN.forEach((column, xpathExpression) -> row.getAsOptionalString(column).ifPresent(expected -> {
			final List<String> actualValues = evaluate(document, xpathExpression);
			final String expectedValue = DataTableUtil.nullToken2Null(expected);
			if (expectedValue == null)
			{
				softly.assertThat(actualValues).as("%s of CII e-invoice %s", column, name).isEmpty();
			}
			else
			{
				softly.assertThat(actualValues).as("%s of CII e-invoice %s", column, name).containsExactly(expectedValue);
			}
		}));
	}

	@NonNull
	private GenerateAndValidateResult getEInvoice(@NonNull final String name)
	{
		final GenerateAndValidateResult result = eInvoicesByName.get(name);
		assertThat(result).as("CII e-invoice %s has been generated", name).isNotNull();
		return result;
	}

	@NonNull
	private static Document parse(@NonNull final String xml)
	{
		try
		{
			final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			factory.setNamespaceAware(true);
			return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
		}
		catch (final Exception e)
		{
			throw AdempiereException.wrapIfNeeded(e);
		}
	}

	@NonNull
	private static List<String> evaluate(@NonNull final Document document, @NonNull final String xpathExpression)
	{
		try
		{
			final XPath xpath = XPathFactory.newInstance().newXPath();
			xpath.setNamespaceContext(new NamespaceContext()
			{
				@Override
				public String getNamespaceURI(final String prefix)
				{
					switch (prefix)
					{
						case "rsm":
							return RSM;
						case "ram":
							return RAM;
						default:
							return null;
					}
				}

				@Override
				public String getPrefix(final String namespaceURI) {throw new UnsupportedOperationException();}

				@Override
				public Iterator<String> getPrefixes(final String namespaceURI) {throw new UnsupportedOperationException();}
			});

			final NodeList nodes = (NodeList)xpath.evaluate(xpathExpression, document, XPathConstants.NODESET);
			final List<String> values = new ArrayList<>();
			for (int i = 0; i < nodes.getLength(); i++)
			{
				values.add(nodes.item(i).getTextContent());
			}
			return values;
		}
		catch (final Exception e)
		{
			throw AdempiereException.wrapIfNeeded(e);
		}
	}
}
