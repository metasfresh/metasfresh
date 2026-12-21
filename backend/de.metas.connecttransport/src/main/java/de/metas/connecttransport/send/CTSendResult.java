package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;

@Value
public class CTSendResult
{
	/** {@code null} if the send was {@link #superseded()} */
	@Nullable CTSendId sendId;
	@NonNull CTSelection selection;

	/**
	 * The result of an hourly send that was due when the scheduler looked but whose run got its final send in the meantime:
	 * nothing was created ({@link #getSendId()} is {@code null}).
	 */
	public static CTSendResult superseded()
	{
		return new CTSendResult(null, new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of()));
	}

	public boolean isSuperseded()
	{
		return sendId == null;
	}
}
