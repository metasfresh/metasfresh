package de.metas.impexp.processing;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableSet;
import de.metas.cache.CacheMgt;
import de.metas.cache.model.CacheInvalidateMultiRequest;
import de.metas.error.AdIssueId;
import de.metas.error.IErrorManager;
import de.metas.impexp.ActualImportRecordsResult;
import de.metas.impexp.DataImportRunId;
import de.metas.impexp.config.DataImportConfigId;
import de.metas.impexp.format.ImportTableDescriptor;
import de.metas.organization.OrgId;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.PInstanceId;
import de.metas.util.Check;
import de.metas.util.ILoggable;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import de.metas.util.collections.IteratorUtils;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.dao.impl.SqlQueryOrderBy;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.db.util.AbstractPreparedStatementBlindIterator;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.exceptions.DBException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.util.DB;
import org.compiere.util.Env;

import javax.annotation.Nullable;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

public class SqlImportSource<ImportRecordType> implements ImportSource<ImportRecordType>
{
	// Services
	@NonNull private final IQueryBL queryBL;
	@NonNull private final IErrorManager errorManager;
	@NonNull private final IADPInstanceDAO adPInstanceDAO = Services.get(IADPInstanceDAO.class);
	@NonNull private final ILoggable loggable;

	// Params
	@NonNull private final ImportTableDescriptor tableDescriptor;
	@NonNull private final ImportRecordLoader<ImportRecordType> recordLoader;
	@NonNull private final DBFunctions dbFunctions;
	@Nullable private final Map<String, Object> importRecordDefaultValues;
	@NonNull private final ClientId clientId;
	@NonNull private final QueryLimit limit;
	@NonNull private final SqlQueryOrderBy sqlOrderBy;
	@Nullable private final String batchGroupColumnName;
	private final boolean importOnly;
	@Nullable private final ImportBatchCursor batchCursor;
	@NonNull private final Set<Integer> excludedRecordIds;

	//
	// State
	@NonNull private final ImportRecordsSelection mainSelection;
	/** Same as {@link #mainSelection} but also with inactive rows; only for deleting */
	@NonNull private final ImportRecordsSelection mainSelectionIncludingInactive;
	@Nullable private ImportRecordsSelection _batchSelection; // lazy
	/** IDs of the batch (import-only key walk), set together with {@link #_batchSelection} */
	@Nullable private Set<Integer> _batchRecordIds;
	@Nullable private ImportBatchCursor _batchEndCursor;

	@Builder
	private SqlImportSource(
			@NonNull final IQueryBL queryBL,
			@NonNull final IErrorManager errorManager,
			@NonNull final ILoggable loggable,
			@NonNull final ImportTableDescriptor tableDescriptor,
			@NonNull final ImportRecordLoader<ImportRecordType> recordLoader,
			@NonNull final DBFunctions dbFunctions,
			@Nullable final Map<String, Object> importRecordDefaultValues,
			@Nullable final String importOrderBySql,
			@NonNull final ClientId clientId,
			@Nullable final PInstanceId selectionId,
			@Nullable final QueryLimit limit,
			final boolean onlyActiveRowsInMainSelection,
			@Nullable final String batchGroupColumnName,
			final boolean importOnly,
			@Nullable final ImportBatchCursor batchCursor,
			@Nullable final Set<Integer> excludedRecordIds)
	{
		if (importOnly && Check.isBlank(batchGroupColumnName))
		{
			throw new AdempiereException("batchGroupColumnName is required for an import-only source");
		}

		this.queryBL = queryBL;
		this.errorManager = errorManager;
		this.loggable = loggable;
		this.tableDescriptor = tableDescriptor;
		this.recordLoader = recordLoader;
		this.dbFunctions = dbFunctions;
		this.importRecordDefaultValues = importRecordDefaultValues;
		this.clientId = clientId;
		this.limit = limit != null ? limit : QueryLimit.NO_LIMIT;
		this.sqlOrderBy = SqlQueryOrderBy.of(StringUtils.trimBlankToOptional(importOrderBySql).orElse(tableDescriptor.getKeyColumnName()));
		this.batchGroupColumnName = batchGroupColumnName;
		this.importOnly = importOnly;
		this.batchCursor = batchCursor;
		this.excludedRecordIds = excludedRecordIds != null ? ImmutableSet.copyOf(excludedRecordIds) : ImmutableSet.of();
		this.mainSelectionIncludingInactive = ImportRecordsSelection.builder()
				.importTableName(tableDescriptor.getTableName())
				.importKeyColumnName(tableDescriptor.getKeyColumnName())
				.clientId(clientId)
				.selectionId(selectionId)
				.build();
		this.mainSelection = this.mainSelectionIncludingInactive.withOnlyActiveRows(onlyActiveRowsInMainSelection);

		loggable.addLog("Using " + this.dbFunctions);
	}

