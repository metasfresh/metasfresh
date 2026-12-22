/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2023 metas GmbH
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

package de.metas.cucumber.stepdefs.invoice;

import com.google.common.collect.ImmutableList;
import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.common.util.Check;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.activity.C_Activity_StepDefData;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_TaxCategory_StepDefData;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOutLine_StepDefData;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.matchinv.service.MatchInvoiceService;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.invoice.service.IInvoiceLineBL;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.money.MoneyService;
import de.metas.product.ProductId;
import de.metas.project.ProjectId;
import de.metas.quantity.Quantity;
import de.metas.tax.api.ITaxDAO;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.uom.X12DE355;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Activity;
import org.compiere.model.I_C_Invoice;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import static de.metas.adempiere.model.I_C_InvoiceLine.COLUMNNAME_IsManualPrice;
import static de.metas.adempiere.model.I_C_InvoiceLine.COLUMNNAME_Price_UOM_ID;
import static de.metas.adempiere.model.I_C_InvoiceLine.COLUMNNAME_QtyInvoicedInPriceUOM;
import static de.metas.adempiere.model.I_C_InvoiceLine.COLUMNNAME_TaxAmtInfo;
import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_Discount;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_LineNetAmt;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_PriceActual;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_PriceEntered;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyInvoiced;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_Invoice_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_Processed;
import static org.compiere.model.I_C_InvoiceLine.COLUMNNAME_C_InvoiceLine_ID;
import static org.compiere.model.I_C_InvoiceLine.COLUMNNAME_C_UOM_ID;
import static org.compiere.model.I_C_InvoiceLine.COLUMNNAME_Line;
import static org.compiere.model.I_M_Product.COLUMNNAME_M_Product_ID;

