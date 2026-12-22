package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTDirection;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.error.IErrorManager;
import de.metas.error.IssueCreateRequest;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Applies the stop results of spec 1.9 ({@code order_finished}, {@code order_cancelled}, {@code tour_cancelled}) to the delivery plannings of the stop.
 * {@code tour_assigned} and {@code tour_finished} are not handled here yet.
 * <ul>
 * <li>The stop is found by its key ({@code ORDER_KEY} without {@code A_}/{@code Z_}, case-insensitive) and the run date in the key, never by the tour reference.
 * Keys that are not in the format metasfresh sends (old-ERP keys, depot stops) are ignored without notice; a key in that format without a planning is
 * written to {@code AD_Issue}.</li>
 * <li>An event older than the last applied one ({@code CT_LastEventAt}) is ignored; an equal one is applied again, which changes nothing when it is the same
 * event: applying an event twice (the file arrives again after a failed delete) is a no-op.</li>
 * <li>{@code order_finished} (green stop): {@code CT_Status} D, {@code CT_ResultCode}, {@code CT_ResultAt}. The pickup at the depot is the other leg of a
 * delivery stop and is no delivery: its green result is ignored.</li>
 * <li>{@code order_cancelled} (red stop) and {@code tour_cancelled}: {@code CT_Status} F with the code and the time, then the planning re-enters
 * ({@link CTReEntryService#reset} with {@link CTReEntryReason#CT_FAILED}). {@code tour_cancelled} spares the stops already delivered.</li>
 * </ul>
 * The result text and the proof of delivery are attached elsewhere (delivery note: R7, PDF: R6); they are no columns.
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

	/** ORDER_RESULT_CODE of "no result" */
	private static final int NO_RESULT = -1;
	private static final Pattern INTEGER = Pattern.compile("-?\\d{1,9}");
	private static final int ISSUE_SUMMARY_MAX_LENGTH = 2000;

	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IErrorManager errorManager = Services.get(IErrorManager.class);
	private final IShipmentSchedulePA shipmentSchedulePA = Services.get(IShipmentSchedulePA.class);
	private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);

	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTReEntryService reEntryService;

	@Override
	public void apply(@NonNull final JsonCTEvent event)
	{
		final String eventType = StringUtils.trimBlankToNull(event.getEventType());
		if (!EVENT_TYPE_ORDER_FINISHED.equals(eventType) && !EVENT_TYPE_ORDER_CANCELLED.equals(eventType) && !EVENT_TYPE_TOUR_CANCELLED.equals(eventType))
		{
			log.debug("Connect-Transport event type {} is not applied here", eventType);
			return;
		}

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

		final Integer resultCode = getResultCodeToApply(event, eventType, stopKey);
		if (resultCode == null)
		{
			return;
		}
		if (EVENT_TYPE_ORDER_FINISHED.equals(eventType) && !isCustomerSide(event, keyParts.getDirection()))
		{
			return; // the other leg of the stop (the pickup at the depot of a delivery): not the result of the stop
		}

		trxManager.runInNewTrx(() -> apply(eventType, stopKey, keyParts, new Timestamp(event.getEventTimestamp()), resultCode));
	}

	/** @return the code to store, or {@code null} if the event is not applied (reported, unless it is a "no result") */
	@Nullable
	private Integer getResultCodeToApply(final JsonCTEvent event, final String eventType, final String stopKey)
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
		final CTResultCode.Outcome expected = EVENT_TYPE_ORDER_FINISHED.equals(eventType) ? CTResultCode.Outcome.FINISHED : CTResultCode.Outcome.CANCELLED;
		if (known != null && (!known.isStopCode() || known.getOutcome() != expected))
		{
			reportIssue("event " + eventType + " for stop " + stopKey + " not applied: ORDER_RESULT_CODE " + code + " (" + known.getDetail() + ") does not fit the event");
			return null;
		}
		return code; // a code that is not in the table is applied by the event type
	}

	private static boolean isCustomerSide(final JsonCTEvent event, final CTDirection direction)
	{
		final String side = StringUtils.trimBlankToNull(event.getSide());
		return side == null || side.equalsIgnoreCase(direction == CTDirection.DELIVERY ? "Z" : "A");
	}

	private void apply(final String eventType, final String stopKey, final CTStopKey.Parts keyParts, final Timestamp eventAt, final int resultCode)
	{
		final List<I_M_Delivery_Planning> plannings = planningRepository.getByStopKey(keyParts.getRunDate(), stopKey);
		if (plannings.isEmpty())
		{
			if (!EVENT_TYPE_ORDER_FINISHED.equals(eventType) && isAlreadyCancelled(keyParts, eventAt, resultCode))
			{
				return; // the same cancel again (a duplicate file, or the other row of the stop): the planning already left the run
			}
			reportIssue("event " + eventType + " for stop " + stopKey + " has no delivery planning");
			return;
		}

		final ImmutableList.Builder<DeliveryPlanningId> toReEnter = ImmutableList.builder();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			if (planning.getCT_LastEventAt() != null && eventAt.before(planning.getCT_LastEventAt()))
			{
				continue; // the row with the highest EVENT_TIMESTAMP counts
			}

			if (EVENT_TYPE_ORDER_FINISHED.equals(eventType))
			{
				applyFinished(planning, eventAt, resultCode);
			}
			else if (!(EVENT_TYPE_TOUR_CANCELLED.equals(eventType) && X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status())))
			{
				applyCancelled(planning, eventAt, resultCode);
				toReEnter.add(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()));
			}
		}
		final ImmutableList<DeliveryPlanningId> toReEnterIds = toReEnter.build();
		if (!toReEnterIds.isEmpty())
		{
			reEntryService.reset(toReEnterIds, CTReEntryReason.CT_FAILED);
		}
	}

	private void applyFinished(final I_M_Delivery_Planning planning, final Timestamp eventAt, final int resultCode)
	{
		if (X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status())
				&& planning.getCT_ResultCode() == resultCode
				&& eventAt.equals(planning.getCT_ResultAt())
				&& eventAt.equals(planning.getCT_LastEventAt()))
		{
			return; // the same event again
		}
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_D);
		saveResult(planning, eventAt, resultCode);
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
	 * A cancel re-enters the planning, which clears its stop key: the stop can no longer be found by its key. It is recognised by what the cancel leaves
	 * behind: the run it left, the event's time and code, and the address of the key.
	 */
	private boolean isAlreadyCancelled(final CTStopKey.Parts keyParts, final Timestamp eventAt, final int resultCode)
	{
		return planningRepository.getReEnteredByEvent(keyParts.getRunDate(), eventAt, resultCode).stream()
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.map(shipmentSchedulePA::getById)
				.map(this::getLocationRepoId)
				.anyMatch(locationRepoId -> locationRepoId == keyParts.getBpartnerLocationRepoId());
	}

	private int getLocationRepoId(final I_M_ShipmentSchedule schedule)
	{
		return scheduleEffectiveBL.getBPartnerLocationId(schedule).getRepoId();
	}

	private void reportIssue(final String text)
	{
		final String message = "Connect-Transport " + text;
		log.warn(message);
		try
		{
			errorManager.createIssue(IssueCreateRequest.builder()
					.summary(StringUtils.trunc(message, ISSUE_SUMMARY_MAX_LENGTH))
					.loggerName(CTEventApplierImpl.class.getName())
					.build());
		}
		catch (final Exception ex)
		{
			log.warn("Failed creating the AD_Issue for: {}", message, ex);
		}
	}
}
