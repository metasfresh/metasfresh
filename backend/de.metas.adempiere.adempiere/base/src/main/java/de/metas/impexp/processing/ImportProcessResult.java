package de.metas.impexp.processing;

import de.metas.impexp.ActualImportRecordsResult;
import de.metas.impexp.ValidateImportRecordsResult;
import de.metas.util.Check;
import de.metas.util.StringUtils;
import lombok.EqualsAndHashCode;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.OptionalInt;

/**
 * The result of an {@link IImportProcess} execution.
 *
 * @author tsa
 */
@Value
public class ImportProcessResult
{
	public static ImportProcessResultCollector newCollector(@NonNull final String targetTableName)
	{
		return new ImportProcessResultCollector(targetTableName);
	}

	@NonNull Instant importStartTime;
	@NonNull Instant importEndTime;
	@NonNull ValidateImportRecordsResult importRecordsValidation;
	@NonNull ActualImportRecordsResult actualImport;

	//
	// Chained (batched) runs
	@NonNull ImportRunState runState;
	/** totals of the run so far, including this execution; {@code null} for {@link ImportRunState#SINGLE_PASS} */
	@Nullable ImportRunTotals runTotals;
	/** import rows of the run flagged as error, counted at its end ({@link ImportRunState#CHAIN_FINISHED} / {@link ImportRunState#CHAIN_STOPPED}); -1 if the count failed */
	int countFailedImportRecordsInRun;
	/** import rows of the run still open when it stopped ({@link ImportRunState#CHAIN_STOPPED}); -1 if the count failed */
	int countOpenImportRecordsInRun;
	/** the error that stopped the run ({@link ImportRunState#CHAIN_STOPPED}) */
	@Nullable String runStopError;

	private ImportProcessResult(@NonNull final ImportProcessResultCollector collector)
	{
		this.importStartTime = collector.importStartTime;
		this.importEndTime = Instant.now();

		this.runState = collector.runState;
		this.runTotals = collector.runTotals;
		this.countFailedImportRecordsInRun = collector.countFailedImportRecordsInRun;
		this.countOpenImportRecordsInRun = collector.countOpenImportRecordsInRun;
		this.runStopError = collector.runStopError;

		this.importRecordsValidation = ValidateImportRecordsResult.builder()
				.importTableName(collector.importTableName)
				.countImportRecordsDeleted(collector.countImportRecordsDeleted.toIntOr(0))
				.countImportRecordsWithValidationErrors(collector.countImportRecordsWithValidationErrors.toOptionalInt())
				.build();

		this.actualImport = ActualImportRecordsResult.builder()
				.targetTableName(collector.targetTableName)
				.importTableName(collector.importTableName)
				.countImportRecordsConsidered(collector.countImportRecordsConsidered.toOptionalInt())
				.countInsertsIntoTargetTable(collector.countInsertsIntoTargetTable.toOptionalInt())
				.countUpdatesIntoTargetTable(collector.countUpdatesIntoTargetTable.toOptionalInt())
				.errors(collector.actualImportErrors)
				.build();
	}

	public String getSummary()
	{
		final StringBuilder sb = new StringBuilder();
		sb.append("Took ").append(getDuration());
		if (runState != ImportRunState.SINGLE_PASS)
		{
			sb.append("; ").append(runState).append(", run totals: ").append(runTotals);
			if (runStopError != null)
			{
				sb.append(", stop error: ").append(runStopError);
			}
		}

		final Duration durationPerRecord = getDurationPerRecord();
		if (durationPerRecord != null)
		{
			sb.append(" (").append(durationPerRecord).append("/record)");
		}

		final String validationSummary = StringUtils.trimBlankToNull(importRecordsValidation.getSummary());
		if (validationSummary != null)
		{
			if (sb.length() > 0) {sb.append("; ");}
			sb.append(validationSummary);
		}

		final String actualImportSummary = StringUtils.trimBlankToNull(actualImport.getSummary());
		if (actualImportSummary != null)
		{
			if (sb.length() > 0) {sb.append("; ");}
			sb.append(actualImportSummary);
		}

		return sb.toString();
	}

	public Duration getDuration()
	{
		return Duration.between(getImportStartTime(), getImportEndTime());
	}

	@Nullable
	private Duration getDurationPerRecord()
	{
		final int recordsCount = actualImport.getCountImportRecordsConsidered().orElse(0);
		if (recordsCount <= 0)
		{
			return null;
		}
		else
		{
			return getDuration().dividedBy(recordsCount);
		}
	}

	//
	//
	//
	//
	//

	@ToString
	public static class ImportProcessResultCollector
	{
		@NonNull private final Instant importStartTime;

