package de.metas.cucumber.stepdefs.accounting;

import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.context.SharedTestContext;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.i18n.Language;
import de.metas.inventory.InventoryValuationRequest;
import de.metas.inventory.InventoryValuationResponse;
import de.metas.inventory.InventoryValuationService;
import de.metas.inventory.InventoryValue;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;

/**
 * Checks the inventory valuation report ({@link InventoryValuationService}) for one product in one warehouse on a date.
 */
@RequiredArgsConstructor
public class Report_InventoryValue_StepDef
{
	@NonNull private final InventoryValuationService inventoryValuationService = SpringContextHolder.instance.getBean(InventoryValuationService.class);
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;

	/**
	 * Asserts the single report line of each row's product and warehouse on the given date; only the listed optional columns are compared.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Date</b> — (required) accounting date of the report, e.g. 2025-05-05<br>
	 *   <b>M_Product_ID</b> — (required) identifier of the product<br>
	 *   <b>M_Warehouse_ID</b> — (required) identifier of the warehouse<br>
	 *   <b>Qty</b> — (optional)<br>
	 *   <b>Acct_ExpectedAmt</b>, <b>Acct_CostPrice</b>, <b>Acct_ErrorAmt</b> — (optional) accounted amounts<br>
	 *   <b>Costing_CostPrice</b>, <b>Costing_ExpectedAmt</b>, <b>Costing_ErrorAmt</b> — (optional) costing amounts<br>
	 *   <b>InventoryValueAcctAmt</b> — (optional)<br>
	 * @cucumber.depends StepDefData: M_Product_StepDefData, M_Warehouse_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then expect inventory valuation report
	 *   | Date       | M_Product_ID | M_Warehouse_ID | Qty | Acct_ExpectedAmt | Costing_ErrorAmt |
	 *   | 2025-05-05 | p1           | warehouseStd   | 10  | 100              | 0                |
	 * </pre>
	 */
	@Then("expect inventory valuation report")
	public void expectInventoryValue(final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::expectInventoryValueRow);
	}

	private void expectInventoryValueRow(final DataTableRow row)
	{
		final InventoryValuationRequest request = extractInventoryValuationRequest(row);
		SharedTestContext.put("request", request);

		final InventoryValuationResponse response = inventoryValuationService.report(request);
		SharedTestContext.put("response", InventoryValuationResponseToTabularStringConverter.toTabularString(response));
		final InventoryValue inventoryValue = response.getSingleLine();

		final SoftAssertions softly = new SoftAssertions();

		row.getAsOptionalBigDecimal("Qty").ifPresent(qty -> softly.assertThat(inventoryValue.getQty()).as("Qty").isEqualByComparingTo(qty));
		row.getAsOptionalBigDecimal("Acct_ExpectedAmt").ifPresent(totalAmt -> softly.assertThat(inventoryValue.getAccounted().getExpectedAmt()).as("Acct_ExpectedAmt").isEqualByComparingTo(totalAmt));
		row.getAsOptionalBigDecimal("Acct_CostPrice").ifPresent(costPrice -> softly.assertThat(inventoryValue.getAccounted().getCostPrice()).as("Acct_CostPrice").isEqualByComparingTo(costPrice));
		row.getAsOptionalBigDecimal("Acct_ErrorAmt").ifPresent(errorAmt -> softly.assertThat(inventoryValue.getAccounted().getErrorAmt()).as("Acct_ErrorAmt").isEqualByComparingTo(errorAmt));
		row.getAsOptionalBigDecimal("Costing_CostPrice").ifPresent(costPrice -> softly.assertThat(inventoryValue.getCosting().getCostPrice()).as("Costing_CostPrice").isEqualByComparingTo(costPrice));
		row.getAsOptionalBigDecimal("Costing_ExpectedAmt").ifPresent(expectedAmt -> softly.assertThat(inventoryValue.getCosting().getExpectedAmt()).as("Costing_ExpectedAmt").isEqualByComparingTo(expectedAmt));
		row.getAsOptionalBigDecimal("Costing_ErrorAmt").ifPresent(errorAmt -> softly.assertThat(inventoryValue.getCosting().getErrorAmt()).as("Costing_ErrorAmt").isEqualByComparingTo(errorAmt));
		row.getAsOptionalBigDecimal("InventoryValueAcctAmt").ifPresent(inventoryValueAcctAmt -> softly.assertThat(inventoryValue.getInventoryValueAcctAmt()).as("InventoryValueAcctAmt").isEqualByComparingTo(inventoryValueAcctAmt));

		softly.assertAll();
	}

	private InventoryValuationRequest extractInventoryValuationRequest(final DataTableRow row)
	{
		return InventoryValuationRequest.builder()
				.dateAcct(row.getAsLocalDate("Date"))
				.productId(row.getAsIdentifier("M_Product_ID").lookupIdIn(productTable))
				.warehouseId(row.getAsIdentifier("M_Warehouse_ID").lookupIdIn(warehouseTable))
				.adLanguage(Language.getBaseAD_Language())
				.build();
	}

}