	@VisibleForTesting
	boolean isImportOnly() {return importOnly;}

	@VisibleForTesting
	@Nullable
	ImportBatchCursor getBatchCursor() {return batchCursor;}

	@VisibleForTesting
	Set<Integer> getExcludedRecordIds() {return excludedRecordIds;}

	@VisibleForTesting
	QueryLimit getLimit() {return limit;}

	@VisibleForTesting
	@Nullable
	String getBatchGroupColumnName() {return batchGroupColumnName;}

	@NonNull
	@Override
	public ImportRecordsSelection getSelection()
	{
		ImportRecordsSelection batchSelection = this._batchSelection;
		if (batchSelection == null)
		{
			batchSelection = this._batchSelection = createBatchSelection();
		}
		return batchSelection;
	}

	@NonNull
	private ImportRecordsSelection createBatchSelection()
	{
		this._batchRecordIds = null;
		this._batchEndCursor = null;

		if (mainSelection.isEmpty())
		{
			return mainSelection;
		}
		else if (limit.isNoLimit())
		{
			return mainSelection;
		}
		else if (importOnly)
		{
			return createBatchSelectionByKeyWalk();
		}
		else
		{
			return createLimitedBatchSelection();
		}
	}

	/**
	 * Partner chain: the first rows in import order. Only open ({@code I_IsImported='N'}), active rows, without the excluded IDs; errors are cleared for the main selection only at the start of the run, so rows flagged by an earlier batch are not taken again.
	 */
	@NonNull
	private ImportRecordsSelection createLimitedBatchSelection()
	{
		final PInstanceId batchSelectionId = adPInstanceDAO.createSelectionId();
		final String sql = ImportBatchSql.toLimitedSelectionSql(
				mainSelection.getImportTableName(),
				tableDescriptor.getKeyColumnName(),
				mainSelection,
				excludedRecordIds,
				sqlOrderBy);
		final int count = DB.executeUpdateAndThrowExceptionOnFail(
				sql,
				new Object[] { batchSelectionId, limit.toInt() },
				ITrx.TRXNAME_None);
		if (count <= 0)
		{
			return mainSelection.withEmpty(true);
		}

		// keep the IDs in memory: if the batch fails and its rows cannot be flagged, they are excluded from the next batches by these IDs
		this._batchRecordIds = ImmutableSet.copyOf(retrieveIds(
				"SELECT T_Selection_ID FROM T_Selection WHERE AD_PInstance_ID=? ORDER BY T_Selection_ID",
				new Object[] { batchSelectionId },
				ITrx.TRXNAME_None));
		return mainSelection.withSelectionId(batchSelectionId);
	}

	/**
	 * Import-only: walk the key order from the cursor, see {@link ImportBatchSql#toKeyWalkSql}.
	 * The only query before the processing of the batch.
	 */
	@NonNull
	private ImportRecordsSelection createBatchSelectionByKeyWalk()
	{
		final String sql = ImportBatchSql.toKeyWalkSql(
				mainSelection.getImportTableName(),
				tableDescriptor.getKeyColumnName(),
				Objects.requireNonNull(batchGroupColumnName),
				mainSelection,
				batchCursor != null);

		final ArrayList<Object> sqlParams = new ArrayList<>();
		if (batchCursor != null)
		{
			sqlParams.add(batchCursor.getAdOrgId());
			sqlParams.add(batchCursor.getGroupValue());
			sqlParams.add(batchCursor.getImportRecordId());
		}
		sqlParams.add(limit.toInt());

		final LinkedHashSet<Integer> ids = new LinkedHashSet<>();
		ImportBatchCursor lastCursor = null;
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try
		{
			pstmt = DB.prepareStatement(sql, ITrx.TRXNAME_None);
			DB.setParameters(pstmt, sqlParams);
			rs = pstmt.executeQuery();
			while (rs.next())
			{
				final int id = rs.getInt(1);
				ids.add(id);
				lastCursor = new ImportBatchCursor(rs.getInt(2), rs.getString(3), id); // the result is ordered by (org, group, id)
			}
		}
		catch (final SQLException ex)
		{
			throw new DBException(ex, sql, sqlParams);
		}
		finally
		{
			DB.close(rs, pstmt);
		}

		if (ids.isEmpty())
		{
			return mainSelection.withEmpty(true);
		}

		final PInstanceId batchSelectionId = DB.createT_Selection(ids, ITrx.TRXNAME_None);
		this._batchRecordIds = ImmutableSet.copyOf(ids);
		this._batchEndCursor = lastCursor;
		return mainSelection.withSelectionId(batchSelectionId);
	}

