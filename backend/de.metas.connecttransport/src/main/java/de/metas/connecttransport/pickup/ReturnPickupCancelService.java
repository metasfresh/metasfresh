package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTFinalSends;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.time.LocalDate;

/**
 * "Stornieren" of a return pickup (status {@code X}, key cleared):
 * <ul>
 * <li>open: always;</li>
 * <li>sent, before the final send of its run: the next file of its run leaves it out, so Connect-Transport deletes it;</li>
 * <li>sent with the final send of its run (a final send that is pending or ends the run, {@link CTFinalSends#exists}: Connect-Transport may
 * have the file): only once its delivery date has passed (a sent
 * pickup has no result of its run yet), so it is never stuck; if the goods are still at the customer, the back office enters a new pickup;</li>
 * <li>picked up, received or cancelled: never.</li>
 * </ul>
 * A keyed pickup is decided under the lock of its run (no send, result or upload of that run changes it meanwhile); the write is a
 * compare-and-set on the stored row. If the pickup changed between the decision and the write (e.g. a send keyed it), the decision is taken
 * once more on the new state.
 */
@Service
@RequiredArgsConstructor
public class ReturnPickupCancelService
{
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final ReturnPickupRepository returnPickupRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTFinalSends finalSends;

	/** Runs in the caller's transaction, or in a new one: the run lock and the row lock hold until its end. */
	public void cancel(@NonNull final ReturnPickupId id)
	{
		trxManager.runInThreadInheritedTrx(() -> {
			if (!tryCancel(id))
			{
				tryCancelOrRefuse(id);
			}
		});
	}

	private void tryCancelOrRefuse(@NonNull final ReturnPickupId id)
	{
		if (!tryCancel(id))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotCancellable).markAsUserValidationError();
		}
	}

	/** @return {@code false} if the pickup changed between the decision and the write */
	private boolean tryCancel(@NonNull final ReturnPickupId id)
	{
		final I_M_ReturnPickup pickup = runLock.readUnderRunLocksOfRuns(
				() -> returnPickupRepository.getById(id),
				read -> {
					final CTRun run = CTRun.ofReturnPickupOrNull(read);
					return run != null ? ImmutableSet.of(run) : ImmutableSet.of();
				});

		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(pickup.getReturnPickupStatus());
		final CTRun run = CTRun.ofReturnPickupOrNull(pickup);
		assertCancellable(pickup, status, run);
		return returnPickupRepository.markCancelled(id, status, status == ReturnPickupStatus.SENT ? run : null);
	}

	private void assertCancellable(@NonNull final I_M_ReturnPickup pickup, @NonNull final ReturnPickupStatus status, @Nullable final CTRun run)
	{
		if (!isCancellableStatus(status))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotCancellable).markAsUserValidationError();
		}
		if (status == ReturnPickupStatus.SENT && isWithFinalSend(pickup, run) && !isDeliveryDatePassed(pickup))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupFinallySent).markAsUserValidationError();
		}
	}

	private boolean isWithFinalSend(@NonNull final I_M_ReturnPickup pickup, @Nullable final CTRun run)
	{
		return pickup.isCT_FinalSent() || (run != null && finalSends.exists(run));
	}

	private boolean isDeliveryDatePassed(@NonNull final I_M_ReturnPickup pickup)
	{
		final LocalDate deliveryDate = TimeUtil.asLocalDate(pickup.getCT_DeliveryDate());
		final LocalDate today = SystemTime.asLocalDate(orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(pickup.getAD_Org_ID())));
		return deliveryDate != null && deliveryDate.isBefore(today);
	}

	/** @return {@code true} if the status leaves the pickup cancellable at all (the process is offered for it) */
	public static boolean isCancellableStatus(@NonNull final ReturnPickupStatus status)
	{
		return status == ReturnPickupStatus.OPEN || status == ReturnPickupStatus.SENT;
	}
}
