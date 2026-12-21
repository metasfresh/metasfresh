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

import de.metas.cucumber.stepdefs.invoice.C_InvoiceLine_StepDefData;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.cucumber.stepdefs.mail.Mailpit_StepDef;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.assertj.core.api.SoftAssertions;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_InvoiceLine;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.annotation.Nullable;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Step definitions that inspect the factur-x.xml (CII) <b>embedded</b> in the ZUGFeRD PDF that was emailed to Mailpit.
 *
 * <p>The PDF is fetched with {@link Mailpit_StepDef#fetchLatestMessagePdfAttachment(String)} (the same attachment the
 * {@code ... with the zugferd pdf of invoice ...} step validates), the XML is extracted with the Mustang
 * {@link ZUGFeRDImporter} and parsed as plain DOM, addressing elements by their local names.
 */
@RequiredArgsConstructor
public class EInvoiceXmlAssert_StepDef
{
	@NonNull private final Mailpit_StepDef mailpitStepDef;
	@NonNull private final C_Invoice_StepDefData invoiceTable;
	@NonNull private final C_InvoiceLine_StepDefData invoiceLineTable;

	/**
	 * Asserts, on the e-invoice XML embedded in the ZUGFeRD PDF of the latest Mailpit message, that an invoice line
	 * with a <i>negative</i> unit price (e.g. a compensation-group bonus: quantity 1 x price -3,84) is emitted
	 * EN 16931-conformant, and that the document totals equal the invoice's:
	 * <ul>
	 *   <li>BT-146 (item net price) is not negative, and equals the absolute value of the line's {@code PriceActual};</li>
	 *   <li>BT-129 (billed quantity) equals {@code -QtyInvoiced};</li>
	 *   <li>BT-131 (line net amount) equals the invoice line's {@code LineNetAmt} (sign untouched);</li>
	 *   <li>BT-106 (sum of line net amounts) equals the sum of the BT-131 of all lines and the invoice's {@code TotalLines};</li>
	 *   <li>BT-109 (total without VAT) equals the invoice's {@code TotalLines};</li>
	 *   <li>BT-112 (total with VAT) equals the invoice's {@code GrandTotal}.</li>
	 * </ul>
	 * The invoice line is matched to its XML line through BT-126 (the line number, {@code C_InvoiceLine.Line}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, C_InvoiceLine_StepDefData (a line registered e.g. by {@code validate invoice lines for ...})
	 * @cucumber.example
	 * <pre>
	 * Then the e-invoice XML embedded in the zugferd pdf mailed from "billing@metasfresh.local" for invoice "invoice" has the negative-price line "invoice_bonus" as positive price times negative quantity and totals equal to the invoice
	 * </pre>
	 */
	@Then("the e-invoice XML embedded in the zugferd pdf mailed from {string} for invoice {string} has the negative-price line {string} as positive price times negative quantity and totals equal to the invoice")
	public void assertNegativePriceLineAndTotals(
			@NonNull final String fromAddress,
			@NonNull final String invoiceIdentifier,
			@NonNull final String invoiceLineIdentifier)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);
		InterfaceWrapperHelper.refresh(invoice);
		final I_C_InvoiceLine invoiceLine = invoiceLineTable.get(invoiceLineIdentifier);
		InterfaceWrapperHelper.refresh(invoiceLine);

		final BigDecimal priceActual = invoiceLine.getPriceActual();
		if (priceActual.signum() >= 0)
		{
			throw new AdempiereException("Test fixture error: invoice line " + invoiceLineIdentifier + " is expected to have a negative PriceActual but has " + priceActual);
		}

		final Document xml = parseEmbeddedXml(mailpitStepDef.fetchLatestMessagePdfAttachment(fromAddress));

		final Node lineNode = findLineByBT126(xml, String.valueOf(invoiceLine.getLine()));
		final BigDecimal bt146 = amount(lineNode, "SpecifiedLineTradeAgreement", "NetPriceProductTradePrice", "ChargeAmount");
		final BigDecimal bt129 = amount(lineNode, "SpecifiedLineTradeDelivery", "BilledQuantity");
		final BigDecimal bt131 = amount(lineNode, "SpecifiedLineTradeSettlement", "SpecifiedTradeSettlementLineMonetarySummation", "LineTotalAmount");

		final Node monetarySummation = single(xml.getDocumentElement(),
				"SupplyChainTradeTransaction", "ApplicableHeaderTradeSettlement", "SpecifiedTradeSettlementHeaderMonetarySummation");
		final BigDecimal bt106 = amount(monetarySummation, "LineTotalAmount");
		final BigDecimal bt109 = amount(monetarySummation, "TaxBasisTotalAmount");
		final BigDecimal bt112 = amount(monetarySummation, "GrandTotalAmount");

		BigDecimal sumOfAllBt131 = BigDecimal.ZERO;
		for (final Node otherLine : lineNodes(xml))
		{
			sumOfAllBt131 = sumOfAllBt131.add(amount(otherLine, "SpecifiedLineTradeSettlement", "SpecifiedTradeSettlementLineMonetarySummation", "LineTotalAmount"));
		}

		final SoftAssertions softly = new SoftAssertions();
		softly.assertThat(bt146.signum()).as("BT-146 (item net price) must not be negative (BR-27); was " + bt146).isGreaterThanOrEqualTo(0);
		softly.assertThat(bt146).as("BT-146 == |PriceActual|").isEqualByComparingTo(priceActual.abs());
		softly.assertThat(bt129).as("BT-129 (billed quantity) == -QtyInvoiced").isEqualByComparingTo(invoiceLine.getQtyInvoiced().negate());
		softly.assertThat(bt131).as("BT-131 (line net amount) == C_InvoiceLine.LineNetAmt").isEqualByComparingTo(invoiceLine.getLineNetAmt());
		softly.assertThat(bt106).as("BT-106 (sum of line net amounts) == sum of all BT-131").isEqualByComparingTo(sumOfAllBt131);
		softly.assertThat(bt106).as("BT-106 == C_Invoice.TotalLines").isEqualByComparingTo(invoice.getTotalLines());
		softly.assertThat(bt109).as("BT-109 (total without VAT) == C_Invoice.TotalLines").isEqualByComparingTo(invoice.getTotalLines());
		softly.assertThat(bt112).as("BT-112 (total with VAT) == C_Invoice.GrandTotal").isEqualByComparingTo(invoice.getGrandTotal());
		softly.assertAll();
	}

	private static Document parseEmbeddedXml(@NonNull final byte[] pdfBytes)
	{
		try
		{
			final ZUGFeRDImporter importer = new ZUGFeRDImporter(new ByteArrayInputStream(pdfBytes));
			if (!importer.canParse())
			{
				throw new AdempiereException("The PDF attachment carries no parseable embedded factur-x.xml");
			}
			final byte[] xmlBytes = importer.getRawXML();

			final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			factory.setNamespaceAware(true);
			return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
		}
		catch (final AdempiereException e)
		{
			throw e;
		}
		catch (final Exception e)
		{
			throw new AdempiereException("Failed extracting/parsing the embedded factur-x.xml of the PDF attachment", e);
		}
	}

	private static List<Node> lineNodes(@NonNull final Document xml)
	{
		final Node transaction = single(xml.getDocumentElement(), "SupplyChainTradeTransaction");
		return children(transaction, "IncludedSupplyChainTradeLineItem");
	}

	private static Node findLineByBT126(@NonNull final Document xml, @NonNull final String lineId)
	{
		final List<Node> matches = new ArrayList<>();
		for (final Node lineNode : lineNodes(xml))
		{
			final Node lineIdNode = single(lineNode, "AssociatedDocumentLineDocument", "LineID");
			if (lineId.equals(lineIdNode.getTextContent().trim()))
			{
				matches.add(lineNode);
			}
		}
		if (matches.size() != 1)
		{
			throw new AdempiereException("Expected exactly one e-invoice line with BT-126 '" + lineId + "' but found " + matches.size());
		}
		return matches.get(0);
	}

	private static BigDecimal amount(@NonNull final Node parent, @NonNull final String... path)
	{
		final String text = single(parent, path).getTextContent().trim();
		return new BigDecimal(text);
	}

	private static Node single(@NonNull final Node parent, @NonNull final String... path)
	{
		Node current = parent;
		for (final String localName : path)
		{
			final List<Node> found = children(current, localName);
			if (found.size() != 1)
			{
				throw new AdempiereException("Expected exactly one <" + localName + "> below <" + current.getLocalName() + "> in the embedded e-invoice XML but found " + found.size());
			}
			current = found.get(0);
		}
		return current;
	}

	private static List<Node> children(@NonNull final Node parent, @Nullable final String localName)
	{
		final List<Node> result = new ArrayList<>();
		final NodeList nodes = parent.getChildNodes();
		for (int i = 0; i < nodes.getLength(); i++)
		{
			final Node child = nodes.item(i);
			if (child.getNodeType() == Node.ELEMENT_NODE && (localName == null || localName.equals(child.getLocalName())))
			{
				result.add(child);
			}
		}
		return result;
	}
}
