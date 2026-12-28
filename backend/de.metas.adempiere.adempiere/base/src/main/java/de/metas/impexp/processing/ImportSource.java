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

	/** @return the position after the last record of the current batch (import-only key walk), without querying */
	Optional<ImportBatchCursor> getBatchEndCursor();

	/** @return the IDs of the records of the current batch, as selected, without querying */
	Set<Integer> getBatchRecordIds();

	/** @return open (not imported, not errored) and active records of the current batch selection */
	int countOpenRecordsInBatchSelection();

	/** @return the IDs of the open (not imported, not errored) and active records of the current batch selection */
	Set<Integer> retrieveOpenRecordIdsInBatchSelection();

	/** @return records of the current batch selection with I_IsImported='Y' */
	int countImportedRecordsInBatchSelection();

	/** @return active records of the main selection with I_IsImported='E' */
	int countErrorRecordsInMainSelection();

	/** @return open and active records of the main selection */
	int countOpenRecordsInMainSelection();

	/** Marks the records of the current batch that are still not imported as errors */
	void markNotImportedRecordsOfBatchAsError(@NonNull Throwable exception);

	/**
	 * Pins the rows of an import run: a new selection of the records of the main selection that are not imported (open or flagged with an error) now.
	 * Rows that become open or active after it is taken (inserted or re-activated) are not part of it.
	 *
	 * @return the ID of the new selection
	 */
	PInstanceId createSelectionOfNotImportedRecordsInMainSelection();

	/** Like {@link #runSQLAfterAllImport()}, but over the whole main selection instead of the current batch */
	void runSQLAfterAllImportForMainSelection();
}
