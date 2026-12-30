package de.metas.cucumber.stepdefs.data_import;

import de.metas.bpartner.impexp.BPartnerImportTableSqlUpdater;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.impexp.processing.ImportRecordsSelection;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.model.IQuery;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_I_BPartner;
import org.compiere.process.ImportBPartner;
import org.compiere.util.DB;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;

/**
 * Step definitions for I_BPartner staging table operations and BPartnerImportProcess execution.
 * Used to test BPartner Value disambiguation during BPartner import.
 */
public class I_BPartner_Import_StepDef
{
	private final I_BPartner_Import_StepDefData iBPartnerTable;
	private final C_BPartner_StepDefData bPartnerTable;
	private final C_BPartner_Location_StepDefData bPartnerLocationTable;
	private final ImportRun_StepDef importRun;
	private final TestContext restTestContext;
	private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final Set<Integer> createdIBPartnerIds = new HashSet<>();

	public I_BPartner_Import_StepDef(
			@NonNull final I_BPartner_Import_StepDefData iBPartnerTable,
			@NonNull final C_BPartner_StepDefData bPartnerTable,
			@NonNull final C_BPartner_Location_StepDefData bPartnerLocationTable,
			@NonNull final ImportRun_StepDef importRun,
			@NonNull final TestContext restTestContext)
	{
		this.iBPartnerTable = iBPartnerTable;
		this.bPartnerTable = bPartnerTable;
		this.bPartnerLocationTable = bPartnerLocationTable;
		this.importRun = importRun;
		this.restTestContext = restTestContext;
	}

	/** Removes the rows of this scenario that are not imported, also after a failure: the next start of the import would take them, too. */
	@After
	public void deleteOpenIBPartners()
	{
		ImportStagingRows.deleteOpenRows(I_I_BPartner.Table_Name, createdIBPartnerIds);
		createdIBPartnerIds.clear();
	}

