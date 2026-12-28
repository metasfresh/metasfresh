package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * "Stornieren" of a return pickup (status {@code X}, key cleared):
 * <ul>
 * <li>open: always;</li>
 * <li>sent, not finally: the next file of its run leaves it out, so Connect-Transport deletes it;</li>
 * <li>finally sent: only once its delivery date has passed without a result, so it is never stuck (if the goods are still at the customer, the back
 * office enters a new pickup);</li>
 * <li>picked up, received or cancelled: never.</li>
 * </ul>
 * A keyed pickup is decided under the lock of its run (no send, result or upload of that run changes it meanwhile); the write is a
 * compare-and-set on the stored row.
 */
@Service
@RequiredArgsConstructor
public class ReturnPickupCancelService
{
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ReturnPickupRepository returnPickupRepository;
	@NonNull private final CTRunLock runLock;

	public void cancel(@NonNull final ReturnPickupId id)
	{
		final I_M_ReturnPickup pickup = runLock.readUnderRunLocksOfRuns(
				() -> returnPickupRepository.getById(id),
				read -> {
					final CTRun run = CTRun.ofReturnPickupOrNull(read);
					return run != null ? ImmutableSet.of(run) : ImmutableSet.of();
				});

		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(pickup.getReturnPickupStatus());
		assertCancellable(pickup, status);
		if (!returnPickupRepository.markCancelled(id, status))
		{
			// changed since it was read (e.g. CT reported it picked up): the new status stays
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotCancellable).markAsUserValidationError();
		}
	}

	private void assertCancellable(@NonNull final I_M_ReturnPickup pickup, @NonNull final ReturnPickupStatus status)
	{
		if (status != ReturnPickupStatus.OPEN && status != ReturnPickupStatus.SENT)
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotCancellable).markAsUserValidationError();
		}
		if (status == ReturnPickupStatus.SENT && pickup.isCT_FinalSent() && !isDeliveryDatePassedWithoutResult(pickup))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupFinallySent).markAsUserValidationError();
		}
	}

	private boolean isDeliveryDatePassedWithoutResult(@NonNull final I_M_ReturnPickup pickup)
	{
		final LocalDate deliveryDate = TimeUtil.asLocalDate(pickup.getCT_DeliveryDate());
		final LocalDate today = SystemTime.asLocalDate(orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(pickup.getAD_Org_ID())));
		return deliveryDate != null
				&& deliveryDate.isBefore(today)
				&& pickup.getCT_ResultAt() == null;
	}
}