@RequiredArgsConstructor
public class C_InvoiceLine_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IInvoiceBL invoiceBL = Services.get(IInvoiceBL.class);
	private final IInvoiceLineBL invoiceLineBL = Services.get(IInvoiceLineBL.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final ITaxDAO taxDAO = Services.get(ITaxDAO.class);
	private final MoneyService moneyService = SpringContextHolder.instance.getBean(MoneyService.class);
	private final MatchInvoiceService matchInvoiceService = SpringContextHolder.instance.getBean(MatchInvoiceService.class);

	private final C_Invoice_StepDefData invoiceTable;
	private final C_InvoiceLine_StepDefData invoiceLineTable;
	private final M_InOutLine_StepDefData inOutLineTable;
	private final M_Product_StepDefData productTable;
	private final C_Project_StepDefData projectTable;
	private final C_Tax_StepDefData taxTable;
	private final C_TaxCategory_StepDefData taxCategoryTable;
	private final C_Activity_StepDefData activityTable;
	// for linking invoice lines back to order lines (C_OrderLine_ID FK, split-payment matching, etc.)
	private final C_OrderLine_StepDefData orderLineTable;
	// for setting a per-line GL account override (C_ElementValue_Override_ID) on draft invoice lines
	private final C_ElementValue_StepDefData elementValueTable;

	/**
	 * Creates {@code C_InvoiceLine} records on existing invoices.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Invoice_ID</b> — (required, identifier-ref) the parent invoice<br>
	 *   <b>M_Product_ID</b> — (required, identifier-ref) the product<br>
	 *   <b>QtyInvoiced</b> — (required) quantity with UOM (e.g. "1 PCE")<br>
	 *   <b>C_UOM_ID</b> — (optional) UOM code; defaults from QtyInvoiced<br>
	 *   <b>C_Tax_ID</b> — (optional, identifier-ref) the tax to apply<br>
	 *   <b>C_Tax_ID$set</b> — (optional, identifier-ref) force this tax on the line<br>
	 *   <b>Price</b> — (optional) explicit price<br>
	 *   <b>IsPackagingMaterial</b> — (optional) mark the line as packaging material; omit to keep the model default (N)<br>
	 *   <b>C_OrderLine_ID</b> — (optional, identifier-ref) source order line<br>
	 *   <b>C_Project_ID</b> — (optional, identifier-ref) project (Positions Nr.) of the line<br>
	 *   <b>M_InOutLine_ID</b> — (optional, identifier-ref) source receipt/shipment line<br>
	 *   <b>C_ElementValue_Override_ID</b> — (optional, identifier-ref) per-line GL account override (purchase invoices)<br>
	 *   <b>Identifier</b> — (optional) alias for cross-step reference<br>
	 * @cucumber.depends C_Invoice_StepDefData, M_Product_StepDefData, C_Tax_StepDefData, C_ElementValue_StepDefData, C_OrderLine_StepDefData, C_Project_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And metasfresh contains C_InvoiceLines
	 *   | Identifier  | C_Invoice_ID | M_Product_ID | QtyInvoiced | C_Tax_ID | C_ElementValue_Override_ID |
	 *   | invoiceLine | invoice      | product      | 1 PCE       | zeroTax  | overrideAccount            |
	 * </pre>
	 */
	@And("metasfresh contains C_InvoiceLines")
	public void addC_InvoiceLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_C_InvoiceLine.COLUMNNAME_C_InvoiceLine_ID)
				.forEach(this::create_C_InvoiceLine);
	}

	/**
	 * Finds one line of the given invoice per row and validates it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_InvoiceLine_ID</b> — (optional) alias to store the found line under, in C_InvoiceLine_StepDefData<br>
	 * <b>C_Invoice_ID</b> — (required, identifier-ref) the invoice<br>
	 * <b>M_Product_ID</b> — (required, identifier-ref or id) filter and assertion: the line's product<br>
	 * <b>QtyInvoiced</b> — (required) filter and assertion: the line's invoiced quantity<br>
	 * <b>M_InOutLine_ID</b> — (optional, identifier-ref) filter: the line's shipment line<br>
	 * <b>C_Project_ID</b> — (optional, identifier-ref or id) expected project; {@code null} expects no project<br>
	 * further optional assertion columns: QtyEntered, QtyEnteredInBPartnerUOM, C_UOM_BPartner_ID.X12DE355, C_UOM_ID.X12DE355,
	 * Processed, PriceEntered, PriceActual, LineNetAmt, Discount, C_Tax_ID, C_TaxCategory_ID, Line, TaxAmtInfo, Price_UOM_ID.X12DE355,
	 * IsManualPrice, QtyInvoicedInPriceUOM, C_Activity_ID.Identifier, Description, QtyMatched, ExternalIds
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, M_Product_StepDefData, M_InOutLine_StepDefData, C_Project_StepDefData
	 * @cucumber.example <pre>
	 * And validate created invoice lines
	 *   | C_InvoiceLine_ID | C_Invoice_ID | M_Product_ID | QtyInvoiced | M_InOutLine_ID | C_Project_ID |
	 *   | packing_line     | invoice      | crate        | 2           | shipment_line  | project_1    |
	 * </pre>
	 */
	@And("validate created invoice lines")
	public void validate_created_invoice_lines(@NonNull final DataTable table)
	{
		DataTableRows.of(table)
				.setAdditionalRowIdentifierColumnName(I_C_InvoiceLine.COLUMNNAME_C_InvoiceLine_ID)
				.forEach(row -> {
					final I_C_InvoiceLine invoiceLineRecord = findInvoiceLineRecord(row);
					final I_C_Invoice invoice = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID).lookupNotNullIn(invoiceTable);
					validateInvoiceLine(invoiceLineRecord, invoice, row);
				});
	}

	private I_C_InvoiceLine findInvoiceLineRecord(final DataTableRow row)
	{
		final InvoiceId invoiceId = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID).lookupNotNullIdIn(invoiceTable);
		final ProductId expectedProductId = getProductId(row);
		final BigDecimal qtyInvoiced = row.getAsBigDecimal(I_C_InvoiceLine.COLUMNNAME_QtyInvoiced);

		//dev-note: we assume the tests are generally not using the same product and qty on different lines...
		final IQueryBuilder<I_C_InvoiceLine> queryBuilder = queryBL.createQueryBuilder(I_C_InvoiceLine.class)
				.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_C_Invoice_ID, invoiceId)
				.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_M_Product_ID, expectedProductId);

		// ...or if they do, they have different inoutlines
		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_M_InOutLine_ID)
				.map(inOutLineTable::getId)
				.ifPresent(inOutLineId -> queryBuilder.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_M_InOutLine_ID, inOutLineId.getRepoId()));

		// ...or the same product and qty on lines of different projects
		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_Project_ID)
				.ifPresent(projectIdentifier -> queryBuilder.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_C_Project_ID, extractExpectedProjectId(projectIdentifier)));

		final List<I_C_InvoiceLine> invoiceLineRecords = queryBuilder.create().list(I_C_InvoiceLine.class);
		if (invoiceLineRecords.isEmpty())
		{
			throw new AdempiereException("Not a single invoice line found")
					.setParameter("query", queryBuilder.toString())
					.setParameter("expected_qty", qtyInvoiced)
					.setParameter("candidates", invoiceLineRecords.size());
		}
		else if (invoiceLineRecords.size() == 1)
		{
			return invoiceLineRecords.get(0);
		}

		final List<I_C_InvoiceLine> invoiceLineRecordsFiltered = invoiceLineRecords.stream()
				.filter(invoiceLine -> invoiceLine.getQtyInvoiced().compareTo(qtyInvoiced) == 0)
				.collect(Collectors.toList());
		if (invoiceLineRecordsFiltered.size() == 1)
		{
			return invoiceLineRecordsFiltered.get(0);
		}
		else
		{
			throw new AdempiereException("Not a single invoice line found")
					.setParameter("query", queryBuilder.toString())
					.setParameter("expected_qty", qtyInvoiced)
					.setParameter("candidates", invoiceLineRecords.size())
					.setParameter("candidates_with_matching_qty", invoiceLineRecordsFiltered.size());
		}
	}

	/**
	 * Finds, per DataTable row, the one line of the given invoice matching product + quantity (+ project) and validates it.
	 * The row count must equal the number of lines on the invoice.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>C_InvoiceLine_ID</b> — (optional) alias to store the found line under, in C_InvoiceLine_StepDefData<br>
	 * <b>M_Product_ID</b> — (required, identifier-ref or id) filter and assertion: the line's product<br>
	 * <b>QtyInvoiced</b> — (required) filter and assertion: the line's invoiced quantity<br>
	 * <b>C_Project_ID</b> — (optional, identifier-ref or id) filter and assertion: the line's project; {@code null} selects the project-less line<br>
	 * <b>GroupCompensationPercentage</b> — (optional) the line's compensation percentage; {@code null} expects an empty column<br>
	 * <b>GroupCompensationBaseAmt</b> — (optional) the line's compensation base amount; {@code null} expects an empty column<br>
	 * plus the same optional assertion columns as {@code validate created invoice lines} (QtyEntered, PriceEntered, PriceActual, LineNetAmt, Discount, C_Tax_ID, …)
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData, M_Product_StepDefData, C_Project_StepDefData
	 * @cucumber.example <pre>
	 * And validate invoice lines for bonusCreditMemo:
	 *   | M_Product_ID | QtyInvoiced | C_Project_ID | LineNetAmt |
	 *   | bonusWare    | 1           | project1     | 3.12       |
	 *   | bonusWare    | 1           | project2     | 2.08       |
	 *   | bonusPack    | 1           | null         | 0.40       |
	 * </pre>
	 */
	@And("^validate invoice lines for (.*):$")
	public void validate_invoice_lines(@NonNull final String invoiceIdentifier, @NonNull final DataTable table)
	{
		final I_C_Invoice invoiceRecord = invoiceTable.get(invoiceIdentifier);

		final List<I_C_InvoiceLine> invoiceLines = queryBL.createQueryBuilder(I_C_InvoiceLine.class)
				.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_C_Invoice_ID, invoiceRecord.getC_Invoice_ID())
				.orderBy(COLUMNNAME_Line)
				.orderBy(COLUMNNAME_C_InvoiceLine_ID)
				.create()
				.list(I_C_InvoiceLine.class);

		final StringBuilder invoiceLinesErrorMessage = new StringBuilder("Found the following invoice lines: \n");
		invoiceLines.forEach(invoiceLine -> {
			invoiceLinesErrorMessage.append("C_InvoiceLine.QtyInvoiced: ").append(invoiceLine.getQtyInvoiced()).append("; ");
			invoiceLinesErrorMessage.append("C_InvoiceLine.Processed: ").append(invoiceLine.isProcessed()).append("; ");
			invoiceLinesErrorMessage.append("C_InvoiceLine.PriceEntered: ").append(invoiceLine.getPriceEntered()).append("; ");
			invoiceLinesErrorMessage.append("C_InvoiceLine.PriceActual: ").append(invoiceLine.getPriceActual()).append("; ");
			invoiceLinesErrorMessage.append("C_InvoiceLine.LineNetAmt: ").append(invoiceLine.getLineNetAmt()).append("; ");
			invoiceLinesErrorMessage.append("C_InvoiceLine.Discount: ").append(invoiceLine.getDiscount()).append("; ");
			invoiceLinesErrorMessage.append("\n");
		});

		final DataTableRows rows = DataTableRows.of(table)
				.setAdditionalRowIdentifierColumnName(I_C_InvoiceLine.COLUMNNAME_C_InvoiceLine_ID);

		assertThat(invoiceLines.size()).as(invoiceLinesErrorMessage.toString()).isEqualTo(rows.size());

		rows.forEach(row -> {
			final ProductId productId = getProductId(row);

			final BigDecimal qtyInvoiced = row.getAsBigDecimal(I_C_InvoiceLine.COLUMNNAME_QtyInvoiced);

			final I_C_InvoiceLine currentInvoiceLine = Check.singleElement(invoiceLines.stream()
					.filter(line -> line.getM_Product_ID() == productId.getRepoId())
					.filter(line -> line.getQtyInvoiced().equals(qtyInvoiced))
					.filter(line -> isOfExpectedProject(line, row))
					.collect(ImmutableList.toImmutableList()));

			validateInvoiceLine(currentInvoiceLine, invoiceRecord, row);
		});
	}

	private boolean isOfExpectedProject(@NonNull final I_C_InvoiceLine invoiceLine, @NonNull final DataTableRow row)
	{
		return row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_Project_ID)
				.map(projectIdentifier -> Objects.equals(ProjectId.ofRepoIdOrNull(invoiceLine.getC_Project_ID()), extractExpectedProjectId(projectIdentifier)))
				.orElse(true);
	}

	/** @return the identified project, or {@code null} for the {@code null} placeholder (expects no project) */
	@Nullable
	private ProjectId extractExpectedProjectId(@NonNull final StepDefDataIdentifier projectIdentifier)
	{
		return projectIdentifier.isNullPlaceholder()
				? null
				: projectTable.getIdOptional(projectIdentifier).orElseGet(() -> projectIdentifier.getAsId(ProjectId.class));
	}

	private ProductId getProductId(final DataTableRow row)
	{
		final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_C_InvoiceLine.COLUMNNAME_M_Product_ID);
		return productTable.getIdOptional(productIdentifier)
				.orElseGet(() -> productIdentifier.getAsId(ProductId.class));
	}

	private void validateInvoiceLine(
			@NonNull final I_C_InvoiceLine invoiceLine,
			@NonNull final I_C_Invoice invoice,
			@NonNull final DataTableRow row)
	{
		final SoftAssertions softly = new SoftAssertions();

		row.getAsOptionalBigDecimal(I_C_InvoiceLine.COLUMNNAME_QtyEntered)
				.ifPresent(qtyEntered -> softly.assertThat(invoiceLine.getQtyEntered()).as("QtyEntered").isEqualByComparingTo(qtyEntered));

		final BigDecimal qtyEnteredInBPartnerUOM = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_InvoiceLine.COLUMNNAME_QtyEnteredInBPartnerUOM);
		if (qtyEnteredInBPartnerUOM != null)
		{
			softly.assertThat(invoiceLine.getQtyEnteredInBPartnerUOM()).isEqualTo(qtyEnteredInBPartnerUOM);
		}

		final String bPartnerUOMx12de355Code = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_InvoiceLine.COLUMNNAME_C_UOM_BPartner_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(bPartnerUOMx12de355Code))
		{
			final UomId bPartnerUOMId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(bPartnerUOMx12de355Code));
			softly.assertThat(invoiceLine.getC_UOM_BPartner_ID()).isEqualTo(bPartnerUOMId.getRepoId());
		}

		final String uomX12de355Code = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_InvoiceLine.COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(uomX12de355Code))
		{
			final UomId uomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(uomX12de355Code));
			softly.assertThat(invoiceLine.getC_UOM_ID()).isEqualTo(uomId.getRepoId());
		}

		final ProductId expectedProductId = getProductId(row);
		softly.assertThat(invoiceLine.getM_Product_ID()).as(COLUMNNAME_M_Product_ID).isEqualTo(expectedProductId.getRepoId());

		row.getAsOptionalBigDecimal(I_C_InvoiceLine.COLUMNNAME_QtyInvoiced)
				.ifPresent(qtyInvoiced -> softly.assertThat(invoiceLine.getQtyInvoiced()).as(COLUMNNAME_QtyInvoiced).isEqualTo(qtyInvoiced));

		row.getAsOptionalBoolean(I_C_InvoiceLine.COLUMNNAME_Processed)
				.ifPresent(processed -> softly.assertThat(invoiceLine.isProcessed()).as(COLUMNNAME_Processed).isEqualTo(processed));

		extractMoney(row, I_C_InvoiceLine.COLUMNNAME_PriceEntered, invoice)
				.ifPresent(priceEntered -> {
					softly.assertThat(invoice.getC_Currency_ID()).as(I_C_Invoice.COLUMNNAME_C_Currency_ID).isEqualTo(priceEntered.getCurrencyId().getRepoId());
					softly.assertThat(invoiceLine.getPriceEntered()).as(COLUMNNAME_PriceEntered).isEqualByComparingTo(priceEntered.toBigDecimal());
				});

		extractMoney(row, I_C_InvoiceLine.COLUMNNAME_PriceActual, invoice)
				.ifPresent(priceActual -> {
					softly.assertThat(invoice.getC_Currency_ID()).as(I_C_Invoice.COLUMNNAME_C_Currency_ID).isEqualTo(priceActual.getCurrencyId().getRepoId());
					softly.assertThat(invoiceLine.getPriceActual()).as(COLUMNNAME_PriceActual).isEqualByComparingTo(priceActual.toBigDecimal());
				});

		extractMoney(row, I_C_InvoiceLine.COLUMNNAME_LineNetAmt, invoice)
				.ifPresent(lineNetAmt -> {
					softly.assertThat(invoice.getC_Currency_ID()).as(I_C_Invoice.COLUMNNAME_C_Currency_ID).isEqualTo(lineNetAmt.getCurrencyId().getRepoId());
					softly.assertThat(invoiceLine.getLineNetAmt()).as(COLUMNNAME_LineNetAmt).isEqualByComparingTo(lineNetAmt.toBigDecimal());
				});

		row.getAsOptionalBigDecimal(I_C_InvoiceLine.COLUMNNAME_Discount)
				.ifPresent(discount -> softly.assertThat(invoiceLine.getDiscount()).as(COLUMNNAME_Discount).isEqualByComparingTo(discount));

		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_Tax_ID)
				.map(taxTable::getId)
				.ifPresent(taxId -> softly.assertThat(invoiceLine.getC_Tax_ID()).isEqualTo(taxId.getRepoId()));

		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_TaxCategory_ID)
				.map(taxCategoryTable::getId)
				.ifPresent(taxCategoryId -> softly.assertThat(invoiceLine.getC_TaxCategory_ID()).as("C_TaxCategory_ID").isEqualTo(taxCategoryId.getRepoId()));

		row.getAsOptionalInt(COLUMNNAME_Line)
				.ifPresent(line -> softly.assertThat(invoiceLine.getLine()).as(COLUMNNAME_Line).isEqualTo(line));

		extractMoney(row, COLUMNNAME_TaxAmtInfo, invoice)
				.ifPresent(taxAmtInfo -> {
					softly.assertThat(invoice.getC_Currency_ID()).as(I_C_Invoice.COLUMNNAME_C_Currency_ID).isEqualTo(taxAmtInfo.getCurrencyId().getRepoId());
					softly.assertThat(invoiceLine.getTaxAmtInfo()).as(COLUMNNAME_TaxAmtInfo).isEqualByComparingTo(taxAmtInfo.toBigDecimal());
				});

		final String uomCode = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_C_UOM_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(uomCode))
		{
			final UomId uomId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(uomCode));

			softly.assertThat(invoiceLine.getC_UOM_ID()).as(COLUMNNAME_C_UOM_ID).isEqualTo(uomId.getRepoId());
		}

		final String priceUOMCode = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_Price_UOM_ID + "." + X12DE355.class.getSimpleName());
		if (Check.isNotBlank(priceUOMCode))
		{
			final UomId priceUOMId = uomDAO.getUomIdByX12DE355(X12DE355.ofCode(priceUOMCode));

			softly.assertThat(invoiceLine.getPrice_UOM_ID()).as(COLUMNNAME_Price_UOM_ID).isEqualTo(priceUOMId.getRepoId());
		}

		final Boolean isManualPrice = row.getAsOptionalBoolean(COLUMNNAME_IsManualPrice).toBooleanOrNull();
		if (isManualPrice != null)
		{
			softly.assertThat(invoiceLine.isManualPrice()).as(COLUMNNAME_IsManualPrice).isEqualTo(isManualPrice);
		}

		final BigDecimal qtyInvoicedInPriceUOM = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_QtyInvoicedInPriceUOM);
		if (qtyInvoicedInPriceUOM != null)
		{
			softly.assertThat(invoiceLine.getQtyInvoicedInPriceUOM()).as(COLUMNNAME_QtyInvoicedInPriceUOM).isEqualByComparingTo(qtyInvoicedInPriceUOM);
		}

		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_Project_ID)
				.ifPresent(projectIdentifier -> softly.assertThat(ProjectId.ofRepoIdOrNull(invoiceLine.getC_Project_ID()))
						.as(I_C_InvoiceLine.COLUMNNAME_C_Project_ID)
						.isEqualTo(extractExpectedProjectId(projectIdentifier)));

		final String costCenterIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_InvoiceLine.COLUMNNAME_C_Activity_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(costCenterIdentifier))
		{
			final I_C_Activity activity = activityTable.get(costCenterIdentifier);
			softly.assertThat(invoiceLine.getC_Activity_ID()).isEqualTo(activity.getC_Activity_ID());
		}

		final String description = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_InvoiceLine.COLUMNNAME_Description);
		if (Check.isNotBlank(description))
		{
			softly.assertThat(invoiceLine.getDescription()).isEqualTo(description);
		}

		row.getAsOptionalQuantity("QtyMatched", uomDAO::getByX12DE355)
				.ifPresent(qtyMatchedExpected -> {
					final Quantity qtyMatchedActual = getQtyMatched(invoiceLine, invoice);
					assertThat(qtyMatchedActual).as("QtyMatched").isEqualTo(qtyMatchedExpected);
				});

		row.getAsOptionalString(I_C_InvoiceLine.COLUMNNAME_ExternalIds)
				.ifPresent(externalIds -> softly.assertThat(invoiceLine.getExternalIds()).as(I_C_InvoiceLine.COLUMNNAME_ExternalIds).isEqualTo(externalIds));

		row.getAsOptionalBoolean(I_C_InvoiceLine.COLUMNNAME_IsWithoutCharge)
				.ifPresent(isWithoutCharge -> softly.assertThat(invoiceLine.isWithoutCharge()).as("IsWithoutCharge").isEqualTo(isWithoutCharge));

		row.getAsOptionalString(I_C_InvoiceLine.COLUMNNAME_Reason)
				.ifPresent(reason -> softly.assertThat(invoiceLine.getReason()).as("Reason").isEqualTo(DataTableUtil.nullToken2Null(reason)));

		row.getAsOptionalString(I_C_InvoiceLine.COLUMNNAME_GroupCompensationPercentage)
				.ifPresent(expected -> assertNullableBigDecimal(softly, invoiceLine, I_C_InvoiceLine.COLUMNNAME_GroupCompensationPercentage, invoiceLine.getGroupCompensationPercentage(), expected));
		row.getAsOptionalString(I_C_InvoiceLine.COLUMNNAME_GroupCompensationBaseAmt)
				.ifPresent(expected -> assertNullableBigDecimal(softly, invoiceLine, I_C_InvoiceLine.COLUMNNAME_GroupCompensationBaseAmt, invoiceLine.getGroupCompensationBaseAmt(), expected));

		softly.assertAll();

		row.getAsOptionalIdentifier().ifPresent(identifier -> invoiceLineTable.putOrReplace(identifier, invoiceLine));
	}

	/**
	 * The generated BigDecimal getters return zero for an empty column, so emptiness is checked on the column itself.
	 *
	 * @param actual   the getter's value of {@code columnName}
	 * @param expected a number, or the {@code null} placeholder for an empty column
	 */
	private static void assertNullableBigDecimal(
			@NonNull final SoftAssertions softly,
			@NonNull final I_C_InvoiceLine invoiceLine,
			@NonNull final String columnName,
			@NonNull final BigDecimal actual,
			@NonNull final String expected)
	{
		final boolean isActualNull = InterfaceWrapperHelper.isNull(invoiceLine, columnName);
		if (DataTableUtil.nullToken2Null(expected) == null)
		{
			softly.assertThat(isActualNull).as("%s is null (actual value: %s)", columnName, actual).isTrue();
		}
		else
		{
			softly.assertThat(isActualNull).as("%s is null", columnName).isFalse();
			softly.assertThat(actual).as(columnName).isEqualByComparingTo(new BigDecimal(expected));
		}
	}

	private Quantity getQtyMatched(final @NonNull I_C_InvoiceLine invoiceLine, final @NonNull I_C_Invoice invoice)
	{
		return matchInvoiceService.getMaterialQtyMatched(invoiceLine)
				.getUOMQtyNotNull()
				.negateIf(invoiceBL.isCreditMemo(invoice)) // CM un-adjust
				;
	}

	private Optional<Money> extractMoney(final DataTableRow row, final String columnName, final I_C_Invoice invoice)
	{
		return row.getAsOptionalMoney(
				columnName,
				() -> moneyService.getCurrencyCodeByCurrencyId(CurrencyId.ofRepoId(invoice.getC_Currency_ID())),
				moneyService::getCurrencyIdByCurrencyCode
		);
	}

	private void create_C_InvoiceLine(@NonNull final DataTableRow row)
	{
		final I_C_Invoice invoice = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID).lookupNotNullIn(invoiceTable);

		final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_C_InvoiceLine.COLUMNNAME_M_Product_ID);
		final ProductId productId = productTable.getIdOptional(productIdentifier)
				.orElseGet(() -> productIdentifier.getAsId(ProductId.class));

		final Quantity qtyEntered = row.getAsQuantity(COLUMNNAME_QtyInvoiced, COLUMNNAME_C_UOM_ID, uomDAO::getByX12DE355);

		final I_C_InvoiceLine invoiceLine = InterfaceWrapperHelper.newInstance(I_C_InvoiceLine.class);
		invoiceLine.setAD_Org_ID(invoice.getAD_Org_ID());
		invoiceLine.setC_Invoice_ID(invoice.getC_Invoice_ID());
		invoiceLine.setM_Product_ID(productId.getRepoId());
		invoiceLine.setQtyEntered(qtyEntered.toBigDecimal());
		invoiceLine.setQtyInvoiced(qtyEntered.toBigDecimal());
		invoiceLine.setPrice_UOM_ID(qtyEntered.getUomId().getRepoId());

		row.getAsOptionalBigDecimal("Price")
				.ifPresent(price -> {
					invoiceLine.setIsManualPrice(true);
					invoiceLine.setPriceEntered(price);
					invoiceLine.setPriceActual(price);
				});

		// link the invoice line back to the order line so M_MatchInv → orderLine.C_Tax_ID
		// traversal in DeliveryPrepaymentAllocationService works correctly.
		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_OrderLine_ID)
				.map(orderLineTable::getId)
				.ifPresent(orderLineId -> invoiceLine.setC_OrderLine_ID(orderLineId.getRepoId()));

		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_Project_ID)
				.filter(StepDefDataIdentifier::isNotNullPlaceholder)
				.map(projectIdentifier -> projectTable.getIdOptional(projectIdentifier).orElseGet(() -> projectIdentifier.getAsId(ProjectId.class)))
				.ifPresent(projectId -> invoiceLine.setC_Project_ID(projectId.getRepoId()));

		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_M_InOutLine_ID)
				.map(inOutLineTable::getId)
				.ifPresent(inOutLineId -> invoiceLine.setM_InOutLine_ID(inOutLineId.getRepoId()));

		// Per-line GL account override for purchase invoices
		row.getAsOptionalIdentifier(I_C_InvoiceLine.COLUMNNAME_C_ElementValue_Override_ID)
				.map(elementValueTable::getId)
				.ifPresent(elementValueId -> invoiceLine.setC_ElementValue_Override_ID(elementValueId.getRepoId()));

		row.getAsOptionalIdentifier("C_Tax_ID$set")
				.ifPresent(taxIdentifier -> {
					final TaxId taxId = taxTable.getId(taxIdentifier);
					invoiceLine.setC_Tax_ID(taxId.getRepoId());
				});

		final Boolean isPackagingMaterial = row.getAsOptionalBoolean(I_C_InvoiceLine.COLUMNNAME_IsPackagingMaterial).toBooleanOrNull();
		if (isPackagingMaterial != null)
		{
			invoiceLine.setIsPackagingMaterial(isPackagingMaterial);
		}

		invoiceLineBL.updatePrices(invoiceLine);
		invoiceLineBL.updateLineNetAmt(invoiceLine, qtyEntered.toBigDecimal());

		InterfaceWrapperHelper.save(invoiceLine);

		row.getAsOptionalIdentifier("C_Tax_ID")
				.ifPresent(taxIdentifier -> {
					final TaxId taxId = TaxId.ofRepoId(invoiceLine.getC_Tax_ID());
					final Tax tax = taxDAO.getTaxById(taxId);
					taxTable.putOrReplaceIfSameId(taxIdentifier, tax);
				});

		row.getAsOptionalIdentifier()
				.ifPresent(identifier -> invoiceLineTable.putOrReplace(identifier, invoiceLine));
	}
}
