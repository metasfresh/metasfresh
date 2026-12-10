package de.metas.connecttransport.lock;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.ShipmentScheduleQuery;
import de.metas.inoutcandidate.ShipmentScheduleRepository;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocDAO;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.quantity.Quantity;
import de.metas.user.UserId;
import de.metas.user.api.IUserDAO;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Takes an order off the Connect-Transport tour by hand (back-office), schedule by schedule:
 * <ol>
 * <li>(iv) the current planning is delivered and a draft shipment of the schedule exists: refuse;</li>
 * <li>(iii) delivered, something still open, nothing shipped: refuse;</li>
 * <li>(ii) delivered, something still open, something shipped: the delivered planning stays as is, the open remainder gets a new
 * current planning that leaves the run of the delivered one (no later send of that run carries it) and the schedule is unlocked;</li>
 * <li>(i) not delivered: the planning re-enters ({@link CTReEntryReason#BACKOFFICE_RELEASE}).</li>
 * </ol>
 * The release takes the locks of the runs its plannings are keyed for ({@link CTRunLock}) before it reads the state it decides on, so it is
 * serialised with the sends of those runs and their success handling.
 * A refusal of one schedule refuses the whole release before anything is changed. A release that changed something writes one comment on the sales order; a no-op release (everything delivered, nothing open) writes none.
 */
@Service
@RequiredArgsConstructor
public class CTLockService
{
	public static final AdMessageKey MSG_DeliveredShipmentInDraft = AdMessageKey.of("de.metas.connecttransport.ReleaseDeliveredShipmentInDraft");
	public static final AdMessageKey MSG_DeliveredCompleteShipmentFirst = AdMessageKey.of("de.metas.connecttransport.ReleaseDeliveredCompleteShipmentFirst");

	private static final DateTimeFormatter COMMENT_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IShipmentScheduleAllocDAO shipmentScheduleAllocDAO = Services.get(IShipmentScheduleAllocDAO.class);
	private final IUserDAO userDAO = Services.get(IUserDAO.class);

	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final DeliveryPlanningService deliveryPlanningService;
	@NonNull private final CTReEntryService reEntryService;
	@NonNull private final CommentsRepository commentsRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final ShipmentScheduleRepository shipmentScheduleRepository;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;

	/** @return {@code true} if the order has a shipment schedule that was ever put into a Connect-Transport file: only such an order can be released */
	public boolean hasCTRelevantSchedule(@NonNull final OrderId orderId)
	{
		return shipmentScheduleRepository.existsByQuery(ShipmentScheduleQuery.builder()
				.queryFilter(queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
						.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
						.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsCT_Relevant, true))
				.build());
	}

	/**
	 * @param reason free text, written to the comment on the sales order
	 * @throws AdempiereException if a schedule of the order is refused (cases iii / iv); nothing is changed then
	 */
	public void releaseByBackOffice(@NonNull final OrderId orderId, @NonNull final String reason)
	{
		final String orderDocumentNo = InterfaceWrapperHelper.load(orderId, I_C_Order.class).getDocumentNo();
		// decided on what is read under the locks of the plannings' runs: a send or its success that committed meanwhile is seen, and none
		// of those runs can send or lock the order again before this release committed
		final List<ScheduleAndPlanning> candidates = runLock.readUnderRunLocks(
				() -> retrieveSchedulesWithPlanning(orderId),
				CTLockService::toPlannings);

		assertNoDraftShipment(candidates, orderDocumentNo); // (iv) first
		assertShippedPartOfOpenDelivered(candidates, orderDocumentNo); // (iii)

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
		reEntryService.reset(notDeliveredPlannings, CTReEntryReason.BACKOFFICE_RELEASE); // (i)
		released |= !notDeliveredPlannings.isEmpty();

		if (!released)
		{
			return; // nothing was released, so nothing to note
		}
		commentsRepository.createCommentEntry(buildComment(reason), TableRecordReference.of(I_C_Order.Table_Name, orderId));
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
		final ImmutableList.Builder<ScheduleAndPlanning> result = ImmutableList.builder();
		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.list(I_M_ShipmentSchedule.class)
				.forEach(schedule -> planningEnsurer.getCurrentPlanning(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
						.ifPresent(planning -> result.add(new ScheduleAndPlanning(schedule, planning))));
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

	/** (ii): the delivered planning is not touched; the open quantity gets a new current planning that leaves the run of the delivered one (the next delivery day's run carries it). */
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

		schedule.setIsCT_Locked(false);
		schedule.setIsCT_ReadyForPicking(false);
		InterfaceWrapperHelper.saveRecord(schedule);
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
		return "Connect-Transport-Sperre aufgehoben von " + userName + " am " + COMMENT_TIMESTAMP_FORMAT.format(now) + ": " + reason;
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
			return X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status());
		}
	}
}
