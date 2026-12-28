package de.metas.connecttransport.notify;

import com.google.common.base.Ticker;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.send.upload.CTLateAnswer;
import de.metas.connecttransport.send.upload.CTUploadOutcome;
import de.metas.i18n.AdMessageKey;
import de.metas.notification.INotificationBL;
import de.metas.notification.UserNotificationRequest;
import de.metas.notification.UserNotificationRequest.TargetRecordAction;
import de.metas.notification.impl.NotificationSeverity;
import de.metas.security.IRoleDAO;
import de.metas.security.RoleId;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.With;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Reports Connect-Transport problems: always an {@code AD_Issue} (English text, for support), plus a translated user notification
 * ({@code AD_Message}) to every user of the role named by sysconfig {@value #SYSCONFIG_NotifyRoleId}. Without a (valid) role only the
 * {@code AD_Issue} is written and a warning logged; a notification problem never propagates to the caller. A refused run
 * is reported only once per run and slot ({@link #notifyRunDeliveryDateTaken}).
 * <p>
 * What was already notified is remembered per server, in memory, for a limited time each (accepted limit: a restart forgets it, so a notice can
 * be sent once more).
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class CTNotifier
{
	public static final String SYSCONFIG_NotifyRoleId = "de.metas.connecttransport.NotifyRoleId";

	public static final AdMessageKey MSG_UploadFailed = AdMessageKey.of("de.metas.connecttransport.UploadFailed");
	public static final AdMessageKey MSG_UploadRejected = AdMessageKey.of("de.metas.connecttransport.UploadRejected");
	public static final AdMessageKey MSG_UploadNoConnection = AdMessageKey.of("de.metas.connecttransport.UploadNoConnection");
	public static final AdMessageKey MSG_UploadPartlyImported = AdMessageKey.of("de.metas.connecttransport.UploadPartlyImported");
	public static final AdMessageKey MSG_UploadPartlyImportedWithoutSteps = AdMessageKey.of("de.metas.connecttransport.UploadPartlyImportedWithoutSteps");
	public static final AdMessageKey MSG_UploadLatePartlyImportedWithoutSteps = AdMessageKey.of("de.metas.connecttransport.UploadLatePartlyImportedWithoutSteps");
	public static final AdMessageKey MSG_UploadResultUnknown = AdMessageKey.of("de.metas.connecttransport.UploadResultUnknown");
	public static final AdMessageKey MSG_FinalImported = AdMessageKey.of("de.metas.connecttransport.FinalImported");
	public static final AdMessageKey MSG_FinalSendDeadlinePassed = AdMessageKey.of("de.metas.connecttransport.FinalSendDeadlinePassed");
	public static final AdMessageKey MSG_WarehouseWithoutPlaceId = AdMessageKey.of("de.metas.connecttransport.WarehouseWithoutPlaceId");
	public static final AdMessageKey MSG_OrdersWithoutTourType = AdMessageKey.of("de.metas.connecttransport.OrdersWithoutTourType");
	public static final AdMessageKey MSG_OrdersOnToursOfBothTourTypes = AdMessageKey.of("de.metas.connecttransport.OrdersOnToursOfBothTourTypes");
	public static final AdMessageKey MSG_OrdersOnTourWithUnsupportedFrequency = AdMessageKey.of("de.metas.connecttransport.OrdersOnTourWithUnsupportedFrequency");
	public static final AdMessageKey MSG_NameTooLong = AdMessageKey.of("de.metas.connecttransport.NameTooLong");
	public static final AdMessageKey MSG_AddressTooLong = AdMessageKey.of("de.metas.connecttransport.AddressTooLong");
	public static final AdMessageKey MSG_PostalMissing = AdMessageKey.of("de.metas.connecttransport.PostalMissing");
	public static final AdMessageKey MSG_OrdersRemainInCT = AdMessageKey.of("de.metas.connecttransport.OrdersRemainInCT");
	public static final AdMessageKey MSG_OrdersReEntered = AdMessageKey.of("de.metas.connecttransport.OrdersReEntered");
	public static final AdMessageKey MSG_OrdersNotDelivered = AdMessageKey.of("de.metas.connecttransport.OrdersNotDelivered");
	public static final AdMessageKey MSG_ImportError = AdMessageKey.of("de.metas.connecttransport.ImportError");
	public static final AdMessageKey MSG_FetchFailed = AdMessageKey.of("de.metas.connecttransport.FetchFailed");
	public static final AdMessageKey MSG_ShipperWithoutOrderCutOffTime = AdMessageKey.of("de.metas.connecttransport.ShipperWithoutOrderCutOffTime");
	public static final AdMessageKey MSG_TourLabelsWaitForTourAssignment = AdMessageKey.of("de.metas.connecttransport.TourLabelsWaitForTourAssignment");
	public static final AdMessageKey MSG_TourLabelsOutdated = AdMessageKey.of("de.metas.connecttransport.TourLabelsOutdated");
	public static final AdMessageKey MSG_TourLabelPrintFailed = AdMessageKey.of("de.metas.connecttransport.TourLabelPrintFailed");

	/** A connect / auth failure repeats at every poll, so it notifies at most once per endpoint in this window. */
	static final Duration FETCH_FAILED_NOTIFICATION_WINDOW = Duration.ofMinutes(60);

	/**
	 * How long a noticed retried rejection, and a reported refused run slot, is remembered: longer than a send is retried (a final send until its
	 * deadline on the day of its run) and than a slot lasts.
	 */
	static final Duration NOTICE_MEMORY = Duration.ofHours(24);

	/** The clock of the memories below: {@link SystemTime}, so that they follow the time the rest of metasfresh sees */
	private static final Ticker SYSTEM_TIME_TICKER = new Ticker()
	{
		@Override
		public long read()
		{
			return TimeUnit.MILLISECONDS.toNanos(SystemTime.millis());
		}
	};

	private final INotificationBL notificationBL = Services.get(INotificationBL.class);
	@NonNull private final CTIssueReporter issueReporter;
	private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	/** The retried rejections already noticed */
	private final Map<RetriedRejectionKey, Boolean> noticedRetriedRejections = newMemory(NOTICE_MEMORY);

	/** The endpoints whose connect / auth failure was notified within {@link #FETCH_FAILED_NOTIFICATION_WINDOW} */
	private final Map<String, Boolean> notifiedFetchFailureEndpoints = newMemory(FETCH_FAILED_NOTIFICATION_WINDOW);

	/** The refused runs already reported, per slot */
	private final Map<RefusedRunSlotKey, Boolean> reportedRefusedRunSlots = newMemory(NOTICE_MEMORY);

	/** A failure that is no upload failure (SFTP delivery, building the file): {0} = send, {1} = its stored error message, {2} = the run of the file */
	public void notifyUploadFailed(@NonNull final I_CT_Send send)
	{
		final String text = "Connect-Transport send " + describeSendAndRun(send) + " failed: " + send.getErrorMsg();
		report(text, userNotice(MSG_UploadFailed, send.getDocumentNo(), send.getErrorMsg(), describeRun(send))
				.withTarget(targetOf(send)));
	}

	/**
	 * The upload got no response and did not reach Connect-Transport completely (no connection, or the upload was not completed): {0} = send,
	 * {1} = the technical cause, {2} = the run of the file
	 */
	public void notifyUploadNoConnection(@NonNull final I_CT_Send send, @NonNull final String cause)
	{
		final String text = "Connect-Transport send " + describeSendAndRun(send) + " failed: no connection to Connect-Transport, or the upload was not completed (" + cause + ")";
		report(text, userNotice(MSG_UploadNoConnection, send.getDocumentNo(), cause, describeRun(send))
				.withTarget(targetOf(send)));
	}

	/**
	 * The file was rejected (an HTTP answer that is neither a success nor "Import failed", nothing imported): {0} = send, {1} = the reason of
	 * Connect-Transport, {2} = the run of the file
	 */
	public void notifyUploadRejected(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		reportRejection(send, outcome);
	}

	/**
	 * Like {@link #notifyUploadRejected}, for a rejection that is retried ({@link CTUploadOutcome.Kind#REJECTED_RETRY}): the dispatcher is told once per send
	 * and HTTP status. A final send is retried in each retry slot until the deadline, each time with a new {@code CT_Send}: those retries are one
	 * send, until the final send goes through or a manual final send ("send final now", re-upload) starts a send of its own
	 * ({@link #forgetRetriedRejectionsOfFinalSend}); each hourly send is a send of its own. Remembered for {@link #NOTICE_MEMORY}.
	 * The {@code AD_Issue} is written every time.
	 */
	public void notifyUploadRejectedRetried(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		if (isFirstTime(noticedRetriedRejections, RetriedRejectionKey.of(send, outcome.getHttpCode())))
		{
			reportRejection(send, outcome);
		}
		else
		{
			logAndCreateIssue(rejectionText(send, outcome));
		}
	}

	/**
	 * A new final send of the run starts: the final send went through (imported, partly imported or result unknown), or a manual final send ("send final
	 * now", re-upload) was created. A rejection of the new final send is told again, even with the same HTTP status.
	 */
	public void forgetRetriedRejectionsOfFinalSend(@NonNull final I_CT_Send finalSend)
	{
		final CTRun run = CTRun.ofSend(finalSend);
		noticedRetriedRejections.keySet().removeIf(key -> key.isOfFinalSendOf(run));
	}

	/**
	 * Identifies a retried rejection: the send (the final send of the run with all its retries, or the hourly send itself) and the HTTP status.
	 */
	@Value
	private static class RetriedRejectionKey
	{
		@NonNull CTRun run;
		/** {@code null} for the final send of the run */
		@Nullable CTSendId hourlySendId;
		@Nullable Integer httpCode;

		static RetriedRejectionKey of(@NonNull final I_CT_Send send, @Nullable final Integer httpCode)
		{
			return new RetriedRejectionKey(CTRun.ofSend(send), send.isCT_Final() ? null : CTSendId.ofRepoId(send.getCT_Send_ID()), httpCode);
		}

		boolean isOfFinalSendOf(@NonNull final CTRun run)
		{
			return hourlySendId == null && this.run.equals(run);
		}
	}

	@Value
	private static class RefusedRunSlotKey
	{
		@NonNull CTRun run;
		@NonNull Instant slotStart;
	}

	private void reportRejection(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		report(rejectionText(send, outcome), userNotice(MSG_UploadRejected, send.getDocumentNo(), outcome.describeRejection(), describeRun(send)).withTarget(targetOf(send)));
	}

	@NonNull
	private static String rejectionText(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		return "Connect-Transport rejected send " + describeSendAndRun(send) + ": " + outcome.describeRejection();
	}

	/**
	 * The file was imported except the failing orders and tours: counts as sent. {0} = send, {1} = the failed orders, {2} = the failed tours (each
	 * with Connect-Transport's error text), {3} = the run of the file; if no failing step was found in the answer, {1} = an excerpt of it and
	 * {2} = the run ({@link #MSG_UploadPartlyImportedWithoutSteps}).
	 */
	public void notifyUploadPartlyImported(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		final String failed = outcome.hasFailedSteps()
				? "failed orders: " + outcome.describeFailedOrders() + "; failed tours: " + outcome.describeFailedTours()
				: "no failed step found in the answer: " + outcome.describeResultExcerpt();
		report("Connect-Transport send " + describeSendAndRun(send) + " was imported partly, " + failed,
				partlyImportedNotice(send, outcome, MSG_UploadPartlyImported, MSG_UploadPartlyImportedWithoutSteps));
	}

	private static UserNotice partlyImportedNotice(
			@NonNull final I_CT_Send send,
			@NonNull final CTUploadOutcome outcome,
			@NonNull final AdMessageKey withSteps,
			@NonNull final AdMessageKey withoutSteps)
	{
		final UserNotice notice = outcome.hasFailedSteps()
				? userNotice(withSteps, send.getDocumentNo(), outcome.describeFailedOrders(), outcome.describeFailedTours(), describeRun(send))
				: userNotice(withoutSteps, send.getDocumentNo(), outcome.describeResultExcerpt(), describeRun(send));
		return notice.withSeverity(NotificationSeverity.Warning).withTarget(targetOf(send));
	}

	/**
	 * No answer within the read timeout: counts as sent, the dispatcher checks the state of the orders in Connect-Transport. {0} = send,
	 * {1} = the run of the file
	 */
	public void notifyUploadResultUnknown(@NonNull final I_CT_Send send)
	{
		report("Connect-Transport send " + describeSendAndRun(send) + ": result unknown",
				userNotice(MSG_UploadResultUnknown, send.getDocumentNo(), describeRun(send))
						.withSeverity(NotificationSeverity.Warning)
						.withTarget(targetOf(send)));
	}

	/**
	 * The answer of Connect-Transport came after the send was declared result unknown and was applied. Each case has its own translated message:
	 * {0} = send; for {@link CTLateAnswer#PARTLY_IMPORTED} the parameters of {@link #notifyUploadPartlyImported}, for a rejection {1} = the HTTP
	 * status and reason; the run of the file is the last parameter ({1} for {@link CTLateAnswer#IMPORTED}, {2} for a rejection).
	 *
	 * @param outcome the failure Connect-Transport answered; {@code null} for {@link CTLateAnswer#IMPORTED}
	 */
	public void notifyUploadLateAnswer(@NonNull final I_CT_Send send, @NonNull final CTLateAnswer answer, @Nullable final CTUploadOutcome outcome)
	{
		final String text = "Connect-Transport send " + describeSendAndRun(send) + ": the answer came after the result was declared unknown (" + answer
				+ (outcome != null ? ", " + outcome.toStoredMessage() : "") + ")";
		if (outcome == null)
		{
			report(text, userNotice(answer.getNoticeMessage(), send.getDocumentNo(), describeRun(send)).withSeverity(NotificationSeverity.Warning).withTarget(targetOf(send)));
		}
		else if (answer == CTLateAnswer.PARTLY_IMPORTED)
		{
			report(text, partlyImportedNotice(send, outcome, answer.getNoticeMessage(), MSG_UploadLatePartlyImportedWithoutSteps));
		}
		else
		{
			report(text, userNotice(answer.getNoticeMessage(), send.getDocumentNo(), outcome.describeRejection(), describeRun(send)).withSeverity(NotificationSeverity.Warning).withTarget(targetOf(send)));
		}
	}

	/** The final send of a run was imported (positive notice, no issue) */
	public void notifyFinalImported(@NonNull final I_CT_Send send)
	{
		final String run = CTRun.ofSend(send).describe();
		log.info("Connect-Transport final send {} of run {} was imported", send.getDocumentNo(), run);
		notifyRoleUsers("final send of run " + run + " imported",
				userNotice(MSG_FinalImported, run)
						.withSeverity(NotificationSeverity.Notice)
						.withTarget(targetOf(send)));
	}

	/** A Connect-Transport shipper without {@code OrderCutOffTime}: its orders are not transmitted on a schedule */
	public void notifyShipperWithoutOrderCutOffTime(@NonNull final String shipperName)
	{
		report("Connect-Transport shipper " + shipperName + " has no order cut-off time: its orders are not transmitted to Connect-Transport",
				MSG_ShipperWithoutOrderCutOffTime, shipperName);
	}

	/** @param sysConfigName the system configuration that names the run tour of the tour type */
	public void notifyRunTourNotConfigured(@NonNull final CTTourType tourType, @NonNull final String sysConfigName)
	{
		report("No active Connect-Transport run tour is configured for the tour type " + tourType.getCode() + " (system configuration " + sysConfigName + "): its runs are not sent",
				CTTourInstanceRepository.MSG_NoTourForTourType, tourType.getCode(), sysConfigName);
	}

	public void notifyFinalSendDeadlinePassed(@NonNull final CTDueSend run)
	{
		report("Connect-Transport final send of run " + describe(run) + " has not succeeded before its deadline", MSG_FinalSendDeadlinePassed, describe(run));
	}

	/**
	 * The run is not sent because its delivery date already belongs to {@code otherRun}. Nothing marks its slot as handled, so it stays due
	 * and comes here at every scheduler tick: it is reported (log, {@code AD_Issue}, notification) once per run and slot.
	 */
	public void notifyRunDeliveryDateTaken(@NonNull final CTRun run, @NonNull final CTRun otherRun, @NonNull final Instant slotStart)
	{
		if (!isFirstTime(reportedRefusedRunSlots, new RefusedRunSlotKey(run, slotStart)))
		{
			return;
		}
		final String runText = run.describe();
		final String text = "Connect-Transport run " + runText + ": not sent, the delivery date " + run.getDeliveryDate()
				+ " already belongs to the run of " + otherRun.getRunDate() + "; check the calendar of non-business days";

		report(text, CTTourInstanceRepository.MSG_RunDeliveryDateTaken,
				runText, run.getDeliveryDate().toString(), otherRun.getRunDate().toString());
	}

	public void notifyOnToursOfBothTourTypes(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, the delivery address is on tours of both tour types and the order has no tour type: orders " + join(orderNos),
				MSG_OrdersOnToursOfBothTourTypes, describe(run), join(orderNos));
	}

	public void notifyOnTourWithUnsupportedFrequency(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": held back, the tour of the delivery address does not run every week: orders " + join(orderNos),
				MSG_OrdersOnTourWithUnsupportedFrequency, describe(run), join(orderNos));
	}

	public void notifyWarehouseWithoutPlaceId(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, the warehouse has no carrier place ID (depot code, CarrierPlaceId): orders " + join(orderNos),
				MSG_WarehouseWithoutPlaceId, describe(run), join(orderNos));
	}

	public void notifyWithoutTourType(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, the order has no tour type and the delivery address is on no tour with a tour type: orders " + join(orderNos),
				MSG_OrdersWithoutTourType, describe(run), join(orderNos));
	}

	/** @param maxLength the Connect-Transport limit of {@code A_NAME} / {@code Z_NAME}, in characters */
	public void notifyNameTooLong(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos, final int maxLength)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, the name of the delivery address is longer than " + maxLength
						+ " characters (Connect-Transport would not create the order): orders " + join(orderNos),
				MSG_NameTooLong, describe(run), join(orderNos), maxLength);
	}

	/** @param maxLength the Connect-Transport limit of the address (street, postcode, city and country name together), in characters */
	public void notifyAddressTooLong(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos, final int maxLength)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, the address (street, postcode, city and country name) of the delivery address or of the depot is longer than "
						+ maxLength + " characters (Connect-Transport would not create the order): orders " + join(orderNos),
				MSG_AddressTooLong, describe(run), join(orderNos), maxLength);
	}

	/**
	 * The stops of the run whose address (delivery or pickup) has no postcode are put into the file all the same (the place ID is the customer number only);
	 * the dispatcher is warned which addresses they are (no {@code AD_Issue}: nothing failed). Raised before the upload, so it says nothing about the upload outcome.
	 *
	 * @param addresses one text per address: the customer, the street, the city and the order numbers
	 */
	public void notifyPostalMissing(@NonNull final CTDueSend run, @NonNull final Collection<String> addresses)
	{
		final String text = "Connect-Transport run " + describe(run) + ": addresses without postcode are sent without postcode (the place ID consists of the customer number only): " + String.join("; ", addresses);
		log.info(text);
		notifyRoleUsers(text, userNotice(MSG_PostalMissing, describe(run), String.join("; ", addresses)).withSeverity(NotificationSeverity.Warning));
	}

	/**
	 * The run has nothing to send any more, so its tour is not in the upload file and Connect-Transport does not remove the orders sent
	 * for it before: the dispatcher removes them by hand.
	 */
	public void notifyOrdersRemainInCT(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": nothing to send any more, the tour is not in the file, so Connect-Transport keeps the orders sent before;"
						+ " remove them by hand in Connect-Transport: orders " + join(orderNos),
				MSG_OrdersRemainInCT, describe(run), join(orderNos));
	}

	public void notifyReEntered(@NonNull final Collection<String> orderNos, @NonNull final Collection<String> waitingRemainderOrderNos)
	{
		report("Connect-Transport: orders re-entered for picking: " + join(orderNos) + "; waiting remainders: " + join(waitingRemainderOrderNos),
				MSG_OrdersReEntered, join(orderNos), join(waitingRemainderOrderNos));
	}

	/**
	 * Connect-Transport reported stops as not delivered (a red stop or a cancelled tour); their orders are planned again. A warning notice, no issue.
	 *
	 * @param orderLines one entry per order: order number, result code and the text of the code
	 */
	public void notifyNotDelivered(@NonNull final Collection<String> orderLines)
	{
		final String orders = String.join("; ", orderLines);
		log.info("Connect-Transport: not delivered, planned again: {}", orders);
		notifyRoleUsers("orders not delivered, planned again: " + orders,
				userNotice(MSG_OrdersNotDelivered, orders)
						.withSeverity(NotificationSeverity.Warning));
	}

	/**
	 * Connect-Transport changed an order after picking had started for it (the stop was moved to another tour, or cancelled): the warehouse
	 * works on the order as it was sent, so the dispatcher decides what to do.
	 *
	 * @param detail the reference of the new tour ({@link CTLateChange#REPOINTED}) or the result code with its text ({@link CTLateChange#CANCELLED})
	 */
	public void notifyAfterPickingStarted(@NonNull final String orderNo, @NonNull final CTLateChange reason, @NonNull final String detail)
	{
		report("Connect-Transport order " + orderNo + " " + reason.getIssueText() + " after picking started: " + detail,
				userNotice(reason.getMessage(), orderNo, detail)
						.withSeverity(NotificationSeverity.Warning));
	}

	/** Picking started for an order whose stop has no tour assignment of Connect-Transport yet: its tour labels print when the assignment arrives. */
	public void notifyLabelsWaitForTourAssignment(@NonNull final String orderNo)
	{
		log.info("Connect-Transport: picking of order {} started before its tour assignment; the tour labels print when it arrives", orderNo);
		notifyRoleUsers("tour labels of order " + orderNo + " wait for the tour assignment",
				userNotice(MSG_TourLabelsWaitForTourAssignment, orderNo)
						.withSeverity(NotificationSeverity.Warning));
	}

	/**
	 * Connect-Transport moved a stop whose tour labels were printed, or gave a stop whose printed labels were due again (tour cancelled after the
	 * picking) a new tour: the labels show the old tour or stop number and must be reprinted.
	 */
	public void notifyLabelsOutdated(@NonNull final String orderNo, @NonNull final String tourRef, final int stopNo)
	{
		log.info("Connect-Transport: tour labels of order {} outdated, now tour {} stop {}", orderNo, tourRef, stopNo);
		notifyRoleUsers("tour labels of order " + orderNo + " outdated: now tour " + tourRef + ", stop " + stopNo,
				userNotice(MSG_TourLabelsOutdated, orderNo, tourRef, String.valueOf(stopNo))
						.withSeverity(NotificationSeverity.Warning));
	}

	/**
	 * The automatic print of tour labels of a stop failed. The labels printed before the failure stay printed, the others stay due; the notice goes
	 * to every order of the stop, also one whose labels were printed before the failure.
	 */
	public void notifyLabelPrintFailed(@NonNull final String orderNo, @NonNull final String errorText)
	{
		report("Connect-Transport tour labels of order " + orderNo + " not printed: " + errorText, MSG_TourLabelPrintFailed, orderNo, errorText);
	}

	public void notifyImportError(@NonNull final String text)
	{
		report("Connect-Transport import error: " + text, MSG_ImportError, text);
	}

	/**
	 * @param fileName the file that failed; empty for a connect / auth failure (repeated at every poll, hence throttled)
	 */
	public void notifyFetchFailed(@NonNull final String endpointName, @Nullable final String fileName, @NonNull final String errorText)
	{
		final String file = StringUtils.trimBlankToNull(fileName);
		final String fileOrDash = file != null ? file : "-";
		final String text = "Connect-Transport file fetch / import failed: " + endpointName + " " + fileOrDash + ": " + errorText;

		if (file != null || isFirstTime(notifiedFetchFailureEndpoints, endpointName))
		{
			report(text, MSG_FetchFailed, endpointName, fileOrDash, errorText);
		}
		else
		{
			logAndCreateIssue(text);
		}
	}

	// ------------------------------------------------------------------

	/** @return a memory whose entries are forgotten the given time after they were remembered (measured with {@link SystemTime}) */
	private static <K> Map<K, Boolean> newMemory(@NonNull final Duration expiry)
	{
		final Cache<K, Boolean> cache = CacheBuilder.newBuilder()
				.expireAfterWrite(expiry.toMillis(), TimeUnit.MILLISECONDS)
				.ticker(SYSTEM_TIME_TICKER)
				.build();
		return cache.asMap();
	}

	/** @return {@code true} (and remembers the key) if the key is not remembered yet */
	private static <K> boolean isFirstTime(@NonNull final Map<K, Boolean> memory, @NonNull final K key)
	{
		return memory.putIfAbsent(key, Boolean.TRUE) == null;
	}

	/** An error that concerns no single record */
	private void report(@NonNull final String issueText, @NonNull final AdMessageKey userMessage, final Object... userMessageParams)
	{
		report(issueText, userNotice(userMessage, userMessageParams));
	}

	private void report(@NonNull final String issueText, @NonNull final UserNotice notice)
	{
		logAndCreateIssue(issueText);
		notifyRoleUsers(issueText, notice);
	}

	private void logAndCreateIssue(@NonNull final String issueText)
	{
		log.warn(issueText);
		createIssue(issueText);
	}

	private void createIssue(final String text)
	{
		issueReporter.createIssue(CTNotifier.class, text);
	}

	private void notifyRoleUsers(@NonNull final String text, @NonNull final UserNotice notice)
	{
		try
		{
			final RoleId roleId = RoleId.ofRepoIdOrNull(sysConfigBL.getIntValue(SYSCONFIG_NotifyRoleId, -1));
			if (roleId == null)
			{
				log.warn("Sysconfig {} is not set: nobody is notified about: {}", SYSCONFIG_NotifyRoleId, text);
				return;
			}

			final Set<UserId> userIds = roleDAO.retrieveUserIdsForRoleId(roleId);
			if (userIds.isEmpty())
			{
				log.warn("Role {} (sysconfig {}) has no users: nobody is notified about: {}", roleId, SYSCONFIG_NotifyRoleId, text);
				return;
			}

			final List<UserNotificationRequest> requests = userIds.stream()
					.map(userId -> UserNotificationRequest.builder()
							.recipientUserId(userId)
							.subjectPlain("Connect-Transport") // product name, the same in every language
							.contentADMessage(notice.getMessage())
							.contentADMessageParams(notice.getParams())
							.severity(notice.getSeverity())
							.important(true)
							.targetAction(notice.getTarget())
							.build())
					.collect(Collectors.toList());
			notificationBL.sendAfterCommit(requests);
		}
		catch (final Exception ex)
		{
			log.warn("Failed notifying the role users about: {}", text, ex);
		}
	}

	/** @return an error notice without a target record */
	private static UserNotice userNotice(@NonNull final AdMessageKey message, final Object... params)
	{
		return new UserNotice(message, Arrays.asList(params), NotificationSeverity.Error, null);
	}

	private static TargetRecordAction targetOf(@NonNull final I_CT_Send send)
	{
		return TargetRecordAction.of(I_CT_Send.Table_Name, send.getCT_Send_ID());
	}

	/** What the role users get: the translated text, its severity and the record it opens */
	@Value
	private static class UserNotice
	{
		@NonNull AdMessageKey message;
		@NonNull List<Object> params;
		@With @NonNull NotificationSeverity severity;
		@With @Nullable TargetRecordAction target;
	}

	/** The run of the file a send carries, as the notices about that file name it (see {@link CTRun#describe()}) */
	private static String describeRun(@NonNull final I_CT_Send send)
	{
		return CTRun.ofSend(send).describe();
	}

	/** e.g. {@code CT-1002 of run 2026-11-23 N}, for the English AD_Issue texts */
	private static String describeSendAndRun(@NonNull final I_CT_Send send)
	{
		return send.getDocumentNo() + " of run " + describeRun(send);
	}

	private static String describe(final CTDueSend run)
	{
		return run.getRun().describe();
	}

	private static String join(final Collection<String> values)
	{
		return values.isEmpty() ? "-" : String.join(", ", values);
	}
}
