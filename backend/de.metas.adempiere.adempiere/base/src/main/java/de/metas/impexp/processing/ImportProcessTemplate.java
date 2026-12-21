package de.metas.impexp.processing;

import ch.qos.logback.classic.Level;
import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.error.IErrorManager;
import de.metas.impexp.ActualImportRecordsResult;
import de.metas.impexp.DataImportService;
import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.ImportRecordsRequest;
import de.metas.impexp.format.ImportStatus;
import de.metas.impexp.format.ImportTableDescriptor;
import de.metas.impexp.format.ImportTableDescriptorRepository;
import de.metas.impexp.processing.ImportProcessResult.ImportProcessResultCollector;
import de.metas.logging.LogManager;
import de.metas.process.PInstanceId;
import de.metas.user.UserId;
import de.metas.util.Check;
import de.metas.util.ILoggable;
import de.metas.util.Loggables;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.trx.processor.api.FailTrxItemExceptionHandler;
import org.adempiere.ad.trx.processor.api.ITrxItemExecutorBuilder.OnItemErrorPolicy;
import org.adempiere.ad.trx.processor.api.ITrxItemProcessorExecutor;
import org.adempiere.ad.trx.processor.api.ITrxItemProcessorExecutorService;
import org.adempiere.ad.trx.processor.spi.TrxItemChunkProcessorAdapter;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.util.api.IParams;
import org.adempiere.util.api.Params;
import org.adempiere.util.lang.IMutable;
import org.adempiere.util.lang.Mutable;
import org.adempiere.util.lang.impl.TableRecordReferenceSelection;
import org.adempiere.util.lang.impl.TableRecordReferenceSet;
import org.compiere.SpringContextHolder;
import org.compiere.model.ModelValidationEngine;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Base implementation of {@link IImportProcess}.
 * <p>
 * Implementors shall extend this class instead of implementing {@link IImportProcess}.
 *
 * @param <ImportRecordType> import table model (e.g. I_I_BPartner).
 * @author tsa
 */