		//
		// Records cleanup before validation+import
		@NonNull private final Counter countImportRecordsDeleted = new Counter();

		//
		// Mass validation
		@NonNull private final Counter countImportRecordsWithValidationErrors = new Counter();

		//
		// Actual data import
		@NonNull private String importTableName;
		@NonNull private final String targetTableName;
		@NonNull private final Counter countImportRecordsConsidered = new Counter();
		/**
		 * target table name, where the records were imported (e.g. C_BPartner)
		 */
		@NonNull private final Counter countInsertsIntoTargetTable = new Counter();
		@NonNull private final Counter countUpdatesIntoTargetTable = new Counter();
		@NonNull private final ArrayList<ActualImportRecordsResult.Error> actualImportErrors = new ArrayList<>();

		//
		// Chained (batched) runs
		@NonNull private ImportRunState runState = ImportRunState.SINGLE_PASS;
		@Nullable private ImportRunTotals runTotals;
		private int countFailedImportRecordsInRun = 0;
		private int countOpenImportRecordsInRun = 0;
		@Nullable private String runStopError;

		private ImportProcessResultCollector(@NonNull final String targetTableName)
		{
			this.targetTableName = targetTableName;
			this.importStartTime = Instant.now();
		}

		public ImportProcessResult toResult()
		{
			return new ImportProcessResult(this);
		}

		public ImportProcessResultCollector importTableName(@NonNull final String importTableName)
		{
			this.importTableName = importTableName;
			return this;
		}

		public void setCountImportRecordsDeleted(final int countImportRecordsDeleted)
		{
			Check.assumeGreaterOrEqualToZero(countImportRecordsDeleted, "countImportRecordsDeleted");
			this.countImportRecordsDeleted.set(countImportRecordsDeleted);
		}

		public void setCountImportRecordsWithValidationErrors(final int count)
		{
			Check.assumeGreaterOrEqualToZero(count, "count");
			this.countImportRecordsWithValidationErrors.set(count);
		}

		public void addCountImportRecordsConsidered(final int count)
		{
			countImportRecordsConsidered.add(count);
		}

		public int getCountImportRecordsConsidered() {return countImportRecordsConsidered.toIntOr(0);}

		public void addInsertsIntoTargetTable(final int count)
		{
			countInsertsIntoTargetTable.add(count);
		}

		public void addUpdatesIntoTargetTable(final int count)
		{
			countUpdatesIntoTargetTable.add(count);
		}

		public void actualImportError(@NonNull final ActualImportRecordsResult.Error error)
		{
			actualImportErrors.add(error);
		}

		public int getCountInsertsIntoTargetTable() {return countInsertsIntoTargetTable.toIntOr(0);}

		public int getCountUpdatesIntoTargetTable() {return countUpdatesIntoTargetTable.toIntOr(0);}

		public void chainContinues(@NonNull final ImportRunTotals runTotals)
		{
			this.runState = ImportRunState.CHAIN_CONTINUES;
			this.runTotals = runTotals;
		}

		public void chainFinished(@NonNull final ImportRunTotals runTotals, final int countFailedImportRecordsInRun)
		{
			this.runState = ImportRunState.CHAIN_FINISHED;
			this.runTotals = runTotals;
			this.countFailedImportRecordsInRun = countFailedImportRecordsInRun;
		}

		public void chainStopped(
				@NonNull final ImportRunTotals runTotals,
				final int countFailedImportRecordsInRun,
				final int countOpenImportRecordsInRun,
				@NonNull final String runStopError)
		{
			this.runState = ImportRunState.CHAIN_STOPPED;
			this.runTotals = runTotals;
			this.countFailedImportRecordsInRun = countFailedImportRecordsInRun;
			this.countOpenImportRecordsInRun = countOpenImportRecordsInRun;
			this.runStopError = runStopError;
		}
	}

	@EqualsAndHashCode
	private static final class Counter
	{
		private boolean unknownValue;
		private int value = 0;

		@Override
		public String toString()
		{
			return unknownValue ? "N/A" : String.valueOf(value);
		}

		public void set(final int value)
		{
			if (value < 0)
			{
				throw new AdempiereException("value shall NOT be negative: " + value);
			}
			this.value = value;
			this.unknownValue = false;
		}

		public void add(final int valueToAdd)
		{
			Check.assumeGreaterOrEqualToZero(valueToAdd, "valueToAdd");
			set(this.value + valueToAdd);
		}

		public OptionalInt toOptionalInt() {return unknownValue ? OptionalInt.empty() : OptionalInt.of(value);}

		public int toIntOr(final int defaultValue) {return unknownValue ? defaultValue : value;}
	}
}
