package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimaps;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.label.async.CTTourLabelPrintEnqueuer;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTMasterDataLoader;
import de.metas.connecttransport.send.CTRecordsById;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTStopJsonMapper;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.document.sequence.IDocumentNoBuilderFactory;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.uom.UomId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Connect-Transport tour labels: one label per piece of a stop. A piece keeps its label ID for good, so a reprint shows the same ID; what the
 * label shows is read anew at every print (the tour and stop number as of the last tour assignment).
 * <p>
 * The labels of a stop print by themselves at the later of the start of a picking job for one of its orders ({@link #onPickingStarted}) and the
 * arrival of the stop's tour assignment ({@link #onTourAssigned}); each label once, or once more after the stop left its tour and came back
 * (labels "due" = not printed since, {@code CT_LastPrintedAt} empty). That print runs asynchronously, one work package per stop
 * ({@link CTTourLabelPrintEnqueuer}, {@link #printDueLabelsOfStop}). The back office prints all labels of a tour ({@link #printTour}) and
 * reprints the labels of an order or one label ({@link #reprintOrder}).
 */
@Service
@RequiredArgsConstructor
public class CTTourLabelService
{
	public static final AdMessageKey MSG_LabelNotOfOrder = AdMessageKey.of("de.metas.connecttransport.TourLabelNotOfOrder");
	public static final AdMessageKey MSG_NoTourLabels = AdMessageKey.of("de.metas.connecttransport.NoTourLabels");

	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);
	@NonNull private final CTTourLabelRepository labelRepository;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTTourRepository tourRepository;
	@NonNull private final CTTourLabelPrinter printer;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTMasterDataLoader masterDataLoader;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTTourLabelPrintEnqueuer printEnqueuer;
	@NonNull private final IDocumentNoBuilderFactory documentNoBuilderFactory;
	@NonNull private final CTSendRepository sendRepository;

	// ------------------------------------------------------------------ triggers

	/**
	 * Picking jobs started for the given shipment schedules (called after their commit). The labels of each Connect-Transport stop of these schedules
	 * print, once; a stop without tour assignment yet prints nothing and gives a notice per order: its labels print when the assignment arrives.
	 */
	public void onPickingStarted(@NonNull final Collection<ShipmentScheduleId> scheduleIds)
	{
		final Collection<I_M_Delivery_Planning> plannings = planningRepository.getCurrentPlannings(scheduleIds, CTMasterDataLoader.MAX_IDS_PER_QUERY).values();
		try
		{
			for (final List<I_M_Delivery_Planning> started : groupByStop(plannings).values())
			{
				// the labels of the not yet assigned plannings exist from the job start on (never printed): their assignment prints them, also if
				// the job is completed by then. Created under the lock of the stop's run, as the print of the stop creates labels too.
				// own transaction on purpose: called after the job start's commit, no caller transaction to join
				final List<I_M_Delivery_Planning> unassigned = started.stream().filter(planning -> !isAssigned(planning)).collect(ImmutableList.toImmutableList());
				if (!unassigned.isEmpty())
				{
					final ImmutableSet<Integer> unassignedIds = unassigned.stream().map(I_M_Delivery_Planning::getM_Delivery_Planning_ID).collect(ImmutableSet.toImmutableSet());
					trxManager.runInNewTrx(() -> ensureLabels(
							// re-read under the lock: a planning that left the stop or got its assignment meanwhile gets no waiting labels here
							runLock.readStopPlanningsUnderRunLocks(TimeUtil.asLocalDate(unassigned.get(0).getCT_RunDate()), Objects.requireNonNull(unassigned.get(0).getCT_StopKey()))
									.stream()
									.filter(planning -> unassignedIds.contains(planning.getM_Delivery_Planning_ID()) && !isAssigned(planning))
									.collect(ImmutableList.toImmutableList())));
					getOrderNos(unassigned).forEach(notifier::notifyLabelsWaitForTourAssignment);
				}

				started.stream().filter(CTTourLabelService::isAssigned).findFirst().ifPresent(printEnqueuer::enqueue);
			}
		}
		catch (final Exception ex)
		{
			notifyPrintFailed(plannings, ex);
		}
	}

	/**
	 * Connect-Transport assigned stops to tours ({@code tour_assigned}, called after its commit). A stop whose labels were printed and that the
	 * assignment moved (other tour or stop number) gives a "labels outdated" notice per order, the labels are not reprinted by themselves. The
	 * labels of a stop with a started picking job that are not printed yet print now.
	 */
	public void onTourAssigned(@NonNull final List<TourAssignment> assignments)
	{
		final List<I_M_Delivery_Planning> plannings = assignments.stream().map(TourAssignment::getPlanning).collect(ImmutableList.toImmutableList());
		try
		{
			notifyOutdatedLabels(assignments);

			final Map<StopKey, List<I_M_Delivery_Planning>> assignedByStop = groupByStop(plannings.stream().filter(CTTourLabelService::isAssigned).collect(ImmutableList.toImmutableList()));
			if (assignedByStop.isEmpty())
			{
				return;
			}
			// the state of all assigned stops, read once
			final List<I_M_Delivery_Planning> allStopPlannings = getStopPlannings(assignedByStop.values().stream().flatMap(List::stream).collect(ImmutableList.toImmutableList()));
			final Map<StopKey, List<I_M_Delivery_Planning>> allByStop = groupByStop(allStopPlannings);
			final ImmutableSet<ShipmentScheduleId> scheduleIds = getScheduleIds(allStopPlannings);
			final ImmutableSet<ShipmentScheduleId> inOpenJob = labelRepository.getScheduleIdsInOpenPickingJob(scheduleIds);
			final ImmutableSet<ShipmentScheduleId> picked = labelRepository.getScheduleIdsWithPickingJob(scheduleIds);
			final Map<Integer, Pieces> pieces = getPieces(allStopPlannings);
			final ImmutableListMultimap<Integer, I_CT_TourLabel> labels = Multimaps.index(
					labelRepository.getByPlanningIds(allStopPlannings.stream().map(CTTourLabelService::planningId).collect(ImmutableSet.toImmutableSet())),
					I_CT_TourLabel::getM_Delivery_Planning_ID);

			final List<I_M_Delivery_Planning> dueAgainAfterPicking = new ArrayList<>();
			assignedByStop.forEach((stop, stopPlannings) -> {
				final List<I_M_Delivery_Planning> allOfStop = allByStop.getOrDefault(stop, stopPlannings);
				final boolean pickingOpen = allOfStop.stream().anyMatch(planning -> inOpenJob.contains(scheduleId(planning)));
				// labels created at a job start before the assignment and never printed: that picking belongs to this stop (an earlier
				// delivery's labels were printed); not those of a voided job or of a failed manual print, they wait for the next job start
				final boolean pickedNotPrinted = allOfStop.stream()
						.filter(planning -> picked.contains(scheduleId(planning)))
						.anyMatch(planning -> labels.get(planning.getM_Delivery_Planning_ID()).stream()
								.anyMatch(label -> label.getCT_PrintCount() == 0 && pieces.getOrDefault(planning.getM_Delivery_Planning_ID(), Pieces.NONE).contains(label.getCT_PieceNo())));
				if (pickingOpen || pickedNotPrinted)
				{
					printEnqueuer.enqueue(stopPlannings.get(0));
					return;
				}
				// printed before and due again (the stop left its tour after a picking that is done, e.g. a cancelled tour): no job start prints
				// them again, the dispatcher is told to reprint. Not after a voided job: nothing was picked, the next job start prints them
				stopPlannings.stream()
						.filter(planning -> picked.contains(scheduleId(planning)))
						.filter(planning -> labels.get(planning.getM_Delivery_Planning_ID()).stream()
								.anyMatch(label -> label.getCT_PrintCount() > 0 && label.getCT_LastPrintedAt() == null && pieces.getOrDefault(planning.getM_Delivery_Planning_ID(), Pieces.NONE).contains(label.getCT_PieceNo())))
						.forEach(dueAgainAfterPicking::add);
			});
			notifyDueAgainLabels(dueAgainAfterPicking);
		}
		catch (final Exception ex)
		{
			notifyPrintFailed(plannings, ex);
		}
	}

	/** The "labels outdated - reprint" notice for the given plannings with labels due again after a done picking, once per order */
	private void notifyDueAgainLabels(@NonNull final List<I_M_Delivery_Planning> dueAgain)
	{
		if (dueAgain.isEmpty())
		{
			return;
		}
		final CTRecordsById<OrderId, I_C_Order> orders = masterDataLoader.getOrdersByIds(dueAgain.stream().map(planning -> OrderId.ofRepoId(planning.getC_Order_ID())).collect(ImmutableSet.toImmutableSet()));
		final Map<String, I_M_Delivery_Planning> dueAgainByOrderNo = new LinkedHashMap<>();
		dueAgain.forEach(planning -> dueAgainByOrderNo.putIfAbsent(orders.get(OrderId.ofRepoId(planning.getC_Order_ID())).getDocumentNo(), planning));
		dueAgainByOrderNo.forEach((orderNo, planning) ->
				notifier.notifyLabelsOutdated(orderNo, tourRepository.getById(CTTourId.ofRepoId(planning.getCT_Tour_ID())).getTourRef(), toStopNo(planning)));
	}

	private void notifyOutdatedLabels(@NonNull final List<TourAssignment> assignments)
	{
		final List<TourAssignment> moved = assignments.stream()
				.filter(assignment -> assignment.getBefore().isAssigned() && !assignment.getBefore().equals(StopPosition.of(assignment.getPlanning())))
				.collect(ImmutableList.toImmutableList());
		if (moved.isEmpty())
		{
			return;
		}

		final Set<DeliveryPlanningId> printedPlanningIds = labelRepository.getByPlanningIds(moved.stream().map(assignment -> planningId(assignment.getPlanning())).collect(ImmutableSet.toImmutableSet()))
				.stream()
				.filter(label -> label.getCT_LastPrintedAt() != null)
				.map(label -> DeliveryPlanningId.ofRepoId(label.getM_Delivery_Planning_ID()))
				.collect(ImmutableSet.toImmutableSet());
		final Map<String, TourAssignment> movedPrintedByOrderNo = new LinkedHashMap<>();
		final CTRecordsById<OrderId, I_C_Order> orders = masterDataLoader.getOrdersByIds(moved.stream().map(assignment -> OrderId.ofRepoId(assignment.getPlanning().getC_Order_ID())).collect(ImmutableSet.toImmutableSet()));
		for (final TourAssignment assignment : moved)
		{
			if (printedPlanningIds.contains(planningId(assignment.getPlanning())))
			{
				movedPrintedByOrderNo.putIfAbsent(orders.get(OrderId.ofRepoId(assignment.getPlanning().getC_Order_ID())).getDocumentNo(), assignment);
			}
		}
		movedPrintedByOrderNo.forEach((orderNo, assignment) -> {
			final I_M_Delivery_Planning planning = assignment.getPlanning();
			notifier.notifyLabelsOutdated(orderNo, tourRepository.getById(CTTourId.ofRepoId(planning.getCT_Tour_ID())).getTourRef(), toStopNo(planning));
		});
	}

	/**
	 * Prints the due labels (not printed since) of the stop of the given planning, creating the missing ones; called by the work package of
	 * {@link CTTourLabelPrintEnqueuer}. The labels are created and committed first, under the lock of the stop's run, so two prints of one stop do
	 * not create a piece's label twice; each label is then printed and marked printed on its own (see {@link #print}). A failure is notified (an
	 * automatic print has no user to tell); the labels printed before it stay printed, the others stay due.
	 * Nothing is printed if the planning left its tour meanwhile: its other plannings of the stop are printed by their own trigger.
	 */
	public void printDueLabelsOfStop(@NonNull final DeliveryPlanningId planningId)
	{
		final I_M_Delivery_Planning planningOfStop = planningRepository.getByIds(ImmutableSet.of(planningId)).stream().findFirst().orElse(null);
		if (planningOfStop == null || !isAssigned(planningOfStop))
		{
			return;
		}

		final List<I_M_Delivery_Planning> stopPlannings = new ArrayList<>();
		try
		{
			// own transaction on purpose: the label report runs out of the caller's transaction (@RunOutOfTrx) and commits its archive and print job at
			// once, so the label rows must be committed before they are printed; it can go once the print joins the caller's transaction
			final List<I_CT_TourLabel> dueLabels = trxManager.callInNewTrx(() -> {
				stopPlannings.addAll(runLock.readStopPlanningsUnderRunLocks(TimeUtil.asLocalDate(planningOfStop.getCT_RunDate()), Objects.requireNonNull(planningOfStop.getCT_StopKey())));
				return ensureLabels(stopPlannings.stream().filter(CTTourLabelService::isAssigned).collect(ImmutableList.toImmutableList()))
						.stream()
						.filter(label -> label.getCT_LastPrintedAt() == null)
						.collect(ImmutableList.toImmutableList());
			});
			print(dueLabels);
		}
		catch (final Exception ex)
		{
			notifyPrintFailed(stopPlannings.isEmpty() ? ImmutableList.of(planningOfStop) : stopPlannings, ex);
		}
	}

	/** Never throws: the trigger itself (job start, import of the assignment) is done. */
	private void notifyPrintFailed(@NonNull final Collection<I_M_Delivery_Planning> plannings, @NonNull final Exception ex)
	{
		final String error = AdempiereException.extractMessage(ex);
		try
		{
			getOrderNos(plannings).forEach(orderNo -> notifier.notifyLabelPrintFailed(orderNo, error));
		}
		catch (final Exception notifyEx)
		{
			notifier.notifyLabelPrintFailed("-", error);
		}
	}

	// ------------------------------------------------------------------ back office

	/** Prints all labels of the tour's stops (also those printed before). */
	public void printTour(@NonNull final CTTourId tourId)
	{
		final List<I_CT_TourLabel> labels = ensureLabelsUnderRunLocks(() -> planningRepository.getByTourId(tourId), tourId);
		if (labels.isEmpty())
		{
			throw new AdempiereException(MSG_NoTourLabels).markAsUserValidationError();
		}
		print(labels);
	}

	/**
	 * Prints the labels of the order's current pieces whose stop has a tour assignment, with their label IDs (labels missing after a failed
	 * automatic print are created), or only the one with the given label ID.
	 */
	public void reprintOrder(@NonNull final OrderId orderId, @Nullable final String labelId)
	{
		final List<I_M_Delivery_Planning> plannings = planningRepository.getByOrderId(orderId).stream()
				.filter(CTTourLabelService::isAssigned)
				.collect(ImmutableList.toImmutableList());
		if (labelId != null)
		{
			// checked before any label is created: a rejected reprint leaves nothing a later assignment would print.
			// Only a label of a current piece: after a quantity cut, the labels of the pieces that are gone are no labels of the order any more
			final Map<Integer, Pieces> piecesByPlanningId = getPieces(plannings);
			final List<I_CT_TourLabel> label = labelRepository.getByPlanningIds(plannings.stream().map(CTTourLabelService::planningId).collect(ImmutableSet.toImmutableSet()))
					.stream()
					.filter(existing -> labelId.equals(existing.getDocumentNo()))
					.filter(existing -> piecesByPlanningId.get(existing.getM_Delivery_Planning_ID()).contains(existing.getCT_PieceNo()))
					.collect(ImmutableList.toImmutableList());
			if (label.isEmpty())
			{
				throw new AdempiereException(MSG_LabelNotOfOrder, labelId).markAsUserValidationError();
			}
			print(label);
			return;
		}

		final List<I_CT_TourLabel> labels = ensureLabelsUnderRunLocks(() -> planningRepository.getByOrderId(orderId), orderId);
		if (labels.isEmpty())
		{
			throw new AdempiereException(MSG_NoTourLabels).markAsUserValidationError();
		}
		print(labels);
	}

	/** @return {@code true} if the order has pieces on a stop with a tour assignment, i.e. tour labels to (re)print */
	public boolean hasLabels(@NonNull final OrderId orderId)
	{
		final List<I_M_Delivery_Planning> assigned = planningRepository.getByOrderId(orderId).stream()
				.filter(CTTourLabelService::isAssigned)
				.collect(ImmutableList.toImmutableList());
		return getPieces(assigned).values().stream().anyMatch(pieces -> !pieces.isEmpty());
	}

	/**
	 * The labels of the current pieces of the read plannings that have a tour assignment (missing ones are created), by planning and piece no. The
	 * plannings are read and the labels created under the locks of the plannings' runs, as the automatic print of their stops creates labels too.
	 */
	private List<I_CT_TourLabel> ensureLabelsUnderRunLocks(@NonNull final Supplier<List<I_M_Delivery_Planning>> plannings, @NonNull final Object context)
	{
		// own transaction on purpose: the label report runs out of the caller's transaction (@RunOutOfTrx) and commits its archive and print job at
		// once, so the label rows must be committed before they are printed; it can go once the print joins the caller's transaction.
		// Retried on a deadlock: the plannings may be on several runs (see CTRunLock)
		return DeadlockRetryPolicy.DEFAULT.call(() -> trxManager.callInNewTrx(() -> ensureLabels(
				runLock.readUnderRunLocks(plannings, Function.identity()).stream()
						.filter(CTTourLabelService::isAssigned)
						.collect(ImmutableList.toImmutableList()))), context);
	}

	// ------------------------------------------------------------------ labels

	/**
	 * Creates the missing labels of the given plannings, one per piece of the planning's quantity; a second call creates none.
	 *
	 * @return the labels of the given plannings' current pieces, in the plannings' order and by piece no.
	 */
	public List<I_CT_TourLabel> ensureLabels(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		final Map<Integer, Pieces> piecesByPlanningId = getPieces(plannings);
		final ImmutableListMultimap<Integer, I_CT_TourLabel> existing = Multimaps.index(
				labelRepository.getByPlanningIds(plannings.stream().map(CTTourLabelService::planningId).collect(ImmutableSet.toImmutableSet())),
				I_CT_TourLabel::getM_Delivery_Planning_ID);

		final ImmutableList.Builder<I_CT_TourLabel> result = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final Map<Integer, I_CT_TourLabel> byPieceNo = existing.get(planning.getM_Delivery_Planning_ID()).stream()
					.collect(Collectors.toMap(I_CT_TourLabel::getCT_PieceNo, Function.identity()));
			final Pieces pieces = piecesByPlanningId.get(planning.getM_Delivery_Planning_ID());
			for (int pieceNo = 1; pieceNo <= pieces.getCount(); pieceNo++)
			{
				final I_CT_TourLabel label = byPieceNo.get(pieceNo);
				result.add(label != null ? label : labelRepository.create(planning, pieceNo, newLabelId()));
			}
		}
		return result.build();
	}

	/**
	 * The pieces of each planning: one piece per unit of the quantity of the newest send that carried the planning's stop (its snapshot,
	 * {@code CT_Send_Planning.Qty}, set from the file as built at the export); a fraction counts as one piece. The newest send counts whatever its
	 * upload status, so after a failed or rejected upload the labels can count a file Connect-Transport did not take, until a later send (a retry
	 * is a new send with a new snapshot) carries the stop. Not the live quantity to deliver, which drops as the goods are picked, and not the
	 * ordered quantity. A snapshot line written before that quantity was kept has none: then the planning's quantity counts. A planning
	 * that is not its schedule's current planning (the remainder of a partial delivery got a new one, with labels of its own) or that
	 * Connect-Transport reported delivered has no pieces. Connect-Transport's goods are counted in pieces (tyres, rims).
	 *
	 * @return the pieces by planning ID, for each of the given plannings; read once per use, the callers pass it on
	 */
	private Map<Integer, Pieces> getPieces(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		final ImmutableSet<ShipmentScheduleId> scheduleIds = getScheduleIds(plannings);
		final Map<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings = planningRepository.getCurrentPlannings(scheduleIds, CTMasterDataLoader.MAX_IDS_PER_QUERY);
		final Map<DeliveryPlanningId, Optional<BigDecimal>> qtysSent = sendRepository.getQtysSentForCurrentStops(plannings);

		final Map<Integer, Pieces> result = new HashMap<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final I_M_Delivery_Planning current = currentPlannings.get(ShipmentScheduleId.ofRepoId(planning.getM_ShipmentSchedule_ID()));
			final BigDecimal qty = qtysSent.getOrDefault(planningId(planning), Optional.empty())
					.orElseGet(() -> CoalesceUtil.coalesceNotNull(planning.getPlannedLoadedQuantity(), BigDecimal.ZERO));
			if (current == null || current.getM_Delivery_Planning_ID() != planning.getM_Delivery_Planning_ID()
					|| CTPlanningStatus.isDeliveredCode(planning.getCT_Status())
					|| qty.signum() <= 0)
			{
				result.put(planning.getM_Delivery_Planning_ID(), Pieces.NONE);
				continue;
			}
			result.put(planning.getM_Delivery_Planning_ID(), new Pieces(qty.setScale(0, RoundingMode.CEILING).intValueExact(), qty));
		}
		return result;
	}

	/** The pieces of a planning on its stop: piece numbers 1 … {@code count}, their quantity {@code qty} (as sent) */
	@Value
	private static class Pieces
	{
		static final Pieces NONE = new Pieces(0, BigDecimal.ZERO);

		int count;
		@NonNull BigDecimal qty;

		boolean isEmpty() {return count <= 0;}

		boolean contains(final int pieceNo) {return pieceNo >= 1 && pieceNo <= count;}
	}

	/**
	 * The label ID: the next number of the system's document sequence {@code DocumentNo_CT_TourLabel} (prefix {@code T}). One sequence for all
	 * tenants, as the label IDs are unique system-wide (unique index); a tenant's own sequence of that name would be created without prefix.
	 */
	private String newLabelId()
	{
		final String labelId = documentNoBuilderFactory.forTableName(I_CT_TourLabel.Table_Name, ClientId.SYSTEM.getRepoId(), OrgId.ANY.getRepoId())
				.setFailOnError(true)
				.build();
		if (Check.isBlank(labelId))
		{
			throw new AdempiereException("No label ID: the document sequence DocumentNo_" + I_CT_TourLabel.Table_Name + " gave none");
		}
		return labelId;
	}

	/**
	 * Prints the (committed) labels in print order - by stop, position, order and piece - and marks each one printed in its own transaction right after its
	 * print: the label report runs out of the caller's transaction ({@code @RunOutOfTrx}), its archive and print job are committed at once, so a
	 * label is marked as soon as it is printed and a later failure does not undo that.
	 */
	private void print(@NonNull final List<I_CT_TourLabel> labels)
	{
		final Instant printTime = SystemTime.asInstant();
		final Map<String, I_CT_TourLabel> labelsById = labels.stream().collect(Collectors.toMap(I_CT_TourLabel::getDocumentNo, Function.identity()));
		final Map<DeliveryPlanningId, StopPosition> printedPositions = new HashMap<>();
		planningRepository.getByIds(labels.stream().map(label -> DeliveryPlanningId.ofRepoId(label.getM_Delivery_Planning_ID())).collect(ImmutableSet.toImmutableSet()))
				.forEach(planning -> printedPositions.put(planningId(planning), StopPosition.of(planning)));
		final Set<DeliveryPlanningId> notifiedMovedPlanningIds = new HashSet<>();

		for (final CTTourLabelData data : getPrintData(labels, printTime))
		{
			printer.print(data);

			final I_CT_TourLabel label = labelsById.get(data.getLabelId());
			final DeliveryPlanningId planningId = DeliveryPlanningId.ofRepoId(label.getM_Delivery_Planning_ID());
			// own transaction on purpose: the print is committed already (see above), its mark must not depend on the caller's transaction
			final I_M_Delivery_Planning movedPlanning = trxManager.callInNewTrx(() -> {
				final I_M_Delivery_Planning planning = planningRepository.getByIds(ImmutableSet.of(planningId)).stream().findFirst().orElse(null);
				if (planning != null && !StopPosition.of(planning).equals(printedPositions.get(planningId)))
				{
					return planning; // moved or re-entered while the label was printed: the label shows the old position, it stays due
				}
				label.setCT_PrintCount(label.getCT_PrintCount() + 1);
				label.setCT_LastPrintedAt(Timestamp.from(printTime));
				labelRepository.save(label);
				return null;
			});
			if (movedPlanning != null && isAssigned(movedPlanning) && notifiedMovedPlanningIds.add(planningId))
			{
				notifier.notifyLabelsOutdated(data.getOrderNo(), tourRepository.getById(CTTourId.ofRepoId(movedPlanning.getCT_Tour_ID())).getTourRef(), toStopNo(movedPlanning));
			}
		}
	}

	/**
	 * @param labels labels of plannings that have a tour assignment (tour, stop key and stop number)
	 * @return what each label shows at a print at {@code printTime}, in print order: by stop, position, order and piece
	 */
	public List<CTTourLabelData> getPrintData(@NonNull final List<I_CT_TourLabel> labels, @NonNull final Instant printTime)
	{
		final Map<Integer, I_M_Delivery_Planning> planningsById = new HashMap<>();
		planningRepository.getByIds(labels.stream().map(label -> DeliveryPlanningId.ofRepoId(label.getM_Delivery_Planning_ID())).collect(ImmutableSet.toImmutableSet()))
				.forEach(planning -> planningsById.put(planning.getM_Delivery_Planning_ID(), planning));
		final Collection<I_M_Delivery_Planning> plannings = planningsById.values();
		plannings.forEach(CTTourLabelService::assertAssigned);

		final MasterData masterData = loadMasterData(plannings);
		// the pieces of the labels' stops, read once: the position numbers and the quantities come from the same state
		final List<I_M_Delivery_Planning> allStopPlannings = getStopPlannings(plannings);
		final Map<Integer, Pieces> pieces = getPieces(allStopPlannings);
		final Map<Integer, Integer> positionNos = getPositionNos(allStopPlannings, pieces, planningsById.keySet());

		final ArrayList<CTTourLabelData> result = new ArrayList<>(labels.size());
		for (final I_CT_TourLabel label : labels)
		{
			final I_M_Delivery_Planning planning = Objects.requireNonNull(planningsById.get(label.getM_Delivery_Planning_ID()));
			// partner and location as Connect-Transport's stop carries them: the schedule's effective ones (overrides), see CTScheduleSelector
			final I_M_ShipmentSchedule schedule = masterData.getSchedules().get(ShipmentScheduleId.ofRepoId(planning.getM_ShipmentSchedule_ID()));
			final I_C_BPartner customer = masterData.getCustomers().get(scheduleEffectiveBL.getBPartnerId(schedule));
			final I_C_BPartner_Location shipTo = masterData.getShipTos().get(scheduleEffectiveBL.getBPartnerLocationId(schedule));
			final Pieces planningPieces = pieces.getOrDefault(planning.getM_Delivery_Planning_ID(), Pieces.NONE);
			final I_M_Product product = masterData.getProducts().get(ProductId.ofRepoId(planning.getM_Product_ID()));

			result.add(CTTourLabelData.builder()
					.tourLabelRepoId(label.getCT_TourLabel_ID())
					.labelId(label.getDocumentNo())
					.tourRef(masterData.getTours().get(planning.getCT_Tour_ID()).getTourRef())
					.stopNo(toStopNo(planning))
					.positionNo(Objects.requireNonNull(positionNos.get(planning.getM_Delivery_Planning_ID())))
					.pieceNo(label.getCT_PieceNo())
					.storagePlace(getStoragePlace(masterData.getPickSteps().get(ShipmentScheduleId.ofRepoId(planning.getM_ShipmentSchedule_ID())), planning, label.getCT_PieceNo()))
					.customerNo(customer.getValue())
					.customerName(CTStopJsonMapper.getCustomerName(shipTo, customer))
					.deliveryAddress(shipTo.getAddress())
					.orderNo(masterData.getOrders().get(OrderId.ofRepoId(planning.getC_Order_ID())).getDocumentNo())
					.productNo(product.getValue())
					.productName(product.getName())
					.qty(toPlainQty(planningPieces.getQty()))
					.commission(CTStopJsonMapper.getEndCustomerReference(masterData.getOrderLines().get(OrderLineId.ofRepoId(planning.getC_OrderLine_ID()))))
					.tourType(planning.getCT_TourType())
					.printedAt(LocalDateTime.ofInstant(printTime, orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(planning.getAD_Org_ID()))))
					.build());
		}
		result.sort(Comparator.comparing(CTTourLabelData::getTourRef)
				.thenComparingInt(CTTourLabelData::getStopNo)
				.thenComparingInt(CTTourLabelData::getPositionNo)
				.thenComparing(CTTourLabelData::getOrderNo, Comparator.nullsFirst(Comparator.naturalOrder())) // the order lines of one position
				.thenComparingInt(CTTourLabelData::getPieceNo));
		return ImmutableList.copyOf(result);
	}

	private MasterData loadMasterData(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		final CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> schedules = masterDataLoader.getShipmentSchedulesByIds(getScheduleIds(plannings));
		return MasterData.builder()
				.schedules(schedules)
				.tours(tourRepository.getByIds(plannings.stream().map(planning -> CTTourId.ofRepoId(planning.getCT_Tour_ID())).collect(ImmutableSet.toImmutableSet()))
						.stream().collect(Collectors.toMap(I_CT_Tour::getCT_Tour_ID, Function.identity())))
				.orders(masterDataLoader.getOrdersByIds(plannings.stream().map(planning -> OrderId.ofRepoId(planning.getC_Order_ID())).collect(ImmutableSet.toImmutableSet())))
				.orderLines(masterDataLoader.getOrderLinesByIds(plannings.stream().map(planning -> OrderLineId.ofRepoId(planning.getC_OrderLine_ID())).collect(ImmutableSet.toImmutableSet())))
				.customers(masterDataLoader.getBPartnersByIds(schedules.getRecords().stream().map(scheduleEffectiveBL::getBPartnerId).collect(ImmutableSet.toImmutableSet())))
				.shipTos(masterDataLoader.getBPartnerLocationsByIds(schedules.getRecords().stream().map(scheduleEffectiveBL::getBPartnerLocationId).collect(ImmutableSet.toImmutableSet())))
				.products(masterDataLoader.getProductsByIds(plannings.stream().map(planning -> ProductId.ofRepoId(planning.getM_Product_ID())).collect(ImmutableSet.toImmutableSet())))
				.pickSteps(labelRepository.getPickSteps(getScheduleIds(plannings)))
				.build();
	}

	/** The records the labels of a print show, loaded once per print */
	@Value
	@Builder
	private static class MasterData
	{
		@NonNull CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> schedules;
		@NonNull Map<Integer, I_CT_Tour> tours;
		@NonNull CTRecordsById<OrderId, I_C_Order> orders;
		@NonNull CTRecordsById<OrderLineId, I_C_OrderLine> orderLines;
		@NonNull CTRecordsById<BPartnerId, I_C_BPartner> customers;
		@NonNull CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> shipTos;
		@NonNull CTRecordsById<ProductId, I_M_Product> products;
		@NonNull ImmutableListMultimap<ShipmentScheduleId, CTTourLabelRepository.PickStep> pickSteps;
	}

	/**
	 * The value of the locator the piece is picked from: the steps of the schedule's picking job, in their order, each covering its quantity to
	 * pick; {@code null} if no step covers the piece (no picking job yet) or a step counts in another unit than the planning.
	 */
	@Nullable
	private static String getStoragePlace(@NonNull final List<CTTourLabelRepository.PickStep> steps, @NonNull final I_M_Delivery_Planning planning, final int pieceNo)
	{
		final UomId planningUomId = UomId.ofRepoIdOrNull(planning.getC_UOM_ID());
		BigDecimal covered = BigDecimal.ZERO;
		for (final CTTourLabelRepository.PickStep step : steps)
		{
			if (!Objects.equals(step.getUomId(), planningUomId))
			{
				return null;
			}
			covered = covered.add(step.getQtyToPick());
			if (covered.compareTo(BigDecimal.valueOf(pieceNo)) >= 0)
			{
				return step.getLocatorValue();
			}
		}
		return null;
	}

	/**
	 * The position numbers within their stops: 1, 2 … per product of the stop, in the order of their first order line (by order no. and line no.);
	 * the order lines of one product on the stop share a position. The plannings with pieces count, and the given ones in any case (a label being
	 * printed always has a position).
	 *
	 * @param stopPlannings all plannings of the stops
	 * @param pieces        their pieces
	 */
	private Map<Integer, Integer> getPositionNos(
			@NonNull final List<I_M_Delivery_Planning> stopPlannings,
			@NonNull final Map<Integer, Pieces> pieces,
			@NonNull final Set<Integer> planningIdsToNumber)
	{
		final CTRecordsById<OrderId, I_C_Order> orders = masterDataLoader.getOrdersByIds(stopPlannings.stream().map(p -> OrderId.ofRepoId(p.getC_Order_ID())).collect(ImmutableSet.toImmutableSet()));
		final CTRecordsById<OrderLineId, I_C_OrderLine> orderLines = masterDataLoader.getOrderLinesByIds(stopPlannings.stream().map(p -> OrderLineId.ofRepoId(p.getC_OrderLine_ID())).collect(ImmutableSet.toImmutableSet()));

		final Map<Integer, Integer> result = new HashMap<>();
		for (final List<I_M_Delivery_Planning> ofStop : groupByStop(stopPlannings).values())
		{
			final Map<Integer, Integer> positionByProductId = new HashMap<>();
			ofStop.stream()
					.filter(stopPlanning -> planningIdsToNumber.contains(stopPlanning.getM_Delivery_Planning_ID())
							|| !pieces.getOrDefault(stopPlanning.getM_Delivery_Planning_ID(), Pieces.NONE).isEmpty())
					.sorted(Comparator.comparing((I_M_Delivery_Planning p) -> orders.get(OrderId.ofRepoId(p.getC_Order_ID())).getDocumentNo())
							.thenComparingInt(p -> orderLines.get(OrderLineId.ofRepoId(p.getC_OrderLine_ID())).getLine())
							.thenComparingInt(I_M_Delivery_Planning::getM_Delivery_Planning_ID))
					.forEach(stopPlanning -> result.put(stopPlanning.getM_Delivery_Planning_ID(),
							positionByProductId.computeIfAbsent(stopPlanning.getM_Product_ID(), productId -> positionByProductId.size() + 1)));
		}
		return result;
	}

	// ------------------------------------------------------------------ helpers

	/** A planning that Connect-Transport put on a tour ({@code tour_assigned}): it carries the tour and its stop. */
	private static boolean isAssigned(@NonNull final I_M_Delivery_Planning planning)
	{
		return planning.getCT_Tour_ID() > 0 && planning.getCT_StopKey() != null && planning.getCT_RunDate() != null;
	}

	private static void assertAssigned(@NonNull final I_M_Delivery_Planning planning)
	{
		if (!isAssigned(planning))
		{
			throw new AdempiereException(MSG_NoTourLabels).markAsUserValidationError();
		}
	}

	/** 10, 20, 30 … : Connect-Transport's stop position ({@code NR}) × 10 */
	private static int toStopNo(@NonNull final I_M_Delivery_Planning planning)
	{
		return planning.getCT_StopSeqNo() * 10;
	}

	/** @return all plannings of the stops of the given plannings (one query), with the given ones */
	private List<I_M_Delivery_Planning> getStopPlannings(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		final Set<StopKey> stops = groupByStop(plannings).keySet();
		final Map<Integer, I_M_Delivery_Planning> result = new LinkedHashMap<>();
		planningRepository.getByRunDatesAndStopKeys(
						stops.stream().map(StopKey::getRunDate).collect(ImmutableSet.toImmutableSet()),
						stops.stream().map(StopKey::getStopKey).collect(ImmutableSet.toImmutableSet()))
				.stream()
				.filter(planning -> planning.getCT_RunDate() != null && stops.contains(StopKey.of(planning)))
				.forEach(planning -> result.put(planning.getM_Delivery_Planning_ID(), planning));
		plannings.stream().filter(planning -> planning.getCT_StopKey() != null && planning.getCT_RunDate() != null)
				.forEach(planning -> result.putIfAbsent(planning.getM_Delivery_Planning_ID(), planning));
		return ImmutableList.copyOf(result.values());
	}

	/** The plannings by stop (run date and stop key); plannings without stop key are left out */
	private static Map<StopKey, List<I_M_Delivery_Planning>> groupByStop(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream()
				.filter(planning -> planning.getCT_StopKey() != null && planning.getCT_RunDate() != null)
				.collect(Collectors.groupingBy(StopKey::of, LinkedHashMap::new, Collectors.toList()));
	}

	private TreeSet<String> getOrderNos(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return masterDataLoader.getOrdersByIds(plannings.stream().map(planning -> OrderId.ofRepoId(planning.getC_Order_ID())).collect(ImmutableSet.toImmutableSet()))
				.getRecords().stream()
				.map(I_C_Order::getDocumentNo)
				.collect(Collectors.toCollection(TreeSet::new));
	}

	private static ImmutableSet<ShipmentScheduleId> getScheduleIds(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream().map(planning -> ShipmentScheduleId.ofRepoId(planning.getM_ShipmentSchedule_ID())).collect(ImmutableSet.toImmutableSet());
	}

	private static ShipmentScheduleId scheduleId(@NonNull final I_M_Delivery_Planning planning)
	{
		return ShipmentScheduleId.ofRepoId(planning.getM_ShipmentSchedule_ID());
	}

	private static DeliveryPlanningId planningId(@NonNull final I_M_Delivery_Planning planning)
	{
		return DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID());
	}

	/** 4.000 → 4, 40 → 40 (not 4E+1) */
	private static BigDecimal toPlainQty(@NonNull final BigDecimal qty)
	{
		final BigDecimal stripped = qty.stripTrailingZeros();
		return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
	}

	/** A Connect-Transport stop: run date and stop key (case-insensitive) */
	@Value
	private static class StopKey
	{
		@NonNull LocalDate runDate;
		@NonNull String stopKey;

		static StopKey of(@NonNull final I_M_Delivery_Planning planning)
		{
			return new StopKey(TimeUtil.asLocalDate(planning.getCT_RunDate()), Objects.requireNonNull(planning.getCT_StopKey()).toUpperCase());
		}
	}

	/** Where a planning stands on Connect-Transport's tours: its tour and stop position ({@code null} / 0 = no tour) */
	@Value
	public static class StopPosition
	{
		@Nullable CTTourId tourId;
		int stopSeqNo;

		public static StopPosition of(@NonNull final I_M_Delivery_Planning planning)
		{
			return new StopPosition(CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID()), planning.getCT_StopSeqNo());
		}

		public boolean isAssigned() {return tourId != null;}
	}

	/** A planning as a tour assignment left it, with where it stood before */
	@Value(staticConstructor = "of")
	public static class TourAssignment
	{
		@NonNull I_M_Delivery_Planning planning;
		@NonNull StopPosition before;
	}
}
