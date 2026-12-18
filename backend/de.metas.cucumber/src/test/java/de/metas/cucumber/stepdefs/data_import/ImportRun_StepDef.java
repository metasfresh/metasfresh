package de.metas.cucumber.stepdefs.data_import;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.user.UserId;
import de.metas.util.Check;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrx;
import org.compiere.util.DB;
import org.compiere.util.Env;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Support for import runs that are processed in the background (async import work packages) and may consist of several
 * chained batches: remembers marks before a run is started, waits until the run is finished and asserts on the work
 * packages and notifications the run produced.
 * <p>
 * The AD_Messages of the run notifications are looked up by value at runtime, so this class does not need them to exist.
 */
@Slf4j
public class ImportRun_StepDef
{
	private static final String IMPORT_PROCESSOR_CLASSNAME = "de.metas.impexp.async.AsyncImportWorkpackageProcessor";

	static final String MSG_ImportRunFinished = "org.adempiere.impexp.async.Event_ImportRunFinished";
	static final String MSG_ImportRunStopped = "org.adempiere.impexp.async.Event_ImportRunStopped";
	static final String MSG_ImportRunFinishedUnflagged = "org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged";
	static final String MSG_RecordsImported = "org.adempiere.impexp.async.Event_RecordsImported";

	private static final ImmutableList<String> RUN_END_MESSAGES = ImmutableList.of(
			MSG_ImportRunFinished, MSG_ImportRunStopped, MSG_ImportRunFinishedUnflagged, MSG_RecordsImported);

	private static final String FROM_IMPORT_WORKPACKAGES = "C_Queue_WorkPackage wp"
			+ " JOIN C_Queue_PackageProcessor pp ON pp.C_Queue_PackageProcessor_ID=wp.C_Queue_PackageProcessor_ID"
			+ " WHERE pp.Classname='" + IMPORT_PROCESSOR_CLASSNAME + "' AND wp.C_Queue_WorkPackage_ID>?";

	private static final long POLL_INTERVAL_MS = 2_000;
	private static final long PROGRESS_LOG_INTERVAL_MS = 60_000;
	public static final int DEFAULT_TIMEOUT_SECONDS = 120;

	private final ObjectMapper jsonMapper = new ObjectMapper();

	private int lastWorkPackageId = 0;
	private int lastNoteId = 0;
	private int lastInventoryId = 0;

	/** Remembers the current max ids of work packages, notes and inventory documents; everything created later belongs to the run to be started. */
	@Given("the import run marks are reset")
	public void resetMarks()
	{
		lastWorkPackageId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COALESCE(MAX(C_Queue_WorkPackage_ID), 0) FROM C_Queue_WorkPackage");
		lastNoteId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COALESCE(MAX(AD_Note_ID), 0) FROM AD_Note");
		lastInventoryId = DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COALESCE(MAX(M_Inventory_ID), 0) FROM M_Inventory");
	}

	/**
	 * Waits until the import run started after the last mark is finished, see class doc of the steps in
	 * {@code I_Product_StepDef}. Fails fast when an import work package ended with an error.
	 */
	public void waitUntilRunFinished(final int timeoutSeconds, @NonNull final String importTableName) throws InterruptedException
	{
		final long start = System.currentTimeMillis();
		final long deadline = start + timeoutSeconds * 1000L;
		long nextProgressLog = start + PROGRESS_LOG_INTERVAL_MS;

		while (true)
		{
			final String error = retrieveFirstWorkPackageError();
			if (error != null)
			{
				throw new AssertionError("Import work package ended with an error: " + error);
			}

			if (isRunFinished())
			{
				return;
			}

			final long now = System.currentTimeMillis();
			if (now >= deadline)
			{
				throw new AssertionError("The import run was not finished within " + timeoutSeconds + "s. " + describeProgress(importTableName));
			}
			if (now >= nextProgressLog)
			{
				log.info("Waiting for the import run to finish: {}", describeProgress(importTableName));
				nextProgressLog = now + PROGRESS_LOG_INTERVAL_MS;
			}
			Thread.sleep(Math.min(POLL_INTERVAL_MS, Math.max(1, deadline - now)));
		}
	}