	/**
	 * Creates I_BPartner staging records for import testing.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias for cross-step reference<br>
	 *   <b>BPValue</b> — (optional) BPartner search key to resolve; {@code @name@} tokens are replaced by the REST context variable of that name<br>
	 *   <b>C_BPartner_ID</b> — (optional, identifier-ref) existing partner the row refers to: its search key is written into
	 *   BPValue, from which the import resolves C_BPartner_ID (alternative to a literal BPValue)<br>
	 *   <b>IsCustomer</b> — (optional) Customer flag (Y/N), defaults to N<br>
	 *   <b>IsVendor</b> — (optional) Vendor flag (Y/N), defaults to N<br>
	 *   <b>Name</b> — (optional) partner name<br>
	 *   <b>BPContactGreeting</b> — (optional) greeting name; a name that matches no C_Greeting makes the row fail validation ("Invalid Greeting")<br>
	 *   <b>C_BPartner_Location_ExternalId</b> — (optional) external identifier of the row's location<br>
	 *   <b>Address1</b>, <b>Address2</b>, <b>City</b>, <b>Postal</b>, <b>Postal_Add</b> — (optional) the row's address<br>
	 *   <b>RegionName</b> — (optional) region name; the import resolves C_Region_ID from it<br>
	 *   <b>CountryCode</b> — (optional) country code (e.g. {@code DE}); the import resolves C_Country_ID from it<br>
	 * @cucumber.depends StepDefData: C_BPartner_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Given metasfresh contains I_BPartner:
	 *   | Identifier | BPValue     | IsCustomer | IsVendor |
	 *   | iBP_1      | BP_VALUE_1  | Y          | N        |
	 * And metasfresh contains I_BPartner:
	 *   | Identifier | C_BPartner_ID | C_BPartner_Location_ExternalId | Address1    | City | Postal | RegionName          | CountryCode |
	 *   | shipToRow  | customer      | SHIPTO                         | Hauptstr. 1 | Köln | 50667  | Nordrhein-Westfalen | DE          |
	 * </pre>
	 */
	@Given("metasfresh contains I_BPartner:")
	public void metasfresh_contains_I_BPartner(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_I_BPartner record = InterfaceWrapperHelper.newInstance(I_I_BPartner.class);
			record.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());

			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_BPValue)
					.map(restTestContext::resolveVariables)
					.ifPresent(record::setBPValue);
			row.getAsOptionalIdentifier(I_I_BPartner.COLUMNNAME_C_BPartner_ID)
					.map(bpIdentifier -> bpIdentifier.lookupNotNullIn(bPartnerTable))
					.ifPresent(bpartner -> record.setBPValue(bpartner.getValue()));

			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_C_BPartner_Location_ExternalId)
					.ifPresent(record::setC_BPartner_Location_ExternalId);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_Address1).ifPresent(record::setAddress1);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_Address2).ifPresent(record::setAddress2);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_City).ifPresent(record::setCity);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_Postal).ifPresent(record::setPostal);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_Postal_Add).ifPresent(record::setPostal_Add);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_RegionName).ifPresent(record::setRegionName);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_CountryCode).ifPresent(record::setCountryCode);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_Name)
					.ifPresent(record::setName);
			row.getAsOptionalString(I_I_BPartner.COLUMNNAME_BPContactGreeting)
					.ifPresent(record::setBPContactGreeting);

			record.setIsCustomer(row.getAsOptionalBoolean(I_I_BPartner.COLUMNNAME_IsCustomer).orElseFalse());
			record.setIsVendor(row.getAsOptionalBoolean(I_I_BPartner.COLUMNNAME_IsVendor).orElseFalse());

			record.setI_IsImported(false);
			InterfaceWrapperHelper.saveRecord(record);
			createdIBPartnerIds.add(record.getI_BPartner_ID());

			DB.executeUpdateAndSaveErrorOnFail(
					"UPDATE I_BPartner SET C_BPartner_ID = NULL WHERE I_BPartner_ID = " + record.getI_BPartner_ID(),
					ITrx.TRXNAME_None);

			row.getAsOptionalIdentifier().ifPresent(identifier -> iBPartnerTable.putOrReplace(identifier, record));
		});
	}

	/**
	 * Cucumber trims data-table cells, so an import value padded with spaces cannot come from a table.
	 * This step pads the row's location ExternalId with one leading and one trailing space (as an import file cell
	 * may carry it) and verifies that the padded value is stored as such.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: I_BPartner_Import_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the C_BPartner_Location_ExternalId of I_BPartner "paddedRow" is padded with spaces
	 * </pre>
	 */
	@Given("the C_BPartner_Location_ExternalId of I_BPartner {string} is padded with spaces")
	public void pad_C_BPartner_Location_ExternalId_with_spaces(@NonNull final String iBPartnerIdentifier)
	{
		final I_I_BPartner record = iBPartnerTable.get(iBPartnerIdentifier);
		final String externalId = record.getC_BPartner_Location_ExternalId();
		assertThat(externalId).as("C_BPartner_Location_ExternalId of %s", iBPartnerIdentifier).isNotBlank();

		final String paddedExternalId = " " + externalId + " ";
		record.setC_BPartner_Location_ExternalId(paddedExternalId);
		InterfaceWrapperHelper.saveRecord(record);

		final I_I_BPartner storedRecord = InterfaceWrapperHelper.loadOutOfTrx(record.getI_BPartner_ID(), I_I_BPartner.class);
		assertThat(storedRecord.getC_BPartner_Location_ExternalId())
				.as("stored C_BPartner_Location_ExternalId of %s", iBPartnerIdentifier)
				.isEqualTo(paddedExternalId);
	}

	/**
	 * Runs BPartnerImportTableSqlUpdater directly (synchronous) to resolve
	 * foreign keys (including C_BPartner_ID from BPValue) on staging rows.
	 *
	 * We call the SQL updater directly instead of the full ImportBPartner process
	 * because the process runs asynchronously via workpackage scheduling,
	 * making it impossible to validate results immediately.
	 * The SQL updater is the component that performs the BPValue→C_BPartner_ID
	 * disambiguation we need to test.
	 */
	@When("the BPartnerImportProcess is invoked")
	public void the_BPartnerImportProcess_is_invoked()
	{
		// Mark stale I_BPartner rows from previous test runs as imported
		// so the SQL updater only processes our test rows
		final String currentIdList = iBPartnerTable.streamRecords()
				.map(r -> String.valueOf(r.getI_BPartner_ID()))
				.collect(Collectors.joining(","));

		if (!currentIdList.isEmpty())
		{
			DB.executeUpdateAndSaveErrorOnFail(
					"UPDATE I_BPartner SET I_IsImported='Y' WHERE I_IsImported<>'Y' AND I_BPartner_ID NOT IN (" + currentIdList + ")",
					ITrx.TRXNAME_None);
		}

		// Deactivate old C_BPartners with the same Values created by previous
		// test runs so the HAVING count(*)=1 disambiguation can work.
		final String currentBPIdList = bPartnerTable.streamRecords()
				.map(r -> String.valueOf(r.getC_BPartner_ID()))
				.collect(Collectors.joining(","));

		if (!currentBPIdList.isEmpty())
		{
			final String bpValues = iBPartnerTable.streamRecords()
					.map(I_I_BPartner::getBPValue)
					.filter(Objects::nonNull)
					.distinct()
					.map(v -> "'" + v.replace("'", "''") + "'")
					.collect(Collectors.joining(","));

			if (!bpValues.isEmpty())
			{
				DB.executeUpdateAndSaveErrorOnFail(
						"UPDATE C_BPartner SET IsActive='N' WHERE Value IN (" + bpValues + ") AND C_BPartner_ID NOT IN (" + currentBPIdList + ")",
						ITrx.TRXNAME_None);
			}
		}

		// Call the SQL updater directly — synchronous, no async workpackage
		final ImportRecordsSelection selection = ImportRecordsSelection.builder()
				.importTableName(I_I_BPartner.Table_Name)
				.importKeyColumnName(I_I_BPartner.COLUMNNAME_I_BPartner_ID)
				.clientId(ClientId.ofRepoId(StepDefConstants.CLIENT_ID.getRepoId()))
				.build();

		BPartnerImportTableSqlUpdater.updateBPartnerImportTable(selection);
	}

	/**
	 * Runs the real {@link ImportBPartner} process for the test client and waits until the import run is finished
	 * (see {@link ImportRun_StepDef}): the process only schedules the background import work packages.
	 * Unlike {@code the BPartnerImportProcess is invoked}, which only runs the SQL updater.
	 */
	@When("the ImportBPartner process is invoked and the run has finished")
	public void the_ImportBPartner_process_is_invoked_and_the_run_has_finished() throws InterruptedException
	{
		invokeImportBPartner(Collections.emptyMap());
	}

	/**
	 * Same as {@code the ImportBPartner process is invoked and the run has finished}, with process parameters.
	 *
	 * @cucumber.columns
	 * <b>Name</b> — (required) parameter name, e.g. {@code IsValidateOnly}<br>
	 * <b>Value</b> — (required) parameter value, e.g. {@code Y}<br>
	 */
	@When("the ImportBPartner process is invoked with parameters and the run has finished:")
	public void the_ImportBPartner_process_is_invoked_with_parameters_and_the_run_has_finished(@NonNull final DataTable dataTable) throws InterruptedException
	{
		final Map<String, String> parameters = new LinkedHashMap<>();
		for (final Map<String, String> row : dataTable.asMaps())
		{
			parameters.put(row.get("Name"), row.get("Value"));
		}
		invokeImportBPartner(parameters);
	}

	private void invokeImportBPartner(@NonNull final Map<String, String> parameters) throws InterruptedException
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(ImportBPartner.class);

		final ProcessInfo.ProcessInfoBuilder builder = ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.addParameter("AD_Client_ID", BigDecimal.valueOf(StepDefConstants.CLIENT_ID.getRepoId()));
		parameters.forEach(builder::addParameter);

		importRun.resetMarks();
		builder.buildAndPrepareExecution()
				.executeSync()
				.getResult();

		importRun.waitUntilRunFinished(ImportRun_StepDef.DEFAULT_TIMEOUT_SECONDS, I_I_BPartner.Table_Name);
	}

	/**
	 * Validates I_BPartner staging records after import process execution.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias referencing a previously created I_BPartner record<br>
	 *   <b>C_BPartner_ID</b> — (optional, identifier-ref) expected resolved BPartner<br>
	 *   <b>C_BPartner_Location_ID</b> — (optional, identifier-ref, null-allowed) expected resolved BPartner location;
	 *   {@code null} asserts that no existing location was matched (the import will create a new one)<br>
	 *   <b>I_IsImported</b> — (optional) exact expected value Y / N / E<br>
	 *   <b>I_ErrorMsg_Contains</b> — (optional) expected substring of I_ErrorMsg<br>
	 *   <b>C_BPartner_Count</b> — (optional) expected number of active C_BPartner records of the client (all orgs) whose Value is the BPValue of the row<br>
	 * @cucumber.depends StepDefData: I_BPartner_Import_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then validate I_BPartner:
	 *   | Identifier | C_BPartner_ID | C_BPartner_Location_ID |
	 *   | iBP_1      | bpartner_cust | mainLocation           |
	 *   | iBP_2      | bpartner_cust | null                   |
	 * </pre>
	 */
	@Then("validate I_BPartner:")
	public void validate_I_BPartner(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier rowIdentifier = row.getAsIdentifier();
			final I_I_BPartner storedRecord = rowIdentifier.lookupNotNullIn(iBPartnerTable);
			final int iBPartnerId = storedRecord.getI_BPartner_ID();

			// load fresh: the import updates the row by SQL, so the stored model is stale
			final I_I_BPartner actualRecord = InterfaceWrapperHelper.loadOutOfTrx(iBPartnerId, I_I_BPartner.class);

			row.getAsOptionalIdentifier(I_I_BPartner.COLUMNNAME_C_BPartner_ID).ifPresent(bpIdentifier -> {
				final I_C_BPartner expectedBP = bpIdentifier.lookupNotNullIn(bPartnerTable);

				assertThat(actualRecord.getC_BPartner_ID())
						.as("I_BPartner[%s].C_BPartner_ID should match %s (I_BPartner_ID=%d)", rowIdentifier, bpIdentifier, iBPartnerId)
						.isEqualTo(expectedBP.getC_BPartner_ID());
			});

			row.getAsOptionalIdentifier(I_I_BPartner.COLUMNNAME_C_BPartner_Location_ID).ifPresent(bpLocationIdentifier -> {
				final int expectedBPLocationId = bpLocationIdentifier.isNullPlaceholder()
						? 0
						: bpLocationIdentifier.lookupNotNullIn(bPartnerLocationTable).getC_BPartner_Location_ID();

				assertThat(actualRecord.getC_BPartner_Location_ID())
						.as("I_BPartner[%s].C_BPartner_Location_ID should match %s (I_BPartner_ID=%d)", rowIdentifier, bpLocationIdentifier, iBPartnerId)
						.isEqualTo(expectedBPLocationId);
			});

			row.getAsOptionalString("I_IsImported").ifPresent(expected -> assertThat(
					// read as string: the model getter is a boolean and does not know the value E
					queryIBPartner(iBPartnerId).first(I_I_BPartner.COLUMNNAME_I_IsImported, String.class))
					.as("I_BPartner[%s].I_IsImported (I_BPartner_ID=%d)", rowIdentifier, iBPartnerId)
					.isEqualTo(expected));

			row.getAsOptionalString("I_ErrorMsg_Contains").ifPresent(expected -> assertThat(
					queryIBPartner(iBPartnerId).firstOnlyNotNull(I_I_BPartner.class).getI_ErrorMsg())
					.as("I_BPartner[%s].I_ErrorMsg (I_BPartner_ID=%d)", rowIdentifier, iBPartnerId)
					.contains(expected));

			row.getAsOptionalInt("C_BPartner_Count").ifPresent(expected -> assertThat(
					queryBL.createQueryBuilderOutOfTrx(I_C_BPartner.class)
							.addOnlyActiveRecordsFilter()
							.addEqualsFilter(I_C_BPartner.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
							.addEqualsFilter(I_C_BPartner.COLUMNNAME_Value, queryIBPartner(iBPartnerId).firstOnlyNotNull(I_I_BPartner.class).getBPValue())
							.create()
							.count())
					.as("active C_BPartner records with the BPValue of I_BPartner[%s] (I_BPartner_ID=%d), all orgs of the client", rowIdentifier, iBPartnerId)
					.isEqualTo(expected));
		});
	}

	/** Reads the row from the database: the import commits in its own transaction. */
	private IQuery<I_I_BPartner> queryIBPartner(final int iBPartnerId)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_I_BPartner.class)
				.addEqualsFilter(I_I_BPartner.COLUMNNAME_I_BPartner_ID, iBPartnerId)
				.create();
	}
}
