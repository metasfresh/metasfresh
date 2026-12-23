package de.metas.connecttransport.send;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.util.Check;
import de.metas.util.lang.RepoIdAware;
import lombok.Value;

import javax.annotation.Nullable;

/** The id of a {@code CT_Send}. */
@Value
public class CTSendId implements RepoIdAware
{
	int repoId;

	@JsonCreator
	public static CTSendId ofRepoId(final int repoId)
	{
		return new CTSendId(repoId);
	}

	@Nullable
	public static CTSendId ofRepoIdOrNull(final int repoId)
	{
		return repoId > 0 ? new CTSendId(repoId) : null;
	}

	private CTSendId(final int repoId)
	{
		this.repoId = Check.assumeGreaterThanZero(repoId, I_CT_Send.COLUMNNAME_CT_Send_ID);
	}

	@Override
	@JsonValue
	public int getRepoId()
	{
		return repoId;
	}

	public static int toRepoId(@Nullable final CTSendId id)
	{
		return id != null ? id.getRepoId() : -1;
	}
}
