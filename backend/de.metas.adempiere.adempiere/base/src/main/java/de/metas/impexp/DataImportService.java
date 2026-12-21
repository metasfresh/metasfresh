package de.metas.impexp;

import com.google.common.base.Stopwatch;
import de.metas.event.Topic;
import de.metas.event.Type;
import de.metas.i18n.AdMessageKey;
import de.metas.impexp.config.DataImportConfig;
import de.metas.impexp.config.DataImportConfigId;
import de.metas.impexp.config.DataImportConfigRepository;
import de.metas.impexp.format.ImpFormat;
import de.metas.impexp.format.ImpFormatRepository;
import de.metas.impexp.processing.IImportProcessFactory;
import de.metas.impexp.processing.ImportDataDeleteRequest;
import de.metas.impexp.processing.ImportOnlyBatching;
import de.metas.impexp.processing.ImportProcessResult;
import de.metas.impexp.processing.ImportRunState;
import de.metas.impexp.processing.ImportRunTotals;
import de.metas.logging.LogManager;
import de.metas.notification.INotificationBL;
import de.metas.notification.UserNotificationRequest;
import de.metas.organization.OrgId;
import de.metas.user.UserId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.slf4j.Logger;
import org.springframework.stereotype.Service;

import java.util.Optional;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2019 metas GmbH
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

@Service
public class DataImportService
{
	public static final Topic USER_NOTIFICATIONS_TOPIC = Topic.of("org.adempiere.impexp.async.RecordsImported", Type.DISTRIBUTED);

