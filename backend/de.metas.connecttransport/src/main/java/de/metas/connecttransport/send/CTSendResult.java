package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import lombok.NonNull;
import lombok.Value;

@Value
public class CTSendResult
{
	int sendId;
	@NonNull CTSelection selection;

	/**
	 * The result of an hourly send that was due when the scheduler looked but whose run got its final send in the meantime:
	 * nothing was created ({@link #getSendId()} is 0).
	 */
	public static CTSendResult superseded()
	{
		return new CTSendResult(0, new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of()));
	}

	public boolean isSuperseded()
	{
		return sendId <= 0;
	}
}
