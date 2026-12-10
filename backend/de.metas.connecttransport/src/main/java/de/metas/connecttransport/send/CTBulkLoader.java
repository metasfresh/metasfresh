package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.model.InterfaceWrapperHelper;

import java.util.Collection;
import java.util.Objects;

/**
 * Loads the records a send needs with one query per table instead of one per row.
 */
@UtilityClass
class CTBulkLoader
{
	/**
	 * Most ids in one {@code IN (?, …)} list: the PostgreSQL JDBC driver allows at most 32767 bind parameters per statement. Same value as
	 * {@code TableModelLoader.MAX_IDS_PER_QUERY}, by which {@link InterfaceWrapperHelper#loadByIds} chunks.
	 */
	static final int MAX_IDS_PER_QUERY = 30000;

	/**
	 * @param ids record ids; {@code null} and ids {@code <= 0} (an empty reference) are skipped
	 * @return the records by id, in the current (thread-inherited) transaction; an id without record is missing from the map
	 */
	static <T> ImmutableMap<Integer, T> loadByIds(@NonNull final Collection<Integer> ids, @NonNull final Class<T> modelClass)
	{
		final ImmutableSet<Integer> validIds = ids.stream()
				.filter(Objects::nonNull)
				.filter(id -> id > 0)
				.collect(ImmutableSet.toImmutableSet());
		if (validIds.isEmpty())
		{
			return ImmutableMap.of();
		}
		return Maps.uniqueIndex(InterfaceWrapperHelper.loadByIds(validIds, modelClass), InterfaceWrapperHelper::getId);
	}
}
