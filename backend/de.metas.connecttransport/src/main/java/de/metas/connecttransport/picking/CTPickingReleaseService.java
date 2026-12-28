package de.metas.connecttransport.picking;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.CTBackOfficeComment;
import de.metas.connecttransport.lock.CTLockService;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTShippingTypeFilter;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderBL;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;

/**
 * "Release for picking without Connect-Transport": the back office releases a sales order for picking by hand, e.g. when Connect-Transport's tour
 * assignment does not come. The current planning of every open Connect-Transport schedule of the order gets {@code CT_PickingReleasedAt}, which opens
 * {@link CTPickingGate} for it; the note goes into one comment on the order.
 * <p>
 * A stop Connect-Transport reported delivered is left out: the gate never opens for it (an open remainder gets its own planning by the lock release,
 * {@code C_Order_CT_ReleaseLock}); an order with nothing else to release is refused. The planning leaving its run (re-entry, a send that drops it or
 * keys it for another run, {@link de.metas.connecttransport.send.CTRunTours#leaveRun}) clears the release: the gate applies again.
 */
@Service
@RequiredArgsConstructor
public class CTPickingReleaseService
{
	public static final AdMessageKey MSG_PickingReleasedComment = AdMessageKey.of("de.metas.connecttransport.PickingReleasedComment");
	public static final AdMessageKey MSG_DeliveredNotReleasable = AdMessageKey.of("de.metas.connecttransport.PickingReleaseDeliveredStop");

	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IOrderBL orderBL = Services.get(IOrderBL.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTShippingTypeFilter shippingTypeFilter;
	@NonNull private final CommentsRepository commentsRepository;

	/** @return {@code true} if the order has an open (not processed) Connect-Transport schedule ({@link CTShippingTypeFilter}): only such an order can be released */
	public boolean hasOpenCTSchedule(@NonNull final OrderId orderId)
	{
		return !getOpenCTScheduleIds(orderId).isEmpty();
	}

	/**
	 * @param note free text, written to the comment on the sales order
	 * @throws AdempiereException if the order has no open Connect-Transport schedule, or only such whose stop Connect-Transport reported
	 *                             delivered; nothing is changed then
	 */
	public void releaseForPicking(@NonNull final OrderId orderId, @NonNull final String note)
	{
		final ImmutableList<ShipmentScheduleId> scheduleIds = getOpenCTScheduleIds(orderId);
		if (scheduleIds.isEmpty())
		{
			throw new AdempiereException(CTLockService.MSG_OrderNotCTRelevant).markAsUserValidationError();
		}

		// a stop Connect-Transport reported delivered stays held back by the gate whatever the release says: it is left out
		final ImmutableList<I_M_Delivery_Planning> releasable = planningEnsurer.ensureCurrentPlannings(scheduleIds).values().stream()
				.filter(planning -> !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()))
				.collect(ImmutableList.toImmutableList());
		if (releasable.isEmpty())
		{
			throw new AdempiereException(MSG_DeliveredNotReleasable, orderBL.getDocumentNoById(orderId)).markAsUserValidationError();
		}

		final Timestamp now = SystemTime.asTimestamp();
		for (final I_M_Delivery_Planning planning : releasable)
		{
			planning.setCT_PickingReleasedAt(now);
			planningRepository.save(planning);
		}

		commentsRepository.createCommentEntry(CTBackOfficeComment.build(MSG_PickingReleasedComment, note), TableRecordReference.of(I_C_Order.Table_Name, orderId));
	}

	private ImmutableList<ShipmentScheduleId> getOpenCTScheduleIds(@NonNull final OrderId orderId)
	{
		final ImmutableList<I_M_ShipmentSchedule> openSchedules = shipmentScheduleBL.retrieveActiveByOrderId(orderId)
				.stream()
				.filter(schedule -> !schedule.isProcessed())
				.collect(ImmutableList.toImmutableList());
		final ImmutableSet<ShipmentScheduleId> ctScheduleIds = shippingTypeFilter.retainCTShippingType(openSchedules);
		return openSchedules.stream()
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.filter(ctScheduleIds::contains)
				.collect(ImmutableList.toImmutableList());
	}
}