	@Override
	public Optional<ImportBatchCursor> getBatchEndCursor()
	{
		getSelection();
		return Optional.ofNullable(_batchEndCursor);
	}

	@Override
	public Set<Integer> getBatchRecordIds()
	{
		getSelection();
		return _batchRecordIds != null ? _batchRecordIds : ImmutableSet.of();
	}

	@Override
	public String getTableName() {return tableDescriptor.getTableName();}

	@Override
	public String getKeyColumnName() {return tableDescriptor.getKeyColumnName();}

	@Override
	public boolean isEmpty()
	{
		return getSelection().isEmpty();
	}

	@Override
	public PInstanceId getMainSelectionId() {return mainSelection.getSelectionId();}

	@Override
	public PInstanceId createSelectionOfNotImportedRecordsInMainSelection()
	{
		final PInstanceId selectionId = adPInstanceDAO.createSelectionId();
		final int count = DB.executeUpdateAndThrowExceptionOnFail(
				ImportBatchSql.toNotImportedSelectionSql(mainSelection.getImportTableName(), tableDescriptor.getKeyColumnName(), mainSelection),
				new Object[] { selectionId },
				ITrx.TRXNAME_None);
		loggable.addLog("Rows of the run: " + count + " (selection " + selectionId.getRepoId() + ")");
		return selectionId;
	}

	@Override
	public ActualImportRecordsResult.Error markAsError(
			@NonNull final Set<Integer> importRecordIds,
			@NonNull final Throwable exception)
	{
		final String importTableName = tableDescriptor.getTableName();
		final String keyColumnName = tableDescriptor.getKeyColumnName();

		final ArrayList<Object> sqlParams = new ArrayList<>();
		final StringBuilder sql = new StringBuilder("UPDATE " + importTableName + " SET ");

		// I_IsImported
		sql.append(ImportTableDescriptor.COLUMNNAME_I_IsImported + "=?");
		sqlParams.add("E");

		// I_ErrorMsg
		final String errorMsg = AdempiereException.extractMessage(exception);
		{
			sql.append(", " + ImportTableDescriptor.COLUMNNAME_I_ErrorMsg + "=I_ErrorMsg || ?");
			sqlParams.add(Check.isEmpty(errorMsg, true) ? "" : errorMsg + ", ");
		}

		// AD_Issue_ID
		final AdIssueId adIssueId = errorManager.createIssue(exception);
		if (tableDescriptor.getAdIssueIdColumnName() != null)
		{
			sql.append(", ").append(tableDescriptor.getAdIssueIdColumnName()).append("=?");
			sqlParams.add(adIssueId);
		}

		//
		// WHERE clause
		sql.append(" WHERE ").append(DB.buildSqlList(keyColumnName, importRecordIds));

		//
		// Execute
		DB.executeUpdateAndThrowExceptionOnFail(
				sql.toString(),
				sqlParams.toArray(),
				ITrx.TRXNAME_ThreadInherited,
				0, // no timeOut
				null);

		CacheMgt.get().resetLocalNowAndBroadcastOnTrxCommit(
				ITrx.TRXNAME_ThreadInherited,
				CacheInvalidateMultiRequest.fromTableNameAndRecordIds(importTableName, importRecordIds));

		return ActualImportRecordsResult.Error.builder()
				.message(errorMsg)
				.adIssueId(adIssueId)
				.affectedImportRecordsCount(importRecordIds.size())
				.build();
	}

	@Override
	public int deleteImportedRecordsOfMainSelection()
	{
		final String importTableName = mainSelectionIncludingInactive.getImportTableName();
		final String sql = "DELETE FROM " + importTableName
				+ " WHERE 1=1"
				+ "\n /* standard import filter */ " +/* AND */mainSelectionIncludingInactive.toSqlWhereClause(importTableName)
				+ "\n /* only imported */ AND " + ImportTableDescriptor.COLUMNNAME_I_IsImported + "='Y'";
		return DB.executeUpdateAndThrowExceptionOnFail(sql, ITrx.TRXNAME_ThreadInherited);
	}

