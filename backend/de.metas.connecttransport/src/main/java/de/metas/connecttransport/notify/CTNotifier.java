package de.metas.connecttransport.notify;

import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.send.upload.CTLateAnswer;
import de.metas.connecttransport.send.upload.CTUploadOutcome;
import de.metas.error.IErrorManager;
import de.metas.error.IssueCreateRequest;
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
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Reports Connect-Transport problems: always an {@code AD_Issue} (English text, for support), plus a translated user notification
 * ({@code AD_Message}) to every user of the role named by sysconfig {@value #SYSCONFIG_NotifyRoleId}. Without a (valid) role only the
 * {@code AD_Issue} is written and a warning logged; a notification problem never propagates to the caller. A refused run
 * is reported only once per run and slot ({@link #notifyRunDeliveryDateTaken}).
 */
@Component
@Slf4j
public class CTNotifier
{
	public static final String SYSCONFIG_NotifyRoleId = "de.metas.connecttransport.NotifyRoleId";

	public static final AdMessageKey MSG_UploadFailed = AdMessageKey.of("de.metas.connecttransport.UploadFailed");
	public static final AdMessageKey MSG_UploadRejected = AdMessageKey.of("de.metas.connecttransport.UploadRejected");
	public static final AdMessageKey MSG_UploadPartlyImported = AdMessageKey.of("de.metas.connecttransport.UploadPartlyImported");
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

	/** A connect / auth failure repeats at every poll, so it notifies at most once per endpoint in this window. */
	static final Duration FETCH_FAILED_NOTIFICATION_WINDOW = Duration.ofMinutes(60);

	private final IErrorManager errorManager = Services.get(IErrorManager.class);
	private final INotificationBL notificationBL = Services.get(INotificationBL.class);
	private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	/**
	 * Per key of a failure that repeats by itself (a connect / auth failure at every poll, a retried rejection in every send slot): when its last
	 * notification was sent. Per JVM, in memory (accepted limit: a restart resets it, at most one extra notification).
	 */
	private final Map<String, Instant> lastRepeatedFailureNotificationByKey = new ConcurrentHashMap<>();

	/** Run and slot of the refused runs already reported. Per JVM, in memory (accepted limit: a restart can report a slot once more). */
	private final Set<String> notifiedRefusedSlots = ConcurrentHashMap.newKeySet();

	public void notifyUploadFailed(@NonNull final I_CT_Send send)
	{
		final String text = "Connect-Transport send " + send.getDocumentNo() + " failed: " + send.getErrorMsg();
		report(text, userNotice(MSG_UploadFailed, send.getDocumentNo(), send.getErrorMsg())
				.withTarget(targetOf(send)));
	}

	/** The file was rejected (an HTTP answer that is neither a success nor "Import failed", nothing imported): {0} = send, {1} = the reason of Connect-Transport */
	public void notifyUploadRejected(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		reportRejection(send, outcome);
	}

	/**
	 * Like {@link #notifyUploadRejected}, for a rejection that is retried ({@link CTUploadOutcome.Kind#REJECTED_RETRY}): the dispatcher is told once per send
	 * and HTTP status. A final send is retried in each retry slot until the deadline, each time with a new {@code CT_Send}: those retries are one
	 * send, until the final send goes through or a manual final send ("send final now", re-upload) starts a send of its own
	 * ({@link #forgetRetriedRejectionsOfFinalSend}); each hourly send is a send of its own. Remembered per server,
	 * in memory: after a restart it can be told once more. The {@code AD_Issue} is written every time.
	 */
	public void notifyUploadRejectedRetried(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		if (isRepeatedFailureNotificationDue(retriedRejectionKeyPrefix(send) + " HTTP " + outcome.getHttpCode(), null))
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
		final String prefix = retriedRejectionKeyPrefix(finalSend) + " HTTP ";
		lastRepeatedFailureNotificationByKey.keySet().removeIf(key -> key.startsWith(prefix));
	}

	/** Identifies the send of a retried rejection: the final send of the run (all its retries), or the hourly send itself */
	@NonNull
	private static String retriedRejectionKeyPrefix(@NonNull final I_CT_Send send)
	{
		return "rejected " + CTRun.ofSend(send).describe() + (send.isCT_Final() ? " final" : " hourly send " + send.getCT_Send_ID());
	}

	private void reportRejection(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		report(rejectionText(send, outcome), userNotice(MSG_UploadRejected, send.getDocumentNo(), outcome.describeRejection()).withTarget(targetOf(send)));
	}

	@NonNull
	private static String rejectionText(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		return "Connect-Transport rejected send " + send.getDocumentNo() + ": " + outcome.describeRejection();
	}

	/** The file was imported except the failing orders and tours (they are named with Connect-Transport's error text): counts as sent */
	public void notifyUploadPartlyImported(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome)
	{
		final String failedSteps = outcome.describeFailedSteps();
		report("Connect-Transport send " + send.getDocumentNo() + " was imported partly, failed: " + failedSteps,
				userNotice(MSG_UploadPartlyImported, send.getDocumentNo(), failedSteps)
						.withSeverity(NotificationSeverity.Warning)
						.withTarget(targetOf(send)));
	}

	/** No answer within the read timeout: counts as sent, the dispatcher checks the state of the orders in Connect-Transport */
	public void notifyUploadResultUnknown(@NonNull final I_CT_Send send)
	{
		report("Connect-Transport send " + send.getDocumentNo() + ": result unknown",
				userNotice(MSG_UploadResultUnknown, send.getDocumentNo())
						.withSeverity(NotificationSeverity.Warning)
						.withTarget(targetOf(send)));
	}

	/**
	 * The answer of Connect-Transport came after the send was declared result unknown and was applied. Each case has its own translated message.
	 *
	 * @param detail {1} of the message: the failed steps ({@link CTLateAnswer#PARTLY_IMPORTED}) or the HTTP reason of the rejection; unused for {@link CTLateAnswer#IMPORTED}
	 */
	public void notifyUploadLateAnswer(@NonNull final I_CT_Send send, @NonNull final CTLateAnswer answer, @Nullable final String detail)
	{
		report("Connect-Transport send " + send.getDocumentNo() + ": the answer came after the result was declared unknown (" + answer + (detail != null ? ", " + detail : "") + ")",
				userNotice(answer.getNoticeMessage(), send.getDocumentNo(), CoalesceUtil.coalesceNotNull(detail, ""))
						.withSeverity(NotificationSeverity.Warning)
						.withTarget(targetOf(send)));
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
		final String runText = run.describe();
		if (!notifiedRefusedSlots.add(runText + " " + slotStart))
		{
			return;
		}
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
	 * the dispatcher is told which addresses they are. Raised before the upload, so it says nothing about the upload outcome.
	 *
	 * @param addresses one text per address: the customer, the street, the city and the order numbers
	 */
	public void notifyPostalMissing(@NonNull final CTDueSend run, @NonNull final Collection<String> addresses)
	{
		report("Connect-Transport run " + describe(run) + ": addresses without postcode are sent without postcode (the place ID consists of the customer number only): " + String.join("; ", addresses),
				MSG_PostalMissing, describe(run), String.join("; ", addresses));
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

		if (file != null || isRepeatedFailureNotificationDue("fetch " + endpointName, FETCH_FAILED_NOTIFICATION_WINDOW))
		{
			report(text, MSG_FetchFailed, endpointName, fileOrDash, errorText);
		}
		else
		{
			logAndCreateIssue(text);
		}
	}

	// ------------------------------------------------------------------

	/**
	 * @param window after this time since its last notification the failure notifies again; {@code null}: it notifies once only
	 * @return {@code true} (and records the notification) if the failure of the given key is to be notified now
	 */
	private boolean isRepeatedFailureNotificationDue(@NonNull final String key, @Nullable final Duration window)
	{
		final Instant now = SystemTime.asInstant();
		final boolean[] due = { false };
		lastRepeatedFailureNotificationByKey.compute(key, (k, last) -> {
			if (last == null || (window != null && !now.isBefore(last.plus(window))))
			{
				due[0] = true;
				return now;
			}
			return last;
		});
		return due[0];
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
		try
		{
			errorManager.createIssue(IssueCreateRequest.builder()
					.summary(text)
					.loggerName(CTNotifier.class.getName())
					.build());
		}
		catch (final Exception ex)
		{
			log.warn("Failed creating the AD_Issue for: {}", text, ex);
		}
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

	private static String describe(final CTDueSend run)
	{
		return run.getRun().describe();
	}

	private static String join(final Collection<String> values)
	{
		return values.isEmpty() ? "-" : String.join(", ", values);
	}
}
