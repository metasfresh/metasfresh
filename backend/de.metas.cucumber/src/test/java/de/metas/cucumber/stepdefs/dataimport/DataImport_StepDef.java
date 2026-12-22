package de.metas.cucumber.stepdefs.dataimport;

import com.google.common.collect.ImmutableList;
import de.metas.cucumber.stepdefs.C_DataImport_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.data_import.ImportRun_StepDef;
import de.metas.cucumber.stepdefs.data_import.ImportStagingRows;
import de.metas.impexp.DataImportRequest;
import de.metas.impexp.DataImportResult;
import de.metas.impexp.DataImportService;
import de.metas.impexp.config.DataImportConfigId;
import de.metas.user.UserId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.column.AdColumnId;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.api.Params;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_ImpFormat;
import org.compiere.model.I_AD_ImpFormat_Row;
import org.compiere.model.I_C_DataImport;
import org.compiere.model.X_AD_ImpFormat;
import org.compiere.model.X_C_DataImport;
import org.compiere.util.DB;
import org.springframework.core.io.ByteArrayResource;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions for creating AD_ImpFormat + C_DataImport configs and importing CSV data
 * through the full {@link DataImportService} pipeline.
 */
@RequiredArgsConstructor
public class DataImport_StepDef
{
	private final DataImportService dataImportService = SpringContextHolder.instance.getBean(DataImportService.class);
	private final IADTableDAO adTableDAO = Services.get(IADTableDAO.class);

	@NonNull private final AD_ImpFormat_StepDefData impFormatTable;
	@NonNull private final C_DataImport_StepDefData dataImportTable;
	@NonNull private final TestContext restTestContext;
	@NonNull private final ImportRun_StepDef importRun;

	/** The parameters of the import process for the next data import of this scenario; see {@link #the_next_data_import_has_the_parameters(DataTable)}. */
	@Nullable private Params nextImportParameters;

	/** The result of the last upload of {@link #the_following_CSV_is_imported_in_background_via_data_import_config(String, String)}. */
	@Nullable private DataImportResult lastBackgroundUploadResult;

	/** The data import configs created by this scenario: C_DataImport_ID to the name of the import table. */
	private final Map<Integer, String> importTableNameByDataImportId = new HashMap<>();

	/**
	 * Creates an AD_ImpFormat record (comma-separated, UTF-8) and its column rows.
	 *
	 * @cucumber.columns
	 * <b>ColumnName</b> — column name in the target import table (e.g. Value, Name, ProductType)<br>
	 * <b>DataType</b> — data type code: S=String, N=Number, D=Date, C=Constant, B=YesNo<br>
	 * <b>OPT.DataFormat</b> — (optional) the format of the column's values, e.g. {@code yyyy-MM-dd} for a D column;
	 * without it a date is parsed with the JVM's default date format
	 */
	@Given("AD_ImpFormat {string} for table {string} with columns:")
	public void ad_ImpFormat_for_table_with_columns(
			@NonNull final String formatIdentifierStr,
			@NonNull final String tableName,
			@NonNull final DataTable dataTable)
	{
		createImpFormat(formatIdentifierStr, tableName, X_AD_ImpFormat.FORMATTYPE_CommaSeparated, 0, dataTable);
	}

	/**
	 * Creates an AD_ImpFormat record with configurable format type and header skip.
	 * <p>
	 * Format types: C=Comma, T=Tab, S=Semicolon, F=Fixed, X=XML
	 *
	 * @cucumber.columns
	 * <b>ColumnName</b> — column name in the target import table (e.g. Value, Name, ProductType)<br>
	 * <b>DataType</b> — data type code: S=String, N=Number, D=Date, C=Constant, B=YesNo
	 */
	@Given("AD_ImpFormat {string} for table {string} with format {string} and skipFirstNRows {int} and columns:")
	public void ad_ImpFormat_for_table_with_format_and_skip(
			@NonNull final String formatIdentifierStr,
			@NonNull final String tableName,
			@NonNull final String formatType,
			final int skipFirstNRows,
			@NonNull final DataTable dataTable)
	{
		createImpFormat(formatIdentifierStr, tableName, formatType, skipFirstNRows, dataTable);
	}

