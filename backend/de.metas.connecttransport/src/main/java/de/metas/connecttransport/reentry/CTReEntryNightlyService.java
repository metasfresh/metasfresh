package de.metas.connecttransport.reentry;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTTourType;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.IQuery;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;

/**
 * Nightly re-entry of open orders of past runs (D27, case (d)): the run at 02:00 of day {@code D} resets, via
 * {@link CTReEntryService#reset(java.util.Collection, CTReEntryReason)} with {@link CTReEntryReason#NIGHTLY} (the lock stays), every
 * <b>current</b> planning that was finally sent, is not delivered ({@code CT_Status} is not {@code D}), whose schedule is still open
 * (not processed, not closed, open quantity &gt; 0) and whose delivery is over:
 * <ul>
 * <li>Tagtour: {@code CT_DeliveryDate <= D - 1};</li>
 * <li>Nachttour: {@code CT_DeliveryDate <= D - 2} (the delivery date is the run date X; the goods arrive the morning of X + 1, so the order is
 * only open for sure from the night of X + 2).</li>
 * </ul>
 * A planning that Connect-Transport reported as delivered is never reset; if its schedule is still open it is a <i>waiting remainder</i>
 * (until the back-office releases it). One notification lists the reset orders and the waiting remainders, when either list is not empty.
 */
@Service
@RequiredArgsConstructor
public class CTReEntryNightlyService
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTReEntryService reEntryService;
	@NonNull private final CTNotifier notifier;

	/**
	 * @param today the day {@code D} of the nightly run, in the org time zone
	 */
	public CTReEntryNightlyResult reEnterOpenOrdersOfPastRuns(@NonNull final LocalDate today)
	{
		final TreeSet<String> resetOrderNos = new TreeSet<>();
		final ImmutableList.Builder<DeliveryPlanningId> resetPlanningIds = ImmutableList.builder();
		int resetCount = 0;
		for (final I_M_Delivery_Planning planning : retrieveFinallySentPlannings())
		{
			final I_M_ShipmentSchedule schedule = getScheduleIfOpenAndCurrent(planning);
			if (schedule == null
					|| X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status())
					|| !isDeliveryOver(planning, today))
			{
				continue;
			}
			resetPlanningIds.add(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()));
			resetOrderNos.add(getOrderNo(schedule));
			resetCount++;
		}

		final TreeSet<String> waitingRemainderOrderNos = new TreeSet<>();
		for (final I_M_Delivery_Planning planning : retrieveDeliveredPlannings())
		{
			final I_M_ShipmentSchedule schedule = getScheduleIfOpenAndCurrent(planning);
			if (schedule != null)
			{
				waitingRemainderOrderNos.add(getOrderNo(schedule));
			}
		}

		reEntryService.reset(resetPlanningIds.build(), CTReEntryReason.NIGHTLY);

		if (!resetOrderNos.isEmpty() || !waitingRemainderOrderNos.isEmpty())
		{
			notifier.notifyReEntered(ImmutableList.copyOf(resetOrderNos), ImmutableList.copyOf(waitingRemainderOrderNos));
		}
		return new CTReEntryNightlyResult(resetCount, waitingRemainderOrderNos.size());
	}

	@VisibleForTesting
	List<I_M_Delivery_Planning> retrieveFinallySentPlannings()
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true)
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, unprocessedSchedules())
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	@VisibleForTesting
	List<I_M_Delivery_Planning> retrieveDeliveredPlannings()
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_Status, X_M_Delivery_Planning.CT_STATUS_D)
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, unprocessedSchedules())
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/**
	 * Only open schedules are ever acted on; bounding the scans to unprocessed schedules keeps them from growing with every completed delivery.
	 */
	private IQuery<I_M_ShipmentSchedule> unprocessedSchedules()
	{
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.create();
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
			return null; // a remainder has a newer current planning (D36)
		}

		final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(scheduleId, I_M_ShipmentSchedule.class);
		return isOpen(schedule) ? schedule : null;
	}

	private boolean isOpen(final I_M_ShipmentSchedule schedule)
	{
		return !schedule.isProcessed()
				&& !schedule.isClosed()
				&& shipmentScheduleBL.getQtyOrdered(schedule).subtract(shipmentScheduleBL.getQtyDelivered(schedule)).signum() > 0;
	}

	/** Tagtour: delivery date &lt;= D - 1. Nachttour: delivery date &lt;= D - 2. */
	private static boolean isDeliveryOver(final I_M_Delivery_Planning planning, final LocalDate today)
	{
		final LocalDate deliveryDate = TimeUtil.asLocalDate(planning.getCT_DeliveryDate());
		final String tourTypeCode = planning.getCT_TourType();
		if (deliveryDate == null || tourTypeCode == null)
		{
			return false;
		}

		final int daysBetweenDeliveryDateAndRun = CTTourType.ofCode(tourTypeCode).isNight() ? 2 : 1;
		return !deliveryDate.isAfter(today.minusDays(daysBetweenDeliveryDateAndRun));
	}

	private static String getOrderNo(final I_M_ShipmentSchedule schedule)
	{
		final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
		return orderId != null
				? InterfaceWrapperHelper.load(orderId, I_C_Order.class).getDocumentNo()
				: "M_ShipmentSchedule_ID=" + schedule.getM_ShipmentSchedule_ID();
	}
}
