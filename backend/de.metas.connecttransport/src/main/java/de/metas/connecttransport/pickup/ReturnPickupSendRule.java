package de.metas.connecttransport.pickup;

import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTRun;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

/**
 * Which return pickup a send of a run may key: an open one; one sent with the same run (the send repeats the run's file); one sent with a run
 * that delivers earlier ({@link CTRun#deliversBefore}) and was not finally sent (a stuck run gives it up to the later delivery).
 */
@UtilityClass
public class ReturnPickupSendRule
{
	/** @param stored the pickup as stored, read under its row lock */
	public static boolean isSendable(@NonNull final I_M_ReturnPickup stored, @NonNull final CTRun run)
	{
		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(stored.getReturnPickupStatus());
		if (status == ReturnPickupStatus.OPEN)
		{
			return true;
		}
		if (status != ReturnPickupStatus.SENT)
		{
			return false;
		}
		final CTRun storedRun = CTRun.ofReturnPickupOrNull(stored);
		if (storedRun == null)
		{
			return false;
		}
		return storedRun.isSameRun(run)
				|| (storedRun.deliversBefore(run) && !stored.isCT_FinalSent());
	}
}
