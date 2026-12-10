package de.metas.connecttransport.reentry;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.TreeSet;

/**
 * Nightly re-entry of open orders of past runs whose delivery day is over: the run at 02:00 of day {@code D} resets, via
 * {@link CTReEntryService#reset(java.util.Collection, CTReEntryReason)} with {@link CTReEntryReason#NIGHTLY} (the lock stays), every
 * <b>current</b> planning that was finally sent, is not delivered ({@code CT_Status} is not {@code D}), whose schedule is still open
 * (not processed, not closed, open quantity &gt; 0) and whose delivery is over:
 * {@code CT_DeliveryDate <= D - 1} for both tour types (night tour: the delivery date is the arrival morning X + 1, so the reset is in the night
 * of X + 2).
 * A planning that Connect-Transport reported as delivered is never reset; if its schedule is still open it is a <i>waiting remainder</i>
 * (until the back-office releases it). One notification lists the reset orders and the waiting remainders, when either list is not empty.
 */
@Service
@RequiredArgsConstructor
public class CTReEntryNightlyService
{
	private final IShipmentSchedulePA shipmentSchedulePA = Services.get(IShipmentSchedulePA.class);
	private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTReEntryService reEntryService;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;

	/**
	 * @param today the day {@code D} of the nightly run, in the org time zone
	 */
	public CTReEntryNightlyResult reEnterOpenOrdersOfPastRuns(@NonNull final LocalDate today)
	{
		// decided under the locks of the runs of the plannings to reset: a release or a send of such a run that committed meanwhile is seen
		final Candidates candidates = runLock.readUnderRunLocks(() -> retrieveCandidates(today), Candidates::getToReset);

		final ImmutableList<DeliveryPlanningId> resetPlanningIds = candidates.getToReset().stream()
				.map(planning -> DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()))
				.collect(ImmutableList.toImmutableList());
		reEntryService.reset(resetPlanningIds, CTReEntryReason.NIGHTLY);

		if (!candidates.getResetOrderNos().isEmpty() || !candidates.getWaitingRemainderOrderNos().isEmpty())
		{
			notifier.notifyReEntered(ImmutableList.copyOf(candidates.getResetOrderNos()), ImmutableList.copyOf(candidates.getWaitingRemainderOrderNos()));
		}
		return new CTReEntryNightlyResult(resetPlanningIds.size(), candidates.getWaitingRemainderOrderNos().size());
	}

	private Candidates retrieveCandidates(final LocalDate today)
	{
		final TreeSet<String> resetOrderNos = new TreeSet<>();
		final ImmutableList.Builder<I_M_Delivery_Planning> toReset = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : planningRepository.getFinallySentOfUnprocessedSchedules())
		{
			final I_M_ShipmentSchedule schedule = getScheduleIfOpenAndCurrent(planning);
			if (schedule == null
					|| X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status())
					|| !isDeliveryOver(planning, today))
			{
				continue;
			}
			toReset.add(planning);
			resetOrderNos.add(getOrderNo(schedule));
		}

		final TreeSet<String> waitingRemainderOrderNos = new TreeSet<>();
		for (final I_M_Delivery_Planning planning : planningRepository.getDeliveredOfUnprocessedSchedules())
		{
			final I_M_ShipmentSchedule schedule = getScheduleIfOpenAndCurrent(planning);
			if (schedule != null)
			{
				waitingRemainderOrderNos.add(getOrderNo(schedule));
			}
		}

		return new Candidates(toReset.build(), resetOrderNos, waitingRemainderOrderNos);
	}

	@Value
	private static class Candidates
	{
		@NonNull ImmutableList<I_M_Delivery_Planning> toReset;
		@NonNull TreeSet<String> resetOrderNos;
		@NonNull TreeSet<String> waitingRemainderOrderNos;
	}

	/** @return the planning's schedule if the planning is the schedule's current one and the schedule is open; else {@code null} */
	@Nullable
	private I_M_ShipmentSchedule getScheduleIfOpenAndCurrent(final I_M_Delivery_Planning planning)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
		if (scheduleId == null)
		{
			return null;
		}

		final boolean isCurrent = planningEnsurer.getCurrentPlanning(scheduleId)
				.map(current -> current.getM_Delivery_Planning_ID() == planning.getM_Delivery_Planning_ID())
				.orElse(false);
		if (!isCurrent)
		{
			return null; // a remainder has a newer current planning
		}

		final I_M_ShipmentSchedule schedule = shipmentSchedulePA.getById(scheduleId);
		return isOpen(schedule) ? schedule : null;
	}

	private boolean isOpen(final I_M_ShipmentSchedule schedule)
	{
		return !schedule.isProcessed()
				&& !schedule.isClosed()
				&& shipmentScheduleBL.getQtyOrdered(schedule).subtract(shipmentScheduleBL.getQtyDelivered(schedule)).signum() > 0;
	}

	/** Delivery date &lt;= D - 1 (day tour: delivered on its delivery date; night tour: the delivery date is already the arrival morning X + 1). */
	private static boolean isDeliveryOver(final I_M_Delivery_Planning planning, final LocalDate today)
	{
		final LocalDate deliveryDate = TimeUtil.asLocalDate(planning.getCT_DeliveryDate());
		final String tourTypeCode = planning.getCT_TourType();
		if (deliveryDate == null || tourTypeCode == null)
		{
			return false;
		}

		return !deliveryDate.isAfter(today.minusDays(1));
	}

	private String getOrderNo(final I_M_ShipmentSchedule schedule)
	{
		final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
		return orderId != null
				? orderDAO.getById(orderId).getDocumentNo()
				: "M_ShipmentSchedule_ID=" + schedule.getM_ShipmentSchedule_ID();
	}
}
