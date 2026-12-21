package org.adempiere.archive.api.impl;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
 * %%
 * Copyright (C) 2015 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program.  If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.process.AdProcessId;
import de.metas.user.UserId;
import de.metas.util.Check;
import de.metas.util.NumberUtils;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.dao.ICompositeQueryFilter;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.archive.api.IArchiveEventManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.util.lang.impl.TableRecordReferenceSet;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.Query;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

import static org.adempiere.model.InterfaceWrapperHelper.loadOutOfTrx;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Repository Tables: AD_Archive
 * Repository Cluster: ArchiveDAO
 */
public class ArchiveDAO implements IArchiveDAO
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IArchiveEventManager archiveEventManager = Services.get(IArchiveEventManager.class);
	// private static final transient Logger logger = CLogMgt.getLogger(ArchiveDAO.class);

	@Override
	public List<I_AD_Archive> retrieveArchives(final Properties ctx, final String whereClause)
	{
		final StringBuilder wc = new StringBuilder();
		final List<Object> sqlParams = new ArrayList<>();

		wc.append(I_AD_Archive.COLUMNNAME_AD_Client_ID).append("=?");
		sqlParams.add(Env.getAD_Client_ID(ctx));

		if (!Check.isEmpty(whereClause, true))
		{
			wc.append(" ").append(whereClause);
		}

		return new Query(ctx, I_AD_Archive.Table_Name, wc.toString(), ITrx.TRXNAME_None)
				.setParameters(sqlParams)
				.setOrderBy(I_AD_Archive.COLUMNNAME_Created)
				.list(I_AD_Archive.class);
	}

	@Override
	public List<I_AD_Archive> retrieveLastArchives(
			@NonNull final Properties ctx,
			@NonNull final TableRecordReference recordRef,
			@NonNull final QueryLimit limit)
	{
		return retrieveArchivesQuery(ctx, recordRef)
				.orderByDescending(I_AD_Archive.COLUMNNAME_Created)
				.setLimit(limit)
				.create()
				.list(I_AD_Archive.class);
	}

	@Override
	public ImmutableMap<TableRecordReference, I_AD_Archive> retrieveLastArchivesByRecordRef(@NonNull final Collection<TableRecordReference> recordRefs)
	{
		if (recordRefs.isEmpty())
		{
			return ImmutableMap.of();
		}

		// 1st query: only the columns needed to pick the last archive per record, so no PDF bytes (BinaryData) of older archives are loaded
		final ICompositeQueryFilter<I_AD_Archive> recordsFilter = queryBL.createCompositeQueryFilter(I_AD_Archive.class).setJoinOr();
		TableRecordReferenceSet.of(recordRefs).extractTableId2RecordIds().asMap()
				.forEach((tableId, recordIds) -> recordsFilter.addCompositeQueryFilter()
						.addEqualsFilter(I_AD_Archive.COLUMNNAME_AD_Table_ID, tableId)
						.addInArrayFilter(I_AD_Archive.COLUMNNAME_Record_ID, recordIds));

		final Map<TableRecordReference, ArchiveCandidate> lastByRecordRef = new HashMap<>();
		queryBL.createQueryBuilderOutOfTrx(I_AD_Archive.class)
				.addOnlyActiveRecordsFilter()
				.filter(recordsFilter)
				.create()
				.listColumns(I_AD_Archive.COLUMNNAME_AD_Archive_ID, I_AD_Archive.COLUMNNAME_AD_Table_ID, I_AD_Archive.COLUMNNAME_Record_ID, I_AD_Archive.COLUMNNAME_Created)
				.forEach(row -> lastByRecordRef.merge(toRecordRef(row), toArchiveCandidate(row), ArchiveCandidate::newerOf));
		if (lastByRecordRef.isEmpty())
		{
			return ImmutableMap.of();
		}

		// 2nd query: the last archive records themselves
		final ImmutableMap<ArchiveId, I_AD_Archive> archivesById = retrieveArchivesByIds(
				lastByRecordRef.values().stream().map(ArchiveCandidate::getArchiveId).collect(ImmutableSet.toImmutableSet()));

		final ImmutableMap.Builder<TableRecordReference, I_AD_Archive> result = ImmutableMap.builder();
		for (final Map.Entry<TableRecordReference, ArchiveCandidate> recordRefAndCandidate : lastByRecordRef.entrySet())
		{
			final ArchiveCandidate candidate = recordRefAndCandidate.getValue();
			final I_AD_Archive archive = archivesById.get(candidate.getArchiveId());
			if (archive != null) // deleted between the two queries
			{
				result.put(recordRefAndCandidate.getKey(), archive);
			}
		}
		return result.build();
	}

	private static TableRecordReference toRecordRef(@NonNull final Map<String, Object> row)
	{
		return TableRecordReference.of(
				NumberUtils.asInt(row.get(I_AD_Archive.COLUMNNAME_AD_Table_ID), -1),
				NumberUtils.asInt(row.get(I_AD_Archive.COLUMNNAME_Record_ID), -1));
	}

	private static ArchiveCandidate toArchiveCandidate(@NonNull final Map<String, Object> row)
	{
		return new ArchiveCandidate(
				ArchiveId.ofRepoId(NumberUtils.asInt(row.get(I_AD_Archive.COLUMNNAME_AD_Archive_ID), -1)),
				TimeUtil.asInstantNonNull((Timestamp)row.get(I_AD_Archive.COLUMNNAME_Created)));
	}

	@Override
	public ImmutableMap<ArchiveId, I_AD_Archive> retrieveArchivesByIds(@NonNull final Collection<ArchiveId> archiveIds)
	{
		if (archiveIds.isEmpty())
		{
			return ImmutableMap.of();
		}
		return queryBL.createQueryBuilderOutOfTrx(I_AD_Archive.class)
				.addInArrayFilter(I_AD_Archive.COLUMNNAME_AD_Archive_ID, archiveIds)
				.create()
				.stream()
				.collect(ImmutableMap.toImmutableMap(archive -> ArchiveId.ofRepoId(archive.getAD_Archive_ID()), archive -> archive));
	}

	@Value
	private static class ArchiveCandidate
	{
		@NonNull ArchiveId archiveId;
		@NonNull Instant created;

		boolean isNewerThan(@NonNull final ArchiveCandidate other)
		{
			final int cmp = created.compareTo(other.created);
			return cmp != 0 ? cmp > 0 : archiveId.getRepoId() > other.archiveId.getRepoId();
		}

		static ArchiveCandidate newerOf(@NonNull final ArchiveCandidate candidate, @NonNull final ArchiveCandidate otherCandidate)
		{
			return candidate.isNewerThan(otherCandidate) ? candidate : otherCandidate;
		}
	}

	@Override
	@Nullable
	public I_AD_Archive retrieveArchiveOrNull(final TableRecordReference recordRef, final ArchiveId archiveId)
	{
		return retrieveArchivesQuery(Env.getCtx(), recordRef)
				.addEqualsFilter(I_AD_Archive.COLUMNNAME_AD_Archive_ID, archiveId)
				.create()
				.firstOnly(I_AD_Archive.class);
	}

	@Override
	public int countArchives(@NonNull final TableRecordReference recordRef, @Nullable final AdProcessId processId)
	{
		final IQueryBuilder<I_AD_Archive> queryBuilder = retrieveArchivesQuery(Env.getCtx(), recordRef);
		if (processId != null)
		{
			queryBuilder.addEqualsFilter(I_AD_Archive.COLUMNNAME_AD_Process_ID, processId);
		}
		return queryBuilder.create().count();
	}

	private IQueryBuilder<I_AD_Archive> retrieveArchivesQuery(final Properties ctx, final TableRecordReference recordRef)
	{
		return queryBL
				.createQueryBuilder(I_AD_Archive.class, ctx, ITrx.TRXNAME_None)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_Archive.COLUMNNAME_AD_Table_ID, recordRef.getAD_Table_ID())
				.addEqualsFilter(I_AD_Archive.COLUMNNAME_Record_ID, recordRef.getRecord_ID());
	}

	@Override
	@Nullable
	public <T> T retrieveReferencedModel(final I_AD_Archive archive, final Class<T> modelClass)
	{
		// TODO: use org.adempiere.ad.dao.cache.impl.TableRecordCacheLocal<ParentModelType>

		if (archive == null)
		{
			return null;
		}

		final int tableId = archive.getAD_Table_ID();
		if (tableId <= 0)
		{
			return null;
		}

		final int recordId = archive.getRecord_ID();
		if (recordId < 0)
		{
			return null;
		}

		final Properties ctx = InterfaceWrapperHelper.getCtx(archive);
		final String trxName = InterfaceWrapperHelper.getTrxName(archive);
		final String tableName = Services.get(IADTableDAO.class).retrieveTableName(tableId);
		return InterfaceWrapperHelper.create(ctx, tableName, recordId, modelClass, trxName);
	}

	@Override
	@Nullable
	public I_AD_Archive retrieveArchive(@NonNull final ArchiveId archiveId)
	{
		return InterfaceWrapperHelper.load(archiveId, I_AD_Archive.class);
	}

	@Override
	public void updatePrintedRecords(final ImmutableSet<ArchiveId> ids, final UserId userId)
	{
		queryBL.createQueryBuilder(I_AD_Archive.class, Env.getCtx(), ITrx.TRXNAME_None)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_AD_Archive.COLUMN_AD_Archive_ID, ids).create().iterateAndStream().filter(Objects::nonNull).forEach(archive -> archiveEventManager.firePdfUpdate(archive, userId));
	}

	@Override
	public <T extends I_AD_Archive> T retrieveArchive(@NonNull final ArchiveId archiveId, @NonNull final Class<T> modelClass)
	{
		final T archive = loadOutOfTrx(archiveId, modelClass);

		if (archive == null)
		{
			throw new AdempiereException("@NotFound@ @AD_Archive_ID@: " + archiveId);
		}
		return archive;
	}

	@Override
	public void updatePOReferenceIfExists(
			@NonNull final TableRecordReference recordReference,
			@Nullable final String poReference)
	{
		retrieveArchivesQuery(Env.getCtx(), recordReference)
				.create()
				.stream()
				.forEach(archive -> {
					archive.setPOReference(poReference);
					
					saveRecord(archive);
				});
	}
}
