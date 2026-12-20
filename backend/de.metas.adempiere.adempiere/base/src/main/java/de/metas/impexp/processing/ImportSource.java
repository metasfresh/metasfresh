package de.metas.impexp.processing;

import de.metas.impexp.ActualImportRecordsResult;
import de.metas.process.PInstanceId;
import lombok.NonNull;

import java.util.Iterator;
import java.util.Optional;
import java.util.Set;

public interface ImportSource<ImportRecordType>
{
	String getTableName();

	String getKeyColumnName();

	boolean isEmpty();

	ImportRecordsSelection getSelection();

	int deleteImportedRecordsOfMainSelection();

	int deleteImportRecords(@NonNull ImportDataDeleteRequest request);

	void clearErrorsForMainSelection();

	/**
	 * Reset standard columns (Client, Org, IsActive, Created/Updated).
	 * <p>
	 * Called before starting to validate.
	 */
	void resetStandardColumns();

	Iterator<ImportRecordType> retrieveRecordsToImport();

	void runSQLAfterRowImport(ImportRecordType importRecord);

	void runSQLAfterAllImport();

	PInstanceId getMainSelectionId();

	ActualImportRecordsResult.Error markAsError(@NonNull Set<Integer> importRecordIds, @NonNull Throwable exception);

	// Batch support. Only SqlImportSource implements these.

	/** @return the position after the last record of the current batch (import-only key walk), without querying */
	default Optional<ImportBatchCursor> getBatchEndCursor() {throw new UnsupportedOperationException("getBatchEndCursor not supported by " + getClass());}

	/** @return the IDs of the records of the current batch, as selected, without querying */
	default Set<Integer> getBatchRecordIds() {throw new UnsupportedOperationException("getBatchRecordIds not supported by " + getClass());}

	/** @return open (not imported, not errored) and active records of the current batch selection */
	default int countOpenRecordsInBatchSelection() {throw new UnsupportedOperationException("countOpenRecordsInBatchSelection not supported by " + getClass());}

	/** @return the IDs of the open (not imported, not errored) and active records of the current batch selection */
	default Set<Integer> retrieveOpenRecordIdsInBatchSelection() {throw new UnsupportedOperationException("retrieveOpenRecordIdsInBatchSelection not supported by " + getClass());}

	/** @return records of the current batch selection with I_IsImported='Y' */
	default int countImportedRecordsInBatchSelection() {throw new UnsupportedOperationException("countImportedRecordsInBatchSelection not supported by " + getClass());}

	/** @return active records of the main selection with I_IsImported='E' */
	default int countErrorRecordsInMainSelection() {throw new UnsupportedOperationException("countErrorRecordsInMainSelection not supported by " + getClass());}

	/** @return open and active records of the main selection */
	default int countOpenRecordsInMainSelection() {throw new UnsupportedOperationException("countOpenRecordsInMainSelection not supported by " + getClass());}

	/** Marks the records of the current batch that are still not imported as errors */
	default void markNotImportedRecordsOfBatchAsError(@NonNull final Throwable exception) {throw new UnsupportedOperationException("markNotImportedRecordsOfBatchAsError not supported by " + getClass());}

	/**
	 * Pins the rows of an import run: a new selection of the records of the main selection that are not imported (open or flagged with an error) now.
	 * Rows that become open or active later (inserted or re-activated while the run is running) are not part of it.
	 *
	 * @return the ID of the new selection
	 */
	default PInstanceId createSelectionOfNotImportedRecordsInMainSelection() {throw new UnsupportedOperationException("createSelectionOfNotImportedRecordsInMainSelection not supported by " + getClass());}

	/** Like {@link #runSQLAfterAllImport()}, but over the whole main selection instead of the current batch */
	default void runSQLAfterAllImportForMainSelection() {throw new UnsupportedOperationException("runSQLAfterAllImportForMainSelection not supported by " + getClass());}
}
