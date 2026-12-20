package de.metas.impexp.processing;

import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.dao.impl.SqlQueryOrderBy;
import org.compiere.util.DB;

import java.util.Set;

/**
 * SQL of the batch selections of {@link SqlImportSource}. Kept apart so that the statements can be pinned in unit tests.
 */
@UtilityClass
class ImportBatchSql
{
	static final String OPEN_AND_ACTIVE = "COALESCE(I_IsImported,'N')='N' AND COALESCE(IsActive,'Y')='Y'";

	/** The order of the key walk; its expressions are those of the index of the import table */
	static String toKeyOrder(@NonNull final String key, @NonNull final String group)
	{
		return "AD_Org_ID, COALESCE(" + group + ",''), " + key;
	}

	/**
	 * Key walk of an import-only table: one batch of rows ordered by {@code (AD_Org_ID, COALESCE(group,''), key)}
	 * (the expressions of the index of the import table), extended by the further rows of the group of the last row,
	 * so that a group is never split between two batches.
	 * <p>
	 * Parameters: with a cursor {@code (AD_Org_ID, group, key)} first, then the limit.
	 * Result columns: key, AD_Org_ID, group.
	 */
	static String toKeyWalkSql(
			@NonNull final String table,
			@NonNull final String key,
			@NonNull final String group,
			@NonNull final ImportRecordsSelection mainSelection,
			final boolean withCursor)
	{
		final String groupExpr = "COALESCE(" + group + ",'')";
		final String keyOrder = toKeyOrder(key, group);

		return "WITH head AS (SELECT " + key + " AS id, AD_Org_ID AS org, " + groupExpr + " AS grp FROM " + table
				+ "\n WHERE " + ImportBatchSql.OPEN_AND_ACTIVE + " " + mainSelection.toSqlWhereClause(table)
				+ (withCursor ? "\n AND (" + keyOrder + ") > (?, ?, ?)" : "")
				+ "\n ORDER BY " + keyOrder + " LIMIT ?),"
				+ "\n last AS (SELECT org, grp, id FROM head ORDER BY org DESC, grp DESC, id DESC LIMIT 1)"
				+ "\n SELECT id, org, grp FROM head"
				+ "\n UNION ALL"
				+ "\n SELECT t." + key + ", t.AD_Org_ID, COALESCE(t." + group + ",'') FROM " + table + " t"
				+ " JOIN last ON t.AD_Org_ID=last.org AND COALESCE(t." + group + ",'')=last.grp AND t." + key + " > last.id"
				+ "\n WHERE COALESCE(t.I_IsImported,'N')='N' AND COALESCE(t.IsActive,'Y')='Y' " + mainSelection.toSqlWhereClause("t")
				+ "\n ORDER BY 2, 3, 1";
	}

	/**
	 * Fills a T_Selection with the rows of the main selection that are not imported (open or flagged with an error): the rows of an
	 * import-only run, taken once at its start, before its validation. The key walk takes only the open ones; the rows flagged by the validation are counted at the end of the run.
	 * <p>
	 * Parameter: AD_PInstance_ID of the new selection.
	 */
	static String toNotImportedSelectionSql(
			@NonNull final String table,
			@NonNull final String key,
			@NonNull final ImportRecordsSelection mainSelection)
	{
		return "INSERT INTO T_Selection (AD_PInstance_ID, T_Selection_ID) SELECT ?, " + key + " FROM " + table
				+ "\n WHERE COALESCE(I_IsImported,'N')<>'Y' " + mainSelection.toSqlWhereClause(table);
	}

	/**
	 * Fills a T_Selection with the first rows in import order. The {@code ORDER BY} is part of the statement that fills
	 * the selection, so the rows are the lowest ones in that order, whatever the physical order of the table is.
	 * <p>
	 * Parameters: AD_PInstance_ID of the new selection, limit.
	 */
	static String toLimitedSelectionSql(
			@NonNull final String table,
			@NonNull final String key,
			@NonNull final ImportRecordsSelection mainSelection,
			@NonNull final Set<Integer> excludedRecordIds,
			@NonNull final SqlQueryOrderBy orderBy)
	{
		return "INSERT INTO T_Selection (AD_PInstance_ID, T_Selection_ID) SELECT ?, " + key + " FROM " + table
				+ "\n WHERE " + OPEN_AND_ACTIVE + " " + mainSelection.toSqlWhereClause(table)
				+ (excludedRecordIds.isEmpty() ? "" : "\n AND NOT (" + DB.buildSqlList(key, excludedRecordIds) + ")")
				+ "\n ORDER BY " + orderBy.getSql() + ", " + key + " LIMIT ?";
	}
}
