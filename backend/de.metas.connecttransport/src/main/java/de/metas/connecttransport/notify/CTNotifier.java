package de.metas.connecttransport.notify;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.error.IErrorManager;
import de.metas.error.IssueCreateRequest;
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
import lombok.extern.slf4j.Slf4j;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Reports Connect-Transport problems: always an {@code AD_Issue}, plus a user notification to every user of the role named by
 * sysconfig {@value #SYSCONFIG_NotifyRoleId}. Without a (valid) role only the {@code AD_Issue} is written and a warning logged;
 * a notification problem never propagates to the caller.
 */
@Component
@Slf4j
public class CTNotifier
{
	public static final String SYSCONFIG_NotifyRoleId = "de.metas.connecttransport.NotifyRoleId";

	/** A connect / auth failure repeats at every poll, so it notifies at most once per endpoint in this window. */
	static final Duration FETCH_FAILED_NOTIFICATION_WINDOW = Duration.ofMinutes(60);

	private final IErrorManager errorManager = Services.get(IErrorManager.class);
	private final INotificationBL notificationBL = Services.get(INotificationBL.class);
	private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	/** Per endpoint name: when the last throttled notification was sent. Per JVM, in memory (accepted limit: restart resets it). */
	private final Map<String, Instant> lastFetchFailedNotificationByEndpoint = new ConcurrentHashMap<>();

	public void notifyUploadFailed(@NonNull final I_CT_Send send)
	{
		final String text = "Connect-Transport send " + send.getDocumentNo() + " failed: " + send.getErrorMsg();
		report(text, TargetRecordAction.of(I_CT_Send.Table_Name, send.getCT_Send_ID()));
	}

	public void notifyFinalSendDeadlinePassed(@NonNull final CTDueSend run)
	{
		report("Connect-Transport final send of run " + describe(run) + " has not succeeded before its deadline", null);
	}

	public void notifyNotSendable(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": not sendable, delivery address not allowed for Connect-Transport: orders " + join(orderNos), null);
	}

	public void notifyWarehouseWithoutPlaceId(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, the warehouse has no Connect-Transport place id (depot code, CT_PlaceId): orders " + join(orderNos), null);
	}

	public void notifyWithoutTourType(@NonNull final CTDueSend run, @NonNull final Collection<String> orderNos)
	{
		report("Connect-Transport run " + describe(run) + ": not sent, neither the order nor the delivery address has a Connect-Transport tour type (CT_TourType): orders " + join(orderNos), null);
	}

	public void notifyReEntered(@NonNull final Collection<String> orderNos, @NonNull final Collection<String> waitingRemainderOrderNos)
	{
		report("Connect-Transport: orders re-entered for picking: " + join(orderNos) + "; waiting remainders: " + join(waitingRemainderOrderNos), null);
	}

	public void notifyImportError(@NonNull final String text)
	{
		report("Connect-Transport import error: " + text, null);
	}

	/**
	 * @param fileName the file that failed; empty for a connect / auth failure (repeated at every poll, hence throttled)
	 */
	public void notifyFetchFailed(@NonNull final String endpointName, @Nullable final String fileName, @NonNull final String errorText)
	{
		final String file = StringUtils.trimBlankToNull(fileName);
		final String text = "Connect-Transport file fetch / import failed: " + endpointName + " " + (file != null ? file : "-") + ": " + errorText;

		final boolean notifyUsers = file != null || isFetchFailedNotificationDue(endpointName);
		report(text, null, notifyUsers);
	}

	public void notifyAfterPickingStarted(@NonNull final String orderNo, @NonNull final String reason)
	{
		report("Connect-Transport: order " + orderNo + " changed after picking started: " + reason, null);
	}

	// ------------------------------------------------------------------

	private boolean isFetchFailedNotificationDue(final String endpointName)
	{
		final Instant now = SystemTime.asInstant();
		final boolean[] due = { false };
		lastFetchFailedNotificationByEndpoint.compute(endpointName, (name, last) -> {
			if (last == null || !now.isBefore(last.plus(FETCH_FAILED_NOTIFICATION_WINDOW)))
			{
				due[0] = true;
				return now;
			}
			return last;
		});
		return due[0];
	}

	private void report(final String text, @Nullable final TargetRecordAction target)
	{
		report(text, target, true);
	}

	private void report(final String text, @Nullable final TargetRecordAction target, final boolean notifyUsers)
	{
		log.warn(text);
		createIssue(text);
		if (notifyUsers)
		{
			notifyRoleUsers(text, target);
		}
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

	private void notifyRoleUsers(final String text, @Nullable final TargetRecordAction target)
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
							.subjectPlain("Connect-Transport")
							.contentPlain(text)
							.severity(NotificationSeverity.Error)
							.important(true)
							.targetAction(target)
							.build())
					.collect(Collectors.toList());
			notificationBL.sendAfterCommit(requests);
		}
		catch (final Exception ex)
		{
			log.warn("Failed notifying the role users about: {}", text, ex);
		}
	}

	private static String describe(final CTDueSend run)
	{
		return run.getRunDate() + " " + run.getTourType().getCode();
	}

	private static String join(final Collection<String> values)
	{
		return values.isEmpty() ? "-" : String.join(", ", values);
	}
}
