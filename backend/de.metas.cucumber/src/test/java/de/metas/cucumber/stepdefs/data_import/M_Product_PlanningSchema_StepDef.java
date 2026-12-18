package de.metas.cucumber.stepdefs.data_import;

import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.product.model.I_M_Product_PlanningSchema;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.DB;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions for default product planning schemas and the product plannings the product import derives from them.
 */
@RequiredArgsConstructor
public class M_Product_PlanningSchema_StepDef
{
	@NonNull private final M_Product_PlanningSchema_StepDefData planningSchemaTable;
	@NonNull private final I_Product_StepDefData iProductTable;
	@NonNull private final AD_Org_StepDefData orgTable;
	private final List<Integer> createdSchemaIds = new ArrayList<>();

	/**
	 * Creates default product planning schemas; they are deleted again, with the plannings created from them, after the scenario.
	 *
	 * @cucumber.columns
	 * <b>Identifier</b> — (required) alias for cross-step reference<br>
	 * <b>M_ProductPlanningSchema_Selector</b> — (required) selector code, e.g. N=Normal<br>
	 * <b>AD_Org_ID.Identifier</b> — (required) identifier of a previously created AD_Org; products of this org get the plannings<br>
	 * <b>IsPurchased</b> — (optional, Y/N) planning value copied to the plannings<br>
	 */
	@Given("metasfresh contains M_Product_PlanningSchema:")
	public void metasfresh_contains_M_Product_PlanningSchema(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createSchema);
	}

	private void createSchema(@NonNull final DataTableRow row)
	{
		final I_M_Product_PlanningSchema schema = InterfaceWrapperHelper.newInstance(I_M_Product_PlanningSchema.class);
		schema.setAD_Org_ID(orgTable.getIdAsInt(row.getAsIdentifier(I_M_Product_PlanningSchema.COLUMNNAME_AD_Org_ID)));
		schema.setM_ProductPlanningSchema_Selector(row.getAsString(I_M_Product_PlanningSchema.COLUMNNAME_M_ProductPlanningSchema_Selector));
		row.getAsOptionalString(I_M_Product_PlanningSchema.COLUMNNAME_IsPurchased)
				.ifPresent(schema::setIsPurchased);
		InterfaceWrapperHelper.saveRecord(schema);

		createdSchemaIds.add(schema.getM_Product_PlanningSchema_ID());
		planningSchemaTable.putOrReplace(row.getAsIdentifier(), schema);
	}

	/**
	 * Asserts that the product of each imported I_Product row has exactly one PP_Product_Planning created from the given schema,
	 * in the org of the schema and with the schema's IsPurchased.
	 * Reads by SQL because the import commits in its own transaction.
	 *
	 * @cucumber.columns
	 * <b>Identifier</b> — (required) the I_Product row; its M_Product_ID is the imported product<br>
	 * <b>M_Product_PlanningSchema_Identifier</b> — (required) identifier of a previously created M_Product_PlanningSchema<br>
	 */
	@Then("the imported products have PP_Product_Planning:")
	public void the_imported_products_have_PP_Product_Planning(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::assertPlanning);
	}

	private void assertPlanning(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier iProductIdentifier = row.getAsIdentifier();
		final int iProductId = iProductIdentifier.lookupNotNullIn(iProductTable).getI_Product_ID();
		final int productId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COALESCE(M_Product_ID, 0) FROM I_Product WHERE I_Product_ID=?", iProductId);
		assertThat(productId).as("I_Product[%s].M_Product_ID", iProductIdentifier).isGreaterThan(0);

		final I_M_Product_PlanningSchema schema = row.getAsIdentifier("M_Product_PlanningSchema_Identifier").lookupNotNullIn(planningSchemaTable);
		final int schemaId = schema.getM_Product_PlanningSchema_ID();
		final int matchingPlannings = DB.getSQLValueEx(ITrx.TRXNAME_None,
				"SELECT COUNT(1) FROM PP_Product_Planning WHERE M_Product_ID=? AND M_Product_PlanningSchema_ID=? AND AD_Org_ID=? AND IsActive='Y'"
						+ " AND IsPurchased=(SELECT s.IsPurchased FROM M_Product_PlanningSchema s WHERE s.M_Product_PlanningSchema_ID=?)", // compared in SQL: the schema's DB default 'N' applies when the step sets none
				productId, schemaId, schema.getAD_Org_ID(), schemaId);
		assertThat(matchingPlannings)
				.as("active PP_Product_Planning rows of M_Product_ID=%s (I_Product[%s]) from M_Product_PlanningSchema_ID=%s with the schema's org and IsPurchased",
					productId, iProductIdentifier, schemaId)
				.isEqualTo(1);
	}

	@After
	public void deleteCreatedSchemas()
	{
		for (final int schemaId : createdSchemaIds)
		{
			DB.executeUpdateAndThrowExceptionOnFail("DELETE FROM PP_Product_Planning WHERE M_Product_PlanningSchema_ID=" + schemaId, ITrx.TRXNAME_None);
			DB.executeUpdateAndThrowExceptionOnFail("DELETE FROM M_Product_PlanningSchema WHERE M_Product_PlanningSchema_ID=" + schemaId, ITrx.TRXNAME_None);
		}
		createdSchemaIds.clear();
	}
}
