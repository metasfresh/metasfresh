/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2022 metas GmbH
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

package de.metas.cucumber.stepdefs.workpackage;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.async.QueueWorkPackageId;
import de.metas.async.api.IQueueDAO;
import de.metas.async.api.IWorkpackageParamDAO;
import de.metas.async.model.*;
import de.metas.async.processor.IWorkpackageProcessorFactory;
import de.metas.async.spi.IWorkpackageProcessor;
import de.metas.async.spi.IWorkpackageProcessor2;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.olcand.C_OLCand_StepDefData;
import de.metas.cucumber.stepdefs.util.IdentifiersResolver;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log_Line;
import de.metas.logging.LogManager;
import de.metas.ordercandidate.model.I_C_OLCand;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.IQuery;
import org.compiere.model.I_AD_Table;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** Step definitions for {@code C_Queue_WorkPackage} — locating, validating, and asserting the state of async workpackages. */
public class C_Queue_WorkPackage_StepDef
{
	private static final Logger logger = LogManager.getLogger(C_Queue_WorkPackage_StepDef.class);

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IADTableDAO tableDAO = Services.get(IADTableDAO.class);
	private final IQueueDAO queueDAO = Services.get(IQueueDAO.class);
	private final IWorkpackageParamDAO workpackageParamDAO = Services.get(IWorkpackageParamDAO.class);
	private final IWorkpackageProcessorFactory workpackageProcessorFactory = Services.get(IWorkpackageProcessorFactory.class);

	private static final String MAIL_WP_PROCESSOR_INTERNAL_NAME = "MailWorkpackageProcessor";

	/** How long {@link #process_next_workpackage(String)} waits for a run the background queue processor already started. */
	private static final int QUEUE_PROCESSOR_RUN_TIMEOUT_SEC = 60;

	/**
	 * {@code LockedAt} value of a claim held by {@link #process_next_workpackage(String)}. Deliberately NOT the current
	 * {@code SystemTime}: the {@code QueueProcessorPlanner} stamps its claims with {@code SystemTime} and then reads its
	 * claimed rows back by {@code LockedAt = <that stamp>}; under the frozen cucumber clock a {@code SystemTime} stamp
	 * here would be read back by the planner as its own claim, and it would run the workpackage anyway.
	 */
	private static final Timestamp STEP_CLAIM_LOCKED_AT = Timestamp.from(Instant.EPOCH);

	@NonNull private final C_Queue_Processor_StepDefData processorTable;
	@NonNull private final C_Queue_WorkPackage_StepDefData workPackageTable;
	@NonNull private final C_Queue_Element_StepDefData queueElementTable;
	@NonNull private final C_OLCand_StepDefData candidateTable;
	@NonNull private final IdentifiersResolver identifiersResolver;
	@NonNull private final WorkPackageQueueUtil workPackageQueueUtil;

	/** Workpackages {@link #process_next_workpackage(String)} claimed and has not processed yet. */
	private final Set<QueueWorkPackageId> claimedWorkPackageIds = new LinkedHashSet<>();

	public C_Queue_WorkPackage_StepDef(
			@NonNull final C_Queue_Processor_StepDefData processorTable,
			@NonNull final C_Queue_WorkPackage_StepDefData workPackageTable,
			@NonNull final C_Queue_Element_StepDefData queueElementTable,
			@NonNull final C_OLCand_StepDefData candidateTable,
			@NonNull final IdentifiersResolver identifiersResolver,
			@NonNull final WorkPackageQueueUtil workPackageQueueUtil)
	{
		this.processorTable = processorTable;
		this.workPackageTable = workPackageTable;
		this.queueElementTable = queueElementTable;
		this.candidateTable = candidateTable;
		this.identifiersResolver = identifiersResolver;
		this.workPackageQueueUtil = workPackageQueueUtil;
	}