	private void createImpFormat(
			@NonNull final String identifierStr,
			@NonNull final String tableName,
			@NonNull final String formatType,
			final int skipFirstNRows,
			@NonNull final DataTable dataTable)
	{
		final StepDefDataIdentifier identifier = StepDefDataIdentifier.ofString(identifierStr);

		final I_AD_ImpFormat format = InterfaceWrapperHelper.newInstance(I_AD_ImpFormat.class);
		format.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		format.setName(identifierStr + "_" + Instant.now());
		format.setAD_Table_ID(adTableDAO.retrieveTableId(tableName));
		format.setFormatType(formatType);
		format.setFileCharset(StandardCharsets.UTF_8.name().toLowerCase());
		format.setSkipFirstNRows(skipFirstNRows);
		format.setIsMultiLine(false);
		format.setIsManualImport(false);
		InterfaceWrapperHelper.saveRecord(format);

		// Clean up any auto-created or orphaned AD_ImpFormat_Row records for this format
		// before adding our specific column definitions
		DB.executeUpdateAndThrowExceptionOnFail(
				"DELETE FROM AD_ImpFormat_Row WHERE AD_ImpFormat_ID=" + format.getAD_ImpFormat_ID(),
				ITrx.TRXNAME_None);

		final AtomicInteger seqNo = new AtomicInteger(10);
		final AtomicInteger csvColumnNo = new AtomicInteger(1);
		DataTableRows.of(dataTable).forEach(row -> createImpFormatRow(format, tableName, row, seqNo.getAndAdd(10), csvColumnNo.getAndIncrement()));

		impFormatTable.putOrReplace(identifier, format);
	}

	private void createImpFormatRow(
			@NonNull final I_AD_ImpFormat format,
			@NonNull final String tableName,
			@NonNull final DataTableRow row,
			final int seqNo,
			final int csvColumnNo)
	{
		final String columnName = row.getAsString("ColumnName");
		final String dataType = row.getAsString("DataType");

		final AdColumnId columnId = adTableDAO.retrieveColumnId(tableName, columnName);

		final I_AD_ImpFormat_Row formatRow = InterfaceWrapperHelper.newInstance(I_AD_ImpFormat_Row.class);
		formatRow.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		formatRow.setAD_ImpFormat_ID(format.getAD_ImpFormat_ID());
		formatRow.setAD_Column_ID(columnId.getRepoId());
		formatRow.setName(columnName);
		formatRow.setSeqNo(seqNo);
		formatRow.setDataType(dataType);
		formatRow.setDecimalPoint(".");
		row.getAsOptionalString("OPT.DataFormat").ifPresent(formatRow::setDataFormat);
		formatRow.setDivideBy100(false);
		formatRow.setStartNo(csvColumnNo);
		formatRow.setEndNo(0);
		InterfaceWrapperHelper.saveRecord(formatRow);
	}

	/**
	 * Creates a C_DataImport config record referencing a previously created AD_ImpFormat.
	 */
	@And("C_DataImport config {string} using AD_ImpFormat {string}")
	public void c_DataImport_config_using_AD_ImpFormat(
			@NonNull final String configIdentifierStr,
			@NonNull final String formatIdentifierStr)
	{
		final StepDefDataIdentifier formatIdentifier = StepDefDataIdentifier.ofString(formatIdentifierStr);
		final I_AD_ImpFormat format = formatIdentifier.lookupNotNullIn(impFormatTable);

		final StepDefDataIdentifier configIdentifier = StepDefDataIdentifier.ofString(configIdentifierStr);

		final I_C_DataImport config = InterfaceWrapperHelper.newInstance(I_C_DataImport.class);
		config.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		config.setAD_ImpFormat_ID(format.getAD_ImpFormat_ID());
		config.setDataImport_ConfigType(X_C_DataImport.DATAIMPORT_CONFIGTYPE_Standard);
		config.setInternalName(configIdentifierStr + "_" + Instant.now());
		InterfaceWrapperHelper.saveRecord(config);

		dataImportTable.putOrReplace(configIdentifier, config);
		importTableNameByDataImportId.put(config.getC_DataImport_ID(), adTableDAO.retrieveTableName(format.getAD_Table_ID()));
	}