	private boolean isRunFinished()
	{
		final int openWorkPackages = DB.getSQLValueEx(ITrx.TRXNAME_None,
				"SELECT COUNT(1) FROM " + FROM_IMPORT_WORKPACKAGES + " AND wp.Processed='N' AND wp.IsError='N'",
				lastWorkPackageId);
		if (openWorkPackages > 0)
		{
			return false;
		}

		if (countImportWorkPackages() == 0)
		{
			return true; // synchronous run, nothing was queued
		}

		return countNotes(RUN_END_MESSAGES, false) > 0;
	}

	private int countImportWorkPackages()
	{
		return DB.getSQLValueEx(ITrx.TRXNAME_None, "SELECT COUNT(1) FROM " + FROM_IMPORT_WORKPACKAGES, lastWorkPackageId);
	}

	private String retrieveFirstWorkPackageError()
	{
		return DB.getSQLValueStringEx(ITrx.TRXNAME_None,
				"SELECT 'C_Queue_WorkPackage_ID=' || wp.C_Queue_WorkPackage_ID || ': ' || COALESCE(wp.ErrorMsg, '')"
						+ " FROM " + FROM_IMPORT_WORKPACKAGES + " AND wp.IsError='Y' ORDER BY wp.C_Queue_WorkPackage_ID LIMIT 1",
				lastWorkPackageId);
	}

	private String describeProgress(@NonNull final String importTableName)
	{
		final int processed = DB.getSQLValueEx(ITrx.TRXNAME_None,
				"SELECT COUNT(1) FROM " + FROM_IMPORT_WORKPACKAGES + " AND wp.Processed='Y'", lastWorkPackageId);
		final int total = countImportWorkPackages();
		final int openRows = DB.getSQLValueEx(ITrx.TRXNAME_None,
				"SELECT COUNT(1) FROM " + importTableName + " WHERE AD_Client_ID=? AND Processed<>'Y' AND I_IsImported<>'Y'",
				StepDefConstants.CLIENT_ID.getRepoId());
		return "import work packages processed=" + processed + " of " + total + ", open " + importTableName + " rows of the client=" + openRows;
	}

	private int getContextUserId()
	{
		return Env.getLoggedUserIdIfExists()
				.map(UserId::getRepoId)
				.orElseThrow(() -> new AssertionError("No logged-in context user: the import run notification steps count only the notes of the context user, so they cannot run without one"));
	}

	private int countNotes(@NonNull final List<String> messageValues, final boolean forContextUserOnly)
	{
		return retrieveNoteParams(messageValues, forContextUserOnly).size();
	}

	private List<String> retrieveNoteParams(@NonNull final List<String> messageValues, final boolean forContextUserOnly)
	{
		final StringBuilder sql = new StringBuilder("SELECT COALESCE(n.AD_Message_ParamsJSON, '[]') FROM AD_Note n"
				+ " JOIN AD_Message m ON m.AD_Message_ID=n.AD_Message_ID"
				+ " WHERE n.AD_Note_ID>? AND m.Value IN (");
		final List<Object> sqlParams = new ArrayList<>();
		sqlParams.add(lastNoteId);
		for (int i = 0; i < messageValues.size(); i++)
		{
			sql.append(i == 0 ? "?" : ",?");
			sqlParams.add(messageValues.get(i));
		}
		sql.append(")");
		if (forContextUserOnly)
		{
			sql.append(" AND n.AD_User_ID=?");
			sqlParams.add(getContextUserId());
		}
		sql.append(" ORDER BY n.AD_Note_ID");

		return DB.retrieveRowsOutOfTrx(sql, sqlParams, rs -> rs.getString(1));
	}

	@Then("the last import run used {int} import work packages")
	public void assertImportWorkPackageCount(final int expectedCount)
	{
		assertThat(countImportWorkPackages())
				.as("import work packages created since the last mark")
				.isEqualTo(expectedCount);
	}

	/**
	 * Every import work package of the run carries its row limit as the parameter {@code Limit} (0 = no limit).
	 */
	@Then("the last import run's work packages have parameter Limit {int}")
	public void assertWorkPackageLimit(final int expectedLimit)
	{
		final List<Integer> limits = DB.retrieveRowsOutOfTrx(
				"SELECT COALESCE((SELECT p.P_Number FROM C_Queue_WorkPackage_Param p"
						+ " WHERE p.C_Queue_WorkPackage_ID=wp.C_Queue_WorkPackage_ID AND p.ParameterName='Limit'), -1)::int" // -1 = no such parameter
						+ " FROM " + FROM_IMPORT_WORKPACKAGES
						+ " ORDER BY wp.C_Queue_WorkPackage_ID",
				ImmutableList.<Object>of(lastWorkPackageId),
				rs -> rs.getInt(1));
		assertThat(limits)
				.as("parameter Limit of the import work packages since the last mark (%s work packages in all)", countImportWorkPackages())
				.isNotEmpty()
				.hasSize(countImportWorkPackages())
				.containsOnly(expectedLimit);
	}

