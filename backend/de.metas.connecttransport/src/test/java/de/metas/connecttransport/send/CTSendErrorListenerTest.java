package de.metas.connecttransport.send;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.upload.CTLateAnswer;
import de.metas.connecttransport.send.upload.CTUploadOutcome;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

public class CTSendErrorListenerTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private static final CTRun RUN = CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1));

	/** An upload answered by Connect-Transport with the given HTTP status and body, as the error callback reports it */
	private static ExternalSystemInvocationError httpAnswer(final int httpCode, final String responseBody)
	{
		return ExternalSystemInvocationError.builder()
				.message("HTTP " + httpCode + ": " + responseBody)
				.httpUploadFailure(HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(httpCode).responseBody(responseBody).build())
				.build();
	}

	private static ExternalSystemInvocationError withoutResponse(final HttpUploadFailure.Kind kind)
	{
		return withoutResponse(kind, "The upload failed without a response");
	}

	private static ExternalSystemInvocationError withoutResponse(final HttpUploadFailure.Kind kind, final String message)
	{
		return ExternalSystemInvocationError.builder()
				.message(message)
				.httpUploadFailure(HttpUploadFailure.builder().kind(kind).build())
				.build();
	}

	private static final ExternalSystemInvocationError TIMEOUT = withoutResponse(HttpUploadFailure.Kind.TIMEOUT);
	private static final String IMPORT_FAILED_BODY = "{\"result\":[{\"order_key\":\"Z_20261123-N-17-D-0-90001\",\"returncode\":1302,\"error\":\"Unknown ORDER_KEY\"},{\"tour_ref\":\"Tour 4\",\"code\":20015,\"error\":\"TOUR_NAME too long\"}],\"reason\":\"Import failed\"}";

	private I_M_Tour_Instance tourInstanceOf(final I_CT_Send send)
	{
		return InterfaceWrapperHelper.load(send.getM_Tour_Instance_ID(), I_M_Tour_Instance.class);
	}

	@Test
	public void rejected5xx_retries_andACallbackDeliveredTwiceNotifiesOnce()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(503, "{\"reason\":\"Service unavailable\"}"));
		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(503, "{\"reason\":\"Service unavailable\"}"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("HTTP 503: Service unavailable");
		assertThat(tourInstanceOf(send).getCT_FinalSentAt()).as("not locked").isNull();
		assertThat(finalSends.exists(RUN)).as("the existing retry applies").isFalse();
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadRejectedRetried(Mockito.any(), Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyUploadRejected(Mockito.any(), Mockito.any());
	}

	/**
	 * A 5xx rejection of a final send is retried in each final-send retry slot (a new send each time) until the deadline: each retry's rejection goes
	 * to the notice of a retried rejection, which tells the dispatcher once per run and HTTP status ({@code CTNotifierTest}); never the notice of a final rejection.
	 */
	@Test
	public void rejected5xx_retriedInEachSendSlot_goesToTheRetriedRejectionNotice()
	{
		final I_CT_Send first = newSend(555, X_CT_Send.CT_SENDSTATUS_P, true);
		final I_CT_Send retry = newSendOfRun(556, first);
		final I_CT_Send secondRetry = newSendOfRun(557, first);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, "{\"reason\":\"Error: Invalid Record Length\"}"));
		listener.onInvocationError(PInstanceId.ofRepoId(556), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, "{\"reason\":\"Error: Invalid Record Length\"}"));

		Mockito.verify(notifier, Mockito.times(2)).notifyUploadRejectedRetried(Mockito.any(), Mockito.any());
		InterfaceWrapperHelper.refresh(retry);
		assertThat(retry.getCT_SendStatus()).as("still marked failed, and retried").isEqualTo(X_CT_Send.CT_SENDSTATUS_E);

		listener.onInvocationError(PInstanceId.ofRepoId(557), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, "{\"reason\":\"Another failure\"}"));

		Mockito.verify(notifier, Mockito.times(3)).notifyUploadRejectedRetried(Mockito.any(), Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyUploadRejected(Mockito.any(), Mockito.any());
		InterfaceWrapperHelper.refresh(secondRetry);
		assertThat(secondRetry.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
	}

	// ---------------------------------------------------------------- an answer that arrives after the send was marked "result unknown"

	@Test
	public void lateAnswer_importFailed_afterUnknown_isApplied_andTheDispatcherIsToldWhatFailed()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_U, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, IMPORT_FAILED_BODY));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).as("the answer is known now: sent, partly imported").isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		final ArgumentCaptor<CTUploadOutcome> outcome = ArgumentCaptor.forClass(CTUploadOutcome.class);
		Mockito.verify(notifier).notifyUploadLateAnswer(Mockito.any(), Mockito.eq(CTLateAnswer.PARTLY_IMPORTED), outcome.capture());
		assertThat(outcome.getValue().describeFailedOrders()).contains("20261123-N-17-D-0-90001").contains("Unknown ORDER_KEY");
		assertThat(outcome.getValue().describeFailedTours()).contains("Tour 4");
		Mockito.verify(notifier, Mockito.never()).notifyUploadPartlyImported(Mockito.any(), Mockito.any());
	}

	@Test
	public void lateAnswer_rejected_afterUnknown_isApplied_withTheRunStillLocked()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_U, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(400, "{\"reason\":\"Invalid token\"}"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_R);
		Mockito.verify(notifier).notifyUploadLateAnswer(Mockito.any(), Mockito.eq(CTLateAnswer.REJECTED_RUN_LOCKED), rejectedWith("HTTP 400: Invalid token"));
	}

	@Test
	public void lateAnswer_rejected_afterUnknown_ofAnHourlySend_saysNothingIsLocked()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_U, false);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(400, "{\"reason\":\"Invalid token\"}"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_R);
		assertThat(tourInstanceOf(send).getCT_FinalSentAt()).as("an hourly send locks nothing").isNull();
		Mockito.verify(notifier).notifyUploadLateAnswer(Mockito.any(), Mockito.eq(CTLateAnswer.REJECTED_NOT_LOCKED), rejectedWith("HTTP 400: Invalid token"));
	}

	/**
	 * One file carries the due sends of several runs, one send per run. A late rejection describes each run by its own send: the run whose send is
	 * final is locked as sent and needs the re-upload; the run whose send is hourly locks nothing, its next hourly file carries the orders again.
	 */
	@Test
	public void lateAnswer_rejected_afterUnknown_ofAFileWithAnHourlyAndAFinalSend_eachRunIsNoticedByItsOwnSend()
	{
		// the hourly send of one run comes first
		final I_CT_Send hourly = newSend(555, X_CT_Send.CT_SENDSTATUS_U, false);
		final I_CT_Send finalSend = newSend(555, X_CT_Send.CT_SENDSTATUS_U, true);
		hourly.setCT_FileSend_ID(hourly.getCT_Send_ID());
		finalSend.setCT_FileSend_ID(hourly.getCT_Send_ID());
		InterfaceWrapperHelper.saveRecord(hourly);
		InterfaceWrapperHelper.saveRecord(finalSend);

		assertThat(hourly.getCT_Send_ID()).as("precondition: the hourly send is the first send of the file").isLessThan(finalSend.getCT_Send_ID());

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(400, "{\"reason\":\"Invalid token\"}"));

		assertLateRejectionNotices(finalSend, hourly);
	}

	/**
	 * The same with a final send without stops (its run had nothing to send, but its final send is locked as sent), whichever of the two sends
	 * comes first in the file: each run is still described by its own send.
	 */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	public void lateAnswer_rejected_afterUnknown_ofAFileWithAnHourlySendWithStopsAndAnEmptyFinalSend_isOrderIndependent(final boolean hourlyFirst)
	{
		final I_CT_Send first = newSend(555, X_CT_Send.CT_SENDSTATUS_U, !hourlyFirst);
		final I_CT_Send second = newSend(555, X_CT_Send.CT_SENDSTATUS_U, hourlyFirst);
		final I_CT_Send hourly = hourlyFirst ? first : second;
		final I_CT_Send emptyFinal = hourlyFirst ? second : first;
		emptyFinal.setCT_StopCount(0);
		first.setCT_FileSend_ID(first.getCT_Send_ID());
		second.setCT_FileSend_ID(first.getCT_Send_ID());
		InterfaceWrapperHelper.saveRecord(first);
		InterfaceWrapperHelper.saveRecord(second);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(400, "{\"reason\":\"Invalid token\"}"));

		assertLateRejectionNotices(emptyFinal, hourly);
	}

	/**
	 * An hourly send without stops had nothing in the file: a late rejection has nothing to tell about its run (no orders to send again), so only
	 * the final send's run is noticed, whichever comes first.
	 */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	public void lateAnswer_rejected_afterUnknown_ofAFileWithAnEmptyHourlySend_noticesOnlyTheFinalSend(final boolean hourlyFirst)
	{
		final I_CT_Send first = newSend(555, X_CT_Send.CT_SENDSTATUS_U, !hourlyFirst);
		final I_CT_Send second = newSend(555, X_CT_Send.CT_SENDSTATUS_U, hourlyFirst);
		final I_CT_Send emptyHourly = hourlyFirst ? first : second;
		final I_CT_Send finalSend = hourlyFirst ? second : first;
		emptyHourly.setCT_StopCount(0);
		first.setCT_FileSend_ID(first.getCT_Send_ID());
		second.setCT_FileSend_ID(first.getCT_Send_ID());
		InterfaceWrapperHelper.saveRecord(first);
		InterfaceWrapperHelper.saveRecord(second);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(400, "{\"reason\":\"Invalid token\"}"));

		Mockito.verify(notifier, Mockito.times(1)).notifyUploadLateAnswer(Mockito.any(), Mockito.any(), Mockito.any());
		Mockito.verify(notifier).notifyUploadLateAnswer(
				Mockito.argThat(send -> send.getCT_Send_ID() == finalSend.getCT_Send_ID()), Mockito.eq(CTLateAnswer.REJECTED_RUN_LOCKED), rejectedWith("HTTP 400: Invalid token"));
	}

	/** One late-rejection notice per run of the file: "run locked" for the final send's run, "nothing is locked" for the hourly send's run */
	private void assertLateRejectionNotices(final I_CT_Send finalSend, final I_CT_Send hourly)
	{
		Mockito.verify(notifier, Mockito.times(2)).notifyUploadLateAnswer(Mockito.any(), Mockito.any(), rejectedWith("HTTP 400: Invalid token"));
		Mockito.verify(notifier).notifyUploadLateAnswer(
				Mockito.argThat(send -> send.getCT_Send_ID() == finalSend.getCT_Send_ID()), Mockito.eq(CTLateAnswer.REJECTED_RUN_LOCKED), Mockito.any());
		Mockito.verify(notifier).notifyUploadLateAnswer(
				Mockito.argThat(send -> send.getCT_Send_ID() == hourly.getCT_Send_ID()), Mockito.eq(CTLateAnswer.REJECTED_NOT_LOCKED), Mockito.any());
	}

	@Test
	public void lateAnswer_unknownAgainOrTransport_afterUnknown_isIgnored()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_U, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, TIMEOUT);
		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("connection reset"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_U);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void rejected4xx_noRetryNotifiesOnce()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(400, "{\"reason\":\"Invalid token\"}"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).as("rejected for good").isEqualTo(X_CT_Send.CT_SENDSTATUS_R);
		assertThat(send.getErrorMsg()).isEqualTo("HTTP 400: Invalid token");
		assertThat(tourInstanceOf(send).getCT_FinalSentAt()).as("not locked").isNull();
		assertThat(finalSends.exists(RUN)).as("no automatic retry of a rejected final send").isTrue();
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadRejected(Mockito.any(), Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyUploadFailed(Mockito.any());
	}

	@Test
	public void partialImport_noRetry_listsKeysAndTours()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, IMPORT_FAILED_BODY));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).as("counts as sent").isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(tourInstanceOf(send).getCT_FinalSentAt()).as("the run is locked").isNotNull();
		assertThat(finalSends.exists(RUN)).isTrue();
		final ArgumentCaptor<CTUploadOutcome> captor = ArgumentCaptor.forClass(CTUploadOutcome.class);
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadPartlyImported(Mockito.any(), captor.capture());
		assertThat(captor.getValue().describeFailedOrders()).contains("20261123-N-17-D-0-90001").doesNotContain("Z_2026").contains("Unknown ORDER_KEY");
		assertThat(captor.getValue().describeFailedTours()).contains("Tour 4").contains("TOUR_NAME too long");
		Mockito.verify(notifier, Mockito.never()).notifyUploadFailed(Mockito.any());
	}

	@Test
	public void timeout_lockedNoRetry_reUploadOffered()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P, true);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, TIMEOUT);

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_U);
		final I_M_Tour_Instance tourInstance = tourInstanceOf(send);
		assertThat(tourInstance.getCT_FinalSentAt()).as("locked").isNotNull();
		assertThat(finalSends.exists(RUN)).as("no retry").isTrue();
		assertThat(new CTTourInstanceRepository().hasInstanceWithoutFinalSend(RUN)).as("no deadline notice").isFalse();
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadResultUnknown(Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyUploadFailed(Mockito.any());
	}

	/** Send final now and the re-upload end in the same classes: the outcome rules do not depend on how the file was started. */
	@Test
	public void sameClassesForReUploadAndSendFinalNow()
	{
		final I_CT_Send sendFinalNow = newSend(555, X_CT_Send.CT_SENDSTATUS_P, true);
		final I_CT_Send reUpload = newSend(556, X_CT_Send.CT_SENDSTATUS_P, true);
		final I_M_Tour_Instance finallySentRun = tourInstanceOf(reUpload);
		finallySentRun.setCT_FinalSentAt(SystemTime.asTimestamp());
		InterfaceWrapperHelper.saveRecord(finallySentRun);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, IMPORT_FAILED_BODY));
		listener.onInvocationError(PInstanceId.ofRepoId(556), ExternalSystemInvocationContext.UNKNOWN, httpAnswer(500, IMPORT_FAILED_BODY));

		InterfaceWrapperHelper.refresh(sendFinalNow);
		InterfaceWrapperHelper.refresh(reUpload);
		assertThat(sendFinalNow.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(reUpload.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(tourInstanceOf(reUpload).getCT_FinalSentAt()).as("a re-upload does not move the lock time").isNotNull();
		Mockito.verify(notifier, Mockito.times(2)).notifyUploadPartlyImported(Mockito.any(), Mockito.any());
	}

	private CTNotifier notifier;
	private CTSendErrorListener listener;
	private CTFinalSends finalSends;
	private I_M_Tour nightRunTour;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// the sends' tour instances are the run's: without a configured run tour, lookups by run find nothing
		nightRunTour = InterfaceWrapperHelper.newInstance(I_M_Tour.class);
		InterfaceWrapperHelper.saveRecord(nightRunTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, nightRunTour);
		notifier = Mockito.mock(CTNotifier.class);
		finalSends = new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository());
		listener = new CTSendErrorListener(
				new CTSendLookup(new CTSendRepository()),
				CTSendTestServices.builder().notifier(notifier).build().newUploadResultService());
	}

	private I_CT_Send newSend(final int pInstanceId, final String status)
	{
		return newSend(pInstanceId, status, false);
	}

	private I_CT_Send newSend(final int pInstanceId, final String status, final boolean isFinal)
	{
		// M_Tour_Instance_ID is mandatory: the error handling locks the send's run
		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(nightRunTour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(RUN.getDeliveryDate()));
		InterfaceWrapperHelper.saveRecord(tourInstance);

		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setAD_PInstance_ID(pInstanceId);
		send.setCT_SendStatus(status);
		send.setIsCT_Final(isFinal);
		send.setCT_StopCount(1); // an uploaded file has data rows; a file without any is not uploaded
		send.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		send.setDeliveryDate(TimeUtil.asTimestamp(RUN.getDeliveryDate()));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	/** A send of the same run (tour instance) as the given one */
	private static I_CT_Send newSendOfRun(final int pInstanceId, final I_CT_Send sameRunAs)
	{
		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(sameRunAs.getM_Tour_Instance_ID());
		send.setAD_PInstance_ID(pInstanceId);
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
		send.setIsCT_Final(true);
		send.setCT_StopCount(1); // an uploaded file has data rows; a file without any is not uploaded
		send.setCT_RunDate(sameRunAs.getCT_RunDate());
		send.setDeliveryDate(sameRunAs.getDeliveryDate());
		send.setCT_TourType(sameRunAs.getCT_TourType());
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	@Test
	public void appliesToEveryContext()
	{
		assertThat(listener.applies(ExternalSystemInvocationContext.UNKNOWN)).isTrue();
	}

	@Test
	public void matchedSend_setToError_andNotified()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("put failed"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("put failed");
		final ArgumentCaptor<I_CT_Send> captor = ArgumentCaptor.forClass(I_CT_Send.class);
		Mockito.verify(notifier).notifyUploadFailed(captor.capture());
		assertThat(captor.getValue().getCT_Send_ID()).isEqualTo(send.getCT_Send_ID());
	}

	/** An upload without any response is reported as an upload failure, too: the dispatcher reads a sentence, with the cause the route reported. */
	@Test
	public void transportFailureOfTheUpload_isStoredAndNoticedAsReadableText()
	{
		final I_CT_Send send = newSend(515, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(515), ExternalSystemInvocationContext.UNKNOWN, withoutResponse(HttpUploadFailure.Kind.TRANSPORT, "The upload failed without a response: Connection refused"));

		Mockito.verify(notifier).notifyUploadNoConnection(
				Mockito.argThat(noticed -> noticed.getCT_Send_ID() == send.getCT_Send_ID()),
				Mockito.eq("The upload failed without a response: Connection refused"));
		Mockito.verify(notifier, Mockito.never()).notifyUploadFailed(Mockito.any());
		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("No connection to Connect-Transport, or the upload was not completed (The upload failed without a response: Connection refused)");
	}

	@Test
	public void unmatchedPInstance_nothing()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(999), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("put failed"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void alreadySucceededSend_isNotTouched()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_S);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("late duplicate error"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void secondErrorOnAlreadyErroredSend_isNoop()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("first failure"));
		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("second failure"));

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("first failure");
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadFailed(Mockito.any());
	}

	private static CTUploadOutcome rejectedWith(final String rejection)
	{
		return Mockito.argThat(outcome -> outcome != null && rejection.equals(outcome.describeRejection()));
	}
}
