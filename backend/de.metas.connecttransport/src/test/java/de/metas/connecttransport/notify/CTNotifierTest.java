package de.metas.connecttransport.notify;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.send.upload.CTUploadOutcome;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.i18n.AdMessageKey;
import de.metas.notification.INotificationBL;
import de.metas.notification.UserNotificationRequest;
import de.metas.notification.impl.NotificationSeverity;
import de.metas.organization.OrgId;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_AD_User_Roles;
import org.compiere.util.Env;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

public class CTNotifierTest
{
	private static final int ROLE_ID = 540123;
	private static final int USER_1 = 100001;
	private static final int USER_2 = 100002;
	private static final int OTHER_ROLE_USER = 100003;

	private INotificationBL notificationBL;
	private CTNotifier notifier;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setLoggedUserId(Env.getCtx(), UserId.METASFRESH);
		notificationBL = Mockito.mock(INotificationBL.class);
		Services.registerService(INotificationBL.class, notificationBL);
		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T10:00:00+01:00"));

		userRole(ROLE_ID, USER_1);
		userRole(ROLE_ID, USER_2);
		userRole(ROLE_ID + 1, OTHER_ROLE_USER);
		setRoleSysConfig(String.valueOf(ROLE_ID));

		notifier = new CTNotifier(new CTIssueReporter());
	}

	@AfterEach
	public void cleanup()
	{
		SystemTime.resetTimeSource();
	}

	private static void userRole(final int roleId, final int userId)
	{
		final I_AD_User_Roles userRole = InterfaceWrapperHelper.newInstance(I_AD_User_Roles.class);
		userRole.setAD_Role_ID(roleId);
		userRole.setAD_User_ID(userId);
		InterfaceWrapperHelper.saveRecord(userRole);
	}

	private static void setRoleSysConfig(final String value)
	{
		Services.get(ISysConfigBL.class).setValue(CTNotifier.SYSCONFIG_NotifyRoleId, value, ClientId.SYSTEM, OrgId.ANY);
	}

	private List<UserNotificationRequest> sentNotifications()
	{
		@SuppressWarnings("unchecked") final ArgumentCaptor<List<UserNotificationRequest>> captor = ArgumentCaptor.forClass(List.class);
		Mockito.verify(notificationBL, Mockito.atLeast(0)).sendAfterCommit(captor.capture());
		return captor.getAllValues().stream().flatMap(List::stream).collect(Collectors.toList());
	}

	private List<Integer> recipientUserIds(final List<UserNotificationRequest> requests)
	{
		return requests.stream().map(r -> r.getRecipient().getUserId().getRepoId()).sorted().collect(Collectors.toList());
	}

	private int issueCount()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class).size();
	}

	/**
	 * The {@code AD_Issue} carries the English text for support; every role user gets the translatable notification:
	 * the given {@code AD_Message} with the given parameters, no plain text.
	 */
	private void assertOneIssueAndNotificationToEveryRoleUser(
			final String expectedIssueText,
			final AdMessageKey expectedMessage,
			final Object... expectedMessageParams)
	{
		assertThat(issueCount()).isEqualTo(1);
		assertThat(POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary()).contains(expectedIssueText);

		final List<UserNotificationRequest> sent = sentNotifications();
		assertThat(recipientUserIds(sent)).containsExactly(USER_1, USER_2);
		assertThat(sent).allSatisfy(r -> {
			assertThat(r.getContentPlain()).isNull();
			assertThat(r.getContentADMessage()).isEqualTo(expectedMessage);
			assertThat(r.getContentADMessageParams()).containsExactly(expectedMessageParams);
		});
	}

	/** A refused run stays due until the calendar is fixed, so every scheduler tick refuses it: it is reported once per run and slot. */
	@Test
	public void notifyRunDeliveryDateTaken_notifiesOncePerRunAndSlot()
	{
		final LocalDate friday = LocalDate.of(2026, 11, 27);
		final CTRun run = CTRun.of(LocalDate.of(2026, 11, 26), CTTourType.DAY, friday);
		final CTRun otherRun = CTRun.of(LocalDate.of(2026, 11, 25), CTTourType.DAY, friday);

		notifier.notifyRunDeliveryDateTaken(run, otherRun, Instant.parse("2026-11-26T05:30:00Z"));
		notifier.notifyRunDeliveryDateTaken(run, otherRun, Instant.parse("2026-11-26T05:30:00Z")); // next tick, same slot

		assertThat(issueCount()).as("one AD_Issue per run and slot").isEqualTo(1);

		assertThat(sentNotifications()).hasSize(2).allSatisfy(r -> {
			assertThat(r.getContentADMessage()).isEqualTo(CTTourInstanceRepository.MSG_RunDeliveryDateTaken);
			assertThat(r.getContentADMessageParams()).containsExactly("2026-11-26 T", "2026-11-27", "2026-11-25");
		});

		notifier.notifyRunDeliveryDateTaken(run, otherRun, Instant.parse("2026-11-26T06:30:00Z"));

		assertThat(sentNotifications()).hasSize(4);
		assertThat(issueCount()).isEqualTo(2);
	}

	private static CTDueSend run()
	{
		return CTDueSend.builder()
				.runDate(LocalDate.of(2026, 12, 7))
				.deliveryDate(LocalDate.of(2026, 12, 8))
				.tourType(CTTourType.NIGHT)
				.isFinal(true)
				.slotStart(Instant.parse("2026-12-07T01:00:00Z"))
				.build();
	}

	@Test
	public void notifyUploadFailed()
	{
		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setDocumentNo("CT-1001");
		send.setErrorMsg("SFTP refused");
		InterfaceWrapperHelper.saveRecord(send);

		notifier.notifyUploadFailed(send);

		assertOneIssueAndNotificationToEveryRoleUser("Connect-Transport send CT-1001 failed: SFTP refused", CTNotifier.MSG_UploadFailed, "CT-1001", "SFTP refused");
	}

	private static I_CT_Send sendWithDocumentNo(final String documentNo)
	{
		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setDocumentNo(documentNo);
		send.setCT_RunDate(Timestamp.valueOf("2026-12-07 00:00:00"));
		send.setDeliveryDate(Timestamp.valueOf("2026-12-08 00:00:00"));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	private static HttpUploadFailure httpAnswer(final int httpCode, final String body)
	{
		return HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(httpCode).responseBody(body).build();
	}

	@Test
	public void notifyUploadRejected()
	{
		notifier.notifyUploadRejected(sendWithDocumentNo("CT-1002"), CTUploadOutcome.of(httpAnswer(400, "{\"reason\":\"Invalid token\"}")));

		assertOneIssueAndNotificationToEveryRoleUser("CT-1002", CTNotifier.MSG_UploadRejected, "CT-1002", "HTTP 400: Invalid token");
	}

	@Test
	public void notifyUploadPartlyImported_namesTheFailingStops()
	{
		final String body = "{\"result\":[{\"order_key\":\"A_K1\",\"returncode\":1302,\"error\":\"Unknown\"}],\"reason\":\"Import failed\"}";
		final CTUploadOutcome outcome = CTUploadOutcome.of(httpAnswer(500, body));

		notifier.notifyUploadPartlyImported(sendWithDocumentNo("CT-1003"), outcome);

		assertOneIssueAndNotificationToEveryRoleUser("CT-1003", CTNotifier.MSG_UploadPartlyImported, "CT-1003", "K1 (1302): Unknown");
	}

	/**
	 * A rejection that is retried (5xx, 408, 429) is noticed once per send. A final send is retried in each retry slot until the deadline,
	 * each time with a new {@code CT_Send}: those retries are one send, so the dispatcher hears of it once per HTTP status, however long it
	 * persists (the answer body, e.g. an error page with a request id, does not matter); an AD_Issue every time.
	 */
	@Test
	public void notifyUploadRejectedRetried_retriesOfTheFinalSend_onceForEachHttpStatus()
	{
		notifier.notifyUploadRejectedRetried(finalSend("CT-2001"), CTUploadOutcome.of(httpAnswer(500, "{\"reason\":\"Error, request 1\"}")));
		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T10:05:00+01:00"));
		notifier.notifyUploadRejectedRetried(finalSend("CT-2002"), CTUploadOutcome.of(httpAnswer(500, "{\"reason\":\"Error, request 2\"}")));

		assertThat(issueCount()).isEqualTo(2);
		assertThat(sentNotifications()).as("one notice, to both role users").hasSize(2);

		notifier.notifyUploadRejectedRetried(finalSend("CT-2003"), CTUploadOutcome.of(httpAnswer(503, "{\"reason\":\"Service unavailable\"}")));
		assertThat(sentNotifications()).as("another HTTP status is another failure").hasSize(4);

		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T13:00:00+01:00"));
		notifier.notifyUploadRejectedRetried(finalSend("CT-2004"), CTUploadOutcome.of(httpAnswer(500, "{\"reason\":\"Error, request 3\"}")));
		assertThat(issueCount()).isEqualTo(4);
		assertThat(sentNotifications()).as("the same failure of the same final send hours later: no new notice").hasSize(4);

		final I_CT_Send finalSendOfAnotherRun = finalSend("CT-2005");
		finalSendOfAnotherRun.setCT_RunDate(Timestamp.valueOf("2026-12-08 00:00:00"));
		InterfaceWrapperHelper.saveRecord(finalSendOfAnotherRun);
		notifier.notifyUploadRejectedRetried(finalSendOfAnotherRun, CTUploadOutcome.of(httpAnswer(500, "{\"reason\":\"Error, request 4\"}")));
		assertThat(sentNotifications()).as("the final send of another run is another send").hasSize(6);
		assertThat(sentNotifications().get(0).getContentADMessage()).isEqualTo(CTNotifier.MSG_UploadRejected);
	}

	/**
	 * Once per send: an hourly send rejected in the morning does not silence the final send of the same run rejected with the same status
	 * in the afternoon (the dispatcher needs a clear signal for the final transmission); each hourly send is a send of its own.
	 */
	@Test
	public void notifyUploadRejectedRetried_hourlySendsAndTheFinalSendOfARun_areNoticedEach()
	{
		notifier.notifyUploadRejectedRetried(sendWithDocumentNo("CT-3001"), CTUploadOutcome.of(httpAnswer(503, "{\"reason\":\"Service unavailable\"}")));
		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T11:30:00+01:00"));
		notifier.notifyUploadRejectedRetried(sendWithDocumentNo("CT-3002"), CTUploadOutcome.of(httpAnswer(503, "{\"reason\":\"Service unavailable\"}")));
		assertThat(sentNotifications()).as("two hourly sends: two notices").hasSize(4);

		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T15:40:00+01:00"));
		notifier.notifyUploadRejectedRetried(finalSend("CT-3003"), CTUploadOutcome.of(httpAnswer(503, "{\"reason\":\"Service unavailable\"}")));
		assertThat(sentNotifications()).as("the final send is noticed after the hourly ones").hasSize(6);
		assertThat(issueCount()).isEqualTo(3);
	}

	/** A re-upload after the final send went through is a send of its own: its rejection is noticed again */
	@Test
	public void notifyUploadRejectedRetried_afterTheFinalSendWentThrough_theReUploadIsNoticed()
	{
		notifier.notifyUploadRejectedRetried(finalSend("CT-4001"), CTUploadOutcome.of(httpAnswer(503, "{\"reason\":\"Service unavailable\"}")));
		final I_CT_Send finalSendThatWentThrough = finalSend("CT-4002");
		notifier.forgetRetriedRejectionsOfFinalSend(finalSendThatWentThrough);

		notifier.notifyUploadRejectedRetried(finalSend("CT-4003"), CTUploadOutcome.of(httpAnswer(503, "{\"reason\":\"Service unavailable\"}")));

		assertThat(sentNotifications()).as("the rejected re-upload is noticed").hasSize(4);
	}

	private static I_CT_Send finalSend(final String documentNo)
	{
		final I_CT_Send send = sendWithDocumentNo(documentNo);
		send.setIsCT_Final(true);
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	/** A response body can be a whole page: the AD_Issue summary stays within its column (2000). */
	@Test
	public void notifyUploadRejected_withAHugeReason_isCutToTheIssueColumn()
	{
		final StringBuilder body = new StringBuilder();
		for (int i = 0; i < 20_000; i++)
		{
			body.append("0123456789");
		}
		final CTUploadOutcome outcome = CTUploadOutcome.of(httpAnswer(502, body.toString()));

		notifier.notifyUploadRejected(sendWithDocumentNo("CT-1006"), outcome);

		assertThat(POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary().length()).isLessThanOrEqualTo(2000);
		assertThat(sentNotifications()).allSatisfy(r -> assertThat(String.valueOf(r.getContentADMessageParams().get(1)).length()).isLessThanOrEqualTo(2000));
	}

	@Test
	public void notifyUploadFailed_withAHugeMessage_isCutToTheIssueColumn()
	{
		final I_CT_Send send = sendWithDocumentNo("CT-1007");
		final StringBuilder message = new StringBuilder();
		for (int i = 0; i < 2_000; i++)
		{
			message.append("x");
		}
		send.setErrorMsg(message.toString());

		notifier.notifyUploadFailed(send);

		assertThat(POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary().length()).isLessThanOrEqualTo(2000);
	}

	@Test
	public void notifyUploadResultUnknown()
	{
		notifier.notifyUploadResultUnknown(sendWithDocumentNo("CT-1004"));

		assertOneIssueAndNotificationToEveryRoleUser("CT-1004", CTNotifier.MSG_UploadResultUnknown, "CT-1004");
	}

	/** The positive notice: no AD_Issue (nothing is wrong), the severity is a plain notice. */
	@Test
	public void notifyFinalImported_isAPlainNotice_noIssue()
	{
		notifier.notifyFinalImported(sendWithDocumentNo("CT-1005"));

		assertThat(issueCount()).isZero();
		final List<UserNotificationRequest> sent = sentNotifications();
		assertThat(recipientUserIds(sent)).containsExactly(USER_1, USER_2);
		assertThat(sent).allSatisfy(r -> {
			assertThat(r.getContentADMessage()).isEqualTo(CTNotifier.MSG_FinalImported);
			assertThat(r.getContentADMessageParams()).containsExactly("2026-12-07 N");
			assertThat(r.getSeverity()).isEqualTo(NotificationSeverity.Notice);
		});
	}

	@Test
	public void notifyFinalSendDeadlinePassed()
	{
		notifier.notifyFinalSendDeadlinePassed(run());
		assertOneIssueAndNotificationToEveryRoleUser("2026-12-07", CTNotifier.MSG_FinalSendDeadlinePassed, "2026-12-07 N");
	}

	@Test
	public void notifyOnToursOfBothTourTypes()
	{
		notifier.notifyOnToursOfBothTourTypes(run(), ImmutableList.of("SO-1", "SO-2"));
		assertOneIssueAndNotificationToEveryRoleUser("tours of both tour types and the order has no tour type: orders SO-1, SO-2", CTNotifier.MSG_OrdersOnToursOfBothTourTypes, "2026-12-07 N", "SO-1, SO-2");
	}

	@Test
	public void notifyOnTourWithUnsupportedFrequency()
	{
		notifier.notifyOnTourWithUnsupportedFrequency(run(), ImmutableList.of("SO-3"));
		assertOneIssueAndNotificationToEveryRoleUser("does not run every week: orders SO-3", CTNotifier.MSG_OrdersOnTourWithUnsupportedFrequency, "2026-12-07 N", "SO-3");
	}

	@Test
	public void notifyWarehouseWithoutPlaceId()
	{
		notifier.notifyWarehouseWithoutPlaceId(run(), ImmutableList.of("SO-3"));
		assertOneIssueAndNotificationToEveryRoleUser("CarrierPlaceId): orders SO-3", CTNotifier.MSG_WarehouseWithoutPlaceId, "2026-12-07 N", "SO-3");
	}

	@Test
	public void notifyWithoutTourType()
	{
		notifier.notifyWithoutTourType(run(), ImmutableList.of("SO-4"));
		assertOneIssueAndNotificationToEveryRoleUser("the delivery address is on no tour with a tour type: orders SO-4", CTNotifier.MSG_OrdersWithoutTourType, "2026-12-07 N", "SO-4");
	}

	@Test
	public void notifyNameTooLong()
	{
		notifier.notifyNameTooLong(run(), ImmutableList.of("SO-5"), 200);
		assertOneIssueAndNotificationToEveryRoleUser("longer than 200 characters (Connect-Transport would not create the order): orders SO-5", CTNotifier.MSG_NameTooLong, "2026-12-07 N", "SO-5", 200);
	}

	@Test
	public void notifyAddressTooLong()
	{
		notifier.notifyAddressTooLong(run(), ImmutableList.of("SO-9"), 200);
		assertOneIssueAndNotificationToEveryRoleUser("longer than 200 characters (Connect-Transport would not create the order): orders SO-9", CTNotifier.MSG_AddressTooLong, "2026-12-07 N", "SO-9", 200);
	}

	@Test
	public void notifyOrdersRemainInCT()
	{
		notifier.notifyOrdersRemainInCT(run(), ImmutableList.of("SO-6"));
		assertOneIssueAndNotificationToEveryRoleUser("remove them by hand in Connect-Transport: orders SO-6", CTNotifier.MSG_OrdersRemainInCT, "2026-12-07 N", "SO-6");
	}

	@Test
	public void notifyReEntered()
	{
		notifier.notifyReEntered(ImmutableList.of("SO-7"), ImmutableList.of("SO-8"));
		assertOneIssueAndNotificationToEveryRoleUser("re-entered for picking: SO-7; waiting remainders: SO-8", CTNotifier.MSG_OrdersReEntered, "SO-7", "SO-8");
	}

	/** A warning notice, not an error: no AD_Issue. One text with every order, its result code and the text of the code. */
	@Test
	public void notifyNotDelivered_isAWarningNoticeWithoutIssue_listingTheOrders()
	{
		notifier.notifyNotDelivered(ImmutableList.of("SO-7: 1210 Abbruch (roter Stopp): Geopunkt falsch", "SO-8: 1098 Abbruch: Problem melden"));

		assertThat(issueCount()).isZero();
		final List<UserNotificationRequest> sent = sentNotifications();
		assertThat(recipientUserIds(sent)).containsExactly(USER_1, USER_2);
		assertThat(sent).allSatisfy(r -> {
			assertThat(r.getContentADMessage()).isEqualTo(CTNotifier.MSG_OrdersNotDelivered);
			assertThat(r.getContentADMessageParams()).containsExactly("SO-7: 1210 Abbruch (roter Stopp): Geopunkt falsch; SO-8: 1098 Abbruch: Problem melden");
			assertThat(r.getSeverity()).isEqualTo(de.metas.notification.impl.NotificationSeverity.Warning);
		});
	}

	/** Each late change has its own translated message: the order number and the detail; an AD_Issue for support as well. */
	@Test
	public void notifyAfterPickingStarted_repointed_andCancelled()
	{
		notifier.notifyAfterPickingStarted("SO-7", CTLateChange.REPOINTED, "2026_12_01_Nachttour_2");
		assertOneIssueAndNotificationToEveryRoleUser("Connect-Transport order SO-7 moved to another tour after picking started: 2026_12_01_Nachttour_2",
				CTLateChange.REPOINTED.getMessage(), "SO-7", "2026_12_01_Nachttour_2");

		notifier.notifyAfterPickingStarted("SO-8", CTLateChange.CANCELLED, "1210 Abbruch");
		assertThat(sentNotifications()).extracting(UserNotificationRequest::getContentADMessage).contains(CTLateChange.CANCELLED.getMessage());
		assertThat(CTLateChange.REPOINTED.getMessage()).isNotEqualTo(CTLateChange.CANCELLED.getMessage());
	}

	@Test
	public void notifyImportError()
	{
		notifier.notifyImportError("bad line 3");
		assertOneIssueAndNotificationToEveryRoleUser("Connect-Transport import error: bad line 3", CTNotifier.MSG_ImportError, "bad line 3");
	}

	@Test
	public void noRoleConfigured_issueOnly_noException_noNotification()
	{
		setRoleSysConfig("");

		assertThatCode(() -> notifier.notifyImportError("bad line 3")).doesNotThrowAnyException();

		assertThat(issueCount()).isEqualTo(1);
		assertThat(sentNotifications()).isEmpty();
	}

	@Test
	public void roleWithoutUsers_issueOnly_noException()
	{
		setRoleSysConfig("999999");

		assertThatCode(() -> notifier.notifyImportError("bad line 3")).doesNotThrowAnyException();

		assertThat(issueCount()).isEqualTo(1);
		assertThat(sentNotifications()).isEmpty();
	}

	// ---------------------------------------------------------------- notifyFetchFailed throttle

	@Test
	public void notifyFetchFailed_textFormat()
	{
		notifier.notifyFetchFailed("ep1", "file1.csv", "parse error");
		assertOneIssueAndNotificationToEveryRoleUser("Connect-Transport file fetch / import failed: ep1 file1.csv: parse error", CTNotifier.MSG_FetchFailed, "ep1", "file1.csv", "parse error");

		POJOLookupMap.get().clear();
		notifier.notifyFetchFailed("ep1", "", "auth failed");
		assertThat(POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary())
				.contains("Connect-Transport file fetch / import failed: ep1 -: auth failed");
	}

	@Test
	public void notifyFetchFailed_emptyFileName_twiceWithin60Min_twoIssues_oneNotification()
	{
		notifier.notifyFetchFailed("ep1", "", "auth failed");
		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T10:59:00+01:00"));
		notifier.notifyFetchFailed("ep1", null, "auth failed");

		assertThat(issueCount()).isEqualTo(2);
		assertThat(sentNotifications()).hasSize(2); // one notification = one request per role user
	}

	@Test
	public void notifyFetchFailed_emptyFileName_after61Min_secondNotification()
	{
		notifier.notifyFetchFailed("ep1", "", "auth failed");
		SystemTime.setFixedTimeSource(ZonedDateTime.parse("2026-12-07T11:01:00+01:00"));
		notifier.notifyFetchFailed("ep1", "", "auth failed");

		assertThat(issueCount()).isEqualTo(2);
		assertThat(sentNotifications()).hasSize(4);
	}

	@Test
	public void notifyFetchFailed_throttleIsPerEndpoint()
	{
		notifier.notifyFetchFailed("ep1", "", "auth failed");
		notifier.notifyFetchFailed("ep2", "", "auth failed");

		assertThat(issueCount()).isEqualTo(2);
		assertThat(sentNotifications()).hasSize(4);
	}

	@Test
	public void notifyFetchFailed_withFileName_notifiesEveryCall()
	{
		notifier.notifyFetchFailed("ep1", "a.csv", "bad");
		notifier.notifyFetchFailed("ep1", "b.csv", "bad");

		assertThat(issueCount()).isEqualTo(2);
		assertThat(sentNotifications()).hasSize(4);
	}
}
