package de.metas.connecttransport.send;

import de.metas.process.PInstanceId;
import lombok.Value;

import javax.annotation.Nullable;

/**
 * Result of invoking the scripted export of a {@code CT_Send}.
 *
 * @param pInstanceId the process instance of the export invocation, when one was created
 * @param failed      {@code true} if the export did not start properly (the send is then set to error)
 * @param errorMsg    why it failed; {@code null} unless {@code failed}
 */
@Value
public class CTExportOutcome
{
	@Nullable PInstanceId pInstanceId;
	boolean failed;
	@Nullable String errorMsg;

	public static CTExportOutcome ok(@Nullable final PInstanceId pInstanceId)
	{
		return new CTExportOutcome(pInstanceId, false, null);
	}

	public static CTExportOutcome failed(@Nullable final PInstanceId pInstanceId, @Nullable final String errorMsg)
	{
		return new CTExportOutcome(pInstanceId, true, errorMsg);
	}
}