	@And("locate last C_Queue_WorkPackage by enqueued element")
	public void locate_C_Queue_WorkPackage_by_enqueued_element(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String workPackageIdentifier = DataTableUtil.extractStringForColumnName(row, I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);

			final String packageProcessorInternalName = DataTableUtil.extractStringForColumnName(row, I_C_Queue_PackageProcessor.COLUMNNAME_C_Queue_PackageProcessor_ID + "." + I_C_Queue_PackageProcessor.COLUMNNAME_InternalName);
			final String tableName = DataTableUtil.extractStringForColumnName(row, I_AD_Table.COLUMNNAME_AD_Table_ID + "." + I_AD_Table.COLUMNNAME_TableName);
			final String recordIdentifier = DataTableUtil.extractStringForColumnName(row, I_C_Queue_Element.COLUMNNAME_Record_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);

			final I_AD_Table adTable = tableDAO.retrieveTable(tableName);

			switch (adTable.getTableName())
			{
				case I_C_OLCand.Table_Name:
					final I_C_OLCand candidate = candidateTable.get(recordIdentifier);
					final TableRecordReference candidateReference = TableRecordReference.of(candidate);

					resolveWorkPackageByQueueElementAndPackageProcessor(workPackageIdentifier, candidateReference, packageProcessorInternalName);
					break;

				default:
					throw new AdempiereException("Table not supported! TableName:" + tableName);
			}
		}
	}

	@And("validate enqueued elements for C_Queue_WorkPackage")
	public void validate_enqueued_elements_for_C_Queue_WorkPackage(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String queueElementIdentifier = DataTableUtil.extractStringForColumnName(row, I_C_Queue_Element.COLUMNNAME_C_Queue_Element_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);

			final String workPackageIdentifier = DataTableUtil.extractStringForColumnName(row, I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_C_Queue_WorkPackage workPackage = workPackageTable.get(workPackageIdentifier);
			final QueueWorkPackageId workPackageId = QueueWorkPackageId.ofRepoId(workPackage.getC_Queue_WorkPackage_ID());

			final String tableName = DataTableUtil.extractStringForColumnName(row, I_AD_Table.COLUMNNAME_AD_Table_ID + "." + I_AD_Table.COLUMNNAME_TableName);
			final String recordIdentifier = DataTableUtil.extractStringForColumnName(row, I_C_Queue_Element.COLUMNNAME_Record_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);

			final I_AD_Table adTable = tableDAO.retrieveTable(tableName);

			switch (adTable.getTableName())
			{
				case I_C_OLCand.Table_Name:
					final I_C_OLCand candidate = candidateTable.get(recordIdentifier);
					final TableRecordReference candidateReference = TableRecordReference.of(candidate);

					validateC_Queue_Element(workPackageId, candidateReference, queueElementIdentifier);
					break;

				default:
					throw new AdempiereException("Table not supported! TableName:" + tableName);
			}

		}
	}

	private void resolveWorkPackageByQueueElementAndPackageProcessor(
			@NonNull final String workPackageIdentifier,
			@NonNull final TableRecordReference reference,
			@NonNull final String packageProcessorName)
	{
		final I_C_Queue_PackageProcessor packageProcessor = queryBL.createQueryBuilder(I_C_Queue_PackageProcessor.class)
				.addEqualsFilter(I_C_Queue_PackageProcessor.COLUMNNAME_InternalName, packageProcessorName)
				.create()
				.firstOnlyNotNull(I_C_Queue_PackageProcessor.class);

		final IQuery<I_C_Queue_PackageProcessor> queueryWithGivenPackageProcessorQuery = queryBL.createQueryBuilder(I_C_Queue_PackageProcessor.class)
				.addEqualsFilter(I_C_Queue_PackageProcessor.COLUMNNAME_C_Queue_PackageProcessor_ID, packageProcessor.getC_Queue_PackageProcessor_ID())
				.create();

		final I_C_Queue_WorkPackage workPackage = queryBL.createQueryBuilder(I_C_Queue_Element.class)
				.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_AD_Table_ID, reference.getAD_Table_ID())
				.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_Record_ID, reference.getRecord_ID())
				.andCollect(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, I_C_Queue_WorkPackage.class)
				.addInSubQueryFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID, I_C_Queue_PackageProcessor.COLUMNNAME_C_Queue_PackageProcessor_ID, queueryWithGivenPackageProcessorQuery)
				.orderByDescending(I_C_Queue_WorkPackage.COLUMNNAME_Created)
				.create()
				.firstOptional(I_C_Queue_WorkPackage.class)
				.orElseThrow(() -> new AdempiereException("No C_Queue_WorkPackage found for TableRecordReference and PackageProcessorName")
						.appendParametersToMessage()
						.setParameter("TableRecordReference", reference)
						.setParameter("PackageProcessorName", packageProcessorName));

		workPackageTable.putOrReplace(workPackageIdentifier, workPackage);
	}

	private void validateC_Queue_Element(
			@NonNull final QueueWorkPackageId workPackageId,
			@NonNull final TableRecordReference recordReference,
			@NonNull final String queueElementIdentifier)
	{
		final I_C_Queue_Element queueElement = queryBL.createQueryBuilder(I_C_Queue_Element.class)
				.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_C_Queue_WorkPackage_ID, workPackageId)
				.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_AD_Table_ID, recordReference.getAD_Table_ID())
				.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_Record_ID, recordReference.getRecord_ID())
				.create()
				.firstOptional(I_C_Queue_Element.class)
				.orElseThrow(() -> new AdempiereException("No C_Queue_Element found for QueueWorkPackageId and TableRecordReference")
						.appendParametersToMessage()
						.setParameter("QueueWorkPackageId", workPackageId)
						.setParameter("TableRecordReference", recordReference));

		assertThat(queueElement).isNotNull();
		queueElementTable.putOrReplace(queueElementIdentifier, queueElement);
	}

	@And("^after not more than (.*)s, there are no C_Queue_WorkPackage pending or running in queue (.*)$")
	public void there_are_no_C_Queue_WorkPackage_Pending_Running(final int nrOfSeconds, @NonNull final String queueProcessorIdentifier) throws InterruptedException
	{
		final I_C_Queue_Processor processor = processorTable.get(queueProcessorIdentifier);

		final Set<Integer> assignedPackageProcessorsIds = queryBL.createQueryBuilder(I_C_Queue_Processor_Assign.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Queue_Processor_Assign.COLUMNNAME_C_Queue_Processor_ID, processor.getC_Queue_Processor_ID())
				.create()
				.stream()
				.map(I_C_Queue_Processor_Assign::getC_Queue_PackageProcessor_ID)
				.collect(ImmutableSet.toImmutableSet());

		assertThat(assignedPackageProcessorsIds.size()).isGreaterThan(0);

		final Supplier<Boolean> noPendingOrRunningPackage = () -> {

			final IQueryFilter<I_C_Queue_WorkPackage> isNotDoneYet = queryBL.createCompositeQueryFilter(I_C_Queue_WorkPackage.class)
					.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, false)
					.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_IsError, false)
					.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_IsReadyForProcessing, true);

			return queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
					.addInArrayFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID, assignedPackageProcessorsIds)
					.filter(isNotDoneYet)
					.create()
					.count() == 0;
		};

		StepDefUtil.tryAndWait(nrOfSeconds, 1000, noPendingOrRunningPackage);
	}

	/**
	 * Waits until no workpackage of the given processors is waiting to be picked up, for every client. Use it before a scenario whose own
	 * workpackages would otherwise queue up behind the ones that earlier scenarios left behind.
	 * <p>
	 * Name every processor whose workpackages can enqueue further ones for the queue in question: they are all checked in the same poll.
	 * <p>
	 * Counted are the workpackages that are ready, not locked and were never skipped. The others might never finish and would block the wait:
	 * failed ones, not-ready ones, skipped ones (the skip time comes from the test clock, the retry is due by the DB clock) and locked ones.
	 * So a workpackage that is running when this step ends can still enqueue a follow-up.
	 * <p>
	 * Unlike {@link #wait_for_pending_workpackage_count(int, int, String)}, it ignores locked and skipped workpackages, so a leftover one can't block it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PackageProcessor</b> — (required) simple class name of the processor, with or without the suffix {@code WorkpackageProcessor}<br>
	 * @cucumber.example
	 * <pre>
	 * And after not more than 300s, no workpackages of these processors are waiting:
	 *   | PackageProcessor               |
	 *   | CreateMissingInvoiceCandidates |
	 *   | UpdateInvalidInvoiceCandidates |
	 * </pre>
	 */
	@And("^after not more than (\\d+)s, no workpackages of these processors are waiting:$")
	public void wait_until_no_workpackages_are_waiting(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final Map<String, ImmutableSet<Integer>> packageProcessorIdsByName = new LinkedHashMap<>();
		DataTableRows.of(dataTable).forEach(row -> {
			final String processorName = row.getAsString("PackageProcessor");
			final ImmutableSet<Integer> packageProcessorIds = workPackageQueueUtil.resolvePackageProcessorIds(processorName);
			assertThat(packageProcessorIds).as("C_Queue_PackageProcessor for %s", processorName).isNotEmpty();
			packageProcessorIdsByName.put(processorName, packageProcessorIds);
		});

		final Map<String, Integer> waitingCountsByName = new LinkedHashMap<>();
		try
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> {
				packageProcessorIdsByName.forEach((processorName, packageProcessorIds) -> waitingCountsByName.put(processorName, countWaitingWorkPackages(packageProcessorIds)));
				return waitingCountsByName.values().stream().allMatch(count -> count == 0);
			});
		}
		catch (final AssertionError timeout)
		{
			throw new AssertionError("Workpackages still waiting to be picked up after " + timeoutSec + "s, by processor: " + waitingCountsByName, timeout);
		}
	}

	private int countWaitingWorkPackages(@NonNull final ImmutableSet<Integer> packageProcessorIds)
	{
		return workPackageQueueUtil.pendingWorkPackagesQuery(packageProcessorIds)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, null)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_SkippedAt, null)
				.create()
				.count();
	}

	/**
	 * Polls until the {@code MailWorkpackageProcessor} workpackage for the given document's
	 * {@link I_C_Doc_Outbound_Log_Line} reaches the expected state:
	 * <ul>
	 *   <li>{@code skipped} — held back by the notification-delay gate:
	 *       {@code SkippedAt IS NOT NULL AND Processed = false AND IsError = false}</li>
	 *   <li>{@code processed} — successfully sent: {@code Processed = true}</li>
	 *   <li>{@code released} — passed the gate (either sent or attempted to send, possibly with an error):
	 *       {@code Processed = true OR IsError = true}</li>
	 * </ul>
	 *
	 * <p>The step navigates the chain:
	 * {@code <document>} → {@code C_Doc_Outbound_Log} (by table+record) →
	 * {@code C_Doc_Outbound_Log_Line} → {@code C_Queue_Element} →
	 * {@code C_Queue_WorkPackage} (filtered by {@code MailWorkpackageProcessor}).</p>
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Record_ID</b> — (required, identifier-ref) the document (e.g. {@code M_InOut}, {@code C_Invoice})
	 *       whose mail workpackage is checked; resolved via {@link IdentifiersResolver}<br>
	 *   <b>ExpectedState</b> — (required) one of {@code skipped}, {@code processed}, or {@code released}<br>
	 * @cucumber.example
	 * <pre>
	 * Then after not more than 30s, MailWorkpackageProcessor workpackage for document is in state:
	 *   | Record_ID | ExpectedState |
	 *   | shipment  | skipped       |
	 * </pre>
	 */
	@And("^after not more than (.*)s, MailWorkpackageProcessor workpackage for document is in state:$")
	public void assertMailWorkpackageState(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		DataTableRows.of(dataTable).forEach(row -> {
			try
			{
				assertMailWorkpackageStateForRow(timeoutSec, row);
			}
			catch (final InterruptedException e)
			{
				Thread.currentThread().interrupt();
				throw new RuntimeException(e);
			}
		});
	}

	private void assertMailWorkpackageStateForRow(final int timeoutSec, @NonNull final DataTableRow row) throws InterruptedException
	{
		final StepDefDataIdentifier recordIdentifier = row.getAsIdentifier(I_C_Doc_Outbound_Log.COLUMNNAME_Record_ID);
		final TableRecordReference documentRef = identifiersResolver.getTableRecordReference(recordIdentifier);
		final int documentTableId = documentRef.getAD_Table_ID();
		final int documentRecordId = documentRef.getRecord_ID();
		final String expectedState = row.getAsString("ExpectedState");

		final I_C_Queue_PackageProcessor mailProcessor = queryBL.createQueryBuilder(I_C_Queue_PackageProcessor.class)
				.addEqualsFilter(I_C_Queue_PackageProcessor.COLUMNNAME_InternalName, MAIL_WP_PROCESSOR_INTERNAL_NAME)
				.create()
				.firstOnlyNotNull(I_C_Queue_PackageProcessor.class);

		final Supplier<Boolean> condition = () -> {
			final I_C_Doc_Outbound_Log docLog = queryBL.createQueryBuilder(I_C_Doc_Outbound_Log.class)
					.addEqualsFilter(I_C_Doc_Outbound_Log.COLUMNNAME_AD_Table_ID, documentTableId)
					.addEqualsFilter(I_C_Doc_Outbound_Log.COLUMNNAME_Record_ID, documentRecordId)
					.orderByDescending(I_C_Doc_Outbound_Log.COLUMNNAME_Created)
					.create()
					.first(I_C_Doc_Outbound_Log.class);
			if (docLog == null)
			{
				return false;
			}

			final I_C_Doc_Outbound_Log_Line docLogLine = queryBL.createQueryBuilder(I_C_Doc_Outbound_Log_Line.class)
					.addEqualsFilter(I_C_Doc_Outbound_Log_Line.COLUMN_C_Doc_Outbound_Log_ID, docLog.getC_Doc_Outbound_Log_ID())
					.orderByDescending(I_C_Doc_Outbound_Log_Line.COLUMNNAME_Created)
					.create()
					.first(I_C_Doc_Outbound_Log_Line.class);
			if (docLogLine == null)
			{
				return false;
			}

			final I_C_Queue_WorkPackage workPackage = queryBL.createQueryBuilder(I_C_Queue_Element.class)
					.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_AD_Table_ID,
							tableDAO.retrieveTableId(I_C_Doc_Outbound_Log_Line.Table_Name))
					.addEqualsFilter(I_C_Queue_Element.COLUMNNAME_Record_ID, docLogLine.getC_Doc_Outbound_Log_Line_ID())
					.andCollect(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, I_C_Queue_WorkPackage.class)
					.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID,
							mailProcessor.getC_Queue_PackageProcessor_ID())
					.orderByDescending(I_C_Queue_WorkPackage.COLUMNNAME_Created)
					.create()
					.first(I_C_Queue_WorkPackage.class);
			if (workPackage == null)
			{
				return false;
			}

			switch (expectedState)
			{
				case "skipped":
					// WP was held back by the delay gate: SkippedAt is set, not yet processed or errored
					return workPackage.getSkippedAt() != null && !workPackage.isProcessed() && !workPackage.isError();
				case "processed":
					return workPackage.isProcessed();
				case "released":
					// WP was NOT held back (or was released after skip) — it ran (successfully or errored for non-delay reasons)
					// IsError=Y (e.g. Azure SDK missing) OR Processed=Y, but SkippedAt must NOT be the sole final state
					return workPackage.isProcessed() || workPackage.isError();
				default:
					throw new AdempiereException("Unknown ExpectedState: " + expectedState
							+ " — use 'skipped', 'processed', or 'released'");
			}
		};

		StepDefUtil.tryAndWait(timeoutSec, 500, condition);

		// Re-read and assert clearly so the failure message is informative
		final boolean satisfied = condition.get();
		assertThat(satisfied)
				.as("MailWorkpackageProcessor workpackage for %s did not reach state '%s' within %ss",
						documentRef, expectedState, timeoutSec)
				.isTrue();
	}

	/**
	 * Processes the OLDEST pending {@code C_Queue_WorkPackage} of the workpackage processor identified by its short
	 * name (e.g. {@code CreateMissingShipmentSchedules} for {@code CreateMissingShipmentSchedulesWorkpackageProcessor}),
	 * exactly once — so a scenario can assert the outcome of one run at a time.
	 * <p>
	 * In production, the background {@code QueueProcessorPlanner} polls for due workpackages and claims each one by
	 * setting {@code C_Queue_WorkPackage.LockedAt} (it only polls rows with {@code LockedAt IS NULL}) before handing
	 * it to the processor; that claim is what keeps two runs off the same workpackage. The planner keeps polling
	 * while a scenario runs, so this step uses the same claim:
	 * <ul>
	 *   <li>it claims the workpackage with a conditional {@code LockedAt} update, then invokes the processor directly
	 *       (instantiated via the same {@link IWorkpackageProcessorFactory} the async framework uses) and marks the
	 *       workpackage {@code Processed=Y} and unclaimed — the essential effect of {@code WorkpackageProcessorTask}
	 *       for a single run;</li>
	 *   <li>if the planner claimed it first, its run IS the next run: the step waits for that run to finish instead of
	 *       running the same workpackage a second time (if the planner releases its claim unprocessed, the step claims
	 *       and runs it itself);</li>
	 *   <li>afterwards it claims the processor's remaining pending workpackages (e.g. a re-enqueued follow-up), so the
	 *       planner does not run them between steps; the next invocation of this step processes them. A follow-up the
	 *       planner already took before this claim is covered by the previous bullet. Claimed workpackages that are
	 *       still unprocessed when the scenario ends are released by {@link #releaseClaimedWorkPackages()}.</li>
	 * </ul>
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the next CreateMissingShipmentSchedules workpackage is processed
	 * </pre>
	 */
	@And("^the next (.*) workpackage is processed$")
	public void process_next_workpackage(@NonNull final String processorShortName) throws InterruptedException
	{
		final I_C_Queue_WorkPackage workPackage = retrieveOldestPendingWorkPackage(processorShortName)
				.orElseThrow(() -> new AdempiereException("No pending C_Queue_WorkPackage found for processor")
						.appendParametersToMessage()
						.setParameter("processorShortName", processorShortName));
		final QueueWorkPackageId workPackageId = QueueWorkPackageId.ofRepoId(workPackage.getC_Queue_WorkPackage_ID());

		if (STEP_CLAIM_LOCKED_AT.equals(workPackage.getLockedAt()))
		{
			claimedWorkPackageIds.add(workPackageId); // held by a hold step: already claimed with our value
		}

		if (claimedWorkPackageIds.contains(workPackageId) || tryClaim(workPackageId))
		{
			// a held processor is prepared like WorkpackageProcessorTask does (GenerateInOutFromShipmentSchedules needs it);
			// processors that are not held run exactly as before
			final boolean held = C_Queue_WorkPackage_HoldInterceptor.getHeldPackageProcessorIds().contains(workPackage.getC_Queue_PackageProcessor_ID());
			processClaimedWorkPackage(workPackageId, processorShortName, ITrx.TRXNAME_None, held);
		}
		else
		{
			awaitQueueProcessorRunOrProcess(workPackageId, processorShortName);
		}

		claimPendingWorkPackages(processorShortName);
	}

	/**
	 * Holds every NEW {@code C_Queue_WorkPackage} of the given workpackage processor: it is inserted already claimed
	 * ({@code LockedAt = }{@link #STEP_CLAIM_LOCKED_AT}), so the background queue processor does not run it and a
	 * scenario can force a specific interleaving of workpackages. Workpackages created before this step are unaffected.
	 * The hold lasts until {@link #release_held_workpackages(String)} or the end of the scenario.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Given new "GenerateInOutFromShipmentSchedules" workpackages are held
	 * </pre>
	 */
	@And("^new \"(.*)\" workpackages are held$")
	public void hold_new_workpackages(@NonNull final String processorShortName)
	{
		final ImmutableSet<Integer> packageProcessorIds = resolveExistingPackageProcessorIds(processorShortName);
		unclaimStaleClaims();
		C_Queue_WorkPackage_HoldInterceptor.hold(packageProcessorIds, STEP_CLAIM_LOCKED_AT);
	}

	/**
	 * Processes the oldest held workpackage of the processor exactly once, with the processor and the
	 * {@code Processed=Y} update sharing ONE transaction (as {@code WorkpackageProcessorTask} does), unlike
	 * {@link #process_next_workpackage(String)} which runs the processor outside a transaction.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the held "GenerateInOutFromShipmentSchedules" workpackage is processed in one transaction as shipmentWorkPackage
	 * </pre>
	 * The optional {@code as <identifier>} stores the processed workpackage, e.g. to check its async batch on the created records.
	 */
	@And("^the held \"(.*)\" workpackage is processed in one transaction(?: as (.*))?$")
	public void process_held_workpackage_in_one_transaction(
			@NonNull final String processorShortName,
			@Nullable final String workPackageIdentifier)
	{
		final I_C_Queue_WorkPackage workPackage = retrieveOldestPendingWorkPackage(processorShortName)
				.orElseThrow(() -> new AdempiereException("No pending C_Queue_WorkPackage found for processor")
						.appendParametersToMessage()
						.setParameter("processorShortName", processorShortName));
		final QueueWorkPackageId workPackageId = QueueWorkPackageId.ofRepoId(workPackage.getC_Queue_WorkPackage_ID());
		if (!claimedWorkPackageIds.contains(workPackageId) && !STEP_CLAIM_LOCKED_AT.equals(workPackage.getLockedAt()))
		{
			throw new AdempiereException("The oldest pending C_Queue_WorkPackage of the processor is not held (not claimed by a step)")
					.appendParametersToMessage()
					.setParameter("processorShortName", processorShortName)
					.setParameter("C_Queue_WorkPackage_ID", workPackageId.getRepoId())
					.setParameter("LockedAt", workPackage.getLockedAt());
		}
		claimedWorkPackageIds.add(workPackageId);

		trxManager.runInNewTrx(localTrxName -> processClaimedWorkPackage(workPackageId, processorShortName, localTrxName, true));

		final I_C_Queue_WorkPackage processedWorkPackage = retrieveWorkPackage(workPackageId);
		assertThat(processedWorkPackage.isProcessed())
				.as("Processed of C_Queue_WorkPackage_ID=%s of processor %s after the one-transaction run", workPackageId.getRepoId(), processorShortName)
				.isTrue();
		if (workPackageIdentifier != null)
		{
			workPackageTable.putOrReplace(workPackageIdentifier, processedWorkPackage);
		}
	}

	/**
	 * Stops holding new workpackages of the processor and unclaims its held workpackages, so the background queue
	 * processor picks them up now. {@link #releaseClaimedWorkPackages()} still releases everything at scenario end.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And held "UpdateInvalidShipmentSchedulesWorkpackageProcessor" workpackages are released
	 * </pre>
	 */
	@And("^held \"(.*)\" workpackages are released$")
	public void release_held_workpackages(@NonNull final String processorShortName)
	{
		final ImmutableSet<Integer> packageProcessorIds = resolveExistingPackageProcessorIds(processorShortName);
		C_Queue_WorkPackage_HoldInterceptor.stopHolding(packageProcessorIds);
		unclaimUnprocessedWorkPackages(packageProcessorIds);
	}

	@NonNull
	private ImmutableSet<Integer> resolveExistingPackageProcessorIds(@NonNull final String processorShortName)
	{
		final ImmutableSet<Integer> packageProcessorIds = workPackageQueueUtil.resolvePackageProcessorIds(processorShortName);
		if (packageProcessorIds.isEmpty())
		{
			throw new AdempiereException("No active C_Queue_PackageProcessor found")
					.appendParametersToMessage()
					.setParameter("processorShortName", processorShortName);
		}
		return packageProcessorIds;
	}

	/**
	 * Unclaims unprocessed workpackages still carrying {@link #STEP_CLAIM_LOCKED_AT} that this scenario does not track
	 * (e.g. committed late by a transaction that was open when {@link #releaseClaimedWorkPackages()} ran, or left by an
	 * aborted run), so they cannot block later scenarios. Workpackages of currently held processors are kept.
	 */
	private void unclaimStaleClaims()
	{
		final ImmutableSet<Integer> heldPackageProcessorIds = C_Queue_WorkPackage_HoldInterceptor.getHeldPackageProcessorIds();
		final ImmutableSet<Integer> staleWorkPackageIds = queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, STEP_CLAIM_LOCKED_AT)
				.create()
				.list(I_C_Queue_WorkPackage.class)
				.stream()
				.filter(wp -> !heldPackageProcessorIds.contains(wp.getC_Queue_PackageProcessor_ID()))
				.map(I_C_Queue_WorkPackage::getC_Queue_WorkPackage_ID)
				.filter(id -> !claimedWorkPackageIds.contains(QueueWorkPackageId.ofRepoId(id)))
				.collect(ImmutableSet.toImmutableSet());
		if (staleWorkPackageIds.isEmpty())
		{
			return;
		}

		queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addInArrayFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, staleWorkPackageIds)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, null)
				.execute();
	}

	private void unclaimUnprocessedWorkPackages(@NonNull final Set<Integer> packageProcessorIds)
	{
		if (packageProcessorIds.isEmpty())
		{
			return;
		}

		final ImmutableSet<Integer> workPackageIds = ImmutableSet.copyOf(queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addInArrayFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_PackageProcessor_ID, packageProcessorIds)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, STEP_CLAIM_LOCKED_AT)
				.create()
				.listIds());
		if (workPackageIds.isEmpty())
		{
			return;
		}

		queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addInArrayFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, workPackageIds)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, null)
				.execute();
		workPackageIds.forEach(id -> claimedWorkPackageIds.remove(QueueWorkPackageId.ofRepoId(id)));
	}

	/**
	 * Unclaims the workpackages {@link #process_next_workpackage(String)} claimed but did not process, so the
	 * background queue processor can run them after the scenario.
	 */
	@After
	public void releaseClaimedWorkPackages()
	{
		// stop every hold and unclaim what it held, so nothing stays claimed (or newly claimed) after the scenario
		final ImmutableSet<Integer> heldPackageProcessorIds = C_Queue_WorkPackage_HoldInterceptor.getHeldPackageProcessorIds();
		C_Queue_WorkPackage_HoldInterceptor.stopHolding(heldPackageProcessorIds);
		unclaimUnprocessedWorkPackages(heldPackageProcessorIds);

		if (claimedWorkPackageIds.isEmpty())
		{
			return;
		}

		queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addInArrayFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, claimedWorkPackageIds)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_Processed, false)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, null)
				.execute();
		claimedWorkPackageIds.clear();
	}

	/**
	 * Claims the workpackage the way the {@code QueueProcessorPlanner} does: sets {@code LockedAt} only if it is still
	 * {@code NULL}. The conditional update is atomic, so exactly one of this step and the planner wins. See
	 * {@link #STEP_CLAIM_LOCKED_AT} for the value.
	 *
	 * @return {@code true} if this step now holds the claim
	 */
	private boolean tryClaim(@NonNull final QueueWorkPackageId workPackageId)
	{
		final int claimedCount = queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, workPackageId.getRepoId())
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, null)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, STEP_CLAIM_LOCKED_AT)
				.execute();
		if (claimedCount <= 0)
		{
			return false;
		}

		claimedWorkPackageIds.add(workPackageId);
		return true;
	}

	private void claimPendingWorkPackages(@NonNull final String processorShortName)
	{
		workPackageQueueUtil.pendingWorkPackagesQuery(workPackageQueueUtil.resolvePackageProcessorIds(processorShortName))
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_LockedAt, null)
				.create()
				.listIds(QueueWorkPackageId::ofRepoId)
				.forEach(this::tryClaim);
	}

	private void processClaimedWorkPackage(
			@NonNull final QueueWorkPackageId workPackageId,
			@NonNull final String processorShortName,
			@Nullable final String trxName,
			final boolean prepareLikeWorkpackageProcessorTask)
	{
		final I_C_Queue_WorkPackage workPackage = retrieveWorkPackage(workPackageId);

		final Properties ctx = InterfaceWrapperHelper.getCtx(workPackage);
		final IWorkpackageProcessor processor = workpackageProcessorFactory.getWorkpackageProcessor(ctx, workPackage.getC_Queue_PackageProcessor_ID());
		if (prepareLikeWorkpackageProcessorTask && processor instanceof IWorkpackageProcessor2)
		{
			// as WorkpackageProcessorTask does before it calls the processor; many processors read these
			final IWorkpackageProcessor2 processor2 = (IWorkpackageProcessor2)processor;
			processor2.setParameters(workpackageParamDAO.retrieveWorkpackageParams(workPackage));
			processor2.setC_Queue_WorkPackage(workPackage);
		}

		final IWorkpackageProcessor.Result result = processor.processWorkPackage(workPackage, trxName);
		assertThat(result)
				.as("Result of processing C_Queue_WorkPackage_ID=%s with processor %s", workPackageId.getRepoId(), processorShortName)
				.isEqualTo(IWorkpackageProcessor.Result.SUCCESS);

		workPackage.setProcessed(true);
		workPackage.setLockedAt(null);
		queueDAO.save(workPackage);
		claimedWorkPackageIds.remove(workPackageId);
	}

	/**
	 * Waits until the background queue processor's run of the given workpackage has finished. If the planner releases
	 * its claim without processing (e.g. no free queue processor, or a retry), this step claims and processes the
	 * workpackage itself.
	 */
	private void awaitQueueProcessorRunOrProcess(@NonNull final QueueWorkPackageId workPackageId, @NonNull final String processorShortName) throws InterruptedException
	{
		final AtomicBoolean claimedByStep = new AtomicBoolean(false);
		StepDefUtil.tryAndWait(QUEUE_PROCESSOR_RUN_TIMEOUT_SEC, 100, () -> {
			final I_C_Queue_WorkPackage workPackage = retrieveWorkPackage(workPackageId);
			if (workPackage.isProcessed() || workPackage.isError())
			{
				return true;
			}
			if (workPackage.getLockedAt() == null && tryClaim(workPackageId))
			{
				claimedByStep.set(true);
				return true;
			}
			return false;
		}, () -> logWorkPackageState(workPackageId, processorShortName));

		if (claimedByStep.get())
		{
			processClaimedWorkPackage(workPackageId, processorShortName, ITrx.TRXNAME_None, false);
			return;
		}

		final I_C_Queue_WorkPackage workPackage = retrieveWorkPackage(workPackageId);
		assertThat(workPackage.isProcessed())
				.as("C_Queue_WorkPackage_ID=%s of processor %s was run by the background queue processor; Processed (IsError=%s, ErrorMsg=%s)",
						workPackageId.getRepoId(), processorShortName, workPackage.isError(), workPackage.getErrorMsg())
				.isTrue();
	}

	private void logWorkPackageState(@NonNull final QueueWorkPackageId workPackageId, @NonNull final String processorShortName)
	{
		final I_C_Queue_WorkPackage workPackage = retrieveWorkPackage(workPackageId);
		logger.info("Waiting for the background queue processor's run of C_Queue_WorkPackage_ID={} of processor {}: Processed={}, IsError={}, LockedAt={}, ErrorMsg={}",
				workPackageId.getRepoId(), processorShortName, workPackage.isProcessed(), workPackage.isError(), workPackage.getLockedAt(), workPackage.getErrorMsg());
	}

	@NonNull
	private I_C_Queue_WorkPackage retrieveWorkPackage(@NonNull final QueueWorkPackageId workPackageId)
	{
		return queryBL.createQueryBuilder(I_C_Queue_WorkPackage.class)
				.addEqualsFilter(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID, workPackageId.getRepoId())
				.create()
				.firstOnlyNotNull(I_C_Queue_WorkPackage.class);
	}

	/**
	 * Asserts how many {@code C_Queue_WorkPackage} rows are currently pending (not yet processed, not errored,
	 * ready for processing) for the workpackage processor identified by its short name — i.e. how many runs of
	 * that processor are still waiting to happen, whether because none has run yet or because a run re-enqueued
	 * a follow-up workpackage for the remaining work.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then there is 1 pending "CreateMissingShipmentSchedules" workpackage
	 * </pre>
	 */
	@And("^there (?:is|are) (\\d+) pending \"(.*)\" workpackages?$")
	public void assert_pending_workpackage_count(final int expectedCount, @NonNull final String processorShortName)
	{
		final int actualCount = workPackageQueueUtil.countPendingWorkPackages(processorShortName);
		assertThat(actualCount)
				.as("Number of pending C_Queue_WorkPackage for processor %s", processorShortName)
				.isEqualTo(expectedCount);
	}

	/**
	 * Asserts that exactly one {@code C_Queue_WorkPackage} of the given processor is pending (not processed, not errored, ready for processing)
	 * and carries the given integer parameter value (read from its persisted {@code C_Queue_WorkPackage_Param}s), and remembers it under the given identifier.
	 * <p>
	 * Scenario-scoped through "pending": use it after the scenario drained the processor's queue and paused it, so every pending
	 * workpackage was enqueued by this scenario (earlier ones are processed or errored).
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Queue_WorkPackage_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then there is exactly 1 pending "UpdateInvalidShipmentSchedules" workpackage with parameter RecomputeRetryGeneration = 1, identified as retryPass_1
	 * </pre>
	 */
	@And("^there is exactly 1 pending \"(.*)\" workpackage with parameter (\\w+) = (\\d+), identified as (.*)$")
	public void assert_single_pending_workpackage_with_parameter(
			@NonNull final String processorShortName,
			@NonNull final String parameterName,
			final int expectedValue,
			@NonNull final String workPackageIdentifier)
	{
		final ImmutableSet<Integer> packageProcessorIds = workPackageQueueUtil.resolvePackageProcessorIds(processorShortName);
		assertThat(packageProcessorIds).as("C_Queue_PackageProcessor for %s", processorShortName).isNotEmpty();

		final ImmutableList<I_C_Queue_WorkPackage> matching = workPackageQueueUtil.pendingWorkPackagesQuery(packageProcessorIds)
				.create()
				.stream()
				.filter(workPackage -> workpackageParamDAO.retrieveWorkpackageParams(workPackage).getParameterAsInt(parameterName, -1) == expectedValue)
				.collect(ImmutableList.toImmutableList());
		assertThat(matching)
				.as("Pending C_Queue_WorkPackage for processor %s with parameter %s = %s", processorShortName, parameterName, expectedValue)
				.hasSize(1);

		workPackageTable.putOrReplace(workPackageIdentifier, matching.get(0));
	}

	/**
	 * Asserts that the remembered {@code C_Queue_WorkPackage} (reloaded from the DB) has {@code Processed=Y} and {@code IsError=N}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Queue_WorkPackage_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the C_Queue_WorkPackage identified as retryPass_1 is processed without error
	 * </pre>
	 */
	@And("^the C_Queue_WorkPackage identified as (.*) is processed without error$")
	public void assert_workpackage_processed_without_error(@NonNull final String workPackageIdentifier)
	{
		final I_C_Queue_WorkPackage workPackage = retrieveWorkPackage(QueueWorkPackageId.ofRepoId(workPackageTable.get(workPackageIdentifier).getC_Queue_WorkPackage_ID()));
		assertThat(workPackage.isProcessed()).as("Processed of C_Queue_WorkPackage %s (ID=%s)", workPackageIdentifier, workPackage.getC_Queue_WorkPackage_ID()).isTrue();
		assertThat(workPackage.isError()).as("IsError of C_Queue_WorkPackage %s (ID=%s)", workPackageIdentifier, workPackage.getC_Queue_WorkPackage_ID()).isFalse();
	}

	/**
	 * Like {@code there are N pending "<processor>" workpackages}, but waits up to the given timeout for the count to reach the expected value,
	 * e.g. for the routine runs that earlier steps scheduled to finish before a step that must be the only one to schedule a run.
	 * The workpackages are counted for every client.
	 * Locked and skipped workpackages count too; to wait for leftovers of earlier scenarios, use {@link #wait_until_no_workpackages_are_waiting(int, DataTable)}, which ignores them.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And after not more than 60s, there are 0 pending "UpdateInvalidInvoiceCandidatesWorkpackageProcessor" workpackages
	 * </pre>
	 */
	@And("^after not more than (\\d+)s, there (?:is|are) (\\d+) pending \"(.*)\" workpackages?$")
	public void wait_for_pending_workpackage_count(final int timeoutSec, final int expectedCount, @NonNull final String processorShortName) throws InterruptedException
	{
		try
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> workPackageQueueUtil.countPendingWorkPackages(processorShortName) == expectedCount);
		}
		catch (final Throwable timeout)
		{
			// fail with the actual count, not with the generic timeout message
			assert_pending_workpackage_count(expectedCount, processorShortName);
			throw timeout;
		}
	}

	private Optional<I_C_Queue_WorkPackage> retrieveOldestPendingWorkPackage(@NonNull final String processorShortName)
	{
		final ImmutableSet<Integer> packageProcessorIds = workPackageQueueUtil.resolvePackageProcessorIds(processorShortName);
		if (packageProcessorIds.isEmpty())
		{
			return Optional.empty();
		}

		return workPackageQueueUtil.pendingWorkPackagesQuery(packageProcessorIds)
				.orderBy(I_C_Queue_WorkPackage.COLUMNNAME_C_Queue_WorkPackage_ID)
				.create()
				.firstOptional(I_C_Queue_WorkPackage.class);
	}
}
