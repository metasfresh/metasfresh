package de.metas.cucumber.stepdefs.data_import;

import com.google.common.collect.ImmutableSet;
import de.metas.impexp.ActualImportRecordsResult;
import de.metas.impexp.processing.ImportBatchCursor;
import de.metas.impexp.processing.ImportDataDeleteRequest;
import de.metas.impexp.processing.ImportRecordsSelection;
import de.metas.impexp.processing.ImportSource;
import de.metas.process.PInstanceId;
import de.metas.product.impexp.ProductImportProcess;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.IMutable;
import org.compiere.model.I_I_Product;

import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Product import process that can be told to fail chosen rows or chosen background batches. It is registered by the
 * steps of {@link ProductImportTestDouble_StepDef}, which also undo the registration at the end of the scenario.
 * <p>
 * Counting:
 * <ul>
 * <li><b>batch number</b>: a static counter, incremented in {@link #createInputSource()} when the process runs with
 * {@code ImportOnly=true}. There is one process instance per import work package and it creates its source once, so
 * this is the number of the import-only batch. The instance that starts the run ({@code ImportOnly=false}) is not
 * counted.</li>
 * <li><b>selection attempt</b>: a call of {@link ImportSource#getSelection()} on the source of that batch.</li>
 * <li><b>flagging call</b>: a call of {@link ImportSource#markNotImportedRecordsOfBatchAsError(Throwable)} on the source of
 * that batch (the flagging of a failed batch and its retry with the generic message are two calls).</li>
 * </ul>
 * It can also run an action before an import-only batch selects its rows (e.g. a load into the import table while the run
 * is running), see {@link #beforeBatch(int, Runnable)}.
 */
public class TestDoubleProductImportProcess extends ProductImportProcess
{
	private static final String PARAM_ImportOnly = "ImportOnly";

	private static final AtomicInteger batchCounter = new AtomicInteger(0);
	private static volatile Set<String> valuesToFail = ImmutableSet.of();
	private static final Set<Integer> wholeBatchesToFail = ConcurrentHashMap.newKeySet();
	private static final Map<Integer, Integer> failingSelectionAttemptsByBatch = new ConcurrentHashMap<>();
	private static final Map<Integer, Integer> failingFlaggingCallsByBatch = new ConcurrentHashMap<>();
	private static final Map<Integer, Runnable> actionsBeforeBatch = new ConcurrentHashMap<>();

	private int batchNo = 0;

	public static void failImportForValues(@NonNull final Set<String> values)
	{
		valuesToFail = ImmutableSet.copyOf(values);
	}

	public static void failWholeBatch(final int batchNo)
	{
		wholeBatchesToFail.add(batchNo);
	}

	/** @param failingAttempts how many {@code getSelection()} calls fail, {@link Integer#MAX_VALUE} = every attempt */
	public static void failBatchSelection(final int batchNo, final int failingAttempts)
	{
		failingSelectionAttemptsByBatch.put(batchNo, failingAttempts);
	}

	/** @param failingCalls how many flagging calls fail, {@link Integer#MAX_VALUE} = every call */
	public static void failFlagging(final int batchNo, final int failingCalls)
	{
		failingFlaggingCallsByBatch.put(batchNo, failingCalls);
	}

	/** @param action runs in the work package of the given import-only batch, before the batch selects its rows */
	public static void beforeBatch(final int batchNo, @NonNull final Runnable action)
	{
		actionsBeforeBatch.merge(batchNo, action, (first, second) -> () -> {
			first.run();
			second.run();
		});
	}

	/** Zeroes the batch counter and drops all configured failures and actions. */
	public static void reset()
	{
		batchCounter.set(0);
		valuesToFail = ImmutableSet.of();
		wholeBatchesToFail.clear();
		failingSelectionAttemptsByBatch.clear();
		failingFlaggingCallsByBatch.clear();
		actionsBeforeBatch.clear();
	}

	@Override
	protected ImportSource<I_I_Product> createInputSource()
	{
		final ImportSource<I_I_Product> source = super.createInputSource();
		if (!getParameters().getParameterAsBool(PARAM_ImportOnly))
		{
			return source;
		}

		batchNo = batchCounter.incrementAndGet();
		final Runnable actionBeforeBatch = actionsBeforeBatch.remove(batchNo);
		if (actionBeforeBatch != null)
		{
			actionBeforeBatch.run();
		}
		final int failingAttempts = failingSelectionAttemptsByBatch.getOrDefault(batchNo, 0);
		final int failingFlaggingCalls = failingFlaggingCallsByBatch.getOrDefault(batchNo, 0);
		if (failingAttempts == 0 && failingFlaggingCalls == 0)
		{
			return source;
		}
		return new FailingImportSource(batchNo, source, failingAttempts, failingFlaggingCalls);
	}

	@Override
	protected Iterator<I_I_Product> retrieveRecordsToImport()
	{
		if (batchNo > 0 && wholeBatchesToFail.contains(batchNo))
		{
			throw new AdempiereException("Simulated database error in batch " + batchNo);
		}
		return super.retrieveRecordsToImport();
	}

	@Override
	protected ImportRecordResult importRecord(
			final @NonNull IMutable<Object> state,
			final @NonNull I_I_Product importRecord,
			final boolean isInsertOnly)
	{
		if (valuesToFail.contains(importRecord.getValue()))
		{
			throw new AdempiereException("Simulated import failure for " + importRecord.getValue());
		}
		return super.importRecord(state, importRecord, isInsertOnly);
	}

	private static final class FailingImportSource implements ImportSource<I_I_Product>
	{
		private final int batchNo;
		private final ImportSource<I_I_Product> delegate;
		private final int failingSelectionAttempts;
		private final AtomicInteger selectionAttempts = new AtomicInteger(0);
		private final int failingFlaggingCalls;
		private final AtomicInteger flaggingCalls = new AtomicInteger(0);

		private FailingImportSource(
				final int batchNo,
				@NonNull final ImportSource<I_I_Product> delegate,
				final int failingSelectionAttempts,
				final int failingFlaggingCalls)
		{
			this.batchNo = batchNo;
			this.delegate = delegate;
			this.failingSelectionAttempts = failingSelectionAttempts;
			this.failingFlaggingCalls = failingFlaggingCalls;
		}

		@Override
		public ImportRecordsSelection getSelection()
		{
			if (selectionAttempts.incrementAndGet() <= failingSelectionAttempts)
			{
				throw new AdempiereException("Simulated selection error in batch " + batchNo);
			}
			return delegate.getSelection();
		}

		@Override
		public boolean isEmpty() {return getSelection().isEmpty();}

		@Override
		public String getTableName() {return delegate.getTableName();}

		@Override
		public String getKeyColumnName() {return delegate.getKeyColumnName();}

		@Override
		public int deleteImportedRecordsOfMainSelection() {return delegate.deleteImportedRecordsOfMainSelection();}

		@Override
		public int deleteImportRecords(@NonNull final ImportDataDeleteRequest request) {return delegate.deleteImportRecords(request);}

		@Override
		public void clearErrorsForMainSelection() {delegate.clearErrorsForMainSelection();}

		@Override
		public void resetStandardColumns() {delegate.resetStandardColumns();}

		@Override
		public Iterator<I_I_Product> retrieveRecordsToImport() {return delegate.retrieveRecordsToImport();}

		@Override
		public void runSQLAfterRowImport(final I_I_Product importRecord) {delegate.runSQLAfterRowImport(importRecord);}

		@Override
		public void runSQLAfterAllImport() {delegate.runSQLAfterAllImport();}

		@Override
		public PInstanceId getMainSelectionId() {return delegate.getMainSelectionId();}

		@Override
		public PInstanceId createSelectionOfNotImportedRecordsInMainSelection() {return delegate.createSelectionOfNotImportedRecordsInMainSelection();}

		@Override
		public ActualImportRecordsResult.Error markAsError(@NonNull final Set<Integer> importRecordIds, @NonNull final Throwable exception)
		{
			return delegate.markAsError(importRecordIds, exception);
		}

		@Override
		public Optional<ImportBatchCursor> getBatchEndCursor() {return delegate.getBatchEndCursor();}

		@Override
		public Set<Integer> getBatchRecordIds() {return delegate.getBatchRecordIds();}

		@Override
		public int countOpenRecordsInBatchSelection() {return delegate.countOpenRecordsInBatchSelection();}

		@Override
		public Set<Integer> retrieveOpenRecordIdsInBatchSelection() {return delegate.retrieveOpenRecordIdsInBatchSelection();}

		@Override
		public int countImportedRecordsInBatchSelection() {return delegate.countImportedRecordsInBatchSelection();}

		@Override
		public int countErrorRecordsInMainSelection() {return delegate.countErrorRecordsInMainSelection();}

		@Override
		public int countOpenRecordsInMainSelection() {return delegate.countOpenRecordsInMainSelection();}

		@Override
		public void markNotImportedRecordsOfBatchAsError(@NonNull final Throwable exception)
		{
			if (flaggingCalls.incrementAndGet() <= failingFlaggingCalls)
			{
				throw new AdempiereException("Simulated flagging error in batch " + batchNo);
			}
			delegate.markNotImportedRecordsOfBatchAsError(exception);
		}

		@Override
		public void runSQLAfterAllImportForMainSelection() {delegate.runSQLAfterAllImportForMainSelection();}
	}
}
