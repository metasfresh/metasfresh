package de.metas.impexp.processing;

import lombok.Value;

/**
 * Totals accumulated over all batches of one import run.
 */
@Value
public class ImportRunTotals
{
	public static final ImportRunTotals ZERO = new ImportRunTotals(0, 0, 0, 0);

	int countImportedRows;
	int countInserted;
	int countUpdated;
	int countUnflaggedRows;

	public ImportRunTotals add(final int importedRows, final int inserted, final int updated, final int unflaggedRows)
	{
		return new ImportRunTotals(
				countImportedRows + importedRows,
				countInserted + inserted,
				countUpdated + updated,
				countUnflaggedRows + unflaggedRows);
	}
}
