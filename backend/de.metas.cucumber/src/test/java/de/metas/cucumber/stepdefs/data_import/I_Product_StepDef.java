package de.metas.cucumber.stepdefs.data_import;

import de.metas.bpartner.BPartnerId;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.cucumber.stepdefs.pricing.M_PriceList_Version_StepDefData;
import de.metas.cucumber.stepdefs.productCategory.M_Product_Category_StepDefData;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.dao.ICompositeQueryUpdaterExecutor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.IQuery;
import org.compiere.model.I_I_Product;
import org.compiere.model.I_M_PriceList_Version;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.process.ImportProduct;
import org.compiere.util.DB;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions for I_Product staging table operations and ImportProduct process execution.
 */
@RequiredArgsConstructor
public class I_Product_StepDef
{
	@NonNull private final I_Product_StepDefData iProductTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final AD_Org_StepDefData orgTable;
	@NonNull private final M_Product_Category_StepDefData productCategoryTable;
	@NonNull private final M_PriceList_Version_StepDefData priceListVersionTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final ImportRun_StepDef importRun;
	@NonNull private final ProductImportTestDouble_StepDef productImportTestDouble;
	@NonNull private final TestContext restTestContext;
	private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	/** M_Product_Category_ID to the IsDefault it had before; only categories whose flag this scenario changed */
	private final Map<Integer, Boolean> changedDefaultProductCategoryFlags = new LinkedHashMap<>();
	/** also filled by the work packages of a run, see {@link #while_the_product_import_runs_metasfresh_contains_I_Product} */
	private final Set<Integer> createdIProductIds = ConcurrentHashMap.newKeySet();
	private final Map<StepDefDataIdentifier, RememberedState> rememberedStates = new HashMap<>();
	/** rows saved by a work package of the run; registered in {@link #iProductTable} by the step thread when the run is finished */
	private final Map<StepDefDataIdentifier, I_I_Product> rowsSavedDuringRun = new ConcurrentHashMap<>();

	/**
	 * Deletes all I_Product staging records for the test client.
	 * Use at the start of import scenarios to ensure a clean staging table.
	 */
	@Given("all I_Product staging records are deleted")
	public void all_I_Product_staging_records_are_deleted()
	{
		DB.executeUpdateAndThrowExceptionOnFail(
				"DELETE FROM I_Product WHERE AD_Client_ID=" + StepDefConstants.CLIENT_ID.getRepoId(),
				ITrx.TRXNAME_None);
	}

	/** Removes the rows of this scenario that are not imported, also after a failure: the next start of the import would take them, too. */
	@After
	public void deleteOpenIProducts()
	{
		ImportStagingRows.deleteOpenRows(I_I_Product.Table_Name, createdIProductIds);
		createdIProductIds.clear();
	}