	@Then("the last import run created {int} M_Inventory documents")
	public void assertInventoryCount(final int expectedCount)
	{
		assertThat(DB.getSQLValueEx(ITrx.TRXNAME_None,
				"SELECT COUNT(1) FROM M_Inventory WHERE M_Inventory_ID>? AND AD_Client_ID=?",
				lastInventoryId, StepDefConstants.CLIENT_ID.getRepoId()))
				.as("M_Inventory documents created since the last mark")
				.isEqualTo(expectedCount);
	}

	@Then("the last import run sent exactly one notification with imported rows {int}, failed rows {int}, created {int}, updated {int}")
	public void assertFinishedNotification(final int imported, final int failed, final int created, final int updated)
	{
		assertNoNote(MSG_ImportRunStopped);
		assertNoNote(MSG_ImportRunFinishedUnflagged);
		final List<String> params = retrieveExactlyOneNote(MSG_ImportRunFinished);
		assertParam(params, 0, "imported rows", imported);
		assertParam(params, 1, "failed rows", failed);
		assertParam(params, 2, "created", created);
		assertParam(params, 3, "updated", updated);
	}

	@Then("the last import run sent exactly one notification with imported rows {int}, failed rows {int} and unflagged rows {int}")
	public void assertFinishedUnflaggedNotification(final int imported, final int failed, final int unflagged)
	{
		assertNoNote(MSG_ImportRunFinished);
		assertNoNote(MSG_ImportRunStopped);
		final List<String> params = retrieveExactlyOneNote(MSG_ImportRunFinishedUnflagged);
		assertParam(params, 0, "imported rows", imported);
		assertParam(params, 1, "failed rows", failed);
		assertParam(params, 5, "unflagged rows", unflagged);
	}

	@Then("the last import run sent exactly one stop notification with imported rows {int}, open rows {int} and error containing {string}")
	public void assertStoppedNotification(final int imported, final int openRows, @NonNull final String errorPart)
	{
		final List<String> params = retrieveExactlyOneNote(MSG_ImportRunStopped);
		assertParam(params, 0, "imported rows", imported);
		assertParam(params, 6, "open rows", openRows);
		assertThat(params.size() > 5 ? params.get(5) : null)
				.as("error text (param 5) of the stop notification")
				.contains(errorPart);
	}

	private void assertNoNote(@NonNull final String messageValue)
	{
		assertThat(retrieveNoteParams(ImmutableList.of(messageValue), true))
				.as("%s notes for the context user since the last mark", messageValue)
				.isEmpty();
	}

	private List<String> retrieveExactlyOneNote(@NonNull final String messageValue)
	{
		final List<String> notes = retrieveNoteParams(ImmutableList.of(messageValue), true);
		assertThat(notes)
				.as("%s notes for the context user since the last mark", messageValue)
				.hasSize(1);
		return parseParams(notes.get(0));
	}

	private List<String> parseParams(@NonNull final String json)
	{
		try
		{
			final List<?> list = jsonMapper.readValue(json, List.class);
			final List<String> result = new ArrayList<>();
			for (final Object o : list)
			{
				result.add(o == null ? null : String.valueOf(o));
			}
			return result;
		}
		catch (final java.io.IOException ex)
		{
			throw new AssertionError("Cannot parse AD_Message_ParamsJSON: " + json, ex);
		}
	}

	private static void assertParam(@NonNull final List<String> params, final int index, @NonNull final String what, final int expected)
	{
		assertThat(params.size())
				.as("number of message params (%s)", params)
				.isGreaterThan(index);
		final String actual = params.get(index);
		assertThat(Check.isBlank(actual) ? null : actual.trim())
				.as("%s (param %s) of %s", what, index, params)
				.isEqualTo(String.valueOf(expected));
	}
}
