package de.metas.impexp.processing;

import de.metas.impexp.ActualImportRecordsResult;
import de.metas.process.PInstanceId;
import org.junit.jupiter.api.Test;

import java.util.Iterator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImportSourceDefaultsTest
{
	/** Minimal implementation, like the anonymous ones in other modules: only the abstract methods */
	private static final ImportSource<Object> MINIMAL = new ImportSource<Object>()
	{
		@Override public String getTableName() {return "T";}
		@Override public String getKeyColumnName() {return "T_ID";}
		@Override public boolean isEmpty() {return true;}
		@Override public ImportRecordsSelection getSelection() {return null;}
		@Override public int deleteImportedRecordsOfMainSelection() {return 0;}
		@Override public int deleteImportRecords(final ImportDataDeleteRequest request) {return 0;}
		@Override public void clearErrorsForMainSelection() {}
		@Override public void resetStandardColumns() {}
		@Override public Iterator<Object> retrieveRecordsToImport() {return null;}
		@Override public void runSQLAfterRowImport(final Object importRecord) {}
		@Override public void runSQLAfterAllImport() {}
		@Override public PInstanceId getMainSelectionId() {return null;}
		@Override public ActualImportRecordsResult.Error markAsError(final Set<Integer> importRecordIds, final Throwable exception) {return null;}
	};

	@Test
	void newMethods_areDefaultMethodsThrowingUnsupportedOperation()
	{
		assertThatThrownBy(MINIMAL::getBatchEndCursor).isInstanceOf(UnsupportedOperationException.class).hasMessageContaining("getBatchEndCursor not supported by");
		assertThatThrownBy(MINIMAL::getBatchRecordIds).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::countOpenRecordsInBatchSelection).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::countImportedRecordsInBatchSelection).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::retrieveOpenRecordIdsInBatchSelection).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::countErrorRecordsInMainSelection).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::countOpenRecordsInMainSelection).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(() -> MINIMAL.markNotImportedRecordsOfBatchAsError(new RuntimeException())).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::runSQLAfterAllImportForMainSelection).isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(MINIMAL::createSelectionOfNotImportedRecordsInMainSelection).isInstanceOf(UnsupportedOperationException.class);
	}
}
