package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.notify.CTLateChange;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTDirection;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.common.util.time.SystemTime;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;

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
 * ({@link CTReEntryService#reset}, reason {@link CTReEntryReason#CT_FAILED} / {@link CTReEntryReason#CT_CANCELLED}). A delivered planning never re-enters
 * (AC23 / AC37): {@code tour_cancelled} spares it, an {@code order_cancelled} for it is reported and not applied.</li>
 * <li>{@code tour_assigned}: {@code CT_Tour} per {@code TOUR_REF} of the run's tour instance, and on the stop's plannings the tour, {@code NR}, the ETAs, status P
 * and the time received ({@link #applyTourAssigned}); {@code tour_finished} finishes the tour only. The ETAs are {@code HH:mm} without a date and the tour start is
 * local time without a zone: they get the run date ({@link CTEtaClock}) and the time zone of the run's org.</li>
 * <li>The plannings are read under the lock of their run ({@link CTRunLock#readUnderRunLocks}), as every writer of a run's plannings does.</li>
 * <li>The orders re-entered by the events of one batch ({@link #applyAll}) are announced in one notification, with the result code and its text.</li>
 * </ul>
 * The result text and the proof of delivery are no columns: they are attached to the stop's plannings and shipments ({@link CTShipmentAttachmentService}, {@link CTPodAttacherImpl}).
 * <p>
 * Repository Tables: M_Delivery_Planning (read, update via CTDeliveryPlanningRepository), M_ShipmentSchedule (read)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CTEventApplierImpl implements CTEventApplier
{
	static final String EVENT_TYPE_ORDER_FINISHED = "order_finished";
	static final String EVENT_TYPE_ORDER_CANCELLED = "order_cancelled";
	static final String EVENT_TYPE_TOUR_CANCELLED = "tour_cancelled";
	static final String EVENT_TYPE_TOUR_ASSIGNED = "tour_assigned";
	static final String EVENT_TYPE_TOUR_FINISHED = "tour_finished";

	/** ORDER_RESULT_CODE of "no result" */
	private static final int NO_RESULT = -1;
	private static final Pattern INTEGER = Pattern.compile("-?\\d{1,9}");
	/** {@code TOUR_START}: local time of the tour's org, without a zone */
	private static final DateTimeFormatter TOUR_START_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]");

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IShipmentSchedulePA shipmentSchedulePA = Services.get(IShipmentSchedulePA.class);
	@NonNull private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);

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
		final TreeSet<String> reEnteredOrders = new TreeSet<>();
		final Set<String> toursReportedWithoutTour = new HashSet<>();
		final CTEtaClock etaClock = new CTEtaClock(events, this::getTourDay);
		try
		{
			for (final JsonCTEvent event : withTourCancelReasonOnEveryRow(events))
			{
				apply(event, reEnteredOrders, etaClock, toursReportedWithoutTour, waitForPod);
			}
		}
		finally
		{
			announce(reEnteredOrders);
		}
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
			if (isCustomerSide(event, keyParts.getDirection()))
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
		return EVENT_TYPE_TOUR_CANCELLED.equals(StringUtils.trimBlankToNull(event.getEventType()));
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

	private void apply(final JsonCTEvent event, final TreeSet<String> reEnteredOrders, final CTEtaClock etaClock, final Set<String> toursReportedWithoutTour, final boolean waitForPod)
	{
		final String eventType = StringUtils.trimBlankToNull(event.getEventType());
		if (!EVENT_TYPE_ORDER_FINISHED.equals(eventType) && !EVENT_TYPE_ORDER_CANCELLED.equals(eventType) && !EVENT_TYPE_TOUR_CANCELLED.equals(eventType)
				&& !EVENT_TYPE_TOUR_ASSIGNED.equals(eventType) && !EVENT_TYPE_TOUR_FINISHED.equals(eventType))
		{
			log.debug("Connect-Transport event type {} is not applied here", eventType);
			return;
		}

		// every row of the tour advances the clock of the ETAs, also the ones that are not applied
		final String tourRef = StringUtils.trimBlankToNull(event.getTourRef());
		final LocalDateTime etaArrived = EVENT_TYPE_TOUR_ASSIGNED.equals(eventType) ? etaClock.resolve(tourRef, event.getEtaArrived()) : null;
		final LocalDateTime etaDone = EVENT_TYPE_TOUR_ASSIGNED.equals(eventType) ? etaClock.resolve(tourRef, event.getEtaDone()) : null;

		final String stopKey = StringUtils.trimBlankToNull(event.getOrderKey());
		if (!CTStopKey.isOwnFormat(stopKey))
		{
			return; // an old-ERP key or a depot stop: not ours, no notice
		}
		final CTStopKey.Parts keyParts = CTStopKey.parse(stopKey).orElse(null);
		if (keyParts == null)
		{
			reportIssue("event " + eventType + " for stop " + stopKey + " not applied: the run date of the key is not a date");
			return;
		}
		if (event.getEventTimestamp() == null)
		{
			reportIssue("event " + eventType + " for stop " + stopKey + " not applied: EVENT_TIMESTAMP is missing or not a number");
			return;
		}

		final boolean isCustomerSide = isCustomerSide(event, keyParts.getDirection());
		if (!isCustomerSide && (EVENT_TYPE_ORDER_FINISHED.equals(eventType) || EVENT_TYPE_TOUR_ASSIGNED.equals(eventType) || EVENT_TYPE_TOUR_FINISHED.equals(eventType)))
		{
			return; // the other leg of the stop (the pickup at the depot of a delivery): not the result nor the position of the stop
		}

		if (EVENT_TYPE_TOUR_ASSIGNED.equals(eventType))
		{
			applyTourAssigned(event, stopKey, keyParts, new Timestamp(event.getEventTimestamp()), tourRef, etaArrived, etaDone);
			return;
		}
		if (EVENT_TYPE_TOUR_FINISHED.equals(eventType))
		{
			applyTourFinished(event, stopKey, keyParts, tourRef, toursReportedWithoutTour);
			return;
		}

		final Integer resultCode = getResultCodeToApply(event, eventType, stopKey, getExpectedKind(keyParts.getDirection(), isCustomerSide));
		if (resultCode == null)
		{
			return;
		}

		final StopEvent stopEvent = new StopEvent(event, eventType, stopKey, keyParts, new Timestamp(event.getEventTimestamp()), resultCode);
		trxManager.runInNewTrx(() -> apply(stopEvent, reEnteredOrders, waitForPod));
	}

	/** @return the code to store, or {@code null} if the event is not applied (reported, unless it is a "no result") */
	@Nullable
	private Integer getResultCodeToApply(final JsonCTEvent event, final String eventType, final String stopKey, final CTResultCode.Kind expectedKind)
	{
		final String codeText = StringUtils.trimBlankToNull(event.getResultCode());
		final Integer code = codeText != null && INTEGER.matcher(codeText).matches() ? Integer.valueOf(codeText) : null;

		if (EVENT_TYPE_TOUR_CANCELLED.equals(eventType))
		{
			return code != null && code > 0 ? code : CTResultCode.TOUR_CANCELLED.getCode();
		}

		if (code == null)
		{
			reportIssue("event " + eventType + " for stop " + stopKey + " not applied: ORDER_RESULT_CODE is not a number: " + codeText);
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
			reportIssue("event " + eventType + " for stop " + stopKey + ": ORDER_RESULT_CODE " + code + " is not in the table of spec 1.9; applied by the event type");
			return code;
		}
		final CTResultCode.Outcome expectedOutcome = EVENT_TYPE_ORDER_FINISHED.equals(eventType) ? CTResultCode.Outcome.FINISHED : CTResultCode.Outcome.CANCELLED;
		if (known.getKind() != expectedKind || known.getOutcome() != expectedOutcome)
		{
			reportIssue("event " + eventType + " for stop " + stopKey + " not applied: ORDER_RESULT_CODE " + code + " (" + known.getDetail() + ") does not fit the event and the side of the stop");
			return null;
		}
		return code;
	}

	private static boolean isCustomerSide(final JsonCTEvent event, final CTDirection direction)
	{
		final String side = StringUtils.trimBlankToNull(event.getSide());
		return side == null || side.equalsIgnoreCase(direction == CTDirection.DELIVERY ? "Z" : "A");
	}

	/** The leg of the stop the row is about: at the customer a delivery is delivered / a pickup is picked up, at the depot it is the other way round. */
	private static CTResultCode.Kind getExpectedKind(final CTDirection direction, final boolean isCustomerSide)
	{
		final boolean isDeliveryLeg = (direction == CTDirection.DELIVERY) == isCustomerSide;
		return isDeliveryLeg ? CTResultCode.Kind.DELIVERY : CTResultCode.Kind.PICKUP;
	}

	/** An event of a customer-side stop whose result is to be applied: the event with what was read from it */
	@Value
	private static class StopEvent
	{
		JsonCTEvent event;
		String eventType;
		String stopKey;
		CTStopKey.Parts keyParts;
		Timestamp eventAt;
		int resultCode;
	}

	private void apply(final StopEvent stopEvent, final TreeSet<String> reEnteredOrders, final boolean waitForPod)
	{
		final JsonCTEvent event = stopEvent.getEvent();
		final String eventType = stopEvent.getEventType();
		final String stopKey = stopEvent.getStopKey();
		final CTStopKey.Parts keyParts = stopEvent.getKeyParts();
		final Timestamp eventAt = stopEvent.getEventAt();
		final int resultCode = stopEvent.getResultCode();
		// the lock of the run is held until the end of the transaction: no send / nightly re-entry of that run overwrites what is decided here
		final List<I_M_Delivery_Planning> plannings = readPlanningsUnderRunLock(keyParts, stopKey);
		if (plannings.isEmpty())
		{
			if (!EVENT_TYPE_ORDER_FINISHED.equals(eventType) && isAlreadyCancelled(keyParts, eventAt, resultCode))
			{
				return; // the same cancel again (a duplicate file, or the other row of the stop): the planning already left the run
			}
			if (EVENT_TYPE_ORDER_CANCELLED.equals(eventType) && addReasonOfTheOtherLeg(stopEvent))
			{
				return;
			}
			reportNoPlanning(eventType, stopKey);
			return;
		}

		if (waitForPod && EVENT_TYPE_ORDER_FINISHED.equals(eventType) && awaitsPod(event, plannings, eventAt, resultCode))
		{
			// decided under the lock of the run: a PDF that arrives now waits for that lock and finds the row
			pendingResultRepository.addIfMissing(event, SystemTime.asTimestamp());
			return;
		}

		if (!EVENT_TYPE_ORDER_FINISHED.equals(eventType) && !applyWaitingFinishes(plannings, stopKey))
		{
			return; // the stop has a finish that cannot be read: fail closed, the cancel must not re-enter a stop that may be delivered
		}

		final ImmutableList.Builder<DeliveryPlanningId> toReEnter = ImmutableList.builder();
		final ImmutableList.Builder<I_M_Delivery_Planning> cancelledPlannings = ImmutableList.builder();
		final ImmutableList.Builder<I_M_Delivery_Planning> appliedPlannings = ImmutableList.builder();
		final TreeSet<String> orders = new TreeSet<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			if (isOlderThanLastEvent(planning, eventAt))
			{
				continue; // the row with the highest EVENT_TIMESTAMP counts
			}

			if (EVENT_TYPE_ORDER_FINISHED.equals(eventType))
			{
				applyFinished(planning, eventAt, resultCode);
				appliedPlannings.add(planning);
				continue;
			}

			if (X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status()))
			{
				// AC23 / AC37: a delivered stop never re-enters. A tour cancel spares it as a matter of course; a cancel of the stop itself is odd
				if (EVENT_TYPE_ORDER_CANCELLED.equals(eventType))
				{
					reportIssue("event " + eventType + " for stop " + stopKey + " not applied: the stop was reported delivered");
				}
				continue;
			}
			applyCancelled(planning, eventAt, resultCode);
			appliedPlannings.add(planning);
			toReEnter.add(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()));
			cancelledPlannings.add(planning);
			orders.add(describeOrder(planning, stopKey, resultCode));
		}

		// the note stays on the plannings that are re-entered next, and goes to the shipments of the stop, which are found by the dates of the planning as they are now
		if (EVENT_TYPE_ORDER_FINISHED.equals(eventType))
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
			notifyCancelledAfterPickingStarted(cancelledPlannings.build(), stopKey, resultCode);
			reEntryService.reset(toReEnterIds, EVENT_TYPE_TOUR_CANCELLED.equals(eventType) ? CTReEntryReason.CT_CANCELLED : CTReEntryReason.CT_FAILED);
			reEnteredOrders.addAll(orders);
		}
	}

	/**
	 * A finish that still waits for its PDF is a delivered stop for Connect-Transport: it is applied before a cancel is looked at, so that the cancel finds the
	 * stop delivered (AC23 / AC37: a delivered stop never re-enters). The row is marked processed in the same transaction.
	 *
	 * @return false if a waiting finish cannot be read (reported): the cancel is then not applied
	 */
	private boolean applyWaitingFinishes(final List<I_M_Delivery_Planning> plannings, final String stopKey)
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
				reportIssue("event for stop " + stopKey + " not applied: its waiting result " + row.getCT_PendingResult_ID() + " cannot be read (" + ex + ")");
				return false; // stays open
			}
			final Timestamp finishedAt = new Timestamp(finish.getEventTimestamp());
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
	 * changes nothing and is not held back) and no PDF is attached to the stop.
	 */
	private boolean awaitsPod(final JsonCTEvent event, final List<I_M_Delivery_Planning> plannings, final Timestamp eventAt, final int resultCode)
	{
		return StringUtils.trimBlankToNull(event.getPdfFileName()) != null
				&& plannings.stream().anyMatch(planning -> !isOlderThanLastEvent(planning, eventAt) && !isFinishedAlready(planning, eventAt, resultCode))
				&& !podAttachments.hasPod(plannings);
	}

	// ------------------------------------------------------------------ tour_assigned / tour_finished

	/**
	 * Puts the stop on the tour of the event: {@code CT_Tour} of the run's tour instance per {@code TOUR_REF}, and on the plannings of the stop the tour,
	 * the position ({@code NR}), the ETAs, the status "planned" and the time the assignment was received. A stop moved to another tour of a newer event
	 * leaves its old tour, which is deactivated when no stop is left on it. An event the plannings already carry (or an older one) changes nothing.
	 */
	private void applyTourAssigned(
			final JsonCTEvent event,
			final String stopKey,
			final CTStopKey.Parts keyParts,
			final Timestamp eventAt,
			@Nullable final String tourRef,
			@Nullable final LocalDateTime etaArrived,
			@Nullable final LocalDateTime etaDone)
	{
		if (tourRef == null)
		{
			reportIssue("event " + EVENT_TYPE_TOUR_ASSIGNED + " for stop " + stopKey + " not applied: TOUR_REF is empty");
			return;
		}
		if (event.getStopPosition() == null)
		{
			reportIssue("event " + EVENT_TYPE_TOUR_ASSIGNED + " for stop " + stopKey + " not applied: NR is missing or not a number");
			return;
		}
		final int stopSeqNo = event.getStopPosition();

		trxManager.runInNewTrx(() -> {
			final List<I_M_Delivery_Planning> plannings = readPlanningsUnderRunLock(keyParts, stopKey);
			if (plannings.isEmpty())
			{
				reportNoPlanning(EVENT_TYPE_TOUR_ASSIGNED, stopKey);
				return;
			}
			final I_M_Tour_Instance tourInstance = getRunTourInstanceOrNull(keyParts);
			if (tourInstance == null)
			{
				reportIssue("event " + EVENT_TYPE_TOUR_ASSIGNED + " for stop " + stopKey + " not applied: the run has no tour instance");
				return;
			}

			// a delivered stop and a stop of a newer event are not touched
			final List<I_M_Delivery_Planning> toAssign = plannings.stream()
					.filter(planning -> !X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status()))
					.filter(planning -> planning.getCT_LastEventAt() == null || !eventAt.before(planning.getCT_LastEventAt()))
					.collect(ImmutableList.toImmutableList());
			if (toAssign.isEmpty())
			{
				return;
			}

			final ZoneId zone = orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(tourInstance.getAD_Org_ID()));
			final I_CT_Tour tour = saveTour(tourInstance, tourRef, event, stopKey, zone);
			final Timestamp arrivedAt = toTimestamp(etaArrived, zone);
			final Timestamp doneAt = toTimestamp(etaDone, zone);
			reportUnreadableTime(stopKey, "ETA_ARRIVED", event.getEtaArrived(), etaArrived);
			reportUnreadableTime(stopKey, "ETA_DONE", event.getEtaDone(), etaDone);

			final Set<Integer> leftTourIds = new HashSet<>();
			final ImmutableList.Builder<I_M_Delivery_Planning> repointed = ImmutableList.builder();
			for (final I_M_Delivery_Planning planning : toAssign)
			{
				final int oldTourId = planning.getCT_Tour_ID();
				if (!assignStop(planning, tour.getCT_Tour_ID(), stopSeqNo, arrivedAt, doneAt, eventAt))
				{
					continue;
				}
				if (oldTourId > 0 && oldTourId != tour.getCT_Tour_ID())
				{
					leftTourIds.add(oldTourId);
					repointed.add(planning);
				}
			}
			notifyRepointedAfterPickingStarted(repointed.build(), stopKey, tourRef);
			leftTourIds.forEach(this::deactivateTourIfEmpty);
		});
	}

	/** @return {@code false} if the planning already carries all of it (the same event again): nothing is written */
	private boolean assignStop(
			final I_M_Delivery_Planning planning,
			final int ctTourId,
			final int stopSeqNo,
			@Nullable final Timestamp arrivedAt,
			@Nullable final Timestamp doneAt,
			final Timestamp eventAt)
	{
		final boolean isNewerEvent = planning.getCT_LastEventAt() == null || eventAt.after(planning.getCT_LastEventAt());
		if (!isNewerEvent
				&& planning.getCT_Tour_ID() == ctTourId
				&& planning.getCT_StopSeqNo() == stopSeqNo
				&& Objects.equals(planning.getCT_ETA_Arrived(), arrivedAt)
				&& Objects.equals(planning.getCT_ETA_Done(), doneAt)
				&& X_M_Delivery_Planning.CT_STATUS_P.equals(planning.getCT_Status()))
		{
			return false;
		}

		planning.setCT_Tour_ID(ctTourId);
		planning.setCT_StopSeqNo(stopSeqNo);
		planning.setCT_ETA_Arrived(arrivedAt);
		planning.setCT_ETA_Done(doneAt);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		planning.setCT_AssignedReceivedAt(SystemTime.asTimestamp());
		planning.setCT_LastEventAt(eventAt);
		planningRepository.save(planning);
		return true;
	}

	/** The tour of the run with the reference: created with the first stop, its driver and start follow the events (an empty value keeps what is there). */
	private I_CT_Tour saveTour(
			final I_M_Tour_Instance tourInstance,
			final String tourRef,
			final JsonCTEvent event,
			final String stopKey,
			final ZoneId zone)
	{
		final TourInstanceId tourInstanceId = TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID());
		I_CT_Tour tour = tourRepository.getActiveByTourRefOrNull(tourInstanceId, tourRef);
		boolean isChanged = false;
		if (tour == null)
		{
			tour = tourRepository.newTour(tourInstanceId, tourInstance.getAD_Org_ID(), tourRef);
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
		final Timestamp tourStart = parseTourStart(event.getTourStart(), zone);
		if (tourStart == null && StringUtils.trimBlankToNull(event.getTourStart()) != null)
		{
			reportIssue("event " + EVENT_TYPE_TOUR_ASSIGNED + " for stop " + stopKey + ": TOUR_START " + event.getTourStart() + " is not a date and time (yyyy-MM-dd HH:mm:ss); not applied");
		}
		if (tourStart != null && !tourStart.equals(tour.getTourStart()))
		{
			tour.setTourStart(tourStart);
			isChanged = true;
		}

		if (isChanged)
		{
			tourRepository.save(tour);
		}
		return tour;
	}

	private void deactivateTourIfEmpty(final int ctTourRepoId)
	{
		if (!planningRepository.existsInRunByTourId(ctTourRepoId))
		{
			tourRepository.deactivate(ctTourRepoId);
		}
	}

	/**
	 * {@code tour_finished}: the tour of the stop is finished and takes the actual start ({@code TOUR_START}: spec 1.9 sends it only from the start on, so not with
	 * {@code tour_assigned}); the stops are not touched (their results come with their own events). The tour is found by the stop, not by {@code TOUR_REF}: that is
	 * the name of the tour at the time of the event and differs from the one of the assignment. A stop that was never assigned (a tour offer sends no
	 * {@code tour_assigned}) is reported once per tour name and file. Known limit: a stop moved in Connect-Transport after the last {@code tour_assigned}
	 * (no file is sent for that) still points to its old tour, which is then finished as well.
	 */
	private void applyTourFinished(
			final JsonCTEvent event,
			final String stopKey,
			final CTStopKey.Parts keyParts,
			@Nullable final String tourRef,
			final Set<String> toursReportedWithoutTour)
	{
		trxManager.runInNewTrx(() -> {
			final List<I_M_Delivery_Planning> plannings = readPlanningsUnderRunLock(keyParts, stopKey);
			if (plannings.isEmpty())
			{
				reportNoPlanning(EVENT_TYPE_TOUR_FINISHED, stopKey);
				return;
			}

			final List<I_CT_Tour> tours = plannings.stream()
					.map(I_M_Delivery_Planning::getCT_Tour_ID)
					.filter(ctTourId -> ctTourId > 0)
					.distinct()
					.map(tourRepository::getById)
					.collect(ImmutableList.toImmutableList());
			if (tours.isEmpty())
			{
				if (toursReportedWithoutTour.add(tourRef != null ? tourRef : stopKey))
				{
					reportIssue("event " + EVENT_TYPE_TOUR_FINISHED + " for stop " + stopKey + " (tour " + tourRef + ") not applied: the stop is on no tour");
				}
				return;
			}

			final I_M_Tour_Instance tourInstance = getRunTourInstanceOrNull(keyParts);
			final Timestamp tourStart = parseTourStart(event.getTourStart(), orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(tourInstance != null ? tourInstance.getAD_Org_ID() : -1)));
			if (tourStart == null && StringUtils.trimBlankToNull(event.getTourStart()) != null && toursReportedWithoutTour.add("start:" + tourRef))
			{
				reportIssue("event " + EVENT_TYPE_TOUR_FINISHED + " for stop " + stopKey + " (tour " + tourRef + "): TOUR_START " + event.getTourStart() + " is not a date and time (yyyy-MM-dd HH:mm:ss); not applied");
			}
			for (final I_CT_Tour tour : tours)
			{
				boolean isChanged = false;
				if (!tour.isFinished())
				{
					tour.setIsFinished(true);
					isChanged = true;
				}
				if (tourStart != null && !tourStart.equals(tour.getTourStart()))
				{
					tour.setTourStart(tourStart);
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

	@Nullable
	private I_M_Tour_Instance getRunTourInstanceOrNull(final CTStopKey.Parts keyParts)
	{
		return tourInstanceRepository.getByRun(keyParts.getRunDate(), keyParts.getTourType()).stream().findFirst().orElse(null);
	}

	@Nullable
	private static Timestamp toTimestamp(@Nullable final LocalDateTime localDateTime, final ZoneId zone)
	{
		return localDateTime != null ? Timestamp.from(localDateTime.atZone(zone).toInstant()) : null;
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
			reportIssue("event " + EVENT_TYPE_TOUR_ASSIGNED + " for stop " + stopKey + ": " + column + " " + text + " is not a time (HH:mm); not applied");
		}
	}

	/** Reads the plannings of the stop under the lock of their run: no send / nightly re-entry of that run overwrites what is decided here. */
	private List<I_M_Delivery_Planning> readPlanningsUnderRunLock(final CTStopKey.Parts keyParts, final String stopKey)
	{
		return runLock.readUnderRunLocks(
				() -> planningRepository.getByStopKey(keyParts.getRunDate(), stopKey),
				Function.identity());
	}

	private void applyFinished(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		if (isFinishedAlready(planning, eventAt, resultCode))
		{
			return; // the same event again
		}
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_D);
		saveResult(planning, eventAt, resultCode);
	}

	private static boolean isOlderThanLastEvent(final I_M_Delivery_Planning planning, final Timestamp eventAt)
	{
		return planning.getCT_LastEventAt() != null && eventAt.before(planning.getCT_LastEventAt());
	}

	private static boolean isFinishedAlready(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		return X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status())
				&& planning.getCT_ResultCode() == resultCode
				&& eventAt.equals(planning.getCT_ResultAt())
				&& eventAt.equals(planning.getCT_LastEventAt());
	}

	private void applyCancelled(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_F);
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
		return planningRepository.getByLastEvent(eventAt, resultCode).stream()
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.map(shipmentSchedulePA::getById)
				.map(this::getLocationRepoId)
				.anyMatch(locationRepoId -> locationRepoId == keyParts.getBpartnerLocationRepoId());
	}

	/**
	 * A stop has a red report per leg (pickup, delivery), each in a file of its own. The first one takes the planning off its run, so the second finds it by what
	 * the send put into its file under the key, and adds its reason to the delivery note; the applied result stays.
	 *
	 * @return false if no planning of the key left the run by a red report of the other leg
	 */
	private boolean addReasonOfTheOtherLeg(final StopEvent stopEvent)
	{
		final CTResultCode code = CTResultCode.ofCodeOrNull(stopEvent.getResultCode());
		if (code == null)
		{
			return false;
		}
		final LocalDate runDate = stopEvent.getKeyParts().getRunDate();
		final List<I_M_Delivery_Planning> plannings = planningRepository.getByIds(sendRepository.getPlanningIdsInSnapshotByStopKey(stopEvent.getStopKey()))
				.stream()
				.filter(planning -> planning.getCT_ReEntryFromRunDate() != null && runDate.equals(TimeUtil.asLocalDate(planning.getCT_ReEntryFromRunDate())))
				.filter(planning -> isCancelOfTheOtherLeg(planning.getCT_ResultCode(), code.getKind()))
				.collect(ImmutableList.toImmutableList());
		if (plannings.isEmpty())
		{
			return false;
		}
		shipmentAttachmentService.addReasonOfTheOtherLeg(plannings, stopEvent.getStopKey(), stopEvent.getEvent(), stopEvent.getResultCode(), code.getKind());
		return true;
	}

	private static boolean isCancelOfTheOtherLeg(final int appliedResultCode, final CTResultCode.Kind leg)
	{
		final CTResultCode applied = CTResultCode.ofCodeOrNull(appliedResultCode);
		return applied != null
				&& applied.getOutcome() == CTResultCode.Outcome.CANCELLED
				&& applied.getKind() != CTResultCode.Kind.TOUR
				&& applied.getKind() != leg;
	}

	private int getLocationRepoId(final I_M_ShipmentSchedule schedule)
	{
		return scheduleEffectiveBL.getBPartnerLocationId(schedule).getRepoId();
	}

	/** @return {@code <order no>: <code> <text of the code>}, for the notification of the re-entered orders */
	private String describeOrder(final I_M_Delivery_Planning planning, final String stopKey, final int resultCode)
	{
		return getOrderNo(planning, stopKey) + ": " + describeResult(resultCode);
	}

	private static String describeResult(final int resultCode)
	{
		final CTResultCode known = CTResultCode.ofCodeOrNull(resultCode);
		return resultCode + (known != null ? " " + known.getDetail() : "");
	}

	/** @return the number of the order of the planning, the stop key if it has none */
	private String getOrderNo(final I_M_Delivery_Planning planning, final String stopKey)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
		final OrderId orderId = scheduleId != null ? OrderId.ofRepoIdOrNull(shipmentSchedulePA.getById(scheduleId).getC_Order_ID()) : null;
		return orderId != null ? orderDAO.getById(orderId).getDocumentNo() : stopKey;
	}

	/** The cancelled plannings are re-entered next; for an order that picking started for, the dispatcher is told (once per order). */
	private void notifyCancelledAfterPickingStarted(final List<I_M_Delivery_Planning> cancelledPlannings, final String stopKey, final int resultCode)
	{
		notifyAfterPickingStarted(cancelledPlannings, stopKey, CTLateChange.CANCELLED, describeResult(resultCode));
	}

	private void notifyRepointedAfterPickingStarted(final List<I_M_Delivery_Planning> repointedPlannings, final String stopKey, final String tourRef)
	{
		notifyAfterPickingStarted(repointedPlannings, stopKey, CTLateChange.REPOINTED, tourRef);
	}

	private void notifyAfterPickingStarted(final List<I_M_Delivery_Planning> plannings, final String stopKey, final CTLateChange change, final String detail)
	{
		// one query for all plannings of the stop
		final Set<ShipmentScheduleId> scheduleIdsInPicking = pickingStartedChecker.getScheduleIdsInPicking(plannings.stream()
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet()));
		final TreeSet<String> orderNos = new TreeSet<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
			if (scheduleId != null && scheduleIdsInPicking.contains(scheduleId))
			{
				orderNos.add(getOrderNo(planning, stopKey));
			}
		}
		orderNos.forEach(orderNo -> notifier.notifyAfterPickingStarted(orderNo, change, detail));
	}

	/** An own key without a planning: an import error for the dispatcher only if metasfresh never issued the key; else an issue only. */
	private void reportNoPlanning(final String eventType, final String stopKey)
	{
		final String text = "event " + eventType + " for stop " + stopKey + " has no delivery planning";
		// a key that a send issued stays known after a re-entry or re-keying cleared it from the planning: the event is late, not unknown
		if (sendRepository.existsInSnapshotByStopKey(stopKey))
		{
			reportIssue(text + " (the key was issued by an earlier send, the stop is no longer planned under it)");
			return;
		}
		notifier.notifyImportError(text);
	}

	private void reportIssue(final String text)
	{
		issueReporter.report(CTEventApplierImpl.class, text);
	}
}
