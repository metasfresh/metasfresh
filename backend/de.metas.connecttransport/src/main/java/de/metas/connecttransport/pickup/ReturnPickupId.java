package de.metas.connecttransport.pickup;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.util.Check;
import de.metas.util.lang.RepoIdAware;
import lombok.Value;

import javax.annotation.Nullable;

/** The id of a {@code M_ReturnPickup}. */
@Value
public class ReturnPickupId implements RepoIdAware
{
	int repoId;

	@JsonCreator
	public static ReturnPickupId ofRepoId(final int repoId)
	{
		return new ReturnPickupId(repoId);
	}

	@Nullable
	public static ReturnPickupId ofRepoIdOrNull(final int repoId)
	{
		return repoId > 0 ? new ReturnPickupId(repoId) : null;
	}

	private ReturnPickupId(final int repoId)
	{
		this.repoId = Check.assumeGreaterThanZero(repoId, I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID);
	}

	@Override
	@JsonValue
	public int getRepoId()
	{
		return repoId;
	}

	public static int toRepoId(@Nullable final ReturnPickupId id)
	{
		return id != null ? id.getRepoId() : -1;
	}
}
