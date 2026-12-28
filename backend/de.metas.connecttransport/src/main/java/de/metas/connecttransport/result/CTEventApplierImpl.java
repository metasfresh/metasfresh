package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.notify.CTLateChange;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTDeliveryPlannings;
import de.metas.connecttransport.send.CTDirection;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import javax.annotation.Nullable;

/**
 * Applies the events of spec 1.9 ({@code order_finished}, {@code order_cancelled}, {@code tour_cancelled}, {@code tour_assigned}, {@code tour_finished}) to the
 * delivery plannings of the stop and to the tours of the run.
 * <ul>
 * <li>The stop is found by its key ({@code ORDER_KEY} without {@code A_}/{@code Z_}, case-insensitive) and the run date in the key, never by the tour reference.
 * Keys that are not in the format metasfresh sends (old-ERP keys, depot stops) are ignored without notice; a key in that format without a planning is
 * written to {@code AD_Issue}.</li>
 * <li>An event older than the last applied one ({@code CT_LastEventAt}) is ignored; an equal one is applied again, which changes nothing when it is the same
 * event: applying an event twice (the file arrives again after a failed delete) is a no-op.</li>
 * <li>{@code order_finished} (green stop): {@code CT_Status} D, {@code CT_ResultCode}, {@code CT_ResultAt}. The pickup at the depot is the other leg of a
 * delivery stop and is no delivery: its green result is ignored.</li>
 * <li>{@code order_cancelled} (red stop) and {@code tour_cancelled}: {@code CT_Status} F with the code and the time, then the planning re-enters
 * ({@link CTReEntryService#reset}, reason {@link CTReEntryReason#CT_FAILED} / {@link CTReEntryReason#CT_CANCELLED}). A delivered planning never re-enters:
 * {@code tour_cancelled} spares it, an {@code order_cancelled} for it is reported and not applied.</li>
 * <li>{@code tour_assigned}: {@code CT_Tour} per {@code TOUR_REF} of the run's tour instance, and on the stop's plannings the tour, {@code NR}, the ETAs, status P
 * and the time received ({@link #applyTourAssigned}); {@code tour_finished} finishes the tour only. The ETAs are {@code HH:mm} without a date and the tour start is
 * local time without a zone: they get the run date ({@link CTEtaClock}) and the time zone of the run's org.</li>
 * <li>The plannings are read under the lock of their run ({@link CTRunLock#readStopPlanningsUnderRunLocks}), as every writer of a run's plannings does.</li>
 * <li>A return pickup stop ({@code -P-} key) applies to the stop's return pickups, read under the lock of their run and then under their row lock: only
 * the customer-side row ({@code A_}) counts; {@code order_finished} makes a sent or picked-up pickup picked up (P); {@code order_cancelled} /
 * {@code tour_cancelled} take a sent pickup back to open for a later delivery to its address ({@code CT_ReEntryFromRunDate}), with the code;
 * {@code tour_cancelled} spares a picked-up one; any other status is reported, not changed. {@code tour_assigned} / {@code tour_finished} change nothing
 * (a pickup has no tour of its own in metasfresh).</li>
 * <li>The orders and return pickups re-entered by the events of one batch ({@link #applyAll}) are announced in one notification, with the result code and its
 * text.</li>
 * </ul>
 * The result text and the proof of delivery are no columns: they are attached to the stop's plannings and shipments ({@link CTShipmentAttachmentService}, {@link CTPodAttacherImpl}).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CTEventApplierImpl implements CTEventApplier
{
	/** ORDER_RESULT_CODE of "no result" */
	private static final int NO_RESULT = -1;
	private static final Pattern INTEGER = Pattern.compile("-?\\d{1,9}");
	/** {@code TOUR_START}: local time of the tour's org, without a zone */
	private static final DateTimeFormatter TOUR_START_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]");

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	@NonNull private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);

	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTReEntryService reEntryService;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTTourRepository tourRepository;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTPendingResultRepository pendingResultRepository;
	@NonNull private final CTPodAttachments podAttachments;
	@NonNull private final CTIssueReporter issueReporter;
	@NonNull private final CTShipmentAttachmentService shipmentAttachmentService;
	@NonNull private final CTPickingStartedChecker pickingStartedChecker;
	@NonNull private final CTSendRepository sendRepository;
	@NonNull private final ReturnPickupRepository returnPickupRepository;

	@Override
	public void apply(@NonNull final JsonCTEvent event)
	{
		applyAll(ImmutableList.of(event));
	}

	@Override
	public void applyWithoutWaitingForPod(@NonNull final JsonCTEvent event)
	{
		applyAll(ImmutableList.of(event), false);
	}

	@Override
	public void applyAll(@NonNull final List<JsonCTEvent> events)
	{
		applyAll(events, true);
	}

	private void applyAll(final List<JsonCTEvent> events, final boolean waitForPod)
	{
		final Batch batch = new Batch(new CTEtaClock(events, this::getTourDay), waitForPod);
		try
		{
			for (final JsonCTEvent event : withTourCancelReasonOnEveryRow(events))
			{
				apply(event, batch);
			}
		}
		finally
		{
			announce(batch.getReEnteredOrders());
		}
	}

	@Override
	@NonNull
	public CTWaitingFinishesResult applyWaitingFinishesOfStops(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		final ImmutableSet<String> stopKeys = plannings.stream()
				.map(planning -> StringUtils.trimBlankToNull(planning.getCT_StopKey()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		final ImmutableSet<String> waitingStopKeys = pendingResultRepository.getStopKeysWithOpen(stopKeys);
		final ImmutableSet.Builder<DeliveryPlanningId> unreadablePlanningIds = ImmutableSet.builder();
		for (final String stopKey : waitingStopKeys)
		{
			final CTStopKey.Parts keyParts = CTStopKey.parse(stopKey).orElse(null);
			if (keyParts == null)
			{
				continue; // not ours: a result is parked only for a key whose run date was read
			}
			final List<I_M_Delivery_Planning> stopPlannings = runLock.readStopPlanningsUnderRunLocks(keyParts.getRunDate(), stopKey);
			if (!applyWaitingFinishes(stopPlannings, stopKey, null))
			{
				stopPlannings.forEach(planning -> unreadablePlanningIds.add(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())));
			}
		}
		return new CTWaitingFinishesResult(!waitingStopKeys.isEmpty(), unreadablePlanningIds.build());
	}

	/** What the events of one batch share: the clock of the ETAs, and what is collected over all of them. */
	@Value
	private static class Batch
	{
		@NonNull CTEtaClock etaClock;
		boolean waitForPod;
		/** the orders and return pickups re-entered by the batch, announced in one notification */
		TreeSet<String> reEnteredOrders = new TreeSet<>();
		/** tours (or stops) reported already as finished without a tour: one report per tour and batch */
		Set<String> toursReportedWithoutTour = new HashSet<>();
	}

	/**
	 * A stop of a cancelled tour has a row for the pickup and one for the delivery, and only one of them may carry the reason. The first row applied takes the
	 * planning off its run, so the later one finds nothing: every row of the stop gets the reason, the one of the customer side if it has one.
	 */
	private static List<JsonCTEvent> withTourCancelReasonOnEveryRow(final List<JsonCTEvent> events)
	{
		final Map<String, String> reasons = new HashMap<>();
		for (final JsonCTEvent event : events)
		{
			final String text = StringUtils.trimBlankToNull(event.getResultText());
			final CTStopKey.Parts keyParts = isTourCancel(event) ? CTStopKey.parse(StringUtils.trimBlankToNull(event.getOrderKey())).orElse(null) : null;
			if (text == null || keyParts == null)
			{
				continue;
			}
			if (keyParts.getDirection().isCustomerSide(event.getSide()))
			{
				reasons.put(toStopRef(event), text);
			}
			else
			{
				reasons.putIfAbsent(toStopRef(event), text);
			}
		}
		return events.stream()
				.map(event -> isTourCancel(event) && reasons.containsKey(toStopRef(event)) ? event.toBuilder().resultText(reasons.get(toStopRef(event))).build() : event)
				.collect(ImmutableList.toImmutableList());
	}

	private static boolean isTourCancel(final JsonCTEvent event)
	{
		return CTEventType.ofCodeOrNull(event.getEventType()) == CTEventType.TOUR_CANCELLED;
	}

	/** The stop and the time of an event: the rows of one stop of one report */
	private static String toStopRef(final JsonCTEvent event)
	{
		return StringUtils.nullToEmpty(event.getOrderKey()).trim().toUpperCase(Locale.ROOT) + "|" + event.getEventTimestamp();
	}

	/** Also called when a later event of the batch failed: the earlier ones are applied for good, a retry of the file re-enters nothing again. Never throws: it must not hide that error. */
	private void announce(final TreeSet<String> reEnteredOrders)
	{
		if (reEnteredOrders.isEmpty())
		{
			return;
		}
		try
		{
			notifier.notifyNotDelivered(ImmutableList.copyOf(reEnteredOrders));
		}
		catch (final Exception ex)
		{
			log.warn("Failed notifying the re-entered orders {}", reEnteredOrders, ex);
		}
	}

	private void apply(final JsonCTEvent event, final Batch batch)
	{
		final CTEventType eventType = CTEventType.ofCodeOrNull(event.getEventType());
		if (eventType == null)
		{
			log.debug("Connect-Transport event type {} is not applied here", event.getEventType());
			return;
		}

		// every row of the tour advances the clock of the ETAs, also the ones that are not applied
		final String tourRef = StringUtils.trimBlankToNull(event.getTourRef());
		final LocalDateTime etaArrived = eventType == CTEventType.TOUR_ASSIGNED ? batch.getEtaClock().resolve(tourRef, event.getEtaArrived()) : null;
		final LocalDateTime etaDone = eventType == CTEventType.TOUR_ASSIGNED ? batch.getEtaClock().resolve(tourRef, event.getEtaDone()) : null;

		final String stopKey = StringUtils.trimBlankToNull(event.getOrderKey());
		if (!CTStopKey.isOwnFormat(stopKey))
		{
			return; // an old-ERP key or a depot stop: not ours, no notice
		}
		final CTStopKey.Parts keyParts = CTStopKey.parse(stopKey).orElse(null);
		if (keyParts == null)
		{
			reportIssue("event " + eventType.getCode() + " for stop " + stopKey + " not applied: the run date of the key is not a date");
			return;
		}
		if (event.getEventTimestamp() == null)
		{
			reportIssue("event " + eventType.getCode() + " for stop " + stopKey + " not applied: EVENT_TIMESTAMP is missing or not a number");
			return;
		}

		final boolean isCustomerSide = keyParts.getDirection().isCustomerSide(event.getSide());
		if (!isCustomerSide && eventType.isCustomerSideOnly())
		{
			return; // the other leg of the stop (the pickup at the depot of a delivery): not the result nor the position of the stop
		}

		final Timestamp eventAt = new Timestamp(event.getEventTimestamp());
		if (keyParts.getDirection() == CTDirection.PICKUP)
		{
			applyToReturnPickups(event, eventType, stopKey, keyParts, eventAt, isCustomerSide, batch);
			return;
		}
		if (eventType == CTEventType.TOUR_ASSIGNED)
		{
			applyTourAssigned(TourEvent.builder()
					.event(event)
					.stopKey(stopKey)
					.keyParts(keyParts)
					.eventAt(eventAt)
					.tourRef(tourRef)
					.etaArrived(etaArrived)
					.etaDone(etaDone)
					.build());
			return;
		}
		if (eventType == CTEventType.TOUR_FINISHED)
		{
			applyTourFinished(TourEvent.builder()
							.event(event)
							.stopKey(stopKey)
							.keyParts(keyParts)
							.eventAt(eventAt)
							.tourRef(tourRef)
							.build(),
					batch.getToursReportedWithoutTour());
			return;
		}

		final Integer resultCode = getResultCodeToApply(event, eventType, stopKey, getExpectedKind(keyParts.getDirection(), isCustomerSide));
		if (resultCode == null)
		{
			return;
		}

		final StopEvent stopEvent = StopEvent.builder()
				.event(event)
				.eventType(eventType)
				.stopKey(stopKey)
				.keyParts(keyParts)
				.eventAt(eventAt)
				.resultCode(resultCode)
				.build();
		trxManager.runInNewTrx(() -> apply(stopEvent, batch));
	}

	/**
	 * A result of a return pickup stop: only the customer-side row ({@code A_}) counts, the depot-side row is the delivery of the goods at the depot.
	 * A pickup has no tour of its own in metasfresh: {@code tour_assigned} / {@code tour_finished} change nothing and are no issue.
	 */
	private void applyToReturnPickups(
			final JsonCTEvent event,
			final CTEventType eventType,
			final String stopKey,
			final CTStopKey.Parts keyParts,
			final Timestamp eventAt,
			final boolean isCustomerSide,
			final Batch batch)
	{
		if (!isCustomerSide || eventType == CTEventType.TOUR_ASSIGNED || eventType == CTEventType.TOUR_FINISHED)
		{
			return;
		}
		final Integer resultCode = getResultCodeToApply(event, eventType, stopKey, getExpectedKind(keyParts.getDirection(), true));
		if (resultCode == null)
		{
			return;
		}
		trxManager.runInNewTrx(() -> applyToReturnPickups(eventType, stopKey, keyParts, eventAt, resultCode, batch));
	}

	private void applyToReturnPickups(
			final CTEventType eventType,
			final String stopKey,
			final CTStopKey.Parts keyParts,
			final Timestamp eventAt,
			final int resultCode,
			final Batch batch)
	{
		// the lock of the run is held until the end of the transaction: no send, cancel or goods receipt of that run changes the pickups meanwhile.
		// A send of a later-delivering run may still take a pickup over: the pickups are read again under their row lock, by key, so one taken over drops out.
		runLock.readUnderRunLocksOfRuns(
				() -> returnPickupRepository.getByStopKey(keyParts.getRunDate(), stopKey),
				read -> read.stream().map(CTRun::ofReturnPickupOrNull).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()));
		final List<I_M_ReturnPickup> pickups = returnPickupRepository.getByStopKeyForUpdate(keyParts.getRunDate(), stopKey);
		if (pickups.isEmpty())
		{
			if (eventType.isCancel() && returnPickupRepository.existsWithLastEvent(keyParts.getBpartnerLocationRepoId(), eventAt, resultCode))
			{
				return; // the same cancel again: the pickup already left the run
			}
			reportNoRecord(eventType, stopKey, "return pickup");
			return;
		}

		for (final I_M_ReturnPickup pickup : pickups)
		{
			if (pickup.getCT_LastEventAt() != null && eventAt.before(pickup.getCT_LastEventAt()))
			{
				continue; // the row with the highest EVENT_TIMESTAMP counts
			}
			final ReturnPickupStatus status = ReturnPickupStatus.ofCode(pickup.getReturnPickupStatus());
			if (eventType == CTEventType.ORDER_FINISHED && (status == ReturnPickupStatus.SENT || status == ReturnPickupStatus.PICKED_UP))
			{
				returnPickupRepository.markPickedUp(pickup, eventAt, resultCode);
			}
			else if (eventType.isCancel() && status == ReturnPickupStatus.SENT)
			{
				returnPickupRepository.reopenAfterCTCancel(pickup, keyParts.getRunDate(), eventAt, resultCode);
				batch.getReEnteredOrders().add("Rückholung R" + pickup.getM_ReturnPickup_ID() + " (" + getCustomerNo(pickup) + "): " + describeResult(resultCode));
			}
			else if (eventType == CTEventType.TOUR_CANCELLED && status == ReturnPickupStatus.PICKED_UP)
			{
				continue; // picked up before the tour was cancelled: stays picked up
			}
			else
			{
				reportIssue("event " + eventType.getCode() + " for stop " + stopKey + " not applied to return pickup R" + pickup.getM_ReturnPickup_ID()
						+ ": its status is " + status.getCode());
			}
		}
	}

	private String getCustomerNo(final I_M_ReturnPickup pickup)
	{
		return bpartnerDAO.getById(BPartnerId.ofRepoId(pickup.getC_BPartner_ID())).getValue();
	}

	/** @return the code to store, or {@code null} if the event is not applied (reported, unless it is a "no result") */
	@Nullable
	private Integer getResultCodeToApply(final JsonCTEvent event, final CTEventType eventType, final String stopKey, final CTResultCode.Kind expectedKind)
	{
		final String codeText = StringUtils.trimBlankToNull(event.getResultCode());
		final Integer code = codeText != null && INTEGER.matcher(codeText).matches() ? Integer.valueOf(codeText) : null;

		if (eventType == CTEventType.TOUR_CANCELLED)
		{
			return code != null && code > 0 ? code : CTResultCode.TOUR_CANCELLED.getCode();
		}

		if (code == null)
		{
			reportIssue("event " + eventType.getCode() + " for stop " + stopKey + " not applied: ORDER_RESULT_CODE is not a number: " + codeText);
			return null;
		}
		if (code == NO_RESULT)
		{
			return null;
		}

		final CTResultCode known = CTResultCode.ofCodeOrNull(code);
		if (known == null)
		{
			// the event type says what happened: applied, but someone should look at the new code
			reportIssue("event " + eventType.getCode() + " for stop " + stopKey + ": ORDER_RESULT_CODE " + code + " is not in the table of spec 1.9; applied by the event type");
			return code;
		}
		final CTResultCode.Outcome expectedOutcome = eventType == CTEventType.ORDER_FINISHED ? CTResultCode.Outcome.FINISHED : CTResultCode.Outcome.CANCELLED;
		if (known.getKind() != expectedKind || known.getOutcome() != expectedOutcome)
		{
			reportIssue("event " + eventType.getCode() + " for stop " + stopKey + " not applied: ORDER_RESULT_CODE " + code + " (" + known.getDetail() + ") does not fit the event and the side of the stop");
			return null;
		}
		return code;
	}

	/** The leg of the stop the row is about: at the customer a delivery is delivered / a pickup is picked up, at the depot it is the other way round. */
	private static CTResultCode.Kind getExpectedKind(final CTDirection direction, final boolean isCustomerSide)
	{
		final boolean isDeliveryLeg = (direction == CTDirection.DELIVERY) == isCustomerSide;
		return isDeliveryLeg ? CTResultCode.Kind.DELIVERY : CTResultCode.Kind.PICKUP;
	}

	/** An event of a customer-side stop whose result is to be applied: the event with what was read from it */
	@Value
	@Builder
	private static class StopEvent
	{
		@NonNull JsonCTEvent event;
		@NonNull CTEventType eventType;
		@NonNull String stopKey;
		@NonNull CTStopKey.Parts keyParts;
		@NonNull Timestamp eventAt;
		int resultCode;
	}

	/** A {@code tour_assigned} / {@code tour_finished} of a customer-side stop: the event with what was read from it */
	@Value
	@Builder
	private static class TourEvent
	{
		@NonNull JsonCTEvent event;
		@NonNull String stopKey;
		@NonNull CTStopKey.Parts keyParts;
		@NonNull Timestamp eventAt;
		@Nullable String tourRef;
		/** {@code ETA_ARRIVED} with the date of the run's clock; {@code tour_assigned} only */
		@Nullable LocalDateTime etaArrived;
		/** {@code ETA_DONE} with the date of the run's clock; {@code tour_assigned} only */
		@Nullable LocalDateTime etaDone;
	}

	private void apply(final StopEvent stopEvent, final Batch batch)
	{
		final JsonCTEvent event = stopEvent.getEvent();
		final CTEventType eventType = stopEvent.getEventType();
		final String stopKey = stopEvent.getStopKey();
		final CTStopKey.Parts keyParts = stopEvent.getKeyParts();
		final Timestamp eventAt = stopEvent.getEventAt();
		final int resultCode = stopEvent.getResultCode();
		// the lock of the run is held until the end of the transaction: no send / nightly re-entry of that run overwrites what is decided here
		final List<I_M_Delivery_Planning> plannings = runLock.readStopPlanningsUnderRunLocks(keyParts.getRunDate(), stopKey);
		if (plannings.isEmpty())
		{
			if (eventType.isCancel() && isAlreadyCancelled(keyParts, eventAt, resultCode))
			{
				return; // the same cancel again (a duplicate file, or the other row of the stop): the planning already left the run
			}
			reportNoPlanning(eventType, stopKey);
			return;
		}

		if (batch.isWaitForPod() && eventType == CTEventType.ORDER_FINISHED && awaitsPod(event, stopKey, plannings, eventAt, resultCode))
		{
			// decided under the lock of the run: a PDF that arrives now waits for that lock and finds the row
			pendingResultRepository.addIfMissing(event, SystemTime.asTimestamp());
			return;
		}

		if (eventType.isCancel() && !applyWaitingFinishes(plannings, stopKey, null))
		{
			return; // the stop has a finish that cannot be read: fail closed, the cancel must not re-enter a stop that may be delivered
		}

		final ImmutableList.Builder<DeliveryPlanningId> toReEnter = ImmutableList.builder();
		final ImmutableList.Builder<I_M_Delivery_Planning> cancelledPlannings = ImmutableList.builder();
		final ImmutableList.Builder<I_M_Delivery_Planning> appliedPlannings = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			if (isOlderThanLastEvent(planning, eventAt))
			{
				continue; // the row with the highest EVENT_TIMESTAMP counts
			}

			if (eventType == CTEventType.ORDER_FINISHED)
			{
				applyFinished(planning, eventAt, resultCode);
				appliedPlannings.add(planning);
				continue;
			}

			if (CTPlanningStatus.DELIVERED.getCode().equals(planning.getCT_Status()))
			{
				// a delivered stop never re-enters. A tour cancel spares it as a matter of course; a cancel of the stop itself is odd
				if (eventType == CTEventType.ORDER_CANCELLED)
				{
					reportIssue("event " + eventType.getCode() + " for stop " + stopKey + " not applied: the stop was reported delivered");
				}
				continue;
			}
			applyCancelled(planning, eventAt, resultCode);
			appliedPlannings.add(planning);
			toReEnter.add(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()));
			cancelledPlannings.add(planning);
		}

		// the note stays on the plannings that are re-entered next, and goes to the shipments of the stop, which are found by the dates of the planning as they are now
		if (eventType == CTEventType.ORDER_FINISHED)
		{
			shipmentAttachmentService.attachFinishedResult(appliedPlannings.build(), stopKey, event, resultCode);
		}
		else
		{
			shipmentAttachmentService.attachCancelledResult(appliedPlannings.build(), stopKey, event, resultCode);
		}

		final ImmutableList<DeliveryPlanningId> toReEnterIds = toReEnter.build();
		if (!toReEnterIds.isEmpty())
		{
			final ImmutableList<I_M_Delivery_Planning> cancelled = cancelledPlannings.build();
			// read before the re-entry, which takes the plannings off the stop
			final Map<ShipmentScheduleId, String> orderNos = getOrderNosBySchedule(cancelled);
			notifyCancelledAfterPickingStarted(cancelled, orderNos, stopKey, resultCode);
			reEntryService.reset(toReEnterIds, eventType == CTEventType.TOUR_CANCELLED ? CTReEntryReason.CT_CANCELLED : CTReEntryReason.CT_FAILED);
			cancelled.forEach(planning -> batch.getReEnteredOrders().add(getOrderNo(planning, orderNos, stopKey) + ": " + describeResult(resultCode)));
		}
	}

	/**
	 * A finish that still waits for its PDF is a delivered stop for Connect-Transport: it is applied before a cancel, a newer {@code tour_assigned}, the nightly
	 * re-entry or a back-office release ({@link #applyWaitingFinishesOfStops}) looks at the stop, so that it finds the stop delivered (a delivered stop never
	 * re-enters and is not put on a tour again). Applied later, the finish would be older than
	 * what the event left on the planning, and lost. The row is marked processed in the same transaction.
	 *
	 * @param onlyFinishedBefore if set, only finishes older than this time are applied: a finish that is not older than a {@code tour_assigned} is not lost by it
	 *                           (the assignment does not move the planning past the finish) and keeps waiting for its PDF
	 * @return false if a waiting finish cannot be read (reported): the event is then not applied
	 */
	private boolean applyWaitingFinishes(final List<I_M_Delivery_Planning> plannings, final String stopKey, @Nullable final Timestamp onlyFinishedBefore)
	{
		for (final I_CT_PendingResult row : pendingResultRepository.getOpenByStopKey(stopKey))
		{
			final JsonCTEvent finish;
			final int resultCode;
			try
			{
				finish = CTEventJson.fromJson(row.getEventPayload());
				resultCode = Integer.parseInt(finish.getResultCode().trim());
			}
			catch (final RuntimeException ex)
			{
				reportIssue("stop " + stopKey + ": its waiting result " + row.getCT_PendingResult_ID() + " cannot be read (" + ex + "); the stop may be delivered, so it is left as it is");
				return false; // stays open
			}
			final Timestamp finishedAt = new Timestamp(finish.getEventTimestamp());
			if (onlyFinishedBefore != null && !finishedAt.before(onlyFinishedBefore))
			{
				continue; // not older than the event: stays open and waits for its PDF
			}
			final ImmutableList.Builder<I_M_Delivery_Planning> appliedPlannings = ImmutableList.builder();
			for (final I_M_Delivery_Planning planning : plannings)
			{
				if (!isOlderThanLastEvent(planning, finishedAt))
				{
					applyFinished(planning, finishedAt, resultCode);
					appliedPlannings.add(planning);
				}
			}
			shipmentAttachmentService.attachFinishedResult(appliedPlannings.build(), stopKey, finish, resultCode);
			pendingResultRepository.markProcessed(row);
		}
		return true;
	}

	/**
	 * A green stop whose event names a PDF waits for it, as long as the event would change a planning (an older event or the one a planning carries already
	 * changes nothing and is not held back) and no PDF of this stop is attached to its plannings.
	 */
	private boolean awaitsPod(final JsonCTEvent event, final String stopKey, final List<I_M_Delivery_Planning> plannings, final Timestamp eventAt, final int resultCode)
	{
		return StringUtils.trimBlankToNull(event.getPdfFileName()) != null
				&& plannings.stream().anyMatch(planning -> !isOlderThanLastEvent(planning, eventAt) && !isFinishedAlready(planning, eventAt, resultCode))
				&& !podAttachments.hasPod(plannings, stopKey);
	}

	// ------------------------------------------------------------------ tour_assigned / tour_finished

	/**
	 * Puts the stop on the tour of the event: {@code CT_Tour} of the run's tour instance per {@code TOUR_REF}, and on the plannings of the stop the tour,
	 * the position ({@code NR}), the ETAs, the status "planned" and the time the assignment was received. A stop moved to another tour of a newer event
	 * leaves its old tour, which is deactivated when no stop is left on it. An event the plannings already carry (or an older one) changes nothing. A finish that
	 * waits for its PDF and is older than the event is applied first ({@link #applyWaitingFinishes}): the stop is delivered and not touched. A finish that is not
	 * older keeps waiting: the stop is put on the tour, and the finish applied by its PDF later finds it there.
	 */
	private void applyTourAssigned(final TourEvent tourEvent)
	{
		final JsonCTEvent event = tourEvent.getEvent();
		final String stopKey = tourEvent.getStopKey();
		final CTStopKey.Parts keyParts = tourEvent.getKeyParts();
		final Timestamp eventAt = tourEvent.getEventAt();
		final String tourRef = tourEvent.getTourRef();
		if (tourRef == null)
		{
			reportIssue("event " + CTEventType.TOUR_ASSIGNED.getCode() + " for stop " + stopKey + " not applied: TOUR_REF is empty");
			return;
		}
		if (event.getStopPosition() == null)
		{
			reportIssue("event " + CTEventType.TOUR_ASSIGNED.getCode() + " for stop " + stopKey + " not applied: NR is missing or not a number");
			return;
		}
		final int stopSeqNo = event.getStopPosition();

		trxManager.runInNewTrx(() -> {
			final List<I_M_Delivery_Planning> plannings = runLock.readStopPlanningsUnderRunLocks(keyParts.getRunDate(), stopKey);
			if (plannings.isEmpty())
			{
				reportNoPlanning(CTEventType.TOUR_ASSIGNED, stopKey);
				return;
			}
			final I_M_Tour_Instance tourInstance = getRunTourInstanceOrNull(keyParts);
			if (tourInstance == null)
			{
				reportIssue("event " + CTEventType.TOUR_ASSIGNED.getCode() + " for stop " + stopKey + " not applied: the run has no tour instance");
				return;
			}

			if (!applyWaitingFinishes(plannings, stopKey, eventAt))
			{
				return; // the stop has a finish that cannot be read: fail closed, the assignment must not make a stop that may be delivered "planned" again
			}

			// a delivered stop and a stop of a newer event are not touched
			final List<I_M_Delivery_Planning> toAssign = plannings.stream()
					.filter(planning -> !CTPlanningStatus.DELIVERED.getCode().equals(planning.getCT_Status()))
					.filter(planning -> planning.getCT_LastEventAt() == null || !eventAt.before(planning.getCT_LastEventAt()))
					.collect(ImmutableList.toImmutableList());
			if (toAssign.isEmpty())
			{
				return;
			}

			final ZoneId zone = orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(tourInstance.getAD_Org_ID()));
			final I_CT_Tour tour = saveTour(tourInstance, tourEvent, zone);
			final CTTourId tourId = CTTourId.ofRepoId(tour.getCT_Tour_ID());
			final StopAssignment assignment = StopAssignment.builder()
					.tourId(tourId)
					.stopSeqNo(stopSeqNo)
					.arrivedAt(toTimestamp(tourEvent.getEtaArrived(), zone))
					.doneAt(toTimestamp(tourEvent.getEtaDone(), zone))
					.eventAt(eventAt)
					.build();
			reportUnreadableTime(stopKey, "ETA_ARRIVED", event.getEtaArrived(), tourEvent.getEtaArrived());
			reportUnreadableTime(stopKey, "ETA_DONE", event.getEtaDone(), tourEvent.getEtaDone());

			final Set<CTTourId> leftTourIds = new HashSet<>();
			final ImmutableList.Builder<I_M_Delivery_Planning> repointed = ImmutableList.builder();
			for (final I_M_Delivery_Planning planning : toAssign)
			{
				final CTTourId oldTourId = CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID());
				if (!assignStop(planning, assignment))
				{
					continue;
				}
				if (oldTourId != null && !oldTourId.equals(tourId))
				{
					leftTourIds.add(oldTourId);
					repointed.add(planning);
				}
			}
			notifyRepointedAfterPickingStarted(repointed.build(), stopKey, tourRef);
			reEntryService.deactivateToursWithoutStopInRun(leftTourIds);
		});
	}

	/** Where a {@code tour_assigned} puts the stop: its tour, its position and its ETAs */
	@Value
	@Builder
	private static class StopAssignment
	{
		@NonNull CTTourId tourId;
		int stopSeqNo;
		@Nullable Timestamp arrivedAt;
		@Nullable Timestamp doneAt;
		@NonNull Timestamp eventAt;
	}

	/** @return {@code false} if the planning already carries all of it (the same event again): nothing is written */
	private boolean assignStop(final I_M_Delivery_Planning planning, final StopAssignment assignment)
	{
		final CTTourId tourId = assignment.getTourId();
		final int stopSeqNo = assignment.getStopSeqNo();
		final Timestamp arrivedAt = assignment.getArrivedAt();
		final Timestamp doneAt = assignment.getDoneAt();
		final Timestamp eventAt = assignment.getEventAt();
		final boolean isNewerEvent = planning.getCT_LastEventAt() == null || eventAt.after(planning.getCT_LastEventAt());
		if (!isNewerEvent
				&& tourId.equals(CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID()))
				&& planning.getCT_StopSeqNo() == stopSeqNo
				&& Objects.equals(planning.getCT_ETA_Arrived(), arrivedAt)
				&& Objects.equals(planning.getCT_ETA_Done(), doneAt)
				&& CTPlanningStatus.PLANNED.getCode().equals(planning.getCT_Status()))
		{
			return false;
		}

		planning.setCT_Tour_ID(tourId.getRepoId());
		planning.setCT_StopSeqNo(stopSeqNo);
		planning.setCT_ETA_Arrived(arrivedAt);
		planning.setCT_ETA_Done(doneAt);
		planning.setCT_Status(CTPlanningStatus.PLANNED.getCode());
		planning.setCT_AssignedReceivedAt(SystemTime.asTimestamp());
		planning.setCT_LastEventAt(eventAt);
		planningRepository.save(planning);
		return true;
	}

	/** The tour of the run with the reference: created with the first stop, its driver and start follow the events (an empty value keeps what is there). */
	private I_CT_Tour saveTour(final I_M_Tour_Instance tourInstance, final TourEvent tourEvent, final ZoneId zone)
	{
		final String tourRef = Objects.requireNonNull(tourEvent.getTourRef());
		final JsonCTEvent event = tourEvent.getEvent();
		final String stopKey = tourEvent.getStopKey();
		final TourInstanceId tourInstanceId = TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID());
		I_CT_Tour tour = tourRepository.getActiveByTourRefOrNull(tourInstanceId, tourRef);
		boolean isChanged = false;
		if (tour == null)
		{
			tour = tourRepository.newTour(tourInstanceId, OrgId.ofRepoIdOrAny(tourInstance.getAD_Org_ID()), tourRef);
			isChanged = true;
		}

		final String driverName = StringUtils.trimBlankToNull(event.getDriverName());
		if (driverName != null && !driverName.equals(tour.getDriverName()))
		{
			tour.setDriverName(driverName);
			isChanged = true;
		}
		final String driverEMail = StringUtils.trimBlankToNull(event.getDriverEMail());
		if (driverEMail != null && !driverEMail.equals(tour.getDriverEMail()))
		{
			tour.setDriverEMail(driverEMail);
			isChanged = true;
		}
		final Timestamp tourStart = getTourStart(event, zone, "event " + CTEventType.TOUR_ASSIGNED.getCode() + " for stop " + stopKey, () -> true);
		if (setTourStartIfChanged(tour, tourStart))
		{
			isChanged = true;
		}

		if (isChanged)
		{
			tourRepository.save(tour);
		}
		return tour;
	}

	/**
	 * {@code tour_finished}: the tour of the stop is finished and takes the actual start ({@code TOUR_START}: spec 1.9 sends it only from the start on, so not with
	 * {@code tour_assigned}); the stops are not touched (their results come with their own events). The tour is found by the stop, not by {@code TOUR_REF}: that is
	 * the name of the tour at the time of the event and differs from the one of the assignment. A stop that was never assigned (a tour offer sends no
	 * {@code tour_assigned}) is reported once per tour name and file. Known limit: a stop moved in Connect-Transport after the last {@code tour_assigned}
	 * (no file is sent for that) still points to its old tour, which is then finished as well.
	 */
	private void applyTourFinished(final TourEvent tourEvent, final Set<String> toursReportedWithoutTour)
	{
		final JsonCTEvent event = tourEvent.getEvent();
		final String stopKey = tourEvent.getStopKey();
		final CTStopKey.Parts keyParts = tourEvent.getKeyParts();
		final String tourRef = tourEvent.getTourRef();
		trxManager.runInNewTrx(() -> {
			final List<I_M_Delivery_Planning> plannings = runLock.readStopPlanningsUnderRunLocks(keyParts.getRunDate(), stopKey);
			if (plannings.isEmpty())
			{
				reportNoPlanning(CTEventType.TOUR_FINISHED, stopKey);
				return;
			}

			final List<I_CT_Tour> tours = tourRepository.getByIds(plannings.stream()
					.map(planning -> CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID()))
					.filter(Objects::nonNull)
					.collect(ImmutableSet.toImmutableSet()));
			if (tours.isEmpty())
			{
				if (toursReportedWithoutTour.add(tourRef != null ? tourRef : stopKey))
				{
					reportIssue("event " + CTEventType.TOUR_FINISHED.getCode() + " for stop " + stopKey + " (tour " + tourRef + ") not applied: the stop is on no tour");
				}
				return;
			}

			final I_M_Tour_Instance tourInstance = getRunTourInstanceOrNull(keyParts);
			final Timestamp tourStart = getTourStart(
					event,
					orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(tourInstance != null ? tourInstance.getAD_Org_ID() : -1)),
					"event " + CTEventType.TOUR_FINISHED.getCode() + " for stop " + stopKey + " (tour " + tourRef + ")",
					() -> toursReportedWithoutTour.add("start:" + tourRef));
			for (final I_CT_Tour tour : tours)
			{
				boolean isChanged = false;
				if (!tour.isFinished())
				{
					tour.setIsFinished(true);
					isChanged = true;
				}
				if (setTourStartIfChanged(tour, tourStart))
				{
					isChanged = true;
				}
				if (isChanged)
				{
					tourRepository.save(tour);
				}
			}
		});
	}

	/** @return the day the tour of the stop departs: the run date of a night tour, the delivery date of the stop's planning for a day tour (as {@code CTDueSend#getTourDay}) */
	private LocalDate getTourDay(final String stopKey, final CTStopKey.Parts keyParts)
	{
		if (keyParts.getTourType().isNight())
		{
			return keyParts.getRunDate();
		}
		return planningRepository.getByStopKey(keyParts.getRunDate(), stopKey).stream()
				.map(I_M_Delivery_Planning::getCT_DeliveryDate)
				.filter(Objects::nonNull)
				.map(TimeUtil::asLocalDate)
				.findFirst()
				.orElse(keyParts.getRunDate()); // no planning: the event is reported anyway
	}

	/** @return the tour instance of the stop's run (keyed by the delivery date its first send froze); {@code null} if the run has no send or no instance */
	@Nullable
	private I_M_Tour_Instance getRunTourInstanceOrNull(final CTStopKey.Parts keyParts)
	{
		return sendRepository.getRunIfSent(keyParts.getRunDate(), keyParts.getTourType())
				.flatMap(run -> tourInstanceRepository.getByRun(run).stream().findFirst())
				.orElse(null);
	}

	@Nullable
	private static Timestamp toTimestamp(@Nullable final LocalDateTime localDateTime, final ZoneId zone)
	{
		return localDateTime != null ? Timestamp.from(localDateTime.atZone(zone).toInstant()) : null;
	}

	/**
	 * @param eventDescription what the issue names, e.g. {@code event tour_assigned for stop <key>}
	 * @param isToReport       asked only for a value that is not blank and cannot be read: whether to report it
	 * @return {@code TOUR_START} in the zone; {@code null} if blank or unreadable (an unreadable one is reported)
	 */
	@Nullable
	private Timestamp getTourStart(final JsonCTEvent event, final ZoneId zone, final String eventDescription, final BooleanSupplier isToReport)
	{
		final Timestamp tourStart = parseTourStart(event.getTourStart(), zone);
		if (tourStart == null && StringUtils.trimBlankToNull(event.getTourStart()) != null && isToReport.getAsBoolean())
		{
			reportIssue(eventDescription + ": TOUR_START " + event.getTourStart() + " is not a date and time (yyyy-MM-dd HH:mm:ss); not applied");
		}
		return tourStart;
	}

	/** @return {@code true} if the tour got the start (not saved); a {@code null} start keeps what is there */
	private static boolean setTourStartIfChanged(final I_CT_Tour tour, @Nullable final Timestamp tourStart)
	{
		if (tourStart == null || tourStart.equals(tour.getTourStart()))
		{
			return false;
		}
		tour.setTourStart(tourStart);
		return true;
	}

	@Nullable
	private static Timestamp parseTourStart(@Nullable final String text, final ZoneId zone)
	{
		final String trimmed = StringUtils.trimBlankToNull(text);
		if (trimmed == null)
		{
			return null;
		}
		try
		{
			return toTimestamp(LocalDateTime.parse(trimmed, TOUR_START_FORMAT), zone);
		}
		catch (final DateTimeParseException ex)
		{
			return null;
		}
	}

	private void reportUnreadableTime(final String stopKey, final String column, @Nullable final String text, @Nullable final LocalDateTime resolved)
	{
		if (resolved == null && StringUtils.trimBlankToNull(text) != null)
		{
			reportIssue("event " + CTEventType.TOUR_ASSIGNED.getCode() + " for stop " + stopKey + ": " + column + " " + text + " is not a time (HH:mm); not applied");
		}
	}

	private void applyFinished(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		if (isFinishedAlready(planning, eventAt, resultCode))
		{
			return; // the same event again
		}
		planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveResult(planning, eventAt, resultCode);
	}

	private static boolean isOlderThanLastEvent(final I_M_Delivery_Planning planning, final Timestamp eventAt)
	{
		return planning.getCT_LastEventAt() != null && eventAt.before(planning.getCT_LastEventAt());
	}

	private static boolean isFinishedAlready(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		return CTPlanningStatus.DELIVERED.getCode().equals(planning.getCT_Status())
				&& planning.getCT_ResultCode() == resultCode
				&& eventAt.equals(planning.getCT_ResultAt())
				&& eventAt.equals(planning.getCT_LastEventAt());
	}

	private void applyCancelled(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		planning.setCT_Status(CTPlanningStatus.FAILED.getCode());
		saveResult(planning, eventAt, resultCode);
	}

	private void saveResult(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		planning.setCT_ResultCode(resultCode);
		planning.setCT_ResultAt(eventAt);
		planning.setCT_LastEventAt(eventAt);
		planningRepository.save(planning);
	}

	/**
	 * A cancel re-enters the planning, which clears its stop key: the stop can no longer be found by its key, and the next send may key the planning
	 * for another run. It is recognised by what the cancel leaves on the planning and what neither of those clears: the event's time, its code and the
	 * address of the key.
	 */
	private boolean isAlreadyCancelled(final CTStopKey.Parts keyParts, final Timestamp eventAt, final int resultCode)
	{
		final Set<ShipmentScheduleId> scheduleIds = CTDeliveryPlannings.getScheduleIds(planningRepository.getByLastEvent(eventAt, resultCode));
		return !scheduleIds.isEmpty() && shipmentScheduleBL.getByIds(scheduleIds).values().stream()
				.map(this::getLocationRepoId)
				.anyMatch(locationRepoId -> locationRepoId == keyParts.getBpartnerLocationRepoId());
	}

	private int getLocationRepoId(final I_M_ShipmentSchedule schedule)
	{
		return scheduleEffectiveBL.getBPartnerLocationId(schedule).getRepoId();
	}

	private static String describeResult(final int resultCode)
	{
		final CTResultCode known = CTResultCode.ofCodeOrNull(resultCode);
		return resultCode + (known != null ? " " + known.getDetail() : "");
	}

	/** @return the number of the order of each planning's schedule: one query for the schedules, one for the orders */
	private Map<ShipmentScheduleId, String> getOrderNosBySchedule(final Collection<I_M_Delivery_Planning> plannings)
	{
		final ImmutableSet<ShipmentScheduleId> scheduleIds = CTDeliveryPlannings.getScheduleIds(plannings);
		if (scheduleIds.isEmpty())
		{
			return ImmutableMap.of();
		}
		final Map<ShipmentScheduleId, OrderId> orderIdsBySchedule = new HashMap<>();
		shipmentScheduleBL.getByIds(scheduleIds).forEach((scheduleId, schedule) -> {
			final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
			if (orderId != null)
			{
				orderIdsBySchedule.put(scheduleId, orderId);
			}
		});
		final Map<OrderId, String> documentNos = orderIdsBySchedule.isEmpty()
				? ImmutableMap.of()
				: orderDAO.getByIds(ImmutableSet.copyOf(orderIdsBySchedule.values())).stream()
				.collect(ImmutableMap.toImmutableMap(order -> OrderId.ofRepoId(order.getC_Order_ID()), I_C_Order::getDocumentNo));
		final ImmutableMap.Builder<ShipmentScheduleId, String> result = ImmutableMap.builder();
		orderIdsBySchedule.forEach((scheduleId, orderId) -> result.put(scheduleId, documentNos.get(orderId)));
		return result.build();
	}

	/** @return the number of the order of the planning, the stop key if it has none */
	private static String getOrderNo(final I_M_Delivery_Planning planning, final Map<ShipmentScheduleId, String> orderNosBySchedule, final String stopKey)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
		final String orderNo = scheduleId != null ? orderNosBySchedule.get(scheduleId) : null;
		return orderNo != null ? orderNo : stopKey;
	}

	/** The cancelled plannings are re-entered next; for an order that picking started for, the dispatcher is told (once per order). */
	private void notifyCancelledAfterPickingStarted(
			final List<I_M_Delivery_Planning> cancelledPlannings,
			final Map<ShipmentScheduleId, String> orderNosBySchedule,
			final String stopKey,
			final int resultCode)
	{
		notifyAfterPickingStarted(cancelledPlannings, orderNosBySchedule, stopKey, new LateChange(CTLateChange.CANCELLED, describeResult(resultCode)));
	}

	private void notifyRepointedAfterPickingStarted(final List<I_M_Delivery_Planning> repointedPlannings, final String stopKey, final String tourRef)
	{
		if (!repointedPlannings.isEmpty())
		{
			notifyAfterPickingStarted(repointedPlannings, getOrderNosBySchedule(repointedPlannings), stopKey, new LateChange(CTLateChange.REPOINTED, tourRef));
		}
	}

	/** A change of Connect-Transport after picking started, with its detail for the notice */
	@Value
	private static class LateChange
	{
		@NonNull CTLateChange change;
		@NonNull String detail;
	}

	private void notifyAfterPickingStarted(
			final List<I_M_Delivery_Planning> plannings,
			final Map<ShipmentScheduleId, String> orderNosBySchedule,
			final String stopKey,
			final LateChange lateChange)
	{
		// one query for all plannings of the stop
		final Set<ShipmentScheduleId> scheduleIdsInPicking = pickingStartedChecker.getScheduleIdsInPicking(CTDeliveryPlannings.getScheduleIds(plannings));
		final TreeSet<String> orderNos = new TreeSet<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
			if (scheduleId != null && scheduleIdsInPicking.contains(scheduleId))
			{
				orderNos.add(getOrderNo(planning, orderNosBySchedule, stopKey));
			}
		}
		orderNos.forEach(orderNo -> notifier.notifyAfterPickingStarted(orderNo, lateChange.getChange(), lateChange.getDetail()));
	}

	/**
	 * An own key without a planning: an issue only, no notice for the dispatcher. A key metasfresh never issued is ignored without notice;
	 * a key that a send issued stays known after a re-entry or re-keying cleared it from the planning: the event is late, not unknown.
	 */
	private void reportNoPlanning(final CTEventType eventType, final String stopKey)
	{
		reportNoRecord(eventType, stopKey, "delivery planning");
	}

	/** @param recordName {@code delivery planning} or {@code return pickup} */
	private void reportNoRecord(final CTEventType eventType, final String stopKey, final String recordName)
	{
		final String text = "event " + eventType.getCode() + " for stop " + stopKey + " has no " + recordName;
		reportIssue(text + (sendRepository.existsInSnapshotByStopKey(stopKey)
				? " (the key was issued by an earlier send, the stop is no longer planned under it)"
				: " (the key was never issued by metasfresh)"));
	}

	private void reportIssue(final String text)
	{
		issueReporter.report(CTEventApplierImpl.class, text);
	}
}