	@Override
	public int deleteImportRecords(@NonNull final ImportDataDeleteRequest request)
	{
		final String sql = toSqlDelete(request);
		return DB.executeUpdateAndThrowExceptionOnFail(sql, ITrx.TRXNAME_ThreadInherited);
	}

	private String toSqlDelete(@NonNull final ImportDataDeleteRequest request)
	{
		final String importTableName = request.getImportTableName();
		final StringBuilder sql = new StringBuilder("DELETE FROM " + importTableName + " WHERE 1=1");

		//
		sql.append("\n /* standard import filter */ ").append(/* AND */mainSelectionIncludingInactive.toSqlWhereClause(importTableName));

		//
		// Delete mode filters
		final boolean appendViewSqlWhereClause;
		final ImportDataDeleteMode mode = request.getMode();
		if (ImportDataDeleteMode.ONLY_SELECTED.equals(mode))
		{
			appendViewSqlWhereClause = false;
			if (!Check.isEmpty(request.getSelectionSqlWhereClause(), true))
			{
				sql.append("\n /* selection */ AND ").append(request.getSelectionSqlWhereClause());
			}
		}
		else if (ImportDataDeleteMode.ALL.equals(mode))
		{
			// allow deleting ALL for the current selection
			appendViewSqlWhereClause = true;
		}
		else if (ImportDataDeleteMode.ONLY_IMPORTED.equals(mode))
		{
			appendViewSqlWhereClause = true;
			sql.append("\n /* only imported */ AND ").append(ImportTableDescriptor.COLUMNNAME_I_IsImported).append("='Y'");
		}
		else
		{
			throw new AdempiereException("Unknown mode: " + mode);
		}

		//
		// View filter
		if (appendViewSqlWhereClause && !Check.isBlank(request.getViewSqlWhereClause()))
		{
			sql.append("\n /* view */ AND (").append(request.getViewSqlWhereClause()).append(")");
		}

		return sql.toString();
	}

	@Override
	public void clearErrorsForMainSelection()
	{
		final String importTableName = mainSelection.getImportTableName();

		final String sql = "UPDATE " + importTableName
				+ " SET "
				+ "  " + ImportTableDescriptor.COLUMNNAME_I_IsImported + "= 'N' "
				+ ", " + ImportTableDescriptor.COLUMNNAME_I_ErrorMsg + " = ' ' "
				+ "\n WHERE "
				+ "\n COALESCE(" + ImportTableDescriptor.COLUMNNAME_I_IsImported + ", 'N') <> 'Y' "
				+ "\n " +/* AND */ mainSelection.toSqlWhereClause();
		final int no = DB.executeUpdateAndThrowExceptionOnFail(sql, null, ITrx.TRXNAME_ThreadInherited);
		loggable.addLog("Cleared errors for {} records", no);

		if (no > 0)
		{
			this._batchSelection = null;
		}
	}

	@Override
	public void resetStandardColumns()
	{
		final ImportRecordsSelection selection = getSelection();
		final String importTableName = selection.getImportTableName();

		final ArrayList<Object> sqlParams = new ArrayList<>();
		final StringBuilder sql = new StringBuilder("UPDATE " + importTableName
				+ " SET "
				+ "  " + ImportTableDescriptor.COLUMNNAME_AD_Client_ID + " = COALESCE(AD_Client_ID, " + clientId.getRepoId() + ")"
				+ ", " + ImportTableDescriptor.COLUMNNAME_AD_Org_ID + "=COALESCE(AD_Org_ID, " + OrgId.ANY.getRepoId() + ")"
				+ ", " + ImportTableDescriptor.COLUMNNAME_IsActive + "=COALESCE(IsActive, 'Y')"
				+ ", Created = COALESCE (Created, now())"
				+ ", CreatedBy = COALESCE (CreatedBy, 0)"
				+ ", Updated = COALESCE (Updated, now())"
				+ ", UpdatedBy = COALESCE (UpdatedBy, 0)"
				+ ", " + ImportTableDescriptor.COLUMNNAME_I_ErrorMsg + " = ' ' "
				+ ", " + ImportTableDescriptor.COLUMNNAME_I_IsImported + "= 'N' ");

		if (importRecordDefaultValues != null && !importRecordDefaultValues.isEmpty())
		{
			for (final Map.Entry<String, Object> defaultValueEntry : importRecordDefaultValues.entrySet())
			{
				final String columnName = defaultValueEntry.getKey();
				final Object value = defaultValueEntry.getValue();

				sql.append("\n, ").append(columnName).append("=COALESCE(").append(columnName).append(", ?)");
				sqlParams.add(value);
			}
		}

		sql.append("\n WHERE ")
				.append("\n (" + ImportTableDescriptor.COLUMNNAME_I_IsImported + "<>'Y' OR " + ImportTableDescriptor.COLUMNNAME_I_IsImported + " IS NULL) ")
				.append("\n ").append(/* AND */ selection.toSqlWhereClause());
		final int no = DB.executeUpdateAndThrowExceptionOnFail(sql.toString(),
				sqlParams.toArray(),
				ITrx.TRXNAME_ThreadInherited);
		loggable.addLog("{} records were reset to standard default values", no);
	}