	/** Removes the rows this scenario loaded and did not import (failed ones), also after a failure: later imports would take them again. */
	@After
	public void deleteOpenImportRows()
	{
		importTableNameByDataImportId.forEach((dataImportId, importTableName) ->
				ImportStagingRows.deleteOpenRowsOfDataImports(importTableName, ImmutableList.of(dataImportId)));
		importTableNameByDataImportId.clear();
	}

	/**
	 * Imports data content through the full DataImportService pipeline.
	 * The content is parsed using the AD_ImpFormat (CSV, TSV, etc.), loaded into the import staging table,
	 * validated, and then processed into target tables — all synchronously.
	 */
	/**
	 * Gives the next data import of the scenario these parameters of its import process, e.g. the {@code Name} of the bank statement that the bank statement import creates.
	 * <p>
	 * <b>Name</b> — the name of the parameter<br>
	 * <b>Value</b> — its value; {@code @name@} tokens are replaced by the REST context variable of that name
	 * <p>
	 * Example:
	 * <pre>
	 * And the next data import has the parameters
	 *   | Name | Value                 |
	 *   | Name | O'Brien @customerName@ |
	 * </pre>
	 */
	@And("the next data import has the parameters")
	public void the_next_data_import_has_the_parameters(@NonNull final DataTable dataTable)
	{
		final Map<String, Object> parameters = new HashMap<>();
		DataTableRows.of(dataTable).forEach(row -> parameters.put(row.getAsString("Name"), restTestContext.resolveVariables(row.getAsString("Value"))));
		nextImportParameters = Params.ofMap(parameters);
	}

	@When("the following CSV is imported via data import config {string}:")
	@When("the following data is imported via data import config {string}:")
	public void the_following_CSV_is_imported_via_data_import_config(
			@NonNull final String configIdentifierStr,
			@NonNull final String csvContent)
	{
		importCsv(configIdentifierStr, csvContent);
	}

	/**
	 * Imports the CSV like the REST endpoint does when it is called to run in the background: the import records are
	 * only validated and then scheduled, not imported in the calling thread (the endpoint's {@code runSynchronous=false}).
	 * Unlike {@link #the_following_CSV_is_imported_via_data_import_config(String, String)} it does not require the upload
	 * to be free of errors: an upload with invalid rows is a case of its own.
	 * <p>
	 * The step takes the marks of the import run (see {@link ImportRun_StepDef}) before the upload and returns when
	 * the run is finished, so that the run steps ({@code the last import run ...}) can assert on it.
	 * <p>
	 * {@code @name@} tokens of the CSV are replaced by the REST context variable of that name.
	 */
	@When("the following CSV is imported in background via data import config {string}:")
	public void the_following_CSV_is_imported_in_background_via_data_import_config(
			@NonNull final String configIdentifierStr,
			@NonNull final String csvContent) throws InterruptedException
	{
		final StepDefDataIdentifier configIdentifier = StepDefDataIdentifier.ofString(configIdentifierStr);
		final I_C_DataImport config = configIdentifier.lookupNotNullIn(dataImportTable);
		final DataImportConfigId configId = DataImportConfigId.ofRepoId(config.getC_DataImport_ID());
		final I_AD_ImpFormat format = InterfaceWrapperHelper.load(config.getAD_ImpFormat_ID(), I_AD_ImpFormat.class);
		final String importTableName = adTableDAO.retrieveTableName(format.getAD_Table_ID());

		final ByteArrayResource csvResource = new ByteArrayResource(restTestContext.resolveVariables(csvContent).getBytes(StandardCharsets.UTF_8));
		final Params additionalParameters = nextImportParameters != null ? nextImportParameters : Params.EMPTY;
		nextImportParameters = null;

		importRun.resetMarks();

		lastBackgroundUploadResult = dataImportService.importDataFromResource(DataImportRequest.builder()
				.data(csvResource)
				.dataImportConfigId(configId)
				.clientId(StepDefConstants.CLIENT_ID)
				.orgId(StepDefConstants.ORG_ID)
				.userId(UserId.METASFRESH)
				.completeDocuments(false)
				.processImportRecordsSynchronously(false)
				.stopOnFirstError(true)
				.additionalParameters(additionalParameters)
				.build());

		importRun.waitUntilRunFinished(ImportRun_StepDef.DEFAULT_TIMEOUT_SECONDS, importTableName);
	}

