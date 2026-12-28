package de.metas.connecttransport.pickup;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTFinalSends;
import de.metas.connecttransport.send.CTRun;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * When a sent return pickup is in Connect-Transport's hands for good, and when that is over without a result: shared by "Stornieren" and
 * "Ware erhalten", so that a pickup is never stuck in either.
 */
@Component
@RequiredArgsConstructor
public class ReturnPickupFinalSendRule
{
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final CTFinalSends finalSends;

	/**
	 * @return {@code true} if the pickup went with the final send of its run, or that send is pending or ended the run ({@link CTFinalSends#exists}):
	 * Connect-Transport may have the file, no later file of the run leaves the pickup out
	 */
	public boolean isWithFinalSend(@NonNull final I_M_ReturnPickup pickup)
	{
		if (pickup.isCT_FinalSent())
		{
			return true;
		}
		final CTRun run = CTRun.ofReturnPickupOrNull(pickup);
		return run != null && finalSends.exists(run);
	}

	/** @return {@code true} if the pickup's delivery date is before today, in the time zone of its org (a sent pickup has no result of its run yet) */
	public boolean isDeliveryDatePassed(@NonNull final I_M_ReturnPickup pickup)
	{
		final LocalDate deliveryDate = TimeUtil.asLocalDate(pickup.getCT_DeliveryDate());
		final LocalDate today = SystemTime.asLocalDate(orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(pickup.getAD_Org_ID())));
		return deliveryDate != null && deliveryDate.isBefore(today);
	}
}
