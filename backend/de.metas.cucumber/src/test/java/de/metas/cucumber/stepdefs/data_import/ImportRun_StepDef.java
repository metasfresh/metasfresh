package de.metas.cucumber.stepdefs.data_import;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import de.metas.async.api.IQueueDAO;
import de.metas.async.api.IWorkpackageParamDAO;
import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.impexp.async.AsyncImportWorkpackageProcessor;
import de.metas.impexp.format.ImportTableDescriptor;
import de.metas.user.UserId;
import de.metas.util.Check;
import de.metas.util.Services;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.compiere.model.IQuery;
import org.compiere.model.I_AD_Message;
import org.compiere.model.I_AD_Note;
import org.compiere.model.I_M_Inventory;
import org.compiere.util.Env;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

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
	static final String MSG_ImportRunFinished = "org.adempiere.impexp.async.Event_ImportRunFinished";
	static final String MSG_ImportRunStopped = "org.adempiere.impexp.async.Event_ImportRunStopped";
	static final String MSG_ImportRunFinishedUnflagged = "org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged";
	static final String MSG_RecordsImported = "org.adempiere.impexp.async.Event_RecordsImported";

	private static final ImmutableList<String> RUN_END_MESSAGES = ImmutableList.of(
			MSG_ImportRunFinished, MSG_ImportRunStopped, MSG_ImportRunFinishedUnflagged, MSG_RecordsImported);

	private static final long POLL_INTERVAL_MS = 2_000;
	private static final long PROGRESS_LOG_INTERVAL_MS = 60_000;
	public static final int DEFAULT_TIMEOUT_SECONDS = 120;

	private final ObjectMapper jsonMapper = new ObjectMapper();

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IWorkpackageParamDAO workpackageParamDAO = Services.get(IWorkpackageParamDAO.class);
	@NonNull private final IQueueDAO queueDAO = Services.get(IQueueDAO.class);

	private int lastWorkPackageId = 0;
	private int lastNoteId = 0;
	private int lastInventoryId = 0;

	/**
	 * The import would take every open row of the client, so the counts of a scenario are right only if there are none but its own.
	 */
	@Given("no open {word} staging record exists")
	public void assertNoOpenStagingRecordExists(@NonNull final String importTableName)
	{
		ImportStagingRows.assertNoOpenRows(importTableName);
	}

	/**
	 * Remembers the current max IDs of work packages, notes and inventory documents; everything created later belongs to the run to be started.
	 * The ID is the marker, because a work package or document that the import creates by mistake must be counted, too.
	 */
	@Given("the import run marks are reset")
	public void resetMarks()
	{
		lastWorkPackageId = retrieveMaxId(I_C_Queue_WorkPackage.class, I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID);
		lastNoteId = retrieveMaxId(I_AD_Note.class, I_AD_Note.COLUMNNAME_AD_Note_ID);
		lastInventoryId = retrieveMaxId(I_M_Inventory.class, I_M_Inventory.COLUMNNAME_M_Inventory_ID);
	}

	private int retrieveMaxId(@NonNull final Class<?> modelClass, @NonNull final String keyColumnName)
	{
		return queryBL.createQueryBuilderOutOfTrx(modelClass).create().maxInt(keyColumnName);
	}

	/**
	 * Waits until the last started import run is finished, see class doc of the steps in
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
		final boolean hasOpenWorkPackages = queryImportWorkPackages()
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_IsError, false)
				.create()
				.anyMatch();
		if (hasOpenWorkPackages)
		{
			return false;
		}

		if (countImportWorkPackages() == 0)
		{
			return true; // synchronous run, nothing was queued
		}

		return !retrieveNoteParams(RUN_END_MESSAGES, false).isEmpty();
	}

	/** @return query for the import work packages created since the last mark, in the order they were created */
	private IQueryBuilder<I_C_Queue_WorkPackage> queryImportWorkPackages()
	{
		return queryBL.createQueryBuilderOutOfTrx(I_C_Queue_WorkPackage.class)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID, queueDAO.retrievePackageProcessorIdByClass(AsyncImportWorkpackageProcessor.class))
				.addCompareFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, CompareQueryFilter.Operator.GREATER, lastWorkPackageId)
				.orderBy(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID);
	}

	private int countImportWorkPackages()
	{
		return queryImportWorkPackages().create().count();
	}

	@Nullable
	private String retrieveFirstWorkPackageError()
	{
		final I_C_Queue_WorkPackage workPackage = queryImportWorkPackages()
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_IsError, true)
				.create()
				.first(I_C_Queue_WorkPackage.class);
		return workPackage != null
				? "C_Queue_WorkPackage_ID=" + workPackage.getC_Queue_WorkPackage_ID() + ": " + workPackage.getErrorMsg()
				: null;
	}

	private String describeProgress(@NonNull final String importTableName)
	{
		final int processed = queryImportWorkPackages()
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, true)
				.create()
				.count();
		final int total = countImportWorkPackages();
		final int openRows = queryBL.createQueryBuilderOutOfTrx(importTableName)
				.addEqualsFilter(ImportTableDescriptor.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
				.addNotEqualsFilter(ImportTableDescriptor.COLUMNNAME_Processed, true)
				.addNotEqualsFilter(ImportTableDescriptor.COLUMNNAME_I_IsImported, "Y")
				.create()
				.count();
		return "import work packages processed=" + processed + " of " + total + ", open " + importTableName + " rows of the client=" + openRows;
	}

	private int getContextUserId()
	{
		return Env.getLoggedUserIdIfExists()
				.map(UserId::getRepoId)
				.orElseThrow(() -> new AssertionError("No logged-in context user: the import run notification steps count only the notes of the context user, so they cannot run without one"));
	}

	/** @return the message parameters (JSON) of the notes with the given messages that were created since the last mark */
	private List<String> retrieveNoteParams(@NonNull final List<String> messageValues, final boolean forContextUserOnly)
	{
		final IQuery<I_AD_Message> messages = queryBL.createQueryBuilderOutOfTrx(I_AD_Message.class)
				.addInArrayFilter(I_AD_Message.COLUMNNAME_Value, messageValues)
				.create();

		final IQueryBuilder<I_AD_Note> notes = queryBL.createQueryBuilderOutOfTrx(I_AD_Note.class)
				.addCompareFilter(I_AD_Note.COLUMNNAME_AD_Note_ID, CompareQueryFilter.Operator.GREATER, lastNoteId)
				.addInSubQueryFilter(I_AD_Note.COLUMNNAME_AD_Message_ID, I_AD_Message.COLUMNNAME_AD_Message_ID, messages)
				.orderBy(I_AD_Note.COLUMNNAME_AD_Note_ID);
		if (forContextUserOnly)
		{
			notes.addEqualsFilter(I_AD_Note.COLUMNNAME_AD_User_ID, getContextUserId());
		}

		return notes.create()
				.list(I_AD_Note.class)
				.stream()
				.map(note -> note.getAD_Message_ParamsJSON() != null ? note.getAD_Message_ParamsJSON() : "[]")
				.collect(Collectors.toList());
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
		final List<Integer> limits = queryImportWorkPackages()
				.create()
				.list(I_C_Queue_WorkPackage.class)
				.stream()
				.map(workPackage -> workpackageParamDAO.retrieveWorkpackageParams(workPackage).getParameterAsInt("Limit", -1)) // -1 = no such parameter
				.collect(Collectors.toList());
		assertThat(limits)
				.as("parameter Limit of the import work packages since the last mark (%s work packages in all)", countImportWorkPackages())
				.isNotEmpty()
				.hasSize(countImportWorkPackages())
				.containsOnly(expectedLimit);
	}

	@Then("the last import run created {int} M_Inventory documents")
	public void assertInventoryCount(final int expectedCount)
	{
		final int count = queryBL.createQueryBuilderOutOfTrx(I_M_Inventory.class)
				.addCompareFilter(I_M_Inventory.COLUMNNAME_M_Inventory_ID, CompareQueryFilter.Operator.GREATER, lastInventoryId)
				.addEqualsFilter(I_M_Inventory.COLUMNNAME_AD_Client_ID, StepDefConstants.CLIENT_ID)
				.create()
				.count();
		assertThat(count)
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