public abstract class ImportProcessTemplate<ImportRecordType, ImportGroupKey>
		implements IImportProcess<ImportRecordType>, ImportRecordLoader<ImportRecordType>
{
	// services
	@NonNull private final transient Logger logger = LogManager.getLogger(getClass());
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IErrorManager errorManager = Services.get(IErrorManager.class);
	@NonNull final ITrxItemProcessorExecutorService trxItemProcessorExecutorService = Services.get(ITrxItemProcessorExecutorService.class);
	@NonNull private final DBFunctionsRepository dbFunctionsRepo = SpringContextHolder.instance.getBean(DBFunctionsRepository.class);
	@NonNull private final ImportTableDescriptorRepository importTableDescriptorRepo = SpringContextHolder.instance.getBean(ImportTableDescriptorRepository.class);
	@NonNull private final ImportRecordsAsyncExecutor asyncImportScheduler = SpringContextHolder.instance.getBean(ImportRecordsAsyncExecutor.class);
	@NonNull private final SpringContextHolder.Lazy<DataImportService> dataImportServiceHolder = SpringContextHolder.lazyBean(DataImportService.class);

	private static final int LOG_PROGRESS_EACH_N_ROWS = 100;

	/**
	 * Pauses before the retries of a failed batch selection: 1 attempt + 3 retries.
	 * The rows are still open, so a retry from the same position selects the same rows.
	 */
	private static final ImmutableList<Duration> BATCH_SELECTION_RETRY_PAUSES = ImmutableList.of(Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(30));
	private static final String MSG_BatchImportFailed = "Batch import failed, details in AD_Issue";

	//
	// Parameters
	@NonNull private Properties _ctx = Env.getCtx();
	@Nullable private ClientId clientId;
	private Boolean validateOnly;
	private boolean completeDocuments;
	@NonNull private Params _parameters = Params.EMPTY;
	@NonNull private ILoggable loggable = Loggables.getLoggableOrLogger(logger, Level.INFO);
	@Nullable private TableRecordReferenceSelection selectedRecordRefs;
	private boolean async;
	@NonNull private QueryLimit limit = QueryLimit.NO_LIMIT;
	@Nullable private UserId notifyUserId;
	@NonNull private ImportRunParams runParams = ImportRunParams.NONE;

	//
	// State
	private ImportProcessResultCollector resultCollector;
	private ImportSource<ImportRecordType> _importSource; // lazy
	private int countImportRecordsConsideredLastLogged = 0;

	private void assertNotStarted()
	{
		if (resultCollector != null)
		{
			throw new AdempiereException("Cannot change parameters after process is started: " + this);
		}
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> setCtx(final Properties ctx)
	{
		assertNotStarted();

		this._ctx = ctx;
		return this;
	}

	public final Properties getCtx() {return Check.assumeNotNull(_ctx, "_ctx not null");}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> clientId(@NonNull final ClientId clientId)
	{
		assertNotStarted();

		this.clientId = clientId;
		return this;
	}

	private ClientId getClientId()
	{
		if (clientId != null)
		{
			return clientId;
		}

		return Env.getClientId(getCtx());
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> setParameters(@NonNull final IParams params)
	{
		assertNotStarted();

		this._parameters = Params.copyOf(params);
		this.runParams = ImportRunParams.ofParams(params);
		return this;
	}

	protected final Params getParameters()
	{
		return _parameters;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> validateOnly(final boolean validateOnly)
	{
		assertNotStarted();

		this.validateOnly = validateOnly;
		return this;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> completeDocuments(final boolean completeDocuments)
	{
		assertNotStarted();

		this.completeDocuments = completeDocuments;
		return this;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> setLoggable(@NonNull final ILoggable loggable)
	{
		assertNotStarted();

		this.loggable = loggable;
		return this;
	}

	@NotNull
	protected final ILoggable getLoggable()
	{
		return loggable;
	}

	private boolean isValidateOnly()
	{
		final Boolean validateOnly = this.validateOnly;
		if (validateOnly != null)
		{
			return validateOnly;
		}

		return getParameters().getParameterAsBool(PARAM_IsValidateOnly);
	}

	private boolean isImportData()
	{
		return !isValidateOnly();
	}

	protected final boolean isCompleteDocuments()
	{
		if (this.completeDocuments)
		{
			return true;
		}
		return getParameters().getParameterAsBool(PARAM_IsDocComplete);
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> selectedRecords(@NonNull final TableRecordReferenceSet selectedRecordRefs)
	{
		assertNotStarted();

		if (selectedRecordRefs.isEmpty())
		{
			throw new AdempiereException("No import records: " + selectedRecordRefs);
		}

		this.selectedRecordRefs = TableRecordReferenceSelection.ofRecordRefs(selectedRecordRefs);
		return this;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> selectedRecords(@Nullable final PInstanceId selectionId)
	{
		assertNotStarted();
		this.selectedRecordRefs = selectionId != null ? TableRecordReferenceSelection.ofSelectionId(selectionId) : null;
		return this;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> async(final boolean async)
	{
		assertNotStarted();
		this.async = async;
		return this;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> limit(@NonNull QueryLimit limit)
	{
		assertNotStarted();
		this.limit = limit;
		return this;
	}

	@Override
	public final ImportProcessTemplate<ImportRecordType, ImportGroupKey> notifyUserId(@Nullable UserId notifyUserId)
	{
		assertNotStarted();
		this.notifyUserId = notifyUserId;
		return this;
	}

	/**
	 * Override it to let this import run as a chain of import-only batches: validated once at the start, then imported batch by batch.
	 *
	 * @return the column that, together with {@code AD_Org_ID}, groups the rows of one target record (e.g. the product's value),
	 * so that the import-only batches never split such a group; {@code null} (default) if this import does not support import-only batches
	 */
	@Nullable
	protected String getBatchGroupColumnNameOrNull() {return null;}

	/**
	 * @return true if this process can validate all rows once at the start and then import them in import-only batches
	 */
	private boolean isImportOnlyBatchingSupported() {return getBatchGroupColumnNameOrNull() != null;}

	/**
	 * @return true if inactive import rows shall not be part of the main selection (so neither reset, validated nor imported)
	 */
	protected boolean isOnlyActiveRowsInMainSelection() {return false;}

	protected final boolean isInsertOnly()
	{
		return getParameters().getParameterAsBool(PARAM_IsInsertOnly);
	}

	private boolean isDeleteOldImported()
	{
		return getParameters().getParameterAsBool(PARAM_DeleteOldImported);
	}

	private ImportSource<ImportRecordType> getImportSource()
	{
		ImportSource<ImportRecordType> importSource = this._importSource;
		if (importSource == null)
		{
			importSource = this._importSource = createInputSource();
		}
		return importSource;
	}

	@VisibleForTesting
	protected ImportSource<ImportRecordType> createInputSource()
	{
		return createInputSource(limit);
	}

	/**
	 * @param limit the batch size; {@link QueryLimit#NO_LIMIT} for a source over the whole main selection
	 */
	@VisibleForTesting
	protected ImportSource<ImportRecordType> createInputSource(@NonNull final QueryLimit limit)
	{
		final PInstanceId mainSelectionId;
		if (selectedRecordRefs != null)
		{
			mainSelectionId = selectedRecordRefs.map(new TableRecordReferenceSelection.CaseMapper<PInstanceId>()
			{
				@Override
				public PInstanceId selectionId(@NonNull final PInstanceId selectionId) {return selectionId;}

				@Override
				public PInstanceId recordRefs(@NonNull final TableRecordReferenceSet recordRefs)
				{
					return DB.createT_Selection(recordRefs, ITrx.TRXNAME_None);
				}
			});
		}
		else
		{
			mainSelectionId = getParameters().getParameterAsId(PARAM_Selection_ID, PInstanceId.class);
		}

		final String importTableName = getImportTableName();
		return SqlImportSource.<ImportRecordType>builder()
				.queryBL(queryBL)
				.errorManager(errorManager)
				.loggable(loggable)
				.tableDescriptor(importTableDescriptorRepo.getByTableName(importTableName))
				.recordLoader(this)
				.dbFunctions(dbFunctionsRepo.retrieveByTableName(importTableName))
				.importRecordDefaultValues(getImportTableDefaultValues())
				.importOrderBySql(getImportOrderBySql())
				.clientId(getClientId())
				.selectionId(mainSelectionId)
				.limit(limit)
				.onlyActiveRowsInMainSelection(isOnlyActiveRowsInMainSelection())
				.batchGroupColumnName(getBatchGroupColumnNameOrNull())
				.importOnly(runParams.isImportOnly())
				.batchCursor(runParams.getBatchCursor())
				.excludedRecordIds(runParams.getExcludedRecordIds())
				.build();
	}

	protected abstract String getTargetTableName();

	protected final ImportRecordsSelection getImportRecordsSelection() {return getImportSource().getSelection();}

	protected final ImportProcessResultCollector getResultCollector()
	{
		if (resultCollector == null)
		{
			throw new AdempiereException("Import not started yet");
		}
		return resultCollector;
	}

	private boolean isRunningInAsyncWorkpackage() {return limit.isLimited();}

	/**
	 * @return true if this is the work package of a background upload (REST): no limit and no run state yet, like a synchronous upload,
	 * but marked by the async executor
	 */
	private boolean isStartInAsyncWorkpackage()
	{
		return getParameters().getParameterAsBool(ImportRecordsAsyncExecutor.PARAM_IsAsyncImportWorkpackage)
				&& !limit.isLimited()
				&& !runParams.isImportOnly();
	}

	@Override
	public final ImportProcessResult run()
	{
		if (resultCollector != null)
		{
			throw new AdempiereException("Process already started: " + this);
		}
		resultCollector = ImportProcessResult.newCollector(getTargetTableName()).importTableName(getImportTableName());

		// Assume we are not running in another transaction because that could introduce deadlocks,
		// because we are creating the transactions here.
		trxManager.assertThreadInheritedTrxNotExists();

		loggable.addLog("AD_Client_ID: " + getClientId().getRepoId());
		loggable.addLog("ValidateOnly: " + validateOnly);
		loggable.addLog("CompleteDocuments: " + completeDocuments);
		loggable.addLog("SelectedRecordRefs: " + selectedRecordRefs);
		loggable.addLog("Async: " + async);
		loggable.addLog("Limit: " + limit);
		loggable.addLog("NotifyUserId: " + UserId.toRepoId(notifyUserId));
		loggable.addLog("ImportOnly: " + runParams.isImportOnly());
		loggable.addLog("BatchCursor: " + runParams.getBatchCursor());
		loggable.addLog("RunTotals: " + runParams.getRunTotals());
		loggable.addLog("ExcludedRecordIds: " + runParams.getExcludedRecordIds().size());

		//
		// Case: start of a run that validates all rows once and then imports them in import-only batches
		if (async && limit.isLimited() && isImportOnlyBatchingSupported())
		{
			startImportOnlyRun();
		}
		//
		// Case: called by asynchronous processor for a background upload: validate all rows once and then import them in import-only batches
		else if (isStartInAsyncWorkpackage() && isImportOnlyBatchingSupported())
		{
			limit = dataImportServiceHolder.get().getImportBatchSize(getClientId());
			loggable.addLog("Import-only batches of " + limit);
			startImportOnlyRun();
		}
		//
		// Case: called by asynchronous processor to import one import-only batch of already validated rows
		else if (runParams.isImportOnly())
		{
			runImportOnlyBatch();
		}
		//
		// Case: asked to enqueue the data to import for asynchronous processing
		else if (async)
		{
			prepareBeforeImporting();
			scheduleNextBatch(false, getImportSource().getMainSelectionId(), null, ImportRunTotals.ZERO, ImmutableSet.of());
			resultCollector.chainContinues(ImportRunTotals.ZERO);
		}
		//
		// Case: called by asynchronous processor to validate and import a batch of data
		else if (isRunningInAsyncWorkpackage())
		{
			// NOTE: in this case we assume the data preparation was already performed for the main selection before enqueuing
			runValidateAndImportBatch();
		}
		//
		// Case: called to directly import the data now
		else
		{
			prepareBeforeImporting();
			runSinglePass();
		}

		final ImportProcessResult result = resultCollector.toResult();
		loggable.addLog(result.getSummary());
		return result;
	}

	/**
	 * Start: validate the whole main selection once, then schedule the first import-only batch.
	 */
	private void startImportOnlyRun()
	{
		// the source of the start covers the whole main selection: deleting, resetting and validating must see every row
		this._importSource = createInputSource(QueryLimit.NO_LIMIT);

		final ImportSource<ImportRecordType> importSource = getImportSource();
		prepareBeforeImporting();
		importSource.resetStandardColumns();

		// Pin the rows of the run before the validation: the batches import only rows that exist now, so every validation statement sees them.
		// Otherwise every batch would re-read the main selection from the live table (for a WebUI start: every row of the client), and rows inserted
		// or re-activated later (during the validation or while the run is running) would be imported without (full) validation.
		// They wait for the next start instead. A selection of its own (REST upload) is narrowed the same way (e.g. a selected row inactive now).
		// A failure here goes to the user who started the import (nothing is imported yet).
		final PInstanceId runSelectionId = isImportData() ? importSource.createSelectionOfNotImportedRecordsInMainSelection() : null;

		updateAndValidateImportRecords();

		if (!isImportData())
		{
			loggable.addLog("Validate only: no import scheduled");
			return; // SINGLE_PASS
		}

		scheduleNextBatch(true, runSelectionId, null, ImportRunTotals.ZERO, ImmutableSet.of());
		getResultCollector().chainContinues(ImportRunTotals.ZERO);
	}

	/**
	 * One import-only batch: (1) select the batch, (2) import it, then schedule the next one.
	 * No reset, no validation (done once at the start), no {@link #afterImport()} until the run is finished.
	 */
	private void runImportOnlyBatch()
	{
		if (!limit.isLimited())
		{
			// without a limit there is no key walk and no cursor, so the run would schedule the same main selection forever
			throw new AdempiereException("An import-only batch needs a limit");
		}

		final ImportSource<ImportRecordType> importSource = getImportSource();

		//
		// Step 1: select the batch
		final ImportRecordsSelection batchSelection;
		try
		{
			batchSelection = selectBatchWithRetry(importSource);
		}
		catch (final Exception ex)
		{
			stopRun(importSource, runParams.getRunTotals(), ex);
			return;
		}

		if (batchSelection.isEmpty())
		{
			finishImportOnlyRun(importSource);
			return;
		}

		//
		// Step 2: import the batch
		int countImportedRows;
		Set<Integer> unflaggedRecordIds = ImmutableSet.of();
		try
		{
			newImportRecordsExecutor().execute(retrieveRecordsToImport());
			logCurrentProgress(true);
			countImportedRows = importSource.countImportedRecordsInBatchSelection();
		}
		catch (final Exception ex)
		{
			unflaggedRecordIds = flagFailedBatch(importSource, ex);
			countImportedRows = countImportedRecordsInBatchSelectionOrZero(importSource);
		}

		final ImportRunTotals newRunTotals = addBatchToRunTotals(countImportedRows, unflaggedRecordIds);

		//
		// Schedule the next batch; the cursor comes from step 1 (in memory), so it also moves past rows that could not be flagged
		final ImportBatchCursor nextCursor;
		try
		{
			nextCursor = importSource.getBatchEndCursor()
					.orElseThrow(() -> new AdempiereException("No batch end cursor for a non-empty batch"));
		}
		catch (final Exception ex)
		{
			stopRun(importSource, newRunTotals, ex);
			return;
		}
		scheduleNextBatchOrStop(importSource, true, nextCursor, newRunTotals, runParams.getExcludedRecordIds());
	}

	/**
	 * The last import-only batch found no rows: run the code that belongs to the end of the import, once per run.
	 */
	private void finishImportOnlyRun(@NonNull final ImportSource<ImportRecordType> importSource)
	{
		try
		{
			afterImport();
			importSource.runSQLAfterAllImportForMainSelection();
		}
		catch (final Exception ex)
		{
			stopRun(importSource, runParams.getRunTotals(), ex);
			return;
		}

		loggable.addLog("Import run finished");
		// as in the validate-per-batch chain: the run is finished even if counting its failed rows fails (shown as unknown)
		getResultCollector().chainFinished(runParams.getRunTotals(), countOrMinusOne(importSource::countErrorRecordsInMainSelection));
	}

	/**
	 * One batch of a run that validates per batch (no import-only support, e.g. business partners): (1) select the batch, (2) reset, validate and import it,
	 * then schedule the next one if the batch made progress.
	 */
	private void runValidateAndImportBatch()
	{
		final ImportSource<ImportRecordType> importSource = getImportSource();

		//
		// Step 1: select the batch (excluding the rows of earlier failed batches that could not be flagged)
		final ImportRecordsSelection batchSelection;
		try
		{
			batchSelection = selectBatchWithRetry(importSource);
		}
		catch (final Exception ex)
		{
			stopRun(importSource, runParams.getRunTotals(), ex);
			return;
		}

		if (batchSelection.isEmpty())
		{
			loggable.addLog("No more records to import");
			getResultCollector().chainFinished(runParams.getRunTotals(), countOrMinusOne(importSource::countErrorRecordsInMainSelection));
			return;
		}

		final int countOpenBefore = importSource.getBatchRecordIds().size(); // all open by construction of the batch selection

		//
		// Step 2: reset, validate and import the batch
		int countOpenAfter = countOpenBefore;
		int countImportedRows;
		Set<Integer> unflaggedRecordIds = ImmutableSet.of();
		boolean batchFailed = false;
		try
		{
			importSource.resetStandardColumns();
			updateAndValidateImportRecords();
			importDataIfNeeded();
			countOpenAfter = importSource.countOpenRecordsInBatchSelection();
			countImportedRows = importSource.countImportedRecordsInBatchSelection();
		}
		catch (final Exception ex)
		{
			batchFailed = true;
			unflaggedRecordIds = flagFailedBatch(importSource, ex);
			countImportedRows = countImportedRecordsInBatchSelectionOrZero(importSource);
		}

		final ImportRunTotals newRunTotals = addBatchToRunTotals(countImportedRows, unflaggedRecordIds);

		//
		// Continue only if the batch moved rows out of 'N' (imported or flagged) or excluded rows, so the run always ends
		if (!isImportData())
		{
			loggable.addLog("Validate only: no further batch");
			getResultCollector().chainFinished(newRunTotals, countOrMinusOne(importSource::countErrorRecordsInMainSelection));
		}
		// NOTE: rows that a successful batch leaves open (neither imported nor flagged) are selected again by the next batch;
		// if a whole batch consists of such rows, there is no progress and the run ends here (it never loops)
		else if (batchFailed || countOpenAfter < countOpenBefore || !unflaggedRecordIds.isEmpty())
		{
			final ImmutableSet<Integer> nextExcludedRecordIds = ImmutableSet.<Integer>builder()
					.addAll(runParams.getExcludedRecordIds())
					.addAll(unflaggedRecordIds)
					.build();
			scheduleNextBatchOrStop(importSource, false, null, newRunTotals, nextExcludedRecordIds);
		}
		else
		{
			loggable.addLog("No row of the batch was imported or flagged: import done");
			getResultCollector().chainFinished(newRunTotals, countOrMinusOne(importSource::countErrorRecordsInMainSelection));
		}
	}

	/**
	 * Today's single pass: validate and import the whole selection now.
	 */
	private void runSinglePass()
	{
		final ImportSource<ImportRecordType> importSource = getImportSource();
		if (importSource.isEmpty())
		{
			loggable.addLog("No more records no import");
			return;
		}

		importSource.resetStandardColumns();
		updateAndValidateImportRecords();
		importDataIfNeeded();
		loggable.addLog("Import done");
	}

	/**
	 * Step 1 of a batch: select its rows. Up to 1 attempt + 3 retries, all on the same source (same cursor, same exclusions),
	 * so that a transient failure neither skips nor repeats rows.
	 *
	 * @throws RuntimeException the error of the last attempt, if every attempt failed
	 */
	private ImportRecordsSelection selectBatchWithRetry(@NonNull final ImportSource<ImportRecordType> importSource)
	{
		for (int attempt = 1; ; attempt++)
		{
			try
			{
				return importSource.getSelection();
			}
			catch (final RuntimeException ex)
			{
				final int maxAttempts = BATCH_SELECTION_RETRY_PAUSES.size() + 1;
				logger.warn("Selecting the import batch failed (attempt {} of {})", attempt, maxAttempts, ex);
				loggable.addLog("Selecting the import batch failed (attempt " + attempt + " of " + maxAttempts + "): " + AdempiereException.extractMessage(ex));
				if (attempt >= maxAttempts)
				{
					throw ex;
				}
				pauseBeforeBatchSelectionRetry(BATCH_SELECTION_RETRY_PAUSES.get(attempt - 1));
			}
		}
	}

	@VisibleForTesting
	protected void pauseBeforeBatchSelectionRetry(@NonNull final Duration pause)
	{
		try
		{
			Thread.sleep(pause.toMillis());
		}
		catch (final InterruptedException ex)
		{
			Thread.currentThread().interrupt();
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}

	/**
	 * Step 2 of a batch failed: flag the batch's rows that are not imported as errors, in a new transaction.
	 * If that fails, retry once with a generic message (the real error might be what makes the flagging fail).
	 *
	 * @return the IDs of the batch's rows that are still open because they could not be flagged; empty if the flagging worked
	 */
	private Set<Integer> flagFailedBatch(@NonNull final ImportSource<ImportRecordType> importSource, @NonNull final Exception batchError)
	{
		logger.warn("Import batch failed; flagging its rows that are not imported", batchError);
		loggable.addLog("Import batch failed: " + AdempiereException.extractMessage(batchError));

		// NOTE: no extra AD_Issue here, the flagging writes one (markAsError)
		try
		{
			trxManager.runInNewTrx(() -> importSource.markNotImportedRecordsOfBatchAsError(batchError));
			return ImmutableSet.of();
		}
		catch (final Exception flaggingError)
		{
			logger.warn("Flagging the rows of the failed import batch failed; retrying with a generic message", flaggingError);
		}

		try
		{
			trxManager.runInNewTrx(() -> importSource.markNotImportedRecordsOfBatchAsError(new AdempiereException(MSG_BatchImportFailed)));
			return ImmutableSet.of();
		}
		catch (final Exception flaggingError)
		{
			logger.warn("Flagging the rows of the failed import batch failed again; they stay open", flaggingError);
		}

		try
		{
			errorManager.createIssue(batchError);
		}
		catch (final Exception issueError)
		{
			logger.warn("Failed creating the AD_Issue for the failed import batch", issueError);
		}

		Set<Integer> unflaggedRecordIds;
		try
		{
			unflaggedRecordIds = ImmutableSet.copyOf(importSource.retrieveOpenRecordIdsInBatchSelection());
		}
		catch (final Exception countError)
		{
			logger.warn("Failed retrieving the open rows of the failed import batch; assuming all its rows are still open", countError);
			unflaggedRecordIds = ImmutableSet.copyOf(importSource.getBatchRecordIds());
		}

		loggable.addLog(unflaggedRecordIds.size() + " rows of the failed import batch could not be flagged and are still open");
		return unflaggedRecordIds;
	}

	private ImportRunTotals addBatchToRunTotals(final int countImportedRows, @NonNull final Set<Integer> unflaggedRecordIds)
	{
		final ImportProcessResultCollector resultCollector = getResultCollector();
		return runParams.getRunTotals().add(
				countImportedRows,
				resultCollector.getCountInsertsIntoTargetTable(),
				resultCollector.getCountUpdatesIntoTargetTable(),
				unflaggedRecordIds.size());
	}

	private int countImportedRecordsInBatchSelectionOrZero(@NonNull final ImportSource<?> importSource)
	{
		try
		{
			return importSource.countImportedRecordsInBatchSelection();
		}
		catch (final Exception ex)
		{
			logger.warn("Failed counting the imported rows of the batch; assuming 0", ex);
			return 0;
		}
	}

	private int countOrMinusOne(@NonNull final IntSupplier counter)
	{
		try
		{
			return counter.getAsInt();
		}
		catch (final Exception ex)
		{
			logger.warn("Failed counting the import rows of the run", ex);
			return -1;
		}
	}

	private void scheduleNextBatchOrStop(
			@NonNull final ImportSource<ImportRecordType> importSource,
			final boolean nextImportOnly,
			@Nullable final ImportBatchCursor nextCursor,
			@NonNull final ImportRunTotals newRunTotals,
			@NonNull final ImmutableSet<Integer> nextExcludedRecordIds)
	{
		try
		{
			scheduleNextBatch(nextImportOnly, importSource.getMainSelectionId(), nextCursor, newRunTotals, nextExcludedRecordIds);
		}
		catch (final Exception ex)
		{
			stopRun(importSource, newRunTotals, ex);
			return;
		}
		getResultCollector().chainContinues(newRunTotals);
	}

	/**
	 * The run cannot go on (its next batch cannot be selected or scheduled, or the end of the run failed).
	 * <p>
	 * NOTE: {@link #afterImport()} is not called for a stopped run; whatever it does for the run's rows is done when a later start of the import finishes.
	 */
	private void stopRun(
			@NonNull final ImportSource<ImportRecordType> importSource,
			@NonNull final ImportRunTotals totals,
			@NonNull final Exception error)
	{
		logger.warn("Import run stopped", error);
		loggable.addLog("Import run stopped: " + AdempiereException.extractMessage(error));

		try
		{
			errorManager.createIssue(error);
		}
		catch (final Exception issueError)
		{
			logger.warn("Failed creating the AD_Issue for the stopped import run", issueError);
		}

		getResultCollector().chainStopped(
				totals,
				countOrMinusOne(importSource::countErrorRecordsInMainSelection),
				countOrMinusOne(importSource::countOpenRecordsInMainSelection),
				AdempiereException.extractMessage(error));
	}

	private void scheduleNextBatch(
			final boolean nextImportOnly,
			@Nullable final PInstanceId selectionId,
			@Nullable final ImportBatchCursor nextCursor,
			@NonNull final ImportRunTotals nextRunTotals,
			@NonNull final ImmutableSet<Integer> nextExcludedRecordIds)
	{
		asyncImportScheduler.schedule(ImportRecordsRequest.builder()
				.importTableName(getImportTableName())
				.clientId(getClientId())
				.selectionId(selectionId)
				.notifyUserId(notifyUserId)
				.limit(limit)
				.completeDocuments(isCompleteDocuments())
				.additionalParameters(ImportRunParams.builder()
						.importOnly(nextImportOnly)
						.batchCursor(nextCursor)
						.runTotals(nextRunTotals)
						.excludedRecordIds(nextExcludedRecordIds)
						.build()
						.toParams(getParameters()))
				.build());

		loggable.addLog("Scheduled next workpackage");
	}

	private void prepareBeforeImporting()
	{
		final ImportSource<ImportRecordType> importSource = getImportSource();

		if (isDeleteOldImported())
		{
			int countDeleted = importSource.deleteImportedRecordsOfMainSelection();
			getResultCollector().setCountImportRecordsDeleted(countDeleted);
		}

		importSource.clearErrorsForMainSelection();
	}

	@Override
	public final int deleteImportRecords(@NonNull final ImportDataDeleteRequest request)
	{
		return getImportSource().deleteImportRecords(request);
	}

	/**
	 * @return a map of ImportTable_ColumnName to DefaultValue, to be used when the value is null
	 */
	protected Map<String, Object> getImportTableDefaultValues()
	{
		return ImmutableMap.of();
	}

	private void updateAndValidateImportRecords()
	{
		ModelValidationEngine.get().fireImportValidate(this, null, null, IImportInterceptor.TIMING_BEFORE_VALIDATE);
		trxManager.runInNewTrx(this::updateAndValidateImportRecordsImpl);
		ModelValidationEngine.get().fireImportValidate(this, null, null, IImportInterceptor.TIMING_AFTER_VALIDATE);
		loggable.addLog("Records were updated and validated - " + resultCollector.toResult().getSummary());
	}

	/**
	 * Prepare data import: fill missing fields (if possible) and validate the records.
	 */
	protected abstract void updateAndValidateImportRecordsImpl();

	protected abstract ImportGroupKey extractImportGroupKey(final ImportRecordType importRecord);

	/**
	 * Actual data import.
	 */
	private void importDataIfNeeded()
	{
		if (!isImportData())
		{
			loggable.addLog("Skip importing the data");
			return;
		}

		//
		// Actual import (allow the method to manage the transaction)
		newImportRecordsExecutor().execute(retrieveRecordsToImport());
		logCurrentProgress(true);

		//
		// run whatever after import code
		afterImport();

		//
		getImportSource().runSQLAfterAllImport();

	}

	private ITrxItemProcessorExecutor<ImportRecordType, Void> newImportRecordsExecutor()
	{
		final IMutable<Object> stateHolder = new Mutable<>();
		final Mutable<ImportGroup<ImportGroupKey, ImportRecordType>> currentImportGroupHolder = new Mutable<>();

		return trxItemProcessorExecutorService
				.<ImportRecordType, Void>createExecutor()
				.setOnItemErrorPolicy(OnItemErrorPolicy.CancelChunkAndRollBack)
				.setExceptionHandler(new FailTrxItemExceptionHandler()
				{
					@Override
					public void onCompleteChunkError(final Throwable ex)
					{
						// do nothing.
						// the error will be handled in the "afterCompleteChunkError" method
					}

					@Override
					public void afterCompleteChunkError(final Throwable ex)
					{
						final ImportGroup<ImportGroupKey, ImportRecordType> currentGroup = currentImportGroupHolder.getValueNotNull();
						onImportError(currentGroup, ex);
					}
				})
				.setProcessor(new TrxItemChunkProcessorAdapter<ImportRecordType, Void>()
				{
					@Override
					public void newChunk(final ImportRecordType importRecord)
					{
						final ImportGroupKey groupKey = extractImportGroupKey(importRecord);
						currentImportGroupHolder.setValue(ImportGroup.newInstance(groupKey));
					}

					@Override
					public boolean isSameChunk(final ImportRecordType importRecord)
					{
						final ImportGroup<ImportGroupKey, ImportRecordType> currentGroup = currentImportGroupHolder.getValueNotNull();
						final ImportGroupKey groupKey = extractImportGroupKey(importRecord);
						return Objects.equals(currentGroup.getGroupKey(), groupKey);
					}

					@Override
					public void process(final ImportRecordType importRecord)
					{
						final ImportGroup<ImportGroupKey, ImportRecordType> currentGroup = currentImportGroupHolder.getValueNotNull();
						currentGroup.addImportRecord(importRecord);
					}

					@Override
					public void completeChunk()
					{
						final ImportGroup<ImportGroupKey, ImportRecordType> currentGroup = currentImportGroupHolder.getValueNotNull();
						importGroup(currentGroup, stateHolder);
					}
				})
				.build();
	}

	@VisibleForTesting
	protected Iterator<ImportRecordType> retrieveRecordsToImport()
	{
		final ImportSource<ImportRecordType> importSource = getImportSource();
		return importSource.retrieveRecordsToImport();
	}

	private void importGroup(
			@NonNull final ImportGroup<ImportGroupKey, ImportRecordType> importGroup,
			@NonNull final IMutable<Object> stateHolder)
	{
		// shall not happen
		if (importGroup.isEmpty())
		{
			logger.warn("Skip importing empty group: {}", importGroup);
			return;
		}

		final ImportProcessResultCollector overallResultCollector = getResultCollector();
		try
		{
			overallResultCollector.addCountImportRecordsConsidered(importGroup.size());

			final ImportGroupResult importGroupResult = importRecords(
					importGroup.getGroupKey(),
					importGroup.getImportRecords(),
					stateHolder);

			onImportSuccess(importGroup);

			overallResultCollector.addInsertsIntoTargetTable(importGroupResult.getCountInserted());
			overallResultCollector.addUpdatesIntoTargetTable(importGroupResult.getCountUpdated());
		}
		catch (Exception ex)
		{
			throw AdempiereException.wrapIfNeeded(ex);
		}
		finally
		{
			logCurrentProgress(false);
		}
	}

	protected abstract String getImportOrderBySql();

	protected abstract ImportGroupResult importRecords(
			final ImportGroupKey groupKey,
			final List<ImportRecordType> importRecords,
			final IMutable<Object> stateHolder) throws Exception;

	private void onImportSuccess(@NonNull final ImportGroup<ImportGroupKey, ImportRecordType> importGroup)
	{
		final ImportSource<ImportRecordType> importSource = getImportSource();

		final ImmutableList<ImportRecordType> importRecords = importGroup.getImportRecords();
		for (final ImportRecordType importRecord : importRecords)
		{
			markImported(importRecord);
		}

		// run after markImported because we need the recordId saved
		for (final ImportRecordType importRecord : importRecords)
		{
			importSource.runSQLAfterRowImport(importRecord);
		}
	}

	protected void markImported(final ImportRecordType importRecord)
	{
		InterfaceWrapperHelper.setValue(importRecord, ImportTableDescriptor.COLUMNNAME_I_IsImported, ImportStatus.IMPORTED.getCode());
		InterfaceWrapperHelper.setValue(importRecord, ImportTableDescriptor.COLUMNNAME_Processed, true);
		InterfaceWrapperHelper.setValue(importRecord, ImportTableDescriptor.COLUMNNAME_Processing, false);
		InterfaceWrapperHelper.save(importRecord);
	}

	protected void afterImport()
	{
	}

	private void onImportError(
			@NonNull final ImportGroup<ImportGroupKey, ImportRecordType> importGroup,
			@NonNull final Throwable exception)
	{
		final ImportSource<ImportRecordType> importSource = getImportSource();
		final ActualImportRecordsResult.Error error = importSource.markAsError(importGroup.getImportRecordIds(), exception);

		importGroup.markImportRecordsAsStale(); // just in case some BL wants to get values from it
		getResultCollector().actualImportError(error);

	}

	private void logCurrentProgress(boolean force)
	{
		final int countImportRecordsConsidered = getResultCollector().getCountImportRecordsConsidered();
		if (force
				|| (countImportRecordsConsidered - countImportRecordsConsideredLastLogged) >= LOG_PROGRESS_EACH_N_ROWS)
		{
			loggable.addLog("Progress: " + getResultCollector().toResult().getSummary());
			loggable.flush();
			countImportRecordsConsideredLastLogged = countImportRecordsConsidered;
		}
	}
}
