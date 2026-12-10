package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import de.metas.util.lang.RepoIdAware;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Objects;

/**
 * Reads the master data Connect-Transport needs (records of core tables, with their Connect-Transport columns) with one query per table
 * instead of one per row.
 * <p>
 * Repository Tables: any (read by id)
 * Repository Cluster: CTMasterDataRepository
 */
@Repository
public class CTMasterDataRepository
{
	/**
	 * Most ids in one {@code IN (?, …)} list: the PostgreSQL JDBC driver allows at most 32767 bind parameters per statement. Same value as
	 * {@code TableModelLoader.MAX_IDS_PER_QUERY}, by which {@link InterfaceWrapperHelper#loadByIds} chunks.
	 */
	public static final int MAX_IDS_PER_QUERY = 30000;

	/**
	 * @param ids record ids; {@code null}s are skipped
	 * @return the records, in the current (thread-inherited) transaction; an id without record is missing
	 */
	@NonNull
	public <T> CTRecordsById<T> getByIds(@NonNull final Collection<? extends RepoIdAware> ids, @NonNull final Class<T> modelClass)
	{
		final ImmutableSet<Integer> repoIds = ids.stream()
				.filter(Objects::nonNull)
				.map(RepoIdAware::getRepoId)
				.collect(ImmutableSet.toImmutableSet());
		if (repoIds.isEmpty())
		{
			return new CTRecordsById<>(ImmutableMap.of(), modelClass);
		}
		return new CTRecordsById<>(Maps.uniqueIndex(InterfaceWrapperHelper.loadByIds(repoIds, modelClass), InterfaceWrapperHelper::getId), modelClass);
	}
}
