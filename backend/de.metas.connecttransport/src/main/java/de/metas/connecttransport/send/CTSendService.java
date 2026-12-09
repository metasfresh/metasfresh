package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.json.JsonCTStopItem;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import de.metas.common.util.CoalesceUtil;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.compiere.model.IQuery;
import org.adempiere.ad.dao.ForUpdate;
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
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Executes one due Connect-Transport send (DESIGN 4): creates the {@code CT_Send}, writes the stop lifecycle onto the delivery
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

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final CTStopBuilder stopBuilder = new CTStopBuilder();

	@NonNull private final CTScheduleSelector scheduleSelector;
	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTExportInvoker exportInvoker;
	@NonNull private final CTNotifier notifier;

	public CTSendResult send(@NonNull final CTDueSend dueSend)
	{
		final CTSendResult result = trxManager.callInNewTrx(() -> createSend(dueSend));
		if (result.isSuperseded())
		{
			return result;
		}

		final CTExportOutcome outcome = invokeExport(result.getSendId());
		trxManager.runInNewTrx(() -> applyOutcome(result.getSendId(), outcome));
		if (outcome.isFailed())
		{
			// own transaction, so the E status is durable even if the surrounding process aborts later
			trxManager.runInNewTrx(() -> markSendError(
					InterfaceWrapperHelper.load(result.getSendId(), I_CT_Send.class),
					CoalesceUtil.coalesceNotNull(outcome.getErrorMsg(), "Export failed")));
		}

		return result;
	}

	private CTExportOutcome invokeExport(final int ctSendId)
	{
		try
		{
			return exportInvoker.export(ctSendId);
		}
		catch (final Exception ex)
		{
			log.warn("Export of CT_Send_ID={} failed", ctSendId, ex);
			return CTExportOutcome.failed(null, ex.getMessage());
		}
	}

	/**
	 * Marks the given send as errored ({@code E} + error message), saves it and notifies the configured role.
	 * <p>
	 * Only a pending send ({@code P}) moves to {@code E}: the same failure can be reported twice (synchronously and by the
	 * external-system error callback), and a late error must not undo a success.
	 */
	public void markSendError(@NonNull final I_CT_Send ctSend, @NonNull final String errorMsg)
	{
		if (!X_CT_Send.CT_SENDSTATUS_P.equals(ctSend.getCT_SendStatus()))
		{
			log.debug("CT_Send_ID={} is not pending (status={}): ignoring the error", ctSend.getCT_Send_ID(), ctSend.getCT_SendStatus());
			return;
		}

		ctSend.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_E);
		ctSend.setErrorMsg(errorMsg);
		InterfaceWrapperHelper.saveRecord(ctSend);

		notifier.notifyUploadFailed(ctSend);
	}

	/**
	 * Marks the given send as succeeded ({@code S}). A <b>final</b> send additionally locks the run: its plannings get
	 * {@code IsCT_FinalSent = Y}, their shipment schedules {@code IsCT_Locked = Y} and the tour instance {@code CT_FinalSentAt = now}
	 * (also for a final re-send). An hourly send changes nothing but its status.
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
		try
		{
			// own transaction (like markSendError): the S status and the lock are durable and succeed or fail together
			trxManager.runInNewTrx(() -> {
				final I_CT_Send send = InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
				// same lock order as the send transaction (tour instance first), so overlapping sends of a run cannot deadlock
				if (send.getM_Tour_Instance_ID() > 0)
				{
					lockTourInstance(InterfaceWrapperHelper.load(send.getM_Tour_Instance_ID(), I_M_Tour_Instance.class));
					InterfaceWrapperHelper.refresh(send);
				}
				if (!X_CT_Send.CT_SENDSTATUS_P.equals(send.getCT_SendStatus()))
				{
					return;
				}

				send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_S);
				InterfaceWrapperHelper.saveRecord(send);

				if (send.isCT_Final())
				{
					lockFinallySentRun(send);
				}
			});
		}
		catch (final RuntimeException ex)
		{
			// the external-system dispatcher only logs listener exceptions: a failed lock must not go unnoticed
			log.error("Failed to mark CT_Send_ID={} as succeeded / lock its run; the send stays pending", ctSendId, ex);
			throw ex;
		}
	}

	/** The lock covers exactly the file of the final send: the plannings it keyed ({@code CT_Send_ID}), not a later or earlier keyed one of the same run. */
	private void lockFinallySentRun(final I_CT_Send finalSend)
	{
		queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_Send_ID, finalSend.getCT_Send_ID())
				.create()
				.stream(I_M_Delivery_Planning.class)
				.forEach(planning -> {
					if (!planning.isCT_FinalSent())
					{
						planning.setIsCT_FinalSent(true);
						InterfaceWrapperHelper.saveRecord(planning);
					}

					final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
					if (scheduleId != null)
					{
						final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(scheduleId, I_M_ShipmentSchedule.class);
						if (!schedule.isCT_Locked())
						{
							schedule.setIsCT_Locked(true);
							InterfaceWrapperHelper.saveRecord(schedule);
						}
					}
				});

		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.load(finalSend.getM_Tour_Instance_ID(), I_M_Tour_Instance.class);
		tourInstance.setCT_FinalSentAt(SystemTime.asTimestamp());
		InterfaceWrapperHelper.saveRecord(tourInstance);
	}

	private void applyOutcome(final int ctSendId, final CTExportOutcome outcome)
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

	private CTSendResult createSend(final CTDueSend dueSend)
	{
		final I_M_Tour_Instance tourInstance = findOrCreateTourInstance(dueSend);

		// One send of a run at a time: the due check ran outside this transaction, so an hourly send that was due when the
		// scheduler looked may only start now, after "send final now" committed. Such a send must not take the plannings away from the final send.
		lockTourInstance(tourInstance);
		if (!dueSend.isFinal() && CTFinalSends.exists(dueSend.getRunDate(), dueSend.getTourType()))
		{
			log.info("Skipping the hourly send of run {} / {}: the run already has its final send", dueSend.getRunDate(), dueSend.getTourType());
			return CTSendResult.superseded();
		}

		final CTSelection selection = isFinalResend(dueSend, tourInstance)
				? new CTSelection(getFinallySentLines(dueSend), ImmutableList.of())
				: scheduleSelector.select(dueSend);

		// only the final send reports; hourly sends see the same selection but must not notify
		if (dueSend.isFinal() && !selection.getNotSendableAddress().isEmpty())
		{
			notifier.notifyNotSendable(dueSend, getOrderDocumentNos(selection.getNotSendableAddress()));
		}

		final List<CTStop> stops = stopBuilder.build(selection.getSelected());

		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setAD_Org_ID(tourInstance.getAD_Org_ID());
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(dueSend.getRunDate()));
		send.setDeliveryDate(TimeUtil.asTimestamp(dueSend.getDeliveryDate()));
		send.setCT_TourType(dueSend.getTourType().getCode());
		send.setIsCT_Final(dueSend.isFinal());
		send.setCT_SlotStart(Timestamp.from(dueSend.getSlotStart()));
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
		send.setCT_StopCount(stops.size());
		// DocumentNo is assigned from the document sequence of CT_Send on save
		InterfaceWrapperHelper.saveRecord(send);

		final Set<Integer> keyedPlanningIds = writeStops(stops, dueSend, CTSendId.ofRepoId(send.getCT_Send_ID()));
		clearDroppedStops(dueSend, keyedPlanningIds);

		exportInvoker.recordPending(send.getCT_Send_ID());

		return new CTSendResult(send.getCT_Send_ID(), selection);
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

	/** Blocks until a concurrent send of the same run has committed; held until the end of the send transaction. */
	void lockTourInstance(final I_M_Tour_Instance tourInstance)
	{
		queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID, tourInstance.getM_Tour_Instance_ID())
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.firstOnly(I_M_Tour_Instance.class);
		InterfaceWrapperHelper.refresh(tourInstance);
	}

	private boolean isFinalResend(final CTDueSend dueSend, final I_M_Tour_Instance tourInstance)
	{
		return dueSend.isFinal() && tourInstance.getCT_FinalSentAt() != null;
	}

	/** D24: a final re-send repeats the run's final snapshot, i.e. exactly the plannings that were finally sent. */
	private ImmutableList<CTScheduleLine> getFinallySentLines(final CTDueSend dueSend)
	{
		final IQuery<I_M_Delivery_Planning> plannings = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(dueSend.getRunDate()))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, dueSend.getTourType().getCode())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create();
		return toLines(plannings, dueSend);
	}

	/** The schedule lines of the (distinct) shipment schedules behind the given plannings. */
	private ImmutableList<CTScheduleLine> toLines(final IQuery<I_M_Delivery_Planning> plannings, final CTDueSend dueSend)
	{
		return plannings.stream(I_M_Delivery_Planning.class)
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.map(scheduleId -> scheduleSelector.getLine(scheduleId, dueSend))
				.filter(Optional::isPresent)
				.map(Optional::get)
				.collect(ImmutableList.toImmutableList());
	}

	// ------------------------------------------------------------------ tour instance

	private I_M_Tour_Instance findOrCreateTourInstance(final CTDueSend dueSend)
	{
		final I_M_Tour tour = queryBL.createQueryBuilder(I_M_Tour.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour.COLUMNNAME_CT_TourType, dueSend.getTourType().getCode())
				.orderBy(I_M_Tour.COLUMNNAME_M_Tour_ID)
				.create()
				.first(I_M_Tour.class);
		if (tour == null)
		{
			throw new AdempiereException("No active M_Tour with CT_TourType=" + dueSend.getTourType().getCode() + " exists; Connect-Transport needs one per tour type");
		}

		// D21: the tour instance is keyed by the run date
		final Timestamp runDate = TimeUtil.asTimestamp(dueSend.getRunDate());
		final I_M_Tour_Instance existing = queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, tour.getM_Tour_ID())
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, runDate)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_ShipperTransportation_ID, null)
				.orderBy(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID)
				.create()
				.first(I_M_Tour_Instance.class);
		if (existing != null)
		{
			return existing;
		}

		final I_M_Tour_Instance created = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		created.setAD_Org_ID(tour.getAD_Org_ID());
		created.setM_Tour_ID(tour.getM_Tour_ID());
		created.setDeliveryDate(runDate);
		InterfaceWrapperHelper.saveRecord(created);
		return created;
	}

	// ------------------------------------------------------------------ stop lifecycle

	/** @return the ids of the plannings that carry a stop key after this send */
	private Set<Integer> writeStops(final List<CTStop> stops, final CTDueSend dueSend, final CTSendId ctSendId)
	{
		final Timestamp now = SystemTime.asTimestamp();
		final Timestamp runDate = TimeUtil.asTimestamp(dueSend.getRunDate());
		final Set<Integer> keyedPlanningIds = new LinkedHashSet<>();

		for (final CTStop stop : stops)
		{
			for (final CTStopItem item : stop.getItems())
			{
				final int planningId = planningEnsurer.ensureCurrentPlanning(item.getShipmentScheduleId()).getRepoId();
				final I_M_Delivery_Planning planning = InterfaceWrapperHelper.load(planningId, I_M_Delivery_Planning.class);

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
				if (StringUtils.trimBlankToNull(planning.getCT_Status()) == null)
				{
					planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
				}
				InterfaceWrapperHelper.saveRecord(planning);
				keyedPlanningIds.add(planningId);

				final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(item.getShipmentScheduleId(), I_M_ShipmentSchedule.class);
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
	 * AC16: plannings of the same run date and tour type that carried a stop key before but are not in this snapshot lose all their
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
		planning.setCT_Tour_ID(0);
		planning.setCT_StopSeqNo(0);
		planning.setCT_AssignedReceivedAt(null);
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_ResultCode(null);
		planning.setCT_ResultText(null);
		planning.setCT_ResultAt(null);
		planning.setCT_LastEventAt(null);
	}

	// ------------------------------------------------------------------ outbound JSON

	/** @return the stops of the {@code CT_Send}: every planning of its run date and tour type that carries a stop key */
	public List<JsonCTStop> getStopsJson(final int ctSendId)
	{
		final I_CT_Send send = InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
		final LocalDate runDate = TimeUtil.asLocalDate(send.getCT_RunDate());
		final CTTourType tourType = CTTourType.ofCode(send.getCT_TourType());
		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.load(send.getM_Tour_Instance_ID(), I_M_Tour_Instance.class);

		final CTDueSend dueSend = CTDueSend.builder()
				.runDate(runDate)
				.deliveryDate(TimeUtil.asLocalDate(send.getDeliveryDate()))
				.tourType(tourType)
				.isFinal(send.isCT_Final())
				.slotStart(send.getCT_SlotStart() != null ? send.getCT_SlotStart().toInstant() : Instant.EPOCH)
				.build();

		final IQuery<I_M_Delivery_Planning> plannings = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, send.getCT_RunDate())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, send.getCT_TourType())
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create();
		final ImmutableList<CTScheduleLine> lines = toLines(plannings, dueSend);

		return stopBuilder.build(lines).stream()
				.map(stop -> toJson(stop, tourInstance.getM_Tour_ID()))
				.collect(Collectors.toList());
	}

	private JsonCTStop toJson(final CTStop stop, final int tourId)
	{
		final List<JsonCTStopItem> items = new ArrayList<>();
		final Set<String> orderNos = new LinkedHashSet<>();
		I_M_Shipper shipper = null;
		for (final CTStopItem item : stop.getItems())
		{
			final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(item.getShipmentScheduleId(), I_M_ShipmentSchedule.class);
			if (shipper == null && schedule.getM_Shipper_ID() > 0)
			{
				shipper = InterfaceWrapperHelper.load(schedule.getM_Shipper_ID(), I_M_Shipper.class);
			}
			orderNos.add(item.getOrderNo());
			items.add(toJson(item, schedule));
		}

		final BPartnerLocationId locationId = stop.getBpartnerLocationId();
		final I_C_BPartner_Location location = InterfaceWrapperHelper.load(locationId, I_C_BPartner_Location.class);
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(locationId.getBpartnerId(), I_C_BPartner.class);
		final I_C_Location address = location.getC_Location_ID() > 0 ? InterfaceWrapperHelper.load(location.getC_Location_ID(), I_C_Location.class) : null;

		final I_M_Warehouse warehouse = InterfaceWrapperHelper.load(stop.getWarehouseId(), I_M_Warehouse.class);
		final I_C_Location depotAddress = warehouse.getC_Location_ID() > 0 ? InterfaceWrapperHelper.load(warehouse.getC_Location_ID(), I_C_Location.class) : null;
		final I_CT_DepotTimeWindow window = queryBL.createQueryBuilder(I_CT_DepotTimeWindow.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_DepotTimeWindow.COLUMNNAME_M_Warehouse_ID, warehouse.getM_Warehouse_ID())
				.addEqualsFilter(I_CT_DepotTimeWindow.COLUMNNAME_M_Tour_ID, tourId)
				.create()
				.first(I_CT_DepotTimeWindow.class);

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
				.depotCountryCode(getCountryCode(depotAddress))
				.depotPlaceId(warehouse.getCT_PlaceId())
				.depotTimeEarliest(window != null ? formatTime(window.getCT_TimeEarliest()) : null)
				.depotTimeLatest(window != null ? formatTime(window.getCT_TimeLatest()) : null)
				.customerNo(bpartner.getValue())
				.customerName(CoalesceUtil.coalesceNotNull(StringUtils.trimBlankToNull(location.getBPartnerName()), bpartner.getName()))
				.address1(address != null ? address.getAddress1() : null)
				.address2(address != null ? address.getAddress2() : null)
				.postal(address != null ? address.getPostal() : null)
				.city(address != null ? address.getCity() : null)
				.countryCode(getCountryCode(address))
				// The generated I_C_Location getter returns BigDecimal.ZERO for a NULL column, so a null-check is required:
				// a location without coordinates must send empty, not 0 (0,0 is a real but wrong location).
				.latitude(address != null && !InterfaceWrapperHelper.isNull(address, I_C_Location.COLUMNNAME_Latitude) ? address.getLatitude() : null)
				.longitude(address != null && !InterfaceWrapperHelper.isNull(address, I_C_Location.COLUMNNAME_Longitude) ? address.getLongitude() : null)
				.email(StringUtils.trimBlankToNull(location.getEMail()))
				.driverNote(StringUtils.trimBlankToNull(location.getCT_DriverNote()))
				.deliveryAgreementText(stop.getDirection() == CTDirection.DELIVERY && shipper != null ? StringUtils.trimBlankToNull(shipper.getCT_DeliveryAgreementText()) : null)
				.orderNos(orderNos)
				.priceInItemText(bpartner.isCT_PriceInItemText())
				.items(items)
				.build();
	}

	private static JsonCTStopItem toJson(final CTStopItem item, final I_M_ShipmentSchedule schedule)
	{
		final I_M_Product product = InterfaceWrapperHelper.load(schedule.getM_Product_ID(), I_M_Product.class);
		final String brand = product.getManufacturer_ID() > 0
				? InterfaceWrapperHelper.load(product.getManufacturer_ID(), I_C_BPartner.class).getName()
				: null;

		BigDecimal priceActual = null;
		String commissionText = null;
		if (schedule.getC_OrderLine_ID() > 0)
		{
			final I_C_OrderLine orderLine = InterfaceWrapperHelper.load(schedule.getC_OrderLine_ID(), I_C_OrderLine.class);
			priceActual = orderLine.getPriceActual();
			// custom column (D33): read by name, no compile-time dependency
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
	private static String getCountryCode(@Nullable final I_C_Location location)
	{
		if (location == null || location.getC_Country_ID() <= 0)
		{
			return null;
		}
		return InterfaceWrapperHelper.load(location.getC_Country_ID(), I_C_Country.class).getCountryCode();
	}

	@Nullable
	private static String formatTime(@Nullable final Timestamp time)
	{
		return time != null ? time.toLocalDateTime().toLocalTime().format(TIME_FORMAT) : null;
	}
}