	/**
	 * Pins the response of the last background upload that the REST endpoint would build from the {@link DataImportResult}:
	 * every line was inserted into the import table and the import of the records was scheduled. It does not pin the
	 * HTTP status (200 or 400 for an upload with flagged rows): the requirement does not define it.
	 */
	@Then("the last background upload inserted all lines and scheduled the import")
	public void the_last_background_upload_inserted_all_lines_and_scheduled_the_import()
	{
		assertThat(lastBackgroundUploadResult).as("result of the last background upload").isNotNull();
		assertThat(lastBackgroundUploadResult.getInsertIntoImportTable().hasErrors())
				.as("insert into the import table has errors: %s", lastBackgroundUploadResult.getInsertIntoImportTable())
				.isFalse();
		assertThat(lastBackgroundUploadResult.getAsyncImportResult())
				.as("async import result (the import of the records is scheduled)")
				.isNotNull();
	}

	/**
	 * Like {@link #the_following_CSV_is_imported_via_data_import_config(String, String)}, but first replaces each
	 * {@code @name@} token of the CSV with the REST context variable of that name, as the REST steps do for their payloads.
	 * A token without such a variable stays as it is.
	 * <p>
	 * Use it when a CSV has to carry a database ID that a feature file cannot know in advance: give the record's
	 * creation step a {@code REST.Context} column (e.g. {@code metasfresh contains C_Invoice}) and write {@code @<that name>@} in the CSV.
	 * <p>
	 * Example:
	 * <pre>
	 * When the following CSV with REST context variables is imported via data import config "csvConfig":
	 *   """
	 *   2026-07-20,163.72,@invoice@
	 *   """
	 * </pre>
	 */
	@When("the following CSV with REST context variables is imported via data import config {string}:")
	public void the_following_CSV_with_context_variables_is_imported_via_data_import_config(
			@NonNull final String configIdentifierStr,
			@NonNull final String csvContent)
	{
		importCsv(configIdentifierStr, restTestContext.resolveVariables(csvContent));
	}

	private void importCsv(
			@NonNull final String configIdentifierStr,
			@NonNull final String csvContent)
	{
		final StepDefDataIdentifier configIdentifier = StepDefDataIdentifier.ofString(configIdentifierStr);
		final I_C_DataImport config = configIdentifier.lookupNotNullIn(dataImportTable);
		final DataImportConfigId configId = DataImportConfigId.ofRepoId(config.getC_DataImport_ID());

		final ByteArrayResource csvResource = new ByteArrayResource(csvContent.getBytes(StandardCharsets.UTF_8));
		final Params additionalParameters = nextImportParameters != null ? nextImportParameters : Params.EMPTY;
		nextImportParameters = null;

		final DataImportResult result = dataImportService.importDataFromResource(DataImportRequest.builder()
				.data(csvResource)
				.dataImportConfigId(configId)
				.clientId(StepDefConstants.CLIENT_ID)
				.orgId(StepDefConstants.ORG_ID)
				.userId(UserId.METASFRESH)
				.completeDocuments(false)
				.processImportRecordsSynchronously(true)
				.stopOnFirstError(true)
				.additionalParameters(additionalParameters)
				.build());

		assertThat(result.hasErrors())
				.as("CSV import via config '%s' should complete without errors", configIdentifierStr)
				.isFalse();
	}
}
