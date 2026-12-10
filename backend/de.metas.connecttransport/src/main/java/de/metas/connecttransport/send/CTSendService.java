package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.json.JsonCTStopItem;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import de.metas.util.lang.RepoIdAwares;
import lombok.Builder;
import de.metas.common.util.CoalesceUtil;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.compiere.model.IQuery;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_M_Delivery_Planning;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Executes one due Connect-Transport send: creates the {@code CT_Send}, writes the stop lifecycle onto the delivery
 * plannings, then starts the scripted export.
 * <p>
 * The snapshot is written in one transaction of its own that commits <b>before</b> the export is invoked, so that the outbound
 * process ({@code CT_Send_OutboundJSON}) reads committed data. The outcome of the export (process instance, failure) is stored in a
 * second transaction.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTSendService
{
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
	private static final String REUPLOAD_AFTER_PICKING_STARTED = "re-uploaded to Connect-Transport; changes may need to be aligned with the warehouse";

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final CTStopBuilder stopBuilder = new CTStopBuilder();

	@NonNull private final CTScheduleSelector scheduleSelector;
	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTExportInvoker exportInvoker;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTInvoiceEmailSource invoiceEmailSource;
	@NonNull private final CTFinalSends finalSends;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTRunLock runLock;

	public CTSendResult send(@NonNull final CTDueSend dueSend)
	{
		return send(dueSend, false);
	}

	/**
	 * The manual re-upload of a run after its final send: a final send ({@code IsCT_Final = Y}, {@code IsCT_ReUpload = Y}) that
	 * ignores the lock and carries every open Connect-Transport order of the run: the still open finally sent orders plus every order now due
	 * for the run (also one entered after the cut-off). Left out: an order that left this run by a CT cancel / CT failure / back-office
	 * release ({@code CT_ReEntryFromRunDate} = the run date), and one CT reported delivered or cancelled. On success the newly included
	 * orders are locked like any final send's ({@link #markSendSuccess}); the run's {@code CT_FinalSentAt} is not moved.
	 *
	 * @throws AdempiereException if the run has no successful final send yet (re-checked under the run's lock)
	 */
	public CTSendResult reUpload(@NonNull final CTDueSend dueSend)
	{
		Check.assume(dueSend.isFinal(), "a re-upload is a final send: {}", dueSend);
		return send(dueSend, true);
	}

	private CTSendResult send(@NonNull final CTDueSend dueSend, final boolean isReUpload)
	{
		final CTSendResult result = trxManager.callInNewTrx(() -> createSend(dueSend, isReUpload));
		if (result.isSuperseded())
		{
			return result;
		}

		final CTSendId sendId = Check.assumeNotNull(result.getSendId(), "a not superseded send has an id: {}", result);
		final CTExportOutcome outcome = invokeExport(sendId);
		trxManager.runInNewTrx(() -> applyOutcome(sendId, outcome));
		if (outcome.isFailed())
		{
			// marked in its own transaction, so the E status is durable even if the surrounding process aborts later
			markSendError(
					InterfaceWrapperHelper.load(sendId, I_CT_Send.class),
					CoalesceUtil.coalesceNotNull(outcome.getErrorMsg(), "Export failed"));
		}

		return result;
	}

	private CTExportOutcome invokeExport(final CTSendId ctSendId)
	{
		try
		{
			return exportInvoker.export(ctSendId);
		}
		catch (final Exception ex)
		{
			log.warn("Export of CT_Send_ID={} failed", ctSendId.getRepoId(), ex);
			return CTExportOutcome.failed(null, ex.getMessage());
		}
	}

	/**
	 * Marks the given send as errored ({@code E} + error message), saves it and notifies the configured role.
	 * <p>
	 * Only a pending send ({@code P}) moves to {@code E}: the same failure can be reported twice (synchronously and by the
	 * external-system error callback), and a late error must not undo a success. Like {@link #markSendSuccess}, the status is re-read under
	 * the run's lock in a transaction of its own, so an error that races the success callback of the same send sees the committed success.
	 * The notice goes out after that transaction committed.
	 */
	public void markSendError(@NonNull final I_CT_Send ctSend, @NonNull final String errorMsg)
	{
		if (!X_CT_Send.CT_SENDSTATUS_P.equals(ctSend.getCT_SendStatus()))
		{
			log.debug("CT_Send_ID={} is not pending (status={}): ignoring the error", ctSend.getCT_Send_ID(), ctSend.getCT_SendStatus());
			return;
		}

		final int ctSendId = ctSend.getCT_Send_ID();
		final I_CT_Send markedSend = trxManager.callInNewTrx(() -> {
			final I_CT_Send send = InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
			// same lock order as the send and the success handling (tour instance first)
			lockRunOf(send);
			InterfaceWrapperHelper.refresh(send);
			if (!X_CT_Send.CT_SENDSTATUS_P.equals(send.getCT_SendStatus()))
			{
				log.debug("CT_Send_ID={} is no longer pending (status={}): ignoring the error", ctSendId, send.getCT_SendStatus());
				return null;
			}

			send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_E);
			send.setErrorMsg(errorMsg);
			InterfaceWrapperHelper.saveRecord(send);
			return send;
		});

		if (markedSend != null)
		{
			InterfaceWrapperHelper.refresh(ctSend);
			notifier.notifyUploadFailed(markedSend);
		}
	}

	private void lockRunOf(final I_CT_Send send)
	{
		final TourInstanceId tourInstanceId = TourInstanceId.ofRepoIdOrNull(send.getM_Tour_Instance_ID());
		if (tourInstanceId != null)
		{
			runLock.lockById(tourInstanceId);
		}
	}

	/**
	 * Marks the given send as succeeded ({@code S}). A <b>final</b> send additionally locks the run: its plannings get
	 * {@code IsCT_FinalSent = Y}, their shipment schedules {@code IsCT_Locked = Y} and the tour instance {@code CT_FinalSentAt = now} if it
	 * is still empty (a re-upload, or a second final send that was pending at the same time, does not move it). An hourly send changes
	 * nothing but its status.
	 * <p>
	 * After a successful <b>re-upload</b>, the configured role is notified once per order of its file for which picking already started:
	 * the changes may need to be aligned with the warehouse. The notices go out after the transaction of the status and the lock committed, so a
	 * rolled-back lock sends none.
	 * <p>
	 * Only a pending send ({@code P}) is acted upon: the success callback can arrive twice, and a late success must not undo an error.
	 */
	public void markSendSuccess(@NonNull final I_CT_Send ctSend)
	{
		if (!X_CT_Send.CT_SENDSTATUS_P.equals(ctSend.getCT_SendStatus()))
		{
			log.debug("CT_Send_ID={} is not pending (status={}): ignoring the success", ctSend.getCT_Send_ID(), ctSend.getCT_SendStatus());
			return;
		}

		final int ctSendId = ctSend.getCT_Send_ID();
		final List<String> orderNosInPicking;
		try
		{
			// own transaction (like markSendError): the S status and the lock are durable and succeed or fail together
			orderNosInPicking = trxManager.callInNewTrx(() -> {
				final I_CT_Send send = InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
				// same lock order as the send transaction (tour instance first), so overlapping sends of a run cannot deadlock
				lockRunOf(send);
				InterfaceWrapperHelper.refresh(send);
				if (!X_CT_Send.CT_SENDSTATUS_P.equals(send.getCT_SendStatus()))
				{
					return ImmutableList.<String>of();
				}

				send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_S);
				InterfaceWrapperHelper.saveRecord(send);

				if (!send.isCT_Final())
				{
					return ImmutableList.<String>of();
				}
				lockFinallySentRun(send);
				// only the re-upload is flagged: a second final send that was pending together with the first is not one (it never notifies)
				return send.isCT_ReUpload() ? getOrderNosInPicking(send) : ImmutableList.<String>of();
			});
		}
		catch (final RuntimeException ex)
		{
			// the external-system dispatcher only logs listener exceptions: a failed lock must not go unnoticed
			log.error("Failed to mark CT_Send_ID={} as succeeded / lock its run; the send stays pending", ctSendId, ex);
			throw ex;
		}

		// after the commit of the transaction above
		orderNosInPicking.forEach(orderNo -> notifier.notifyAfterPickingStarted(orderNo, REUPLOAD_AFTER_PICKING_STARTED));
	}

	/**
	 * The lock covers exactly the file of the final send: the plannings of its snapshot ({@link #queryPlanningsOfFile}), even if an overlapping
	 * send of the run re-keyed them meanwhile; not a planning only another send carried.
	 */
	private void lockFinallySentRun(final I_CT_Send finalSend)
	{
		final List<I_M_Delivery_Planning> plannings = queryPlanningsOfFile(finalSend).list(I_M_Delivery_Planning.class);
		final ImmutableMap<Integer, I_M_ShipmentSchedule> schedulesById = CTBulkLoader.loadByIds(
				plannings.stream().map(I_M_Delivery_Planning::getM_ShipmentSchedule_ID).collect(ImmutableSet.toImmutableSet()),
				I_M_ShipmentSchedule.class);
		for (final I_M_Delivery_Planning planning : plannings)
		{
			if (!planning.isCT_FinalSent())
			{
				planning.setIsCT_FinalSent(true);
				InterfaceWrapperHelper.saveRecord(planning);
			}

			final I_M_ShipmentSchedule schedule = schedulesById.get(planning.getM_ShipmentSchedule_ID());
			if (schedule != null && !schedule.isCT_Locked())
			{
				schedule.setIsCT_Locked(true);
				InterfaceWrapperHelper.saveRecord(schedule);
			}
		}

		// set by the first successful final send only: the picking gate keys on it
		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.load(finalSend.getM_Tour_Instance_ID(), I_M_Tour_Instance.class);
		if (tourInstance.getCT_FinalSentAt() == null)
		{
			tourInstance.setCT_FinalSentAt(SystemTime.asTimestamp());
			InterfaceWrapperHelper.saveRecord(tourInstance);
		}
	}

	/**
	 * The plannings of the send's file: its snapshot ({@code CT_Send_Planning}, written by the send under the run's lock) that are still keyed
	 * for the send's run. A planning that left the run since (released, CT cancel / failure: stop key and run date cleared, or keyed for
	 * another run) is neither in the file nor locked by a late success. An overlapping send of the same run re-keying it does not matter.
	 */
	private IQuery<I_M_Delivery_Planning> queryPlanningsOfFile(final I_CT_Send send)
	{
		final IQuery<I_CT_Send_Planning> snapshot = queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
				.create();

		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, snapshot)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, send.getCT_RunDate())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, send.getCT_TourType())
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create();
	}

	/** @return the document numbers of the orders in the file of the given send for which a picking job exists (once per order) */
	private List<String> getOrderNosInPicking(final I_CT_Send send)
	{
		final IQuery<I_M_Delivery_Planning> plannings = queryPlanningsOfFile(send);

		final List<ShipmentScheduleId> scheduleIdsInPicking = queryBL.createQueryBuilder(I_M_Picking_Job_Line.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Picking_Job_Line.COLUMNNAME_M_ShipmentSchedule_ID, I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, plannings)
				.create()
				.stream(I_M_Picking_Job_Line.class)
				.map(jobLine -> ShipmentScheduleId.ofRepoIdOrNull(jobLine.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());

		return scheduleIdsInPicking.isEmpty() ? ImmutableList.of() : getOrderDocumentNos(scheduleIdsInPicking);
	}

	private void applyOutcome(final CTSendId ctSendId, final CTExportOutcome outcome)
	{
		final I_CT_Send send = InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
		final PInstanceId pInstanceId = outcome.getPInstanceId();
		if (pInstanceId != null)
		{
			send.setAD_PInstance_ID(pInstanceId.getRepoId());
		}
		InterfaceWrapperHelper.saveRecord(send);
	}

	// ------------------------------------------------------------------ the send transaction

	private CTSendResult createSend(final CTDueSend dueSend, final boolean isReUpload)
	{
		final I_M_Tour_Instance tourInstance = tourInstanceRepository.getOrCreateByRun(dueSend.getRunDate(), dueSend.getTourType());

		// One send of a run at a time: the due check ran outside this transaction, so an hourly send that was due when the
		// scheduler looked may only start now, after "send final now" committed. Such a send must not take the plannings away from the final send.
		runLock.lock(tourInstance);
		if (!dueSend.isFinal() && finalSends.exists(dueSend.getRunDate(), dueSend.getTourType()))
		{
			log.info("Skipping the hourly send of run {} / {}: the run already has its final send", dueSend.getRunDate(), dueSend.getTourType());
			return CTSendResult.superseded();
		}
		// same for a final send: "send final now" passed its check while the first final send was still pending; if that one succeeded
		// meanwhile, the run is finally sent and only the re-upload sends again (this send would carry only the orders entered since)
		if (dueSend.isFinal() && !isReUpload && tourInstance.getCT_FinalSentAt() != null)
		{
			log.info("Skipping the final send of run {} / {}: the run was finally sent meanwhile", dueSend.getRunDate(), dueSend.getTourType());
			return CTSendResult.superseded();
		}

		if (isReUpload && tourInstance.getCT_FinalSentAt() == null)
		{
			throw new AdempiereException("Run " + dueSend.getRunDate() + " / " + dueSend.getTourType() + " has no successful final send yet: nothing to re-upload");
		}

		final CTSelection selection = isReUpload ? selectForReUpload(dueSend) : scheduleSelector.select(dueSend);

		// only the final send reports; hourly sends see the same selection but must not notify
		if (dueSend.isFinal() && !selection.getNotSendableAddress().isEmpty())
		{
			notifier.notifyNotSendable(dueSend, getOrderDocumentNos(selection.getNotSendableAddress()));
		}
		if (dueSend.isFinal() && !selection.getWarehouseWithoutPlaceId().isEmpty())
		{
			notifier.notifyWarehouseWithoutPlaceId(dueSend, getOrderDocumentNos(selection.getWarehouseWithoutPlaceId()));
		}
		if (dueSend.isFinal() && !selection.getWithoutTourType().isEmpty())
		{
			notifier.notifyWithoutTourType(dueSend, getOrderDocumentNos(selection.getWithoutTourType()));
		}

		final List<CTStop> stops = stopBuilder.build(selection.getSelected());

		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setAD_Org_ID(tourInstance.getAD_Org_ID());
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(dueSend.getRunDate()));
		send.setDeliveryDate(TimeUtil.asTimestamp(dueSend.getDeliveryDate()));
		send.setCT_TourType(dueSend.getTourType().getCode());
		send.setIsCT_Final(dueSend.isFinal());
		send.setIsCT_ReUpload(isReUpload);
		send.setCT_SlotStart(Timestamp.from(dueSend.getSlotStart()));
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
		send.setCT_StopCount(stops.size());
		// DocumentNo is assigned from the document sequence of CT_Send on save
		InterfaceWrapperHelper.saveRecord(send);

		final Set<Integer> keyedPlanningIds = writeStops(stops, dueSend, CTSendId.ofRepoId(send.getCT_Send_ID()));
		clearDroppedStops(dueSend, keyedPlanningIds);
		// the snapshot of this send, under the run's lock: the export runs after this transaction committed, and a later send of the run may
		// re-key the plannings by then; the file, the lock and the re-upload notice are derived from it
		saveSnapshot(send, keyedPlanningIds);

		final CTSendId sendId = CTSendId.ofRepoId(send.getCT_Send_ID());
		exportInvoker.recordPending(sendId);

		return new CTSendResult(sendId, selection);
	}

	private static List<String> getOrderDocumentNos(final List<ShipmentScheduleId> shipmentScheduleIds)
	{
		final Set<OrderId> orderIds = new LinkedHashSet<>();
		for (final I_M_ShipmentSchedule schedule : InterfaceWrapperHelper.loadByRepoIdAwares(ImmutableSet.copyOf(shipmentScheduleIds), I_M_ShipmentSchedule.class))
		{
			final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
			if (orderId != null)
			{
				orderIds.add(orderId);
			}
		}

		final Set<String> documentNos = new LinkedHashSet<>();
		for (final I_C_Order order : InterfaceWrapperHelper.loadByRepoIdAwares(orderIds, I_C_Order.class))
		{
			documentNos.add(order.getDocumentNo());
		}
		return new ArrayList<>(documentNos);
	}

	/**
	 * The file of a re-upload: the run's still open finally sent orders (ignoring the lock) plus every order now due for the run, deduplicated
	 * by shipment schedule, without the orders that left this run and those CT reported delivered or cancelled.
	 */
	private CTSelection selectForReUpload(final CTDueSend dueSend)
	{
		final Map<ShipmentScheduleId, CTScheduleLine> lines = new LinkedHashMap<>();
		final Set<ShipmentScheduleId> warehouseWithoutPlaceId = new LinkedHashSet<>();

		final ImmutableList<ShipmentScheduleId> finallySentScheduleIds = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(dueSend.getRunDate()))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, dueSend.getTourType().getCode())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.stream(I_M_Delivery_Planning.class)
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());

		final ImmutableMap<Integer, I_M_ShipmentSchedule> finallySentSchedules = CTBulkLoader.loadByIds(RepoIdAwares.asRepoIds(finallySentScheduleIds), I_M_ShipmentSchedule.class);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> finallySentCurrentPlannings = planningEnsurer.getCurrentPlannings(finallySentScheduleIds);
		final ImmutableList<ShipmentScheduleId> stillOpen = finallySentScheduleIds.stream()
				.filter(scheduleId -> isScheduleOpen(finallySentSchedules.get(scheduleId.getRepoId())))
				.filter(scheduleId -> isInReUpload(finallySentCurrentPlannings.get(scheduleId), dueSend))
				.collect(ImmutableList.toImmutableList());
		final ImmutableMap<ShipmentScheduleId, CTScheduleLine> stillOpenLines = scheduleSelector.getLines(stillOpen, dueSend);
		for (final ShipmentScheduleId scheduleId : stillOpen)
		{
			final CTScheduleLine line = stillOpenLines.get(scheduleId);
			if (line != null)
			{
				lines.putIfAbsent(scheduleId, line);
			}
			else
			{
				warehouseWithoutPlaceId.add(scheduleId);
			}
		}

		// the selector already skips finally sent and CT-delivered plannings and those that left this run; CT-cancelled ones are left out here
		final CTSelection due = scheduleSelector.select(dueSend);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> dueCurrentPlannings = planningEnsurer.getCurrentPlannings(
				due.getSelected().stream().map(CTScheduleLine::getShipmentScheduleId).collect(ImmutableList.toImmutableList()));
		due.getSelected().stream()
				.filter(line -> isInReUpload(dueCurrentPlannings.get(line.getShipmentScheduleId()), dueSend))
				.forEach(line -> lines.putIfAbsent(line.getShipmentScheduleId(), line));

		warehouseWithoutPlaceId.addAll(due.getWarehouseWithoutPlaceId());

		return new CTSelection(ImmutableList.copyOf(lines.values()), due.getNotSendableAddress(), ImmutableList.copyOf(warehouseWithoutPlaceId), due.getWithoutTourType());
	}

	/** Same open criteria as the normal selection ({@link CTScheduleSelector}): not processed, not closed and an open quantity &gt; 0. */
	private boolean isScheduleOpen(@Nullable final I_M_ShipmentSchedule schedule)
	{
		if (schedule == null)
		{
			throw new AdempiereException("Shipment schedule of a finally sent planning not found");
		}
		return !schedule.isProcessed()
				&& !schedule.isClosed()
				&& scheduleSelector.computeOpenQty(schedule).signum() > 0;
	}

	/**
	 * @param currentPlanning the current planning of the schedule, {@code null} if it has none
	 * @return {@code false} if the current planning was reported delivered / cancelled by CT, or left this run (released, CT cancel / failure).
	 */
	private static boolean isInReUpload(@Nullable final I_M_Delivery_Planning currentPlanning, final CTDueSend dueSend)
	{
		if (currentPlanning == null)
		{
			return true;
		}

		final String ctStatus = currentPlanning.getCT_Status();
		if (X_M_Delivery_Planning.CT_STATUS_D.equals(ctStatus) || X_M_Delivery_Planning.CT_STATUS_C.equals(ctStatus))
		{
			return false;
		}

		return !CTScheduleSelector.hasLeftRun(currentPlanning, dueSend);
	}

	// ------------------------------------------------------------------ stop lifecycle

	/** @return the ids of the plannings that carry a stop key after this send */
	private Set<Integer> writeStops(final List<CTStop> stops, final CTDueSend dueSend, final CTSendId ctSendId)
	{
		final Timestamp now = SystemTime.asTimestamp();
		final Timestamp runDate = TimeUtil.asTimestamp(dueSend.getRunDate());
		final Set<Integer> keyedPlanningIds = new LinkedHashSet<>();

		// read once per send, inside the send transaction after the run's lock was taken (fresh state), not per stop item
		final ImmutableList<ShipmentScheduleId> scheduleIds = stops.stream()
				.flatMap(stop -> stop.getItems().stream())
				.map(CTStopItem::getShipmentScheduleId)
				.distinct()
				.collect(ImmutableList.toImmutableList());
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> plannings = planningEnsurer.ensureCurrentPlannings(scheduleIds);
		final ImmutableMap<Integer, I_M_ShipmentSchedule> schedulesById = CTBulkLoader.loadByIds(RepoIdAwares.asRepoIds(scheduleIds), I_M_ShipmentSchedule.class);

		for (final CTStop stop : stops)
		{
			for (final CTStopItem item : stop.getItems())
			{
				final I_M_Delivery_Planning planning = plannings.get(item.getShipmentScheduleId());
				final int planningId = planning.getM_Delivery_Planning_ID();

				// a planning sent for another run (or whose stop changed) starts without tour (stale tour must never open the gate)
				final boolean sentBefore = planning.getCT_StopKey() != null;
				final boolean sameStop = sentBefore
						&& stop.getKey().equals(planning.getCT_StopKey())
						&& runDate.equals(planning.getCT_RunDate());
				// a delivered planning is never reset (same guard as clearDroppedStops)
				if (sentBefore && !sameStop && !X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status()))
				{
					clearTourFields(planning);
					planning.setCT_Status(null);
				}

				planning.setCT_StopKey(stop.getKey());
				planning.setCT_RunDate(runDate);
				planning.setCT_DeliveryDate(TimeUtil.asTimestamp(stop.getDeliveryDate()));
				planning.setCT_TourType(stop.getTourType().getCode());
				planning.setCT_SentAt(now);
				planning.setCT_Send_ID(ctSendId.getRepoId());
				planning.setCT_ReEntryFromRunDate(null); // keyed again: whatever run it left before, it is in this one now
				if (StringUtils.trimBlankToNull(planning.getCT_Status()) == null)
				{
					planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
				}
				InterfaceWrapperHelper.saveRecord(planning);
				keyedPlanningIds.add(planningId);

				final I_M_ShipmentSchedule schedule = schedulesById.get(item.getShipmentScheduleId().getRepoId());
				if (!schedule.isCT_Relevant())
				{
					schedule.setIsCT_Relevant(true);
					InterfaceWrapperHelper.saveRecord(schedule);
				}
			}
		}
		return keyedPlanningIds;
	}

	/**
	 * Plannings of the same run date and tour type that carried a stop key before but are not in this snapshot lose all their
	 * CT stop and tour fields. Delivered and finally sent plannings are never touched.
	 */
	private void clearDroppedStops(final CTDueSend dueSend, final Set<Integer> keyedPlanningIds)
	{
		queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(dueSend.getRunDate()))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, dueSend.getTourType().getCode())
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, false)
				.create()
				.stream(I_M_Delivery_Planning.class)
				.filter(planning -> !keyedPlanningIds.contains(planning.getM_Delivery_Planning_ID()))
				.filter(planning -> !X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status()))
				.forEach(planning -> {
					planning.setCT_StopKey(null);
					planning.setCT_RunDate(null);
					planning.setCT_DeliveryDate(null);
					planning.setCT_TourType(null);
					planning.setCT_SentAt(null);
					planning.setCT_Send_ID(CTSendId.toRepoId(null));
					planning.setCT_Status(null);
					clearTourFields(planning);
					InterfaceWrapperHelper.saveRecord(planning);
				});
	}

	private static void clearTourFields(final I_M_Delivery_Planning planning)
	{
		planning.setCT_Tour_ID(-1);
		InterfaceWrapperHelper.setValue(planning, I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo, null); // NULL, not 0: 0 would read as a sequence number
		planning.setCT_AssignedReceivedAt(null);
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_ResultCode(null);
		planning.setCT_ResultText(null);
		planning.setCT_ResultAt(null);
		planning.setCT_LastEventAt(null);
	}

	// ------------------------------------------------------------------ outbound JSON

	private static void saveSnapshot(final I_CT_Send send, final Set<Integer> planningIds)
	{
		for (final int planningId : planningIds)
		{
			final I_CT_Send_Planning snapshotLine = InterfaceWrapperHelper.newInstance(I_CT_Send_Planning.class);
			snapshotLine.setAD_Org_ID(send.getAD_Org_ID());
			snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
			snapshotLine.setM_Delivery_Planning_ID(planningId);
			InterfaceWrapperHelper.saveRecord(snapshotLine);
		}
	}

	/**
	 * @return the stops of the file of the {@code CT_Send}: built from the plannings of its snapshot ({@link #queryPlanningsOfFile}), so a
	 * later send of the same run that re-keys the plannings before this send's export runs does not shrink it
	 */
	public List<JsonCTStop> getStopsJson(@NonNull final CTSendId ctSendId)
	{
		final I_CT_Send send = InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.load(send.getM_Tour_Instance_ID(), I_M_Tour_Instance.class);
		final CTDueSend dueSend = CTDueSend.builder()
				.runDate(TimeUtil.asLocalDate(send.getCT_RunDate()))
				.deliveryDate(TimeUtil.asLocalDate(send.getDeliveryDate()))
				.tourType(CTTourType.ofCode(send.getCT_TourType()))
				.isFinal(send.isCT_Final())
				.slotStart(send.getCT_SlotStart() != null ? send.getCT_SlotStart().toInstant() : Instant.EPOCH)
				.build();

		final ImmutableList<ShipmentScheduleId> scheduleIds = queryPlanningsOfFile(send)
				.stream(I_M_Delivery_Planning.class)
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());
		final ImmutableList<CTScheduleLine> lines = ImmutableList.copyOf(scheduleSelector.getLines(scheduleIds, dueSend).values());

		final List<CTStop> stops = stopBuilder.build(lines);
		final ImmutableMap<BPartnerId, String> invoiceEmails = invoiceEmailSource.getInvoiceEmails(
				stops.stream().map(stop -> stop.getBpartnerLocationId().getBpartnerId()).collect(ImmutableSet.toImmutableSet()));
		final StopsMasterData masterData = loadStopsMasterData(stops, tourInstance.getM_Tour_ID());
		return stops.stream()
				.map(stop -> toJson(stop, invoiceEmails, masterData))
				.collect(Collectors.toList());
	}

	/** Everything the stops of one file need, with one query per table (and one for the depot time windows of the tour). */
	private StopsMasterData loadStopsMasterData(final List<CTStop> stops, final int tourId)
	{
		final ImmutableMap<Integer, I_M_ShipmentSchedule> schedules = CTBulkLoader.loadByIds(
				stops.stream().flatMap(stop -> stop.getItems().stream()).map(item -> item.getShipmentScheduleId().getRepoId()).collect(ImmutableSet.toImmutableSet()),
				I_M_ShipmentSchedule.class);
		final ImmutableMap<Integer, I_C_BPartner_Location> locations = CTBulkLoader.loadByIds(
				stops.stream().map(stop -> stop.getBpartnerLocationId().getRepoId()).collect(ImmutableSet.toImmutableSet()),
				I_C_BPartner_Location.class);
		final ImmutableMap<Integer, I_M_Warehouse> warehouses = CTBulkLoader.loadByIds(
				stops.stream().map(stop -> stop.getWarehouseId().getRepoId()).collect(ImmutableSet.toImmutableSet()),
				I_M_Warehouse.class);
		final ImmutableMap<Integer, I_M_Product> products = CTBulkLoader.loadByIds(
				schedules.values().stream().map(I_M_ShipmentSchedule::getM_Product_ID).collect(ImmutableSet.toImmutableSet()),
				I_M_Product.class);

		final Set<Integer> bpartnerIds = new LinkedHashSet<>();
		stops.forEach(stop -> bpartnerIds.add(stop.getBpartnerLocationId().getBpartnerId().getRepoId()));
		products.values().forEach(product -> bpartnerIds.add(product.getManufacturer_ID())); // the brand

		final Set<Integer> addressIds = new LinkedHashSet<>();
		locations.values().forEach(location -> addressIds.add(location.getC_Location_ID()));
		warehouses.values().forEach(warehouse -> addressIds.add(warehouse.getC_Location_ID()));
		final ImmutableMap<Integer, I_C_Location> addresses = CTBulkLoader.loadByIds(addressIds, I_C_Location.class);

		final Map<Integer, I_CT_DepotTimeWindow> depotTimeWindows = new LinkedHashMap<>();
		for (final List<Integer> warehouseIdsChunk : Iterables.partition(warehouses.keySet(), CTBulkLoader.MAX_IDS_PER_QUERY))
		{
			queryBL.createQueryBuilder(I_CT_DepotTimeWindow.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(I_CT_DepotTimeWindow.COLUMNNAME_M_Warehouse_ID, warehouseIdsChunk)
					.addEqualsFilter(I_CT_DepotTimeWindow.COLUMNNAME_M_Tour_ID, tourId)
					.create()
					.stream(I_CT_DepotTimeWindow.class)
					// unique per warehouse and tour (index CT_DepotTimeWindow_Warehouse_Tour)
					.forEach(window -> depotTimeWindows.putIfAbsent(window.getM_Warehouse_ID(), window));
		}

		return StopsMasterData.builder()
				.schedules(schedules)
				.shippers(CTBulkLoader.loadByIds(
						schedules.values().stream().map(I_M_ShipmentSchedule::getM_Shipper_ID).collect(ImmutableSet.toImmutableSet()),
						I_M_Shipper.class))
				.locations(locations)
				.bpartners(CTBulkLoader.loadByIds(bpartnerIds, I_C_BPartner.class))
				.addresses(addresses)
				.countries(CTBulkLoader.loadByIds(
						addresses.values().stream().map(I_C_Location::getC_Country_ID).collect(ImmutableSet.toImmutableSet()),
						I_C_Country.class))
				.warehouses(warehouses)
				.depotTimeWindows(ImmutableMap.copyOf(depotTimeWindows))
				.products(products)
				.orderLines(CTBulkLoader.loadByIds(
						schedules.values().stream().map(I_M_ShipmentSchedule::getC_OrderLine_ID).collect(ImmutableSet.toImmutableSet()),
						I_C_OrderLine.class))
				.build();
	}

	private static JsonCTStop toJson(final CTStop stop, final Map<BPartnerId, String> invoiceEmails, final StopsMasterData masterData)
	{
		final List<JsonCTStopItem> items = new ArrayList<>();
		final Set<String> orderNos = new LinkedHashSet<>();
		I_M_Shipper shipper = null;
		for (final CTStopItem item : stop.getItems())
		{
			final I_M_ShipmentSchedule schedule = masterData.getSchedule(item.getShipmentScheduleId());
			if (shipper == null && schedule.getM_Shipper_ID() > 0)
			{
				shipper = masterData.getShipperOrNull(schedule.getM_Shipper_ID());
			}
			orderNos.add(item.getOrderNo());
			items.add(toJson(item, schedule, masterData));
		}

		final BPartnerLocationId locationId = stop.getBpartnerLocationId();
		final I_C_BPartner_Location location = masterData.getLocation(locationId);
		final I_C_BPartner bpartner = masterData.getBPartner(locationId.getBpartnerId().getRepoId());
		final I_C_Location address = masterData.getAddressOrNull(location.getC_Location_ID());

		final I_M_Warehouse warehouse = masterData.getWarehouse(stop.getWarehouseId());
		final I_C_Location depotAddress = masterData.getAddressOrNull(warehouse.getC_Location_ID());
		final I_CT_DepotTimeWindow window = masterData.getDepotTimeWindowOrNull(warehouse.getM_Warehouse_ID());

		return JsonCTStop.builder()
				.stopKey(stop.getKey())
				.runDate(stop.getRunDate().toString())
				.deliveryDate(stop.getDeliveryDate().toString())
				.tourType(stop.getTourType().getCode())
				.direction(stop.getDirection().getCode())
				.weightKg(stop.getWeightKg())
				.space(stop.getSpace())
				.depotName(warehouse.getName())
				.depotAddress1(depotAddress != null ? depotAddress.getAddress1() : null)
				.depotAddress2(depotAddress != null ? depotAddress.getAddress2() : null)
				.depotPostal(depotAddress != null ? depotAddress.getPostal() : null)
				.depotCity(depotAddress != null ? depotAddress.getCity() : null)
				.depotCountryCode(masterData.getCountryCodeOrNull(depotAddress))
				.depotPlaceId(warehouse.getCT_PlaceId())
				.depotTimeEarliest(window != null ? formatTime(window.getCT_TimeEarliest()) : null)
				.depotTimeLatest(window != null ? formatTime(window.getCT_TimeLatest()) : null)
				.customerNo(bpartner.getValue())
				.customerName(CoalesceUtil.coalesceNotNull(StringUtils.trimBlankToNull(location.getBPartnerName()), bpartner.getName()))
				.address1(address != null ? address.getAddress1() : null)
				.address2(address != null ? address.getAddress2() : null)
				.postal(address != null ? address.getPostal() : null)
				.city(address != null ? address.getCity() : null)
				.countryCode(masterData.getCountryCodeOrNull(address))
				// The generated I_C_Location getter returns BigDecimal.ZERO for a NULL column, so a null-check is required:
				// a location without coordinates must send empty, not 0 (0,0 is a real but wrong location).
				.latitude(address != null && !InterfaceWrapperHelper.isNull(address, I_C_Location.COLUMNNAME_Latitude) ? address.getLatitude() : null)
				.longitude(address != null && !InterfaceWrapperHelper.isNull(address, I_C_Location.COLUMNNAME_Longitude) ? address.getLongitude() : null)
				.email(getDeliveryEmail(location, invoiceEmails.get(locationId.getBpartnerId())))
				.driverNote(StringUtils.trimBlankToNull(location.getCT_DriverNote()))
				.deliveryAgreementText(stop.getDirection() == CTDirection.DELIVERY && shipper != null ? StringUtils.trimBlankToNull(shipper.getCT_DeliveryAgreementText()) : null)
				.orderNos(orderNos)
				.priceInItemText(bpartner.isCT_PriceInItemText())
				.items(items)
				.build();
	}

	/** {@code Z_EMAIL}: the first non-blank of the location's tour-notification e-mail, the location's e-mail, the partner's invoice e-mail. */
	@Nullable
	private static String getDeliveryEmail(@NonNull final I_C_BPartner_Location location, @Nullable final String invoiceEmail)
	{
		return CoalesceUtil.firstNotBlank(location.getCT_TourNotificationEMail(), location.getEMail(), invoiceEmail);
	}

	private static JsonCTStopItem toJson(final CTStopItem item, final I_M_ShipmentSchedule schedule, final StopsMasterData masterData)
	{
		final I_M_Product product = masterData.getProduct(schedule.getM_Product_ID());
		final String brand = product.getManufacturer_ID() > 0
				? masterData.getBPartner(product.getManufacturer_ID()).getName()
				: null;

		BigDecimal priceActual = null;
		String commissionText = null;
		if (schedule.getC_OrderLine_ID() > 0)
		{
			final I_C_OrderLine orderLine = masterData.getOrderLine(schedule.getC_OrderLine_ID());
			priceActual = orderLine.getPriceActual();
			// custom column: read by name, no compile-time dependency
			commissionText = StringUtils.trimBlankToNull(InterfaceWrapperHelper.getValueOrNull(orderLine, "CT_CommissionText"));
		}

		return JsonCTStopItem.builder()
				.shipmentScheduleId(item.getShipmentScheduleId().getRepoId())
				.orderNo(item.getOrderNo())
				.qty(item.getQty())
				.productNo(item.getProductNo())
				.productName(item.getProductName())
				.brand(brand)
				.gtin(StringUtils.trimBlankToNull(product.getGTIN()))
				.unitGrossWeightKg(item.getWeightKg())
				.spaceQty(item.getSpaceQty())
				.priceActual(priceActual)
				.commissionText(commissionText)
				.build();
	}


	@Nullable
	private static String formatTime(@Nullable final Timestamp time)
	{
		return time != null ? time.toLocalDateTime().toLocalTime().format(TIME_FORMAT) : null;
	}

	@Builder
	private static class StopsMasterData
	{
		@NonNull ImmutableMap<Integer, I_M_ShipmentSchedule> schedules;
		@NonNull ImmutableMap<Integer, I_M_Shipper> shippers;
		@NonNull ImmutableMap<Integer, I_C_BPartner_Location> locations;
		@NonNull ImmutableMap<Integer, I_C_BPartner> bpartners;
		@NonNull ImmutableMap<Integer, I_C_Location> addresses;
		@NonNull ImmutableMap<Integer, I_C_Country> countries;
		@NonNull ImmutableMap<Integer, I_M_Warehouse> warehouses;
		/** by {@code M_Warehouse_ID}, for the tour of the send */
		@NonNull ImmutableMap<Integer, I_CT_DepotTimeWindow> depotTimeWindows;
		@NonNull ImmutableMap<Integer, I_M_Product> products;
		@NonNull ImmutableMap<Integer, I_C_OrderLine> orderLines;

		I_M_ShipmentSchedule getSchedule(final ShipmentScheduleId scheduleId)
		{
			return get(schedules, scheduleId.getRepoId(), I_M_ShipmentSchedule.class);
		}

		@Nullable
		I_M_Shipper getShipperOrNull(final int shipperId)
		{
			return shippers.get(shipperId);
		}

		I_C_BPartner_Location getLocation(final BPartnerLocationId locationId)
		{
			return get(locations, locationId.getRepoId(), I_C_BPartner_Location.class);
		}

		I_C_BPartner getBPartner(final int bpartnerId)
		{
			return get(bpartners, bpartnerId, I_C_BPartner.class);
		}

		@Nullable
		I_C_Location getAddressOrNull(final int locationId)
		{
			return addresses.get(locationId);
		}

		@Nullable
		String getCountryCodeOrNull(@Nullable final I_C_Location address)
		{
			if (address == null || address.getC_Country_ID() <= 0)
			{
				return null;
			}
			return get(countries, address.getC_Country_ID(), I_C_Country.class).getCountryCode();
		}

		I_M_Warehouse getWarehouse(final WarehouseId warehouseId)
		{
			return get(warehouses, warehouseId.getRepoId(), I_M_Warehouse.class);
		}

		@Nullable
		I_CT_DepotTimeWindow getDepotTimeWindowOrNull(final int warehouseId)
		{
			return depotTimeWindows.get(warehouseId);
		}

		I_M_Product getProduct(final int productId)
		{
			return get(products, productId, I_M_Product.class);
		}

		I_C_OrderLine getOrderLine(final int orderLineId)
		{
			return get(orderLines, orderLineId, I_C_OrderLine.class);
		}

		private static <T> T get(final Map<Integer, T> recordsById, final int id, final Class<T> modelClass)
		{
			final T record = recordsById.get(id);
			if (record == null)
			{
				throw new AdempiereException("No " + modelClass.getSimpleName() + " found for ID=" + id);
			}
			return record;
		}
	}
}