	@Override
	public Iterator<ImportRecordType> retrieveRecordsToImport()
	{
		final Properties ctx = Env.getCtx();

		final ImportRecordsSelection selection = getSelection();
		final String importTableName = selection.getImportTableName();
		final String sql = "SELECT * "
				+ " FROM " + importTableName
				+ " WHERE "
				+ " " + ImportTableDescriptor.COLUMNNAME_I_IsImported + "='N' "
				+ " AND " + ImportTableDescriptor.COLUMNNAME_IsActive + "='Y' "
				+ " " + /* and */ selection.toSqlWhereClause(importTableName)
				+ " ORDER BY " + (importOnly ? ImportBatchSql.toKeyOrder(tableDescriptor.getKeyColumnName(), batchGroupColumnName) : sqlOrderBy);

		return IteratorUtils.asIterator(new AbstractPreparedStatementBlindIterator<ImportRecordType>()
		{
			@Override
			protected PreparedStatement createPreparedStatement() {return DB.prepareStatement(sql, ITrx.TRXNAME_ThreadInherited);}

			@Override
			protected ImportRecordType fetch(final ResultSet rs) throws SQLException
			{
				return recordLoader.retrieveImportRecord(ctx, rs);
			}
		});
	}

	@Override
	public int countOpenRecordsInBatchSelection()
	{
		return countRecords(getSelection(), ImportBatchSql.OPEN_AND_ACTIVE);
	}

	@Override
	public int countImportedRecordsInBatchSelection()
	{
		return countRecords(getSelection(), ImportTableDescriptor.COLUMNNAME_I_IsImported + "='Y'");
	}

	@Override
	public int countErrorRecordsInMainSelection()
	{
		return countRecords(mainSelection, ImportTableDescriptor.COLUMNNAME_I_IsImported + "='E' AND COALESCE(" + ImportTableDescriptor.COLUMNNAME_IsActive + ",'Y')='Y'");
	}

	@Override
	public int countOpenRecordsInMainSelection()
	{
		return countRecords(mainSelection, ImportBatchSql.OPEN_AND_ACTIVE);
	}

	private int countRecords(@NonNull final ImportRecordsSelection selection, @NonNull final String sqlCondition)
	{
		final String sql = "SELECT COUNT(1) FROM " + selection.getImportTableName()
				+ " WHERE " + sqlCondition + " " + selection.toSqlWhereClause(selection.getImportTableName());
		return DB.getSQLValueEx(ITrx.TRXNAME_ThreadInherited, sql);
	}

	@Override
	public Set<Integer> retrieveOpenRecordIdsInBatchSelection()
	{
		return retrieveBatchRecordIds(ImportBatchSql.OPEN_AND_ACTIVE);
	}

	@Override
	public void markNotImportedRecordsOfBatchAsError(@NonNull final Throwable exception)
	{
		final Set<Integer> notImportedIds = retrieveBatchRecordIds("COALESCE(" + ImportTableDescriptor.COLUMNNAME_I_IsImported + ",'N')='N'");
		if (!notImportedIds.isEmpty())
		{
			markAsError(notImportedIds, exception);
		}
	}