	private static final Logger logger = LogManager.getLogger(DataImportService.class);
	private final IImportProcessFactory importProcessFactory = Services.get(IImportProcessFactory.class);
	private final INotificationBL notificationBL = Services.get(INotificationBL.class);
	private final IADTableDAO adTableDAO = Services.get(IADTableDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	private final DataImportConfigRepository dataImportConfigsRepo;
	private final ImpFormatRepository importFormatsRepo;
	private final DataImportRunsService dataImportRunService;
	private final InsertIntoImportTableService insertIntoImportTableService;
	private final ImportRecordsAsyncExecutor importRecordsAsyncExecutor;
	private final DatabaseReachabilityCheck databaseReachabilityCheck;

	private static final String SYSCONFIG_ImportBatchSize = "Import.BatchSize";
	private static final int DEFAULT_ImportBatchSize = 1000;

	private static final AdMessageKey MSG_Event_RecordsImported = AdMessageKey.of("org.adempiere.impexp.async.Event_RecordsImported");
	private static final AdMessageKey MSG_Event_ImportRunFinished = AdMessageKey.of("org.adempiere.impexp.async.Event_ImportRunFinished");
	private static final AdMessageKey MSG_Event_ImportRunFinishedUnflagged = AdMessageKey.of("org.adempiere.impexp.async.Event_ImportRunFinishedUnflagged");
	private static final AdMessageKey MSG_Event_ImportRunStopped = AdMessageKey.of("org.adempiere.impexp.async.Event_ImportRunStopped");

	/** shown in a notification instead of a count that could not be determined */
	private static final String UNKNOWN_COUNT = "?";

	public DataImportService(
			@NonNull final DataImportConfigRepository dataImportConfigsRepo,
			@NonNull final ImpFormatRepository importFormatsRepo,
			@NonNull final DataImportRunsService dataImportRunService,
			@NonNull final InsertIntoImportTableService insertIntoImportTableService,
			@NonNull final Optional<ImportRecordsAsyncExecutor> importRecordsAsyncExecutor,
			@NonNull final DatabaseReachabilityCheck databaseReachabilityCheck)
	{
		this.dataImportConfigsRepo = dataImportConfigsRepo;
		this.importFormatsRepo = importFormatsRepo;
		this.dataImportRunService = dataImportRunService;
		this.insertIntoImportTableService = insertIntoImportTableService;

		this.databaseReachabilityCheck = databaseReachabilityCheck;

		this.importRecordsAsyncExecutor = importRecordsAsyncExecutor.orElse(null);
		if (this.importRecordsAsyncExecutor != null)
		{
			logger.info("Async executor: {}", importRecordsAsyncExecutor);
		}
		else
		{
			logger.warn("Async executor: NOT FOUND");
		}
	}

	public Optional<DataImportConfig> getDataImportConfigByInternalName(@NonNull final String internalName)
	{
		return dataImportConfigsRepo.getByInternalName(internalName);
	}

	public DataImportResult importDataFromResource(@NonNull final DataImportRequest request)
	{
		final DataImportConfigId dataImportConfigId = request.getDataImportConfigId();
		final DataImportConfig dataImportConfig = dataImportConfigsRepo.getById(dataImportConfigId);
		final ImpFormat importFormat = importFormatsRepo.getById(dataImportConfig.getImpFormatId());

		return DataImportCommand.builder()
				.dataImportService(this)
				.dataImportRunService(dataImportRunService)
				.insertIntoImportTableService(insertIntoImportTableService)
				//
				.clientId(request.getClientId())
				.orgId(request.getOrgId())
				.userId(request.getUserId())
				.completeDocuments(request.isCompleteDocuments())
				.additionalParameters(request.getAdditionalParameters())
				//
				.dataImportConfigId(request.getDataImportConfigId())
				.importFormat(importFormat)
				//
				.data(request.getData())
				//
				.processImportRecordsSynchronously(request.isProcessImportRecordsSynchronously())
				.stopOnFirstError(request.isStopOnFirstError())
				//
				.build()
				//
				.execute();
	}

	ValidateImportRecordsResult validateImportRecords(@NonNull final ValidateImportRecordsRequest request)
	{
		final Stopwatch stopwatch = Stopwatch.createStarted();
		try
		{
			final ImportProcessResult processResult = importProcessFactory.newImportProcessForTableName(request.getImportTableName())
					.validate(request);

			stopwatch.stop();

			return processResult.getImportRecordsValidation()
					.withDuration(TimeUtil.toDuration(stopwatch));
		}
		finally
		{
			logger.debug("Took {} to validate import records for {}", stopwatch, request);
		}
	}

	public ValidateAndActualImportRecordsResult validateAndImportRecordsNow(@NonNull final ImportRecordsRequest request)
	{
		final ImportProcessResult result = importProcessFactory.newImportProcessForTableName(request.getImportTableName())
				.validateAndImport(request);

		if (request.getNotifyUserId() != null)
		{
			notifyImportDone(result, request.getNotifyUserId());
		}

		return ValidateAndActualImportRecordsResult.builder()
				.importRecordsValidation(result.getImportRecordsValidation())
				.actualImport(result.getActualImport())
				.build();
	}

	AsyncImportRecordsResponse importRecordsAsync(@NonNull final ImportRecordsRequest request)
	{
		if (importRecordsAsyncExecutor == null)
		{
			throw new AdempiereException("No " + ImportRecordsAsyncExecutor.class + " defined");
		}

		return importRecordsAsyncExecutor.schedule(request);
	}

	/**
	 * @return true if the import of the given import table can run as a chain of import-only batches (see {@link ImportOnlyBatching});
	 * answered from the registered process class, no process is created
	 */
	public boolean isImportOnlyBatchingSupported(@NonNull final String importTableName)
	{
		return importProcessFactory.isImportOnlyBatchingSupported(importTableName);
	}

	/**
	 * @return the number of import rows per background batch, from the sysconfig {@code Import.BatchSize} (default 1000)
	 */
	public QueryLimit getImportBatchSize(@NonNull final ClientId clientId)
	{
		final int batchSize = sysConfigBL.getIntValue(SYSCONFIG_ImportBatchSize, -1, clientId.getRepoId(), OrgId.ANY.getRepoId());
		return QueryLimit.ofInt(batchSize > 0 ? batchSize : DEFAULT_ImportBatchSize);
	}

	/**
	 * Sends the end-of-run notification: the single-pass message as before, or one message per run for a chain
	 * (nothing while the chain continues, i.e. one notification per run, from the last work package).
	 */
	private void notifyImportDone(
			@NonNull final ImportProcessResult processResult,
			@NonNull final UserId recipientUserId)
	{
		final ActualImportRecordsResult result = processResult.getActualImport();

		// a stopped run must not end silently when the stop notification cannot be sent (the send below swallows)
		final boolean stopped = processResult.getRunState() == ImportRunState.CHAIN_STOPPED;
		if (stopped)
		{
			assertDatabaseReachableForStoppedRun();
		}

		try
		{
			final UserNotificationRequest.UserNotificationRequestBuilder request = UserNotificationRequest.builder()
					.topic(USER_NOTIFICATIONS_TOPIC)
					.recipientUserId(recipientUserId);

			if (processResult.getRunState() == ImportRunState.CHAIN_CONTINUES)
			{
				return;
			}

			final String windowName = adTableDAO.retrieveWindowName(Env.getCtx(), result.getTargetTableName());
			switch (processResult.getRunState())
			{
				case SINGLE_PASS:
					request.contentADMessage(MSG_Event_RecordsImported)
							.contentADMessageParam(result.getCountInsertsIntoTargetTableString())
							.contentADMessageParam(result.getCountUpdatesIntoTargetTableString())
							.contentADMessageParam(windowName);
					break;
				case CHAIN_FINISHED:
					final ImportRunTotals finishedTotals = processResult.getRunTotals();
					final boolean unflagged = finishedTotals.getCountUnflaggedRows() > 0;
					request.contentADMessage(unflagged ? MSG_Event_ImportRunFinishedUnflagged : MSG_Event_ImportRunFinished);
					addRunParams(request, processResult, finishedTotals, windowName);
					if (unflagged)
					{
						request.contentADMessageParam(String.valueOf(finishedTotals.getCountUnflaggedRows()));
					}
					break;
				case CHAIN_STOPPED:
					request.contentADMessage(MSG_Event_ImportRunStopped);
					addRunParams(request, processResult, processResult.getRunTotals(), windowName);
					request.contentADMessageParam(processResult.getRunStopError());
					request.contentADMessageParam(countToString(processResult.getCountOpenImportRecordsInRun()));
					break;
				default:
					throw new AdempiereException("Unexpected run state: " + processResult.getRunState());
			}

			notificationBL.send(request.build());
		}
		catch (final Exception ex)
		{
			logger.warn("Failed notifying user '{}' about {}. Ignored.", recipientUserId, result, ex);
		}

		if (stopped)
		{
			assertDatabaseReachableForStoppedRun();
		}
	}

	/** @throws AdempiereException (so the work package ends in error) if the database is unreachable */
	private void assertDatabaseReachableForStoppedRun()
	{
		try
		{
			databaseReachabilityCheck.assertReachable();
		}
		catch (final Exception ex)
		{
			throw new AdempiereException("Import run stopped and the database is unreachable: " + ex.getMessage(), ex);
		}
	}

	/** params 0 to 4 of the run messages: imported rows, failed rows, created, updated, window name */
	private static void addRunParams(
			@NonNull final UserNotificationRequest.UserNotificationRequestBuilder request,
			@NonNull final ImportProcessResult processResult,
			@NonNull final ImportRunTotals totals,
			@NonNull final String windowName)
	{
		request.contentADMessageParam(String.valueOf(totals.getCountImportedRows()))
				.contentADMessageParam(countToString(processResult.getCountFailedImportRecordsInRun()))
				.contentADMessageParam(String.valueOf(totals.getCountInserted()))
				.contentADMessageParam(String.valueOf(totals.getCountUpdated()))
				.contentADMessageParam(windowName);
	}

	private static String countToString(final int count)
	{
		return count >= 0 ? String.valueOf(count) : UNKNOWN_COUNT;
	}

	public int deleteImportRecords(@NonNull final ImportDataDeleteRequest request)
	{
		return importProcessFactory.newImportProcessForTableName(request.getImportTableName())
				.setParameters(request.getAdditionalParameters())
				.deleteImportRecords(request);
	}
}
