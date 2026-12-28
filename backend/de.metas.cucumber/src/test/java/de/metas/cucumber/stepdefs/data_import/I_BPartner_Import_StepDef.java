package de.metas.cucumber.stepdefs.data_import;

import de.metas.bpartner.impexp.BPartnerImportTableSqlUpdater;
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
	private final ImportRun_StepDef importRun;
	private final TestContext restTestContext;
	private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final Set<Integer> createdIBPartnerIds = new HashSet<>();

	public I_BPartner_Import_StepDef(
			@NonNull final I_BPartner_Import_StepDefData iBPartnerTable,
			@NonNull final C_BPartner_StepDefData bPartnerTable,
			@NonNull final ImportRun_StepDef importRun,
			@NonNull final TestContext restTestContext)
	{
		this.iBPartnerTable = iBPartnerTable;
		this.bPartnerTable = bPartnerTable;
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
	 *   <b>IsCustomer</b> — (optional) Customer flag (Y/N), defaults to N<br>
	 *   <b>IsVendor</b> — (optional) Vendor flag (Y/N), defaults to N<br>
	 *   <b>Name</b> — (optional) partner name<br>
	 *   <b>BPContactGreeting</b> — (optional) greeting name; a name that matches no C_Greeting makes the row fail validation ("Invalid Greeting")<br>
	 * @cucumber.example
	 * <pre>
	 * Given metasfresh contains I_BPartner:
	 *   | Identifier | BPValue     | IsCustomer | IsVendor |
	 *   | iBP_1      | BP_VALUE_1  | Y          | N        |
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
	 *   <b>I_IsImported</b> — (optional) exact expected value Y / N / E<br>
	 *   <b>I_ErrorMsg_Contains</b> — (optional) expected substring of I_ErrorMsg<br>
	 *   <b>C_BPartner_Count</b> — (optional) expected number of active C_BPartner records of the client (all orgs) whose Value is the BPValue of the row<br>
	 * @cucumber.depends StepDefData: I_BPartner_Import_StepDefData, C_BPartner_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then validate I_BPartner:
	 *   | Identifier | C_BPartner_ID |
	 *   | iBP_1      | bpartner_cust |
	 * </pre>
	 */
	@Then("validate I_BPartner:")
	public void validate_I_BPartner(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier rowIdentifier = row.getAsIdentifier();
			final I_I_BPartner storedRecord = rowIdentifier.lookupNotNullIn(iBPartnerTable);
			final int iBPartnerId = storedRecord.getI_BPartner_ID();

			row.getAsOptionalIdentifier(I_I_BPartner.COLUMNNAME_C_BPartner_ID).ifPresent(bpIdentifier -> {
				final I_C_BPartner expectedBP = bpIdentifier.lookupNotNullIn(bPartnerTable);

				// Use direct SQL to bypass PO caching — the import process commits
				// in its own transaction and InterfaceWrapperHelper may return stale data.
				final int actualBPartnerId = DB.getSQLValueEx(
						ITrx.TRXNAME_None,
						"SELECT COALESCE(C_BPartner_ID, 0) FROM I_BPartner WHERE I_BPartner_ID = ?",
						iBPartnerId);

				assertThat(actualBPartnerId)
						.as("I_BPartner[%s].C_BPartner_ID should match %s (I_BPartner_ID=%d)", rowIdentifier, bpIdentifier, iBPartnerId)
						.isEqualTo(expectedBP.getC_BPartner_ID());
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
