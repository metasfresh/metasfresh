package de.metas.connecttransport.lock;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.result.CTEventApplier;
import de.metas.connecttransport.result.CTWaitingFinishesResult;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocDAO;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.quantity.Quantity;
import de.metas.user.UserId;
import de.metas.user.api.IUserDAO;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.Env;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Takes an order off the Connect-Transport tour by hand (back-office), schedule by schedule:
 * <ol>
 * <li>the current planning is delivered and a draft shipment of the schedule exists: refuse;</li>
 * <li>delivered, something still open, nothing shipped: refuse;</li>
 * <li>delivered, something still open, something shipped: the delivered planning stays as is, the open remainder gets a new
 * current planning that leaves the run of the delivered one (no later send of that run carries it) and the schedule is unlocked;</li>
 * <li>not delivered: the planning re-enters ({@link CTReEntryReason#BACKOFFICE_RELEASE}).</li>
 * </ol>
 * The release takes the locks of the runs its plannings are keyed for ({@link CTRunLock}) before it reads the state it decides on, so it is
 * serialised with the sends of those runs and their success handling. A stop whose finish waits for its PDF counts as delivered: the finish is applied
 * first ({@link CTEventApplier#applyWaitingFinishesOfStops}).
 * A refusal of one schedule refuses the whole release before anything is changed. A release that changed something writes one comment on the sales order; a no-op release (everything delivered, nothing open) writes none.
 */
@Service
public class CTLockService
{
	public static final AdMessageKey MSG_DeliveredShipmentInDraft = AdMessageKey.of("de.metas.connecttransport.ReleaseDeliveredShipmentInDraft");
	public static final AdMessageKey MSG_DeliveredCompleteShipmentFirst = AdMessageKey.of("de.metas.connecttransport.ReleaseDeliveredCompleteShipmentFirst");
	public static final AdMessageKey MSG_OrderNotCTRelevant = AdMessageKey.of("de.metas.connecttransport.OrderNotCTRelevant");
	public static final AdMessageKey MSG_LockReleasedComment = AdMessageKey.of("de.metas.connecttransport.LockReleasedComment");

	private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IShipmentScheduleAllocDAO shipmentScheduleAllocDAO = Services.get(IShipmentScheduleAllocDAO.class);
	private final IUserDAO userDAO = Services.get(IUserDAO.class);
	private final IMsgBL msgBL = Services.get(IMsgBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final DeliveryPlanningService deliveryPlanningService;
	@NonNull private final CTReEntryService reEntryService;
	@NonNull private final CommentsRepository commentsRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTEventApplier eventApplier;
	@NonNull private final DeadlockRetryPolicy deadlockRetryPolicy;

	@Autowired
	public CTLockService(
			@NonNull final CTPlanningEnsurer planningEnsurer,
			@NonNull final DeliveryPlanningService deliveryPlanningService,
			@NonNull final CTReEntryService reEntryService,
			@NonNull final CommentsRepository commentsRepository,
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository,
			@NonNull final CTEventApplier eventApplier)
	{
		this(planningEnsurer, deliveryPlanningService, reEntryService, commentsRepository, runLock, planningRepository, eventApplier, DeadlockRetryPolicy.DEFAULT);
	}

	@VisibleForTesting
	CTLockService(
			@NonNull final CTPlanningEnsurer planningEnsurer,
			@NonNull final DeliveryPlanningService deliveryPlanningService,
			@NonNull final CTReEntryService reEntryService,
			@NonNull final CommentsRepository commentsRepository,
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository,
			@NonNull final CTEventApplier eventApplier,
			@NonNull final DeadlockRetryPolicy deadlockRetryPolicy)
	{
		this.planningEnsurer = planningEnsurer;
		this.deliveryPlanningService = deliveryPlanningService;
		this.reEntryService = reEntryService;
		this.commentsRepository = commentsRepository;
		this.runLock = runLock;
		this.planningRepository = planningRepository;
		this.eventApplier = eventApplier;
		this.deadlockRetryPolicy = deadlockRetryPolicy;
	}

	/** @return {@code true} if a shipment schedule of the order was ever in a Connect-Transport file: only such an order can be released */
	public boolean hasCTRelevantSchedule(@NonNull final OrderId orderId)
	{
		return planningRepository.existsInAnyFileByOrderId(orderId);
	}

	/**
	 * Runs and commits in a transaction of its own, independently of the caller's transaction; repeated as a whole on a DB deadlock.
	 * The caller must not hold row locks.
	 *
	 * @param reason free text, written to the comment on the sales order
	 * @throws AdempiereException if a schedule of the order is refused (delivered with a draft shipment, or delivered and open with nothing shipped); nothing is changed then
	 */
	public void releaseByBackOffice(@NonNull final OrderId orderId, @NonNull final String reason)
	{
		// New transaction: a deadlock aborts the whole DB transaction, so only a transaction of its own can be run again.
		// Removable once the process framework itself repeats a process transaction on a deadlock.
		deadlockRetryPolicy.run(() -> trxManager.runInNewTrx(() -> releaseInTrx(orderId, reason)), orderId);
	}

	private void releaseInTrx(final OrderId orderId, final String reason)
	{
		final String orderDocumentNo = orderDAO.getById(orderId).getDocumentNo();
		// decided on what is read under the locks of the plannings' runs: a send or its success that committed meanwhile is seen, and none
		// of those runs can send or lock the order again before this release committed
		final List<ScheduleAndPlanning> candidates = retrieveCandidatesWithoutWaitingFinishes(orderId, orderDocumentNo);

		assertNoDraftShipment(candidates, orderDocumentNo); // checked first: a draft shipment refuses even if something was shipped
		assertShippedPartOfOpenDelivered(candidates, orderDocumentNo);

		boolean released = false;
		final List<DeliveryPlanningId> notDeliveredPlannings = new ArrayList<>();
		for (final ScheduleAndPlanning candidate : candidates)
		{
			if (candidate.isDelivered())
			{
				released |= releaseRemainder(candidate);
			}
			else
			{
				notDeliveredPlannings.add(DeliveryPlanningId.ofRepoId(candidate.planning.getM_Delivery_Planning_ID()));
			}
		}
		reEntryService.reset(notDeliveredPlannings, CTReEntryReason.BACKOFFICE_RELEASE);
		released |= !notDeliveredPlannings.isEmpty();

		if (!released)
		{
			return; // nothing was released, so nothing to note
		}
		commentsRepository.createCommentEntry(buildComment(reason), TableRecordReference.of(I_C_Order.Table_Name, orderId));
	}

	/**
	 * A stop whose finish waits for its PDF is delivered for Connect-Transport: its finish is applied first, under the locks of the runs, and the
	 * schedules are read again, so the release handles it as a delivered one.
	 *
	 * @throws AdempiereException if a waiting finish of the order's stops cannot be read (reported): the stop may be delivered, so nothing is released
	 */
	private List<ScheduleAndPlanning> retrieveCandidatesWithoutWaitingFinishes(final OrderId orderId, final String orderDocumentNo)
	{
		final List<ScheduleAndPlanning> candidates = runLock.readUnderRunLocks(() -> retrieveSchedulesWithPlanning(orderId), CTLockService::toPlannings);
		final CTWaitingFinishesResult waitingFinishes = eventApplier.applyWaitingFinishesOfStops(toPlannings(candidates));
		if (!waitingFinishes.getUnreadablePlanningIds().isEmpty())
		{
			throw new AdempiereException("Order " + orderDocumentNo + " not released: a Connect-Transport result of its stop that waits for its proof of delivery "
					+ "cannot be read, so the stop may be delivered (see AD_Issue)");
		}
		if (!waitingFinishes.isAnyWaiting())
		{
			return candidates;
		}
		return runLock.readUnderRunLocks(() -> retrieveSchedulesWithPlanning(orderId), CTLockService::toPlannings);
	}

	/**
	 * A schedule without a current planning is skipped on purpose: the lock is only ever set by a final send, which sets it on the
	 * schedule of a planning that carries a stop key ({@code CTSendService#lockFinallySentRun}), and a UI delete of the last planning of
	 * an order line is blocked ({@code DeliveryPlanningService#validateDeletion} — which guards UI-action deletes only). So in practice a
	 * locked schedule has a planning; only a non-UI delete/deactivation could bypass that, and such a schedule would simply be skipped
	 * (left for the next release) rather than mishandled.
	 */
	private List<ScheduleAndPlanning> retrieveSchedulesWithPlanning(final OrderId orderId)
	{
		final List<I_M_ShipmentSchedule> schedules = shipmentScheduleBL.retrieveActiveByOrderId(orderId);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings = planningEnsurer.getCurrentPlannings(
				schedules.stream().map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID())).collect(ImmutableList.toImmutableList()));

		final ImmutableList.Builder<ScheduleAndPlanning> result = ImmutableList.builder();
		for (final I_M_ShipmentSchedule schedule : schedules)
		{
			final I_M_Delivery_Planning planning = currentPlannings.get(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()));
			if (planning != null)
			{
				result.add(new ScheduleAndPlanning(schedule, planning));
			}
		}
		return result.build();
	}

	private static List<I_M_Delivery_Planning> toPlannings(final List<ScheduleAndPlanning> candidates)
	{
		return candidates.stream().map(candidate -> candidate.planning).collect(ImmutableList.toImmutableList());
	}

	private void assertNoDraftShipment(final List<ScheduleAndPlanning> candidates, final String orderDocumentNo)
	{
		final Set<ShipmentScheduleId> deliveredScheduleIds = candidates.stream()
				.filter(ScheduleAndPlanning::isDelivered)
				.map(ScheduleAndPlanning::getScheduleId)
				.collect(ImmutableSet.toImmutableSet());
		if (!shipmentScheduleAllocDAO.getScheduleIdsWithDraftShipmentAllocations(deliveredScheduleIds).isEmpty())
		{
			throw new AdempiereException(MSG_DeliveredShipmentInDraft, orderDocumentNo).markAsUserValidationError();
		}
	}

	private void assertShippedPartOfOpenDelivered(final List<ScheduleAndPlanning> candidates, final String orderDocumentNo)
	{
		for (final ScheduleAndPlanning candidate : candidates)
		{
			if (candidate.isDelivered() && isOpen(candidate.schedule) && getQtyShipped(candidate.schedule).signum() <= 0)
			{
				throw new AdempiereException(MSG_DeliveredCompleteShipmentFirst, orderDocumentNo).markAsUserValidationError();
			}
		}
	}

	/** Delivered with something shipped: the delivered planning is not touched; the open quantity gets a new current planning that leaves the run of the delivered one (the next delivery day's run carries it). */
	private boolean releaseRemainder(final ScheduleAndPlanning candidate)
	{
		final I_M_ShipmentSchedule schedule = candidate.schedule;
		if (!isOpen(schedule))
		{
			return false; // delivered completely: nothing to do
		}

		final Quantity qtyOpen = getQtyOpen(schedule);
		deliveryPlanningService.generateOutgoingDeliveryPlanning(schedule); // returns void: the new planning is the newest one
		final I_M_Delivery_Planning remainderPlanning = planningEnsurer.getCurrentPlanning(candidate.getScheduleId())
				.filter(planning -> planning.getM_Delivery_Planning_ID() != candidate.planning.getM_Delivery_Planning_ID())
				.orElseThrow(() -> new AdempiereException("No new delivery planning was created for the remainder of " + candidate.getScheduleId()));
		remainderPlanning.setPlannedLoadedQuantity(qtyOpen.toBigDecimal()); // the interceptor copies it to PlannedDischargeQuantity
		remainderPlanning.setCT_ReEntryFromRunDate(candidate.planning.getCT_RunDate()); // the delivered planning keeps its run date: no later send of that run carries the remainder
		planningRepository.save(remainderPlanning);

		schedule.setIsDeliveryDataLocked(false);
		shipmentScheduleBL.save(schedule);
		return true;
	}

	private boolean isOpen(final I_M_ShipmentSchedule schedule)
	{
		return getQtyOpen(schedule).signum() > 0;
	}

	private Quantity getQtyOpen(final I_M_ShipmentSchedule schedule)
	{
		return shipmentScheduleBL.getQtyOrdered(schedule).subtract(shipmentScheduleBL.getQtyDelivered(schedule));
	}

	private BigDecimal getQtyShipped(final I_M_ShipmentSchedule schedule)
	{
		return shipmentScheduleBL.getQtyDelivered(schedule).toBigDecimal(); // as stored, no recompute
	}

	private String buildComment(final String reason)
	{
		final Optional<UserId> userId = Env.getLoggedUserIdIfExists();
		final String userName = userId.map(userDAO::retrieveUserFullName).orElse("Connect-Transport");
		final ZonedDateTime now = SystemTime.asZonedDateTime();
		return msgBL.getTranslatableMsgText(MSG_LockReleasedComment, userName, TranslatableStrings.dateAndTime(now), reason)
				.translate(Env.getADLanguageOrBaseLanguage());
	}

	@RequiredArgsConstructor
	private static class ScheduleAndPlanning
	{
		@NonNull final I_M_ShipmentSchedule schedule;
		@NonNull final I_M_Delivery_Planning planning;

		ShipmentScheduleId getScheduleId()
		{
			return ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
		}

		boolean isDelivered()
		{
			return CTPlanningStatus.isDeliveredCode(planning.getCT_Status());
		}
	}
}
