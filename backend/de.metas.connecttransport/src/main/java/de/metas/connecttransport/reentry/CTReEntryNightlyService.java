package de.metas.connecttransport.reentry;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.result.CTEventApplier;
import de.metas.connecttransport.result.CTWaitingFinishesResult;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Nightly re-entry of open orders of past runs whose delivery day is over: the run at 02:00 of day {@code D} resets, via
 * {@link CTReEntryService#reset(java.util.Collection, CTReEntryReason)} with {@link CTReEntryReason#NIGHTLY} (the lock stays), every
 * <b>current</b> planning that was finally sent, is not delivered ({@code CT_Status} is not {@code D}), whose schedule is still open
 * (not processed, not closed, open quantity &gt; 0) and whose delivery is over:
 * {@code CT_DeliveryDate <= D - 1} for both tour types (night tour: the delivery date is the arrival morning X + 1, so the reset is in the night
 * of X + 2).
 * A planning that Connect-Transport reported as delivered is never reset; if its schedule is still open it is a <i>waiting remainder</i>
 * (until the back-office releases it). A stop whose finish waits for its PDF counts as reported delivered: the finish is applied first
 * ({@link CTEventApplier#applyWaitingFinishesOfStops}). One notification lists the reset orders and the waiting remainders, when either list is not empty.
 */
@Service
public class CTReEntryNightlyService
{
	private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTReEntryService reEntryService;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTEventApplier eventApplier;
	@NonNull private final DeadlockRetryPolicy deadlockRetryPolicy;

	@Autowired
	public CTReEntryNightlyService(
			@NonNull final CTPlanningEnsurer planningEnsurer,
			@NonNull final CTReEntryService reEntryService,
			@NonNull final CTNotifier notifier,
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository,
			@NonNull final CTEventApplier eventApplier)
	{
		this(planningEnsurer, reEntryService, notifier, runLock, planningRepository, eventApplier, DeadlockRetryPolicy.DEFAULT);
	}

	@VisibleForTesting
	CTReEntryNightlyService(
			@NonNull final CTPlanningEnsurer planningEnsurer,
			@NonNull final CTReEntryService reEntryService,
			@NonNull final CTNotifier notifier,
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository,
			@NonNull final CTEventApplier eventApplier,
			@NonNull final DeadlockRetryPolicy deadlockRetryPolicy)
	{
		this.planningEnsurer = planningEnsurer;
		this.reEntryService = reEntryService;
		this.notifier = notifier;
		this.runLock = runLock;
		this.planningRepository = planningRepository;
		this.eventApplier = eventApplier;
		this.deadlockRetryPolicy = deadlockRetryPolicy;
	}

	/**
	 * Runs and commits in a transaction of its own, independently of the caller's transaction; repeated as a whole on a DB deadlock.
	 * The caller must not hold row locks.
	 *
	 * @param today the day {@code D} of the nightly run, in the org time zone
	 */
	public CTReEntryNightlyResult reEnterOpenOrdersOfPastRuns(@NonNull final LocalDate today)
	{
		// New transaction: a deadlock aborts the whole DB transaction, so only a transaction of its own can be run again.
		// Removable once the process framework itself repeats a process transaction on a deadlock.
		return deadlockRetryPolicy.call(() -> trxManager.callInNewTrx(() -> reEnterInTrx(today)), today);
	}

	private CTReEntryNightlyResult reEnterInTrx(final LocalDate today)
	{
		// decided under the locks of the runs of the plannings to reset: a release or a send of such a run that committed meanwhile is seen
		final Candidates candidates = retrieveCandidatesWithoutWaitingFinishes(today);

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

	/**
	 * A stop whose finish waits for its PDF is delivered for Connect-Transport and never re-enters: its finish is applied first, under the locks
	 * of the runs, and the candidates are read again. A stop whose waiting finish cannot be read may be delivered: it is not reset.
	 */
	private Candidates retrieveCandidatesWithoutWaitingFinishes(final LocalDate today)
	{
		final Candidates candidates = runLock.readUnderRunLocks(() -> retrieveCandidates(today, ImmutableSet.of()), Candidates::getToReset);
		final CTWaitingFinishesResult waitingFinishes = eventApplier.applyWaitingFinishesOfStops(candidates.getToReset());
		if (!waitingFinishes.isAnyWaiting())
		{
			return candidates;
		}
		return runLock.readUnderRunLocks(() -> retrieveCandidates(today, waitingFinishes.getUnreadablePlanningIds()), Candidates::getToReset);
	}

	/** @param mayBeDelivered plannings not to reset: their stop has a waiting finish that cannot be read */
	private Candidates retrieveCandidates(final LocalDate today, final Set<DeliveryPlanningId> mayBeDelivered)
	{
		final List<I_M_Delivery_Planning> finallySent = planningRepository.getFinallySentOfUnprocessedSchedules();
		final List<I_M_Delivery_Planning> delivered = planningRepository.getDeliveredOfUnprocessedSchedules();
		final OpenSchedules openSchedules = loadOpenSchedules(ImmutableList.<I_M_Delivery_Planning>builder().addAll(finallySent).addAll(delivered).build());

		final TreeSet<String> resetOrderNos = new TreeSet<>();
		final ImmutableList.Builder<I_M_Delivery_Planning> toReset = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : finallySent)
		{
			final I_M_ShipmentSchedule schedule = openSchedules.getScheduleIfOpenAndCurrent(planning);
			if (schedule == null
					|| CTPlanningStatus.isDeliveredCode(planning.getCT_Status())
					|| mayBeDelivered.contains(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()))
					|| !isDeliveryOver(planning, today))
			{
				continue;
			}
			toReset.add(planning);
			resetOrderNos.add(openSchedules.getOrderNo(schedule));
		}

		final TreeSet<String> waitingRemainderOrderNos = new TreeSet<>();
		for (final I_M_Delivery_Planning planning : delivered)
		{
			final I_M_ShipmentSchedule schedule = openSchedules.getScheduleIfOpenAndCurrent(planning);
			if (schedule != null)
			{
				waitingRemainderOrderNos.add(openSchedules.getOrderNo(schedule));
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

	/** Loads the current plannings, the open schedules and their orders of the given plannings, with one query per table. */
	private OpenSchedules loadOpenSchedules(final List<I_M_Delivery_Planning> plannings)
	{
		final ImmutableSet<ShipmentScheduleId> scheduleIds = plannings.stream()
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		if (scheduleIds.isEmpty())
		{
			return new OpenSchedules(ImmutableMap.of(), ImmutableMap.of(), ImmutableMap.of());
		}

		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings = planningEnsurer.getCurrentPlannings(scheduleIds);
		final ImmutableMap<ShipmentScheduleId, I_M_ShipmentSchedule> openSchedules = shipmentScheduleBL.getByIds(scheduleIds).entrySet().stream()
				.filter(entry -> isOpen(entry.getValue()))
				.collect(ImmutableMap.toImmutableMap(Map.Entry::getKey, Map.Entry::getValue));
		final ImmutableSet<OrderId> orderIds = openSchedules.values().stream()
				.map(schedule -> OrderId.ofRepoIdOrNull(schedule.getC_Order_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		final ImmutableMap<OrderId, String> documentNos = orderIds.isEmpty()
				? ImmutableMap.of()
				: orderDAO.getByIds(orderIds).stream().collect(ImmutableMap.toImmutableMap(order -> OrderId.ofRepoId(order.getC_Order_ID()), I_C_Order::getDocumentNo));
		return new OpenSchedules(currentPlannings, openSchedules, documentNos);
	}

	@Value
	private static class OpenSchedules
	{
		@NonNull ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings;
		@NonNull ImmutableMap<ShipmentScheduleId, I_M_ShipmentSchedule> openSchedules;
		@NonNull ImmutableMap<OrderId, String> orderDocumentNos;

		/** @return the planning's schedule if the planning is the schedule's current one and the schedule is open; else {@code null} */
		@Nullable
		I_M_ShipmentSchedule getScheduleIfOpenAndCurrent(final I_M_Delivery_Planning planning)
		{
			final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
			if (scheduleId == null)
			{
				return null;
			}

			final I_M_Delivery_Planning current = currentPlannings.get(scheduleId);
			if (current == null || current.getM_Delivery_Planning_ID() != planning.getM_Delivery_Planning_ID())
			{
				return null; // a remainder has a newer current planning
			}
			return openSchedules.get(scheduleId);
		}

		String getOrderNo(final I_M_ShipmentSchedule schedule)
		{
			final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
			return orderId != null
					? orderDocumentNos.get(orderId)
					: "M_ShipmentSchedule_ID=" + schedule.getM_ShipmentSchedule_ID();
		}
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
}
