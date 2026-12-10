package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableCollection;
import com.google.common.collect.ImmutableMap;
import de.metas.util.lang.RepoIdAware;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;

/**
 * Records of one table, loaded in bulk (e.g. by {@link CTMasterDataRepository#getByIds}); {@link #get} fails for an id that was not found.
 *
 * @param <ID> the id type of the table
 */
public final class CTRecordsById<ID extends RepoIdAware, T>
{
	@NonNull private final ImmutableMap<Integer, T> recordsById;
	@NonNull private final Class<T> modelClass;

	CTRecordsById(@NonNull final ImmutableMap<Integer, T> recordsById, @NonNull final Class<T> modelClass)
	{
		this.recordsById = recordsById;
		this.modelClass = modelClass;
	}

	@NonNull
	public T get(@NonNull final ID id)
	{
		final T record = recordsById.get(id.getRepoId());
		if (record == null)
		{
			throw new AdempiereException("No " + modelClass.getSimpleName() + " found for ID=" + id.getRepoId());
		}
		return record;
	}

	@Nullable
	public T getOrNull(@Nullable final ID id)
	{
		return id != null ? recordsById.get(id.getRepoId()) : null;
	}

	/** @return the loaded records, in load order */
	@NonNull
	public ImmutableCollection<T> getRecords()
	{
		return recordsById.values();
	}
}
