package de.metas.connecttransport.tour;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.util.Check;
import de.metas.util.lang.RepoIdAware;
import lombok.Value;

import javax.annotation.Nullable;

/** The id of a {@code CT_Tour}. */
@Value
public class CTTourId implements RepoIdAware
{
	int repoId;

	@JsonCreator
	public static CTTourId ofRepoId(final int repoId)
	{
		return new CTTourId(repoId);
	}

	@Nullable
	public static CTTourId ofRepoIdOrNull(final int repoId)
	{
		return repoId > 0 ? new CTTourId(repoId) : null;
	}

	private CTTourId(final int repoId)
	{
		this.repoId = Check.assumeGreaterThanZero(repoId, I_CT_Tour.COLUMNNAME_CT_Tour_ID);
	}

	@Override
	@JsonValue
	public int getRepoId()
	{
		return repoId;
	}

	public static int toRepoId(@Nullable final CTTourId id)
	{
		return id != null ? id.getRepoId() : -1;
	}
}