	private Set<Integer> retrieveBatchRecordIds(@NonNull final String sqlCondition)
	{
		final ImportRecordsSelection batchSelection = getSelection();
		final String importTableName = batchSelection.getImportTableName();
		final String keyColumnName = tableDescriptor.getKeyColumnName();

		final String sql = "SELECT " + keyColumnName + " FROM " + importTableName
				+ " WHERE " + sqlCondition + " "
				+ batchSelection.toSqlWhereClause(importTableName)
				+ (_batchRecordIds != null ? " AND " + DB.buildSqlList(keyColumnName, _batchRecordIds) : "");
		return retrieveIds(sql, null, ITrx.TRXNAME_ThreadInherited);
	}

	private static Set<Integer> retrieveIds(@NonNull final String sql, @Nullable final Object[] sqlParams, @Nullable final String trxName)
	{
		final Set<Integer> ids = new LinkedHashSet<>();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try
		{
			pstmt = DB.prepareStatement(sql, trxName);
			DB.setParameters(pstmt, sqlParams);
			rs = pstmt.executeQuery();
			while (rs.next())
			{
				ids.add(rs.getInt(1));
			}
		}
		catch (final SQLException ex)
		{
			throw new DBException(ex, sql, sqlParams);
		}
		finally
		{
			DB.close(rs, pstmt);
		}
		return ids;
	}

	@Override
	public void runSQLAfterRowImport(@NonNull final ImportRecordType importRecord)
	{
		final List<DBFunction> functions = dbFunctions.getAvailableAfterRowFunctions();
		if (functions.isEmpty())
		{
			return;
		}

		final DataImportConfigId dataImportConfigId = extractDataImportConfigId(importRecord).orElse(null);
		final Optional<Integer> recordId = InterfaceWrapperHelper.getValue(importRecord, getKeyColumnName());
		functions.forEach(function -> {
			try
			{
				DBFunctionHelper.doDBFunctionCall(function, dataImportConfigId, recordId.orElse(0));
			}
			catch (final Exception ex)
			{
				final AdempiereException metasfreshEx = AdempiereException.wrapIfNeeded(ex);
				final AdIssueId issueId = errorManager.createIssue(metasfreshEx);
				loggable.addLog("Failed running " + function + ": " + AdempiereException.extractMessage(metasfreshEx) + " (AD_Issue_ID=" + issueId.getRepoId() + ")");
				throw metasfreshEx;
			}
		});
	}

	@Override
	public void runSQLAfterAllImport()
	{
		runSQLAfterAllImport(getSelection());
	}

	@Override
	public void runSQLAfterAllImportForMainSelection()
	{
		runSQLAfterAllImport(mainSelection);
	}

	private void runSQLAfterAllImport(@NonNull final ImportRecordsSelection selection)
	{
		final List<DBFunction> functions = dbFunctions.getAvailableAfterAllFunctions();
		if (functions.isEmpty())
		{
			return;
		}

		final DataImportRunId dataImportRunId = getDataImportRunIdOfImportedRecords(selection);
		functions.forEach(function -> {
			try
			{
				DBFunctionHelper.doDBFunctionCall(function, dataImportRunId);
			}
			catch (Exception ex)
			{
				final AdempiereException metasfreshEx = AdempiereException.wrapIfNeeded(ex);
				final AdIssueId issueId = errorManager.createIssue(metasfreshEx);
				loggable.addLog("Failed running " + function + ": " + AdempiereException.extractMessage(metasfreshEx) + " (AD_Issue_ID=" + issueId.getRepoId() + ")");
				throw metasfreshEx;
			}
		});
	}

	private DataImportRunId getDataImportRunIdOfImportedRecords(@NonNull final ImportRecordsSelection selection)
	{
		final String importTableName = selection.getImportTableName();

		return DataImportRunId.ofRepoIdOrNull(
				DB.getSQLValueEx(
						ITrx.TRXNAME_ThreadInherited,
						"SELECT " + ImportTableDescriptor.COLUMNNAME_C_DataImport_Run_ID
								+ " FROM " + importTableName
								+ " WHERE " + ImportTableDescriptor.COLUMNNAME_I_IsImported + "='Y' "
								+ " " + selection.toSqlWhereClause(importTableName)
				)
		);
	}

	private Optional<DataImportConfigId> extractDataImportConfigId(@NonNull final ImportRecordType importRecord)
	{
		if (tableDescriptor.getDataImportConfigIdColumnName() == null)
		{
			return Optional.empty();
		}

		final Optional<Integer> value = InterfaceWrapperHelper.getValue(importRecord, tableDescriptor.getDataImportConfigIdColumnName());
		return value.map(DataImportConfigId::ofRepoIdOrNull);
	}
}