	/**
	 * Creates I_Product staging records for import testing.
	 * <p>
	 * Value and Name are auto-generated from the Identifier when not provided,
	 * ensuring unique data across test runs and scenarios. In Value, BPartner_Value and M_PriceList_Version_Name
	 * {@code @name@} tokens are replaced by the REST context variable of that name.
	 *
	 * @cucumber.columns
	 * <b>Identifier</b> — (required) alias for cross-step reference<br>
	 * <b>Value</b> — (optional) product search key; auto-generated if not provided<br>
	 * <b>Name</b> — (optional) product name; auto-generated if not provided; overrides the name copied via M_Product_Identifier<br>
	 * <b>ProductType</b> — (optional) product type: I=Item, S=Service, etc.<br>
	 * <b>IsStocked</b> — (optional) is stocked flag (Y/N); when omitted, NULL means "not provided"<br>
	 * <b>X12DE355</b> — (optional) UOM code (e.g. PCE, KGM)<br>
	 * <b>ProductCategory_Value</b> — (optional) product category search key<br>
	 * <b>BPartner_Value</b> — (optional) BPartner search key to resolve<br>
	 * <b>M_Product_Identifier</b> — (optional) copies Value from the referenced M_Product (for upsert tests)<br>
	 * <b>UPC</b> — (optional) product UPC<br>
	 * <b>AD_Org_ID</b> — (optional) identifier of a previously created AD_Org; defaults to the main org<br>
	 * <b>VendorProductNo</b> — (optional)<br>
	 * <b>IsActive</b> — (optional, Y/N) N saves the row inactive<br>
	 * <b>M_PriceList_Version_Name</b> — (optional)<br>
	 * <b>PriceList</b>, <b>PriceStd</b> — (optional) prices<br>
	 * <b>M_ProductPlanningSchema_Selector</b> — (optional)<br>
	 */
	@Given("metasfresh contains I_Product:")
	public void metasfresh_contains_I_Product(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createIProduct);
	}

	/**
	 * Like {@code metasfresh contains I_Product:}, but the rows are saved while the product import runs: in the work package
	 * of the given import-only batch, before that batch selects its rows (uses the product import test double).
	 * The rows are prepared now and can be referenced by their Identifier once the run is finished.
	 */
	@Given("while the product import runs, before import batch {int}, metasfresh contains I_Product:")
	public void while_the_product_import_runs_metasfresh_contains_I_Product(final int batchNo, @NonNull final DataTable dataTable)
	{
		final Map<StepDefDataIdentifier, I_I_Product> records = new LinkedHashMap<>();
		DataTableRows.of(dataTable).forEach(row -> records.put(row.getAsIdentifier(), newIProduct(row)));

		productImportTestDouble.registerKeepingConfig();
		TestDoubleProductImportProcess.beforeBatch(batchNo, () -> records.forEach((identifier, record) -> {
			saveIProduct(record);
			rowsSavedDuringRun.put(identifier, record);
		}));
	}

	private void createIProduct(@NonNull final DataTableRow row)
	{
		final I_I_Product record = newIProduct(row);
		saveIProduct(record);
		row.getAsOptionalIdentifier().ifPresent(identifier -> iProductTable.putOrReplace(identifier, record));
	}

	/** @return a new, not yet saved row */
	private I_I_Product newIProduct(@NonNull final DataTableRow row)
	{
		final I_I_Product record = InterfaceWrapperHelper.newInstance(I_I_Product.class);
		record.setAD_Org_ID(row.getAsOptionalIdentifier(I_I_Product.COLUMNNAME_AD_Org_ID)
									.map(orgTable::getIdAsInt)
									.orElse(StepDefConstants.ORG_ID.getRepoId()));

		// Value/Name: copy from referenced M_Product, or use explicit value, or auto-generate
		final StepDefDataIdentifier mProductIdentifier = row.getAsOptionalIdentifier("M_Product_Identifier").orElse(null);
		if (mProductIdentifier != null)
		{
			final I_M_Product product = mProductIdentifier.lookupNotNullIn(productTable);
			record.setValue(product.getValue());
			record.setName(product.getName());
		}
		else
		{
			final ValueAndName valueAndName = row.suggestValueAndName();
			record.setValue(restTestContext.resolveVariables(valueAndName.getValue()));
			record.setName(restTestContext.resolveVariables(valueAndName.getName()));
		}

		row.getAsOptionalString(I_I_Product.COLUMNNAME_ProductType)
				.ifPresent(record::setProductType);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_ProductCategory_Value)
				.ifPresent(record::setProductCategory_Value);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_X12DE355)
				.ifPresent(record::setX12DE355);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_BPartner_Value)
				.map(restTestContext::resolveVariables)
				.ifPresent(record::setBPartner_Value);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_UPC)
				.ifPresent(record::setUPC);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_Name)
				.ifPresent(record::setName);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_VendorProductNo)
				.ifPresent(record::setVendorProductNo);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_M_PriceList_Version_Name)
				.map(restTestContext::resolveVariables)
				.ifPresent(record::setM_PriceList_Version_Name);
		row.getAsOptionalBigDecimal(I_I_Product.COLUMNNAME_PriceList)
				.ifPresent(record::setPriceList);
		row.getAsOptionalBigDecimal(I_I_Product.COLUMNNAME_PriceStd)
				.ifPresent(record::setPriceStd);
		row.getAsOptionalString(I_I_Product.COLUMNNAME_M_ProductPlanningSchema_Selector)
				.ifPresent(record::setM_ProductPlanningSchema_Selector);
		row.getAsOptionalBoolean(I_I_Product.COLUMNNAME_IsActive)
				.ifPresent(record::setIsActive);
		// IsStocked is a List column (not YesNo) so we must set it as a String, not Boolean.
		row.getAsOptionalString(I_I_Product.COLUMNNAME_IsStocked)
				.ifPresent(value -> InterfaceWrapperHelper.setValue(record, I_I_Product.COLUMNNAME_IsStocked, value));

		record.setI_IsImported(false);
		return record;
	}

	private void saveIProduct(@NonNull final I_I_Product record)
	{
		InterfaceWrapperHelper.saveRecord(record);
		createdIProductIds.add(record.getI_Product_ID());

		// The PO framework auto-fills C_BPartner_ID from context; null it out so the import resolves it from BPartner_Value.
		// This cannot be done via InterfaceWrapperHelper because the generated setter takes int (not nullable).
		record.setC_BPartner_ID(0);
		InterfaceWrapperHelper.saveRecord(record);
	}

	/**
	 * Runs the ImportProduct process with the current client context and waits until the import run is finished
	 * (see {@link ImportRun_StepDef}): a background run is processed by the async queue processor.
	 */
	@When("the ImportProduct process is invoked")
	public void the_ImportProduct_process_is_invoked() throws InterruptedException
	{
		invokeImportProduct(Collections.emptyMap(), ImportRun_StepDef.DEFAULT_TIMEOUT_SECONDS);
	}

	/**
	 * Same as {@code the ImportProduct process is invoked}, with additional process parameters.
	 *
	 * @cucumber.columns
	 * <b>Name</b> — (required) parameter name; {@code M_PriceList_Version_ID.Identifier} is resolved via the price list version identifier<br>
	 * <b>Value</b> — (required) parameter value, e.g. {@code Y} for {@code IsValidateOnly}<br>
	 */
	@When("the ImportProduct process is invoked with parameters:")
	public void the_ImportProduct_process_is_invoked_with_parameters(@NonNull final DataTable dataTable) throws InterruptedException
	{
		invokeImportProduct(toParameters(dataTable), ImportRun_StepDef.DEFAULT_TIMEOUT_SECONDS);
	}

	@When("the ImportProduct process is invoked and the run is awaited for at most {int} seconds")
	public void the_ImportProduct_process_is_invoked_and_awaited(final int timeoutSeconds) throws InterruptedException
	{
		invokeImportProduct(Collections.emptyMap(), timeoutSeconds);
	}

	@When("the ImportProduct process is invoked with parameters and the run is awaited for at most {int} seconds:")
	public void the_ImportProduct_process_is_invoked_with_parameters_and_awaited(final int timeoutSeconds, @NonNull final DataTable dataTable) throws InterruptedException
	{
		invokeImportProduct(toParameters(dataTable), timeoutSeconds);
	}

	private Map<String, Object> toParameters(@NonNull final DataTable dataTable)
	{
		final Map<String, Object> parameters = new LinkedHashMap<>();
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String name = row.get("Name");
			final String value = row.get("Value");
			if (name.endsWith(".Identifier"))
			{
				final String parameterName = name.substring(0, name.length() - ".Identifier".length());
				Check.assume(I_M_PriceList_Version.COLUMNNAME_M_PriceList_Version_ID.equals(parameterName),
							 "Only {}.Identifier is supported but got {}", I_M_PriceList_Version.COLUMNNAME_M_PriceList_Version_ID, name);
				final I_M_PriceList_Version plv = StepDefDataIdentifier.ofString(value).lookupNotNullIn(priceListVersionTable);
				parameters.put(parameterName, plv.getM_PriceList_Version_ID());
			}
			else
			{
				parameters.put(name, value);
			}
		}
		return parameters;
	}

	private void invokeImportProduct(@NonNull final Map<String, Object> parameters, final int timeoutSeconds) throws InterruptedException
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(ImportProduct.class);
		final int adClientId = StepDefConstants.CLIENT_ID.getRepoId();

		final ProcessInfo.ProcessInfoBuilder builder = ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.addParameter("AD_Client_ID", BigDecimal.valueOf(adClientId));
		parameters.forEach((name, value) -> {
			if (value instanceof Integer)
			{
				builder.addParameter(name, ((Integer)value).intValue());
			}
			else
			{
				builder.addParameter(name, (String)value);
			}
		});

		importRun.resetMarks();
		builder.buildAndPrepareExecution()
				.executeSync()
				.getResult();

		importRun.waitUntilRunFinished(timeoutSeconds, I_I_Product.Table_Name);

		rowsSavedDuringRun.forEach(iProductTable::putOrReplace);
		rowsSavedDuringRun.clear();
	}

	/**
	 * Validates I_Product staging records after import process execution.
	 * Uses direct SQL to read I_ErrorMsg and I_IsImported because the
	 * import process commits in its own transaction.
	 *
	 * @cucumber.columns
	 * <b>Identifier</b> — (required) alias referencing a previously created I_Product record<br>
	 * <b>I_ErrorMsg</b> — (optional) expected error message substring; also asserts I_IsImported='E' and C_BPartner_ID=0<br>
	 * <b>I_ErrorMsg_Contains</b> — (optional) expected error message substring; also asserts I_IsImported='E' (unlike I_ErrorMsg, no BPartner assertion)<br>
	 * <b>I_ErrorMsg_NotContains</b> — (optional) error message substring that must NOT be in I_ErrorMsg (the row may have other errors)<br>
	 * <b>IsResolved</b> — (optional, boolean) if true, asserts C_BPartner_ID &gt; 0<br>
	 * <b>I_IsImported</b> — (optional) exact expected value Y / N / E<br>
	 * <b>Unchanged</b> — (optional, boolean) if true, asserts the row state equals the one remembered by {@code the state of I_Product rows is remembered:}<br>
	 */
	@Then("validate I_Product:")
	public void validate_I_Product(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::validateIProduct);
	}

	private void validateIProduct(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier rowIdentifier = row.getAsIdentifier();
		final I_I_Product record = rowIdentifier.lookupNotNullIn(iProductTable);

		row.getAsOptionalString(I_I_Product.COLUMNNAME_I_ErrorMsg).ifPresent(expectedErr -> {
			// Use direct SQL because the import process commits in its own transaction
			final String dbErrorMsg = DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT I_ErrorMsg FROM I_Product WHERE I_Product_ID=?", record.getI_Product_ID());
			final String dbImported = DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT I_IsImported FROM I_Product WHERE I_Product_ID=?", record.getI_Product_ID());
			assertThat(dbErrorMsg)
					.as("I_Product[%s].I_ErrorMsg should contain '%s'", rowIdentifier, expectedErr)
					.contains(expectedErr);
			assertThat(dbImported)
					.as("I_Product[%s].I_IsImported should be 'E'", rowIdentifier)
					.isEqualTo("E");
			assertThat(record.getC_BPartner_ID())
					.as("I_Product[%s].C_BPartner_ID should be 0 (NULL)", rowIdentifier)
					.isEqualTo(0);
		});

		row.getAsOptionalString("I_ErrorMsg_Contains").ifPresent(expectedErr -> {
			final String dbErrorMsg = DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT COALESCE(I_ErrorMsg, '') FROM I_Product WHERE I_Product_ID=?", record.getI_Product_ID());
			final String dbImported = DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT I_IsImported FROM I_Product WHERE I_Product_ID=?", record.getI_Product_ID());
			assertThat(dbErrorMsg)
					.as("I_Product[%s].I_ErrorMsg should contain '%s'", rowIdentifier, expectedErr)
					.contains(expectedErr);
			assertThat(dbImported)
					.as("I_Product[%s].I_IsImported should be 'E'", rowIdentifier)
					.isEqualTo("E");
		});

		row.getAsOptionalString("I_ErrorMsg_NotContains").ifPresent(unexpectedErr -> {
			final String dbErrorMsg = DB.getSQLValueStringEx(ITrx.TRXNAME_None,
					"SELECT COALESCE(I_ErrorMsg, '') FROM I_Product WHERE I_Product_ID=?", record.getI_Product_ID());
			assertThat(dbErrorMsg)
					.as("I_Product[%s].I_ErrorMsg should not contain '%s'", rowIdentifier, unexpectedErr)
					.doesNotContain(unexpectedErr);
		});

		row.getAsOptionalString("I_IsImported").ifPresent(expected -> {
			// read as string: the model getter is a boolean and does not know the value E
			final String dbImported = queryIProduct(record.getI_Product_ID()).first(I_I_Product.COLUMNNAME_I_IsImported, String.class);
			assertThat(dbImported)
					.as("I_Product[%s].I_IsImported", rowIdentifier)
					.isEqualTo(expected);
		});

		if (row.getAsOptionalBoolean("Unchanged").orElseFalse())
		{
			final RememberedState remembered = rememberedStates.get(rowIdentifier);
			assertThat(remembered).as("I_Product[%s] must have been remembered by 'the state of I_Product rows is remembered:'", rowIdentifier).isNotNull();
			assertThat(retrieveState(record.getI_Product_ID()))
					.as("state (xmin, I_IsImported, I_ErrorMsg, Updated) of I_Product[%s]", rowIdentifier)
					.isEqualTo(remembered);
		}

		if (row.getAsOptionalBoolean("IsResolved").orElseFalse())
		{
			assertThat(record.getC_BPartner_ID())
					.as("I_Product[%s].C_BPartner_ID should be resolved (non-zero)", rowIdentifier)
					.isGreaterThan(0);
		}
	}

	/**
	 * Validates the M_Product record created/updated by the import process.
	 * Uses {@link InterfaceWrapperHelper#loadOutOfTrx} because the import process commits in its own transaction.
	 *
	 * @cucumber.columns
	 * <b>I_Product_Identifier</b> — (required) alias referencing I_Product staging record<br>
	 * <b>Value</b> — (optional) expected M_Product.Value; {@code @name@} tokens are replaced by the REST context variable of that name<br>
	 * <b>Name</b> — (optional) expected M_Product.Name; {@code @name@} tokens are replaced like in Value<br>
	 * <b>IsStocked</b> — (optional) expected IsStocked value (Y/N)<br>
	 * <b>IsActive</b> — (optional) expected IsActive value (Y/N)<br>
	 * <b>ProductType</b> — (optional) expected ProductType (I/S/R/E)<br>
	 * <b>Expected_M_Product_Identifier</b> — (optional) assert the product equals the M_Product stored under this identifier<br>
	 * <b>NotExpected_M_Product_Identifier</b> — (optional) assert the product differs from the M_Product stored under this identifier<br>
	 * <b>AD_Org_ID</b> — (optional) identifier of a previously created AD_Org; assert the product belongs to it<br>
	 * <b>M_Product_Category_ID</b> — (optional) identifier of a previously created M_Product_Category; assert the product has it<br>
	 * <b>Manufacturer_ID</b> — (optional) identifier of a previously created C_BPartner; assert it is the product's manufacturer; {@code -} asserts that the product has none<br>
	 * <b>M_Product_Identifier</b> — (optional) store resulting M_Product for later reference<br>
	 */
	@Then("validate M_Product for I_Product:")
	public void validate_M_Product_for_I_Product(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::validateMProductForIProduct);
	}

	private void validateMProductForIProduct(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier iProductIdentifier = row.getAsIdentifier("I_Product_Identifier");
		final I_I_Product iProduct = iProductIdentifier.lookupNotNullIn(iProductTable);

		// Reload I_Product out of trx to see the M_Product_ID set by the import process (committed in its own trx)
		final I_I_Product freshIProduct = InterfaceWrapperHelper.loadOutOfTrx(iProduct.getI_Product_ID(), I_I_Product.class);
		final int mProductId = freshIProduct.getM_Product_ID();

		assertThat(mProductId)
				.as("I_Product[%s] should have M_Product_ID set after import", iProductIdentifier)
				.isGreaterThan(0);

		final I_M_Product product = InterfaceWrapperHelper.loadOutOfTrx(mProductId, I_M_Product.class);

		row.getAsOptionalString("Value").map(restTestContext::resolveVariables).ifPresent(expected ->
				assertThat(product.getValue())
						.as("M_Product.Value for I_Product[%s]", iProductIdentifier)
						.isEqualTo(expected));

		row.getAsOptionalString("Name").map(restTestContext::resolveVariables).ifPresent(expected ->
				assertThat(product.getName())
						.as("M_Product.Name for I_Product[%s]", iProductIdentifier)
						.isEqualTo(expected));

		row.getAsOptionalBoolean("IsStocked").ifPresent(expected ->
				assertThat(product.isStocked())
						.as("M_Product.IsStocked for I_Product[%s]", iProductIdentifier)
						.isEqualTo(expected));

		row.getAsOptionalBoolean("IsActive").ifPresent(expected ->
				assertThat(product.isActive())
						.as("M_Product.IsActive for I_Product[%s]", iProductIdentifier)
						.isEqualTo(expected));

		row.getAsOptionalString("ProductType").ifPresent(expected ->
				assertThat(product.getProductType())
						.as("M_Product.ProductType for I_Product[%s]", iProductIdentifier)
						.isEqualTo(expected));

		row.getAsOptionalIdentifier("Expected_M_Product_Identifier").ifPresent(expectedIdentifier ->
				assertThat(product.getM_Product_ID())
						.as("M_Product for I_Product[%s] should be the stored M_Product[%s]", iProductIdentifier, expectedIdentifier)
						.isEqualTo(expectedIdentifier.lookupNotNullIn(productTable).getM_Product_ID()));

		row.getAsOptionalIdentifier("NotExpected_M_Product_Identifier").ifPresent(notExpectedIdentifier ->
				assertThat(product.getM_Product_ID())
						.as("M_Product for I_Product[%s] should not be the stored M_Product[%s]", iProductIdentifier, notExpectedIdentifier)
						.isNotEqualTo(notExpectedIdentifier.lookupNotNullIn(productTable).getM_Product_ID()));

		row.getAsOptionalIdentifier(I_M_Product.COLUMNNAME_AD_Org_ID).ifPresent(orgIdentifier ->
				assertThat(product.getAD_Org_ID())
						.as("M_Product.AD_Org_ID for I_Product[%s]", iProductIdentifier)
						.isEqualTo(orgTable.getIdAsInt(orgIdentifier)));

		row.getAsOptionalIdentifier(I_M_Product.COLUMNNAME_M_Product_Category_ID).ifPresent(categoryIdentifier ->
				assertThat(product.getM_Product_Category_ID())
						.as("M_Product.M_Product_Category_ID for I_Product[%s]", iProductIdentifier)
						.isEqualTo(categoryIdentifier.lookupNotNullIn(productCategoryTable).getM_Product_Category_ID()));

		row.getAsOptionalIdentifier(I_M_Product.COLUMNNAME_Manufacturer_ID).ifPresent(manufacturerIdentifier ->
				assertThat(BPartnerId.ofRepoIdOrNull(product.getManufacturer_ID()))
						.as("M_Product.Manufacturer_ID for I_Product[%s]", iProductIdentifier)
						.isEqualTo(manufacturerIdentifier.lookupIdIn(bpartnerTable)));

		// Optionally store the M_Product for later reference
		row.getAsOptionalIdentifier("M_Product_Identifier").ifPresent(productIdentifier ->
				productTable.putOrReplace(productIdentifier, product));
	}

	/**
	 * Loads I_Product staging records by their Value column (used after CSV pipeline import).
	 * Uses {@link InterfaceWrapperHelper#loadOutOfTrx} because the import commits in its own transaction.
	 *
	 * @cucumber.columns
	 * <b>Identifier</b> — (required) alias for cross-step reference<br>
	 * <b>Value</b> — (required) product search key to look up in I_Product; {@code @name@} tokens are replaced by the REST context variable of that name<br>
	 */
	@Then("load imported I_Product records by Value:")
	public void load_imported_I_Product_records_by_Value(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::loadIProductByValue);
	}

	private void loadIProductByValue(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final String value = restTestContext.resolveVariables(row.getAsString("Value"));

		final I_I_Product record = Services.get(IQueryBL.class)
				.createQueryBuilderOutOfTrx(I_I_Product.class)
				.addEqualsFilter(I_I_Product.COLUMNNAME_Value, value)
				.addEqualsFilter(I_I_Product.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
				.orderByDescending(I_I_Product.COLUMNNAME_I_Product_ID)
				.create()
				.first(I_I_Product.class);

		assertThat(record)
				.as("I_Product with Value='%s' should exist", value)
				.isNotNull();

		iProductTable.putOrReplace(identifier, record);
	}

	@Value
	private static class RememberedState
	{
		String xmin;
		String isImported;
		String errorMsg;
		String updated;
	}

	private IQuery<I_I_Product> queryIProduct(final int iProductId)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_I_Product.class)
				.addEqualsFilter(I_I_Product.COLUMNNAME_I_Product_ID, iProductId)
				.create();
	}

	private RememberedState retrieveState(final int iProductId)
	{
		// SQL because of xmin, which is no column of the model: only xmin proves that the row was not written at all, not even with equal values
		final List<RememberedState> states = DB.retrieveRowsOutOfTrx(
				"SELECT xmin::text, I_IsImported, I_ErrorMsg, Updated::text FROM I_Product WHERE I_Product_ID=?",
				Collections.<Object>singletonList(iProductId),
				rs -> new RememberedState(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)));
		assertThat(states).as("I_Product_ID=%s", iProductId).hasSize(1);
		return states.get(0);
	}

	/**
	 * Remembers xmin (changes on every UPDATE, even one writing equal values), I_IsImported, I_ErrorMsg and Updated of the given rows,
	 * to be compared via {@code Unchanged = true} in {@code validate I_Product:}.
	 */
	@Given("the state of I_Product rows is remembered:")
	public void the_state_of_I_Product_rows_is_remembered(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier identifier = row.getAsIdentifier();
			final I_I_Product record = identifier.lookupNotNullIn(iProductTable);
			rememberedStates.put(identifier, retrieveState(record.getI_Product_ID()));
		});
	}

	/**
	 * Makes the given category (loaded by identifier, or created with a value derived from the identifier) the only default product category of the client.
	 * There can be only one, so the category that is the default now loses the flag; it gets it back after the scenario, also after a failure.
	 */
	@Given("the product category {string} is the only default product category of the client")
	public void the_product_category_is_the_only_default_product_category_of_the_client(@NonNull final String categoryIdentifierString)
	{
		final StepDefDataIdentifier identifier = StepDefDataIdentifier.ofString(categoryIdentifierString);
		I_M_Product_Category category = productCategoryTable.getOptional(identifier).orElse(null);
		if (category == null)
		{
			final String value = ValueAndName.unique(categoryIdentifierString).getValue();
			category = InterfaceWrapperHelper.newInstance(I_M_Product_Category.class);
			category.setIsActive(true);
			category.setValue(value);
			category.setName(value);
			InterfaceWrapperHelper.saveRecord(category);
			productCategoryTable.putOrReplace(identifier, category);
		}

		final int categoryId = category.getM_Product_Category_ID();
		final List<Integer> otherDefaultCategoryIds = queryBL.createQueryBuilderOutOfTrx(I_M_Product_Category.class)
				.addEqualsFilter(I_M_Product_Category.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
				.addEqualsFilter(I_M_Product_Category.COLUMNNAME_IsDefault, true)
				.addNotEqualsFilter(I_M_Product_Category.COLUMNNAME_M_Product_Category_ID, categoryId)
				.create()
				.listDistinct(I_M_Product_Category.COLUMNNAME_M_Product_Category_ID, Integer.class);
		// first the others: a unique index allows only one active default category
		otherDefaultCategoryIds.forEach(otherCategoryId -> changeDefaultProductCategoryFlag(otherCategoryId, false));
		changeDefaultProductCategoryFlag(categoryId, true);
	}

	private void changeDefaultProductCategoryFlag(final int categoryId, final boolean isDefault)
	{
		final boolean isDefaultBefore = setDefaultProductCategoryFlag(categoryId, isDefault);
		if (isDefaultBefore != isDefault)
		{
			changedDefaultProductCategoryFlags.putIfAbsent(categoryId, isDefaultBefore);
		}
	}

	/** @return the flag before */
	private static boolean setDefaultProductCategoryFlag(final int categoryId, final boolean isDefault)
	{
		final I_M_Product_Category category = InterfaceWrapperHelper.loadOutOfTrx(categoryId, I_M_Product_Category.class);
		final boolean isDefaultBefore = category.isDefault();
		category.setIsDefault(isDefault);
		InterfaceWrapperHelper.saveRecord(category);
		return isDefaultBefore;
	}

	@After
	public void restoreDefaultProductCategoryFlags()
	{
		// first those that lose the flag: a unique index allows only one active default category
		changedDefaultProductCategoryFlags.forEach((categoryId, wasDefault) -> {
			if (!wasDefault)
			{
				setDefaultProductCategoryFlag(categoryId, false);
			}
		});
		changedDefaultProductCategoryFlags.forEach((categoryId, wasDefault) -> {
			if (wasDefault)
			{
				setDefaultProductCategoryFlag(categoryId, true);
			}
		});
		changedDefaultProductCategoryFlags.clear();
	}

	@Then("exactly {int} M_Product exist with the value of I_Product {string}")
	public void exactly_n_M_Product_exist_with_the_value_of_I_Product(final int expectedCount, @NonNull final String iProductIdentifierString)
	{
		final I_I_Product record = StepDefDataIdentifier.ofString(iProductIdentifierString).lookupNotNullIn(iProductTable);
		final int count = queryBL.createQueryBuilderOutOfTrx(I_M_Product.class)
				.addEqualsFilter(I_M_Product.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
				.addEqualsFilter(I_M_Product.COLUMNNAME_Value, record.getValue())
				.create()
				.count();
		assertThat(count)
				.as("M_Product records with Value='%s' (I_Product[%s]), all orgs of the client", record.getValue(), iProductIdentifierString)
				.isEqualTo(expectedCount);
	}

	/**
	 * Updates only the given columns of I_Product rows, directly in the database: the model has no setter for I_IsImported=E.
	 *
	 * @cucumber.columns
	 * <b>Identifier</b> — (required) the I_Product row<br>
	 * <b>Name, VendorProductNo, IsActive (Y/N), M_PriceList_Version_Name, PriceList, PriceStd, M_ProductPlanningSchema_Selector, X12DE355, I_IsImported, I_ErrorMsg</b> — (optional) new values<br>
	 * <b>C_BPartner_ID</b> — (optional) identifier of a previously loaded C_BPartner<br>
	 */
	@And("update I_Product:")
	public void update_I_Product(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_I_Product record = row.getAsIdentifier().lookupNotNullIn(iProductTable);
			prepareIProductUpdate(row).run();
			iProductTable.putOrReplace(row.getAsIdentifier(), InterfaceWrapperHelper.loadOutOfTrx(record.getI_Product_ID(), I_I_Product.class));
		});
	}

	/**
	 * Like {@code update I_Product:}, but the rows are updated while the product import runs: in the work package of the
	 * given import-only batch, before that batch selects its rows (uses the product import test double). E.g. {@code IsActive = Y}
	 * re-activates a row during the run.
	 */
	@Given("while the product import runs, before import batch {int}, update I_Product:")
	public void while_the_product_import_runs_update_I_Product(final int batchNo, @NonNull final DataTable dataTable)
	{
		final List<Runnable> updates = new ArrayList<>();
		DataTableRows.of(dataTable).forEach(row -> updates.add(prepareIProductUpdate(row)));

		productImportTestDouble.registerKeepingConfig();
		TestDoubleProductImportProcess.beforeBatch(batchNo, () -> updates.forEach(Runnable::run));
	}

	/** @return the update of the row, resolved now (identifiers, values) and executed when run */
	private Runnable prepareIProductUpdate(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final I_I_Product record = identifier.lookupNotNullIn(iProductTable);

		final Map<String, Object> newValues = new LinkedHashMap<>();
		for (final String column : new String[] {
				I_I_Product.COLUMNNAME_Name, I_I_Product.COLUMNNAME_VendorProductNo, I_I_Product.COLUMNNAME_M_PriceList_Version_Name,
				I_I_Product.COLUMNNAME_M_ProductPlanningSchema_Selector, I_I_Product.COLUMNNAME_X12DE355,
				I_I_Product.COLUMNNAME_I_IsImported, I_I_Product.COLUMNNAME_I_ErrorMsg })
		{
			row.getAsOptionalString(column).ifPresent(value -> newValues.put(column, value));
		}
		for (final String column : new String[] { I_I_Product.COLUMNNAME_PriceList, I_I_Product.COLUMNNAME_PriceStd })
		{
			row.getAsOptionalBigDecimal(column).ifPresent(value -> newValues.put(column, value));
		}
		row.getAsOptionalBoolean(I_I_Product.COLUMNNAME_IsActive)
				.ifPresent(value -> newValues.put(I_I_Product.COLUMNNAME_IsActive, StringUtils.ofBoolean(value)));
		row.getAsOptionalIdentifier(I_I_Product.COLUMNNAME_C_BPartner_ID)
				.ifPresent(bpIdentifier -> newValues.put(I_I_Product.COLUMNNAME_C_BPartner_ID, bpIdentifier.lookupNotNullIn(bpartnerTable).getC_BPartner_ID()));

		assertThat(newValues).as("update I_Product[%s] needs at least one column to update", identifier).isNotEmpty();
		return () -> {
			final ICompositeQueryUpdaterExecutor<I_I_Product> updater = queryIProduct(record.getI_Product_ID()).updateDirectly();
			newValues.forEach(updater::addSetColumnValue);
			assertThat(updater.execute()).as("updated rows of I_Product[%s]", identifier).isEqualTo(1);
		};
	}
}
