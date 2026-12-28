package de.metas.connecttransport.send.upload;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTExportInvoker;
import de.metas.connecttransport.send.CTMasterDataLoader;
import de.metas.connecttransport.send.CTRecordsById;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTSendStatus;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.endpoint.ExternalSystemEndpoint;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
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
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Applies the result of an upload to every send of its file: the answer of Connect-Transport (success, {@link CTUploadOutcome failure}), or
 * the absence of an answer once the upload awaited it for too long ({@link #markExpiredUploadsResultUnknown()}). A final send that is sent
 * locks its run.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTUploadResultService
{
	/**
	 * How long an upload is awaited when no upload endpoint is configured: the read timeout a {@code FormToken} endpoint has without one of its
	 * own, which is the client timeout Connect-Transport asks for (its import of a file can take up to about 7 minutes). This window only bounds
	 * the wait when neither an answer nor a failure arrives (e.g. the integration service is down).
	 */
	public static final Duration DEFAULT_UPLOAD_RESPONSE_TIMEOUT = ExternalSystemEndpoint.DEFAULT_FORM_TOKEN_READ_TIMEOUT;
	/** The time after the read timeout for the answer to be applied. */
	public static final Duration UPLOAD_RESPONSE_MARGIN = Duration.ofSeconds(60);

	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final CTExportInvoker exportInvoker;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTMasterDataLoader masterDataLoader;
	@NonNull private final CTSendRepository sendRepository;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final ReturnPickupRepository returnPickupRepository;

	/**
	 * Applies the failure of an upload to every send of its file, by its {@link CTUploadOutcome.Kind}: partly imported and result unknown count as
	 * sent, a rejection for good is {@code R}, everything else is errored ({@code E}) and retried. Only a pending send takes it, except that a real
	 * answer is also applied to a send already declared result unknown (with a late-answer notice). How each send is marked: {@link #markFile}.
	 */
	public void markFileError(@NonNull final I_CT_Send sendOfFile, @NonNull final ExternalSystemInvocationError error)
	{
		final String errorMessage = error.getMessage();
		final CTUploadOutcome outcome = CTUploadOutcome.of(error.getHttpUploadFailure().orElse(null));
		switch (outcome.getKind())
		{
			case PARTLY_IMPORTED:
				// imported except the failing steps: a successful send (locks the run), never retried
				markFile(sendOfFile, FileResult.builder()
						.status(CTSendStatus.SENT)
						.errorMsg(outcome.toStoredMessage())
						.lateAnswer(CTLateAnswer.PARTLY_IMPORTED)
						.answeredFailure(outcome)
						// only a run with stops in the file had anything imported (or failed)
						.notice(marked -> forEachNamedRunOfFile(marked, CTUploadResultService::hadStops, send -> notifier.notifyUploadPartlyImported(send, outcome)))
						.build());
				return;
			case UNKNOWN:
				markFile(sendOfFile, resultUnknown());
				return;
			case REJECTED_FINAL:
				// nothing imported and a retry cannot change that: status R, not retried (CTFinalSends)
				markFile(sendOfFile, rejection(outcome)
						.status(CTSendStatus.REJECTED)
						.notice(marked -> forEachNamedRunOfFile(marked, CTUploadResultService::isLockedOrHadStops, send -> notifier.notifyUploadRejected(send, outcome)))
						.build());
				return;
			case REJECTED_RETRY:
				// nothing imported, and a retry can help: failed; a final send is retried in each final-send retry slot until the deadline, an hourly send's orders go with the next hourly send. The dispatcher is told about a failure that repeats once, not at every retry
				markFile(sendOfFile, rejection(outcome)
						.status(CTSendStatus.ERROR)
						.notice(marked -> forEachNamedRunOfFile(marked, CTUploadResultService::isLockedOrHadStops, send -> notifier.notifyUploadRejectedRetried(send, outcome)))
						.build());
				return;
			default:
				// transport error, or a plain message (SFTP, file building): failed, retried
				markFile(sendOfFile, FileResult.builder()
						.status(CTSendStatus.ERROR)
						.errorMsg(outcome.toStoredMessage(errorMessage))
						.notice(marked -> forEachNamedRunOfFile(marked, CTUploadResultService::isLockedOrHadStops,
								send -> notifyFailedWithoutAnswer(send, outcome, errorMessage)))
						.build());
		}
	}

	private void notifyFailedWithoutAnswer(@NonNull final I_CT_Send send, @NonNull final CTUploadOutcome outcome, @NonNull final String errorMessage)
	{
		if (outcome.isUploadTransportFailure())
		{
			notifier.notifyUploadNoConnection(send, StringUtils.trunc(errorMessage, CTUploadOutcome.MAX_TEXT_LENGTH));
		}
		else
		{
			notifier.notifyUploadFailed(send);
		}
	}

	/** A failure that is no upload failure (SFTP delivery, building the file): failed and retried, the message is kept as it is */
	public void markFileError(@NonNull final I_CT_Send sendOfFile, @NonNull final String errorMessage)
	{
		markFileError(sendOfFile, ExternalSystemInvocationError.ofMessage(errorMessage));
	}

	private static FileResult.FileResultBuilder rejection(@NonNull final CTUploadOutcome outcome)
	{
		return FileResult.builder()
				.errorMsg(outcome.toStoredMessage())
				.lateAnswer(CTLateAnswer.REJECTED_RUN_LOCKED)
				.answeredFailure(outcome);
	}

	private FileResult resultUnknown()
	{
		return FileResult.builder()
				.status(CTSendStatus.RESULT_UNKNOWN)
				.notice(marked -> forEachNamedRunOfFile(marked, CTUploadResultService::isLockedOrHadStops, notifier::notifyUploadResultUnknown))
				.build();
	}

	/**
	 * Each notice names the run(s) of the file: a file carries one send per run, so the notice goes out once per run that qualifies, naming that run's
	 * send. If no send qualifies (the stop counts of a file that failed while it was built are not known yet), the first send of the file stands for it.
	 *
	 * @param isNamed which runs are named: see {@link #isLockedOrHadStops}, {@link #hadStops}
	 */
	private static void forEachNamedRunOfFile(
			@NonNull final List<I_CT_Send> sendsOfFile,
			@NonNull final Predicate<I_CT_Send> isNamed,
			@NonNull final Consumer<I_CT_Send> notice)
	{
		final List<I_CT_Send> named = sendsOfFile.stream().filter(isNamed).collect(ImmutableList.toImmutableList());
		(named.isEmpty() ? ImmutableList.of(sendsOfFile.get(0)) : named).forEach(notice);
	}

	/**
	 * For a notice about the state of a run's send (failed, rejected, result unknown): a final send concerns its run either way (with or without
	 * stops); an hourly send without stops had nothing in the file, so there is nothing to tell about its run.
	 */
	private static boolean isLockedOrHadStops(@NonNull final I_CT_Send send)
	{
		return send.isCT_Final() || hadStops(send);
	}

	/** For a notice about what was imported: only a send with stops in the file had anything imported (or failed in the import) */
	private static boolean hadStops(@NonNull final I_CT_Send send)
	{
		return send.getCT_StopCount() > 0;
	}

	/** A final send of a file that had stops in it: only for such a send can Connect-Transport have imported anything */
	private static boolean isFinalWithStops(@NonNull final I_CT_Send send)
	{
		return send.isCT_Final() && hadStops(send);
	}

	/** A final send that was imported is reported for each run of the file; a final send of the file without stops had nothing imported, so it is not named */
	private void notifyFinalImportedPerRun(@NonNull final List<I_CT_Send> markedSends)
	{
		markedSends.stream()
				.filter(CTUploadResultService::isFinalWithStops)
				.forEach(notifier::notifyFinalImported);
	}

	/** What the upload of a file ended with, to be stored on every send of the file */
	@Value
	@Builder
	private static class FileResult
	{
		@NonNull CTSendStatus status;
		@Nullable String errorMsg;
		/** set if this is a real answer of Connect-Transport: it is then applied to a send declared result unknown, too */
		@Nullable CTLateAnswer lateAnswer;
		/** the failure Connect-Transport answered, for the late-answer notice; {@code null} for a success */
		@Nullable CTUploadOutcome answeredFailure;
		/** gets the marked sends that had no late answer */
		@NonNull Consumer<List<I_CT_Send>> notice;

		boolean isAnswer()
		{
			return lateAnswer != null;
		}
	}

	/**
	 * Stores the result on every send of the file that takes it: a pending send, or for a real answer also one declared result unknown. A failed
	 * result errors the send, see {@link #storeFailed}; any other one marks it sent, see {@link #storeSent}. The notice gets the marked sends once,
	 * after those transactions committed.
	 */
	private void markFile(@NonNull final I_CT_Send sendOfFile, @NonNull final FileResult result)
	{
		final List<MarkedSend> markedSends = new ArrayList<>();
		final RuntimeException failure = forEachSendOfFile(sendOfFile,
				ctSendId -> Optional.ofNullable(markSend(ctSendId, result)).ifPresent(markedSends::add));

		sendRepository.refresh(sendOfFile);
		noticeOfMarkedSends(markedSends, result);
		if (failure != null)
		{
			throw failure;
		}
	}

	/**
	 * Runs the given action for every send of the file of the given send, in send order, each in its own error boundary (the action takes its own
	 * transaction and run lock): a failing send does not keep the other sends of the file from being handled.
	 *
	 * @return the first failure, the further ones attached as suppressed; {@code null} if none failed
	 */
	@Nullable
	private RuntimeException forEachSendOfFile(@NonNull final I_CT_Send sendOfFile, @NonNull final Consumer<CTSendId> action)
	{
		RuntimeException failure = null;
		for (final CTSendId ctSendId : sendRepository.getSendIdsOfFile(sendOfFile))
		{
			try
			{
				action.accept(ctSendId);
			}
			catch (final RuntimeException ex)
			{
				log.error("Failed to apply the upload result to CT_Send_ID={} (it stays pending); continuing with the other sends of its file", ctSendId.getRepoId(), ex);
				if (failure == null)
				{
					failure = ex;
				}
				else
				{
					failure.addSuppressed(ex);
				}
			}
		}
		return failure;
	}

	/** A send that took the result of its file */
	@Value
	private static class MarkedSend
	{
		@NonNull I_CT_Send send;
		/** the send had been declared result unknown, so the result is a late answer */
		boolean isLate;
	}

	/**
	 * Only a pending send ({@code P}) is acted upon: the callback can arrive twice, and a late answer must not undo an error or a success. A send
	 * declared result unknown ({@code U}) also takes a real answer ({@code FileResult#isAnswer()}); it is then marked as late.
	 *
	 * @return the send if it is now marked, else {@code null}
	 */
	@Nullable
	private MarkedSend markSend(@NonNull final CTSendId ctSendId, @NonNull final FileResult result)
	{
		// own transaction: the status and the lock of a final send are durable and succeed or fail together;
		// a failure is logged by forEachSendOfFile (the external-system dispatcher only logs listener exceptions)
		return trxManager.callInNewTrx(() -> markSendInTrx(ctSendId, result));
	}

	@Nullable
	private MarkedSend markSendInTrx(@NonNull final CTSendId ctSendId, @NonNull final FileResult result)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		// same lock order as the send transaction (tour instance first), so overlapping sends of a run cannot deadlock
		runLock.lockRunOf(send);
		sendRepository.refresh(send);
		if (!isPendingOrAwaitingLateAnswer(send, result.isAnswer()))
		{
			log.debug("CT_Send_ID={} is not pending (status={}): ignoring the upload result", ctSendId.getRepoId(), send.getCT_SendStatus());
			return null;
		}

		final boolean isLate = CTSendStatus.ofCode(send.getCT_SendStatus()).isResultUnknown();
		if (result.getStatus().isFailed())
		{
			storeFailed(send, result, isLate);
		}
		else
		{
			storeSent(send, result);
		}
		return new MarkedSend(send, isLate);
	}

	private void storeFailed(@NonNull final I_CT_Send send, @NonNull final FileResult result, final boolean isLate)
	{
		// a late rejection is never retried (whatever its class): a final send already locked the run as sent when it was declared unknown
		send.setCT_SendStatus((isLate ? CTSendStatus.REJECTED : result.getStatus()).getCode());
		send.setErrorMsg(result.getErrorMsg());
		sendRepository.save(send);
	}

	/**
	 * Marks the send as sent ({@code S} or {@code U}). A <b>final</b> send additionally locks the run: its plannings and its return pickups get {@code IsCT_FinalSent = Y},
	 * their shipment schedules {@code IsDeliveryDataLocked = Y} and the tour instance {@code CT_FinalSentAt = now} if it is still empty (a
	 * re-upload, or a second final send that was pending at the same time, does not move it). An hourly send changes nothing but its status.
	 */
	private void storeSent(@NonNull final I_CT_Send send, @NonNull final FileResult result)
	{
		send.setCT_SendStatus(result.getStatus().getCode());
		if (result.getErrorMsg() != null)
		{
			send.setErrorMsg(result.getErrorMsg());
		}
		sendRepository.save(send);

		if (send.isCT_Final())
		{
			lockFinallySentRun(send);
			notifier.forgetRetriedRejectionsOfFinalSend(send);
		}
	}

	/** A pending send takes its answer; so does a send declared result unknown ({@code U}) when a real answer arrives late */
	private static boolean isPendingOrAwaitingLateAnswer(@NonNull final I_CT_Send send, final boolean isLateAnswer)
	{
		final CTSendStatus status = CTSendStatus.ofCode(send.getCT_SendStatus());
		return status.isPending() || (isLateAnswer && status.isResultUnknown());
	}

	/** A late answer has a notice of its own (once per run of the file); the other marked sends get the regular one */
	private void noticeOfMarkedSends(@NonNull final List<MarkedSend> markedSends, @NonNull final FileResult result)
	{
		final List<I_CT_Send> regular = new ArrayList<>();
		final List<I_CT_Send> late = new ArrayList<>();
		for (final MarkedSend marked : markedSends)
		{
			(marked.isLate() ? late : regular).add(marked.getSend());
		}
		if (!regular.isEmpty())
		{
			result.getNotice().accept(regular);
		}
		final CTLateAnswer lateAnswer = result.getLateAnswer();
		if (late.isEmpty() || lateAnswer == null)
		{
			return;
		}
		if (lateAnswer == CTLateAnswer.REJECTED_RUN_LOCKED)
		{
			// a rejection (see #rejection, which carries REJECTED_RUN_LOCKED for any rejection): what it means depends on the run, so each run
			// is described by its own send
			forEachNamedRunOfFile(late, CTUploadResultService::isLockedOrHadStops, send -> notifier.notifyUploadLateAnswer(send, resolveLateRejection(send), result.getAnsweredFailure()));
		}
		else
		{
			// imported / partly imported: only a run with stops in the file had anything imported, and each such run is named
			forEachNamedRunOfFile(late, CTUploadResultService::hadStops, send -> notifier.notifyUploadLateAnswer(send, lateAnswer, result.getAnsweredFailure()));
		}
	}

	/** A late rejection reads differently for a final send (its run is locked as sent, re-upload) and an hourly one (nothing is locked) */
	private static CTLateAnswer resolveLateRejection(@NonNull final I_CT_Send send)
	{
		return send.isCT_Final() ? CTLateAnswer.REJECTED_RUN_LOCKED : CTLateAnswer.REJECTED_NOT_LOCKED;
	}

	/**
	 * Marks every send of the upload file of the given send as succeeded, see {@link #markSend}; one after the other, in send order. A send
	 * that cannot be marked (it stays pending) does not stop the others of the file; the first such failure is rethrown afterwards. A final send
	 * that was imported notifies the dispatcher once per run.
	 */
	public void markFileSuccess(@NonNull final I_CT_Send sendOfFile)
	{
		markFile(sendOfFile, FileResult.builder()
				.status(CTSendStatus.SENT)
				.lateAnswer(CTLateAnswer.IMPORTED)
				.notice(this::notifyFinalImportedPerRun)
				.build());
	}

	/**
	 * Marks every send of a file that was not uploaded because it has no data rows as sent: a final send still counts as its run's final send. Nothing
	 * reached Connect-Transport, so there is no answer to apply and no "final send imported" notice.
	 */
	public void markFileNotUploaded(@NonNull final I_CT_Send sendOfFile)
	{
		markFile(sendOfFile, FileResult.builder()
				.status(CTSendStatus.SENT)
				.notice(markedSends -> {})
				.build());
	}

	/**
	 * A send whose upload got no answer within the read timeout (plus a margin, {@link #getUploadAwaitingWindow()}) is a result-unknown send ({@code U}):
	 * it counts as sent and locks the run, is not retried, and the dispatcher checks the state of the orders in Connect-Transport. A real answer that arrives later is still applied ({@link #markFileError}, {@link #markFileSuccess}).
	 * <p>
	 * The window counts from {@code CT_ExportedAt}, i.e. from when metasfresh hands the export over to the integration service, not from when the
	 * file was sent. So a send whose upload never started (e.g. the integration service is down) also ends as result unknown, and the recovery is a
	 * re-upload. Chosen on purpose: a result-unknown send is never retried, so a queued upload that starts late stays the only automatic upload of
	 * its file and can never become a double upload (its answer, if any, is applied as a late answer); a re-upload is the dispatcher's decision.
	 * <p>
	 * Safe to call concurrently and repeatedly: only a pending send is marked.
	 */
	public void markExpiredUploadsResultUnknown()
	{
		final Instant exportedBefore = SystemTime.asInstant().minus(getUploadAwaitingWindow());
		for (final I_CT_Send expired : sendRepository.getUploadsWithoutResponseSince(exportedBefore))
		{
			try
			{
				markFile(expired, resultUnknown());
			}
			catch (final RuntimeException ex)
			{
				log.error("Failed to mark CT_Send_ID={} as result unknown; continuing", expired.getCT_Send_ID(), ex);
			}
		}
	}

	/**
	 * The lock covers exactly the file of the final send: the plannings and return pickups of its snapshot ({@link CTDeliveryPlanningRepository#getPlanningsOfFile},
	 * {@link ReturnPickupRepository#getPickupsOfFile}), even if an overlapping
	 * send of the run re-keyed them meanwhile; not a planning only another send carried.
	 */
	private void lockFinallySentRun(final I_CT_Send finalSend)
	{
		final List<I_M_Delivery_Planning> plannings = planningRepository.getPlanningsOfFile(finalSend);
		final CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> schedules = masterDataLoader.getShipmentSchedulesByIds(
				plannings.stream().map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()));
		for (final I_M_Delivery_Planning planning : plannings)
		{
			if (!planning.isCT_FinalSent())
			{
				planning.setIsCT_FinalSent(true);
				planningRepository.save(planning);
			}

			final I_M_ShipmentSchedule schedule = schedules.getOrNull(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()));
			if (schedule != null && !schedule.isDeliveryDataLocked())
			{
				schedule.setIsDeliveryDataLocked(true);
				shipmentScheduleBL.save(schedule);
			}
		}

		// the pickups of the file: only those still sent with the run (not cancelled or reported by CT meanwhile)
		final List<I_M_ReturnPickup> pickups = returnPickupRepository.getPickupsOfFile(finalSend);
		if (!pickups.isEmpty())
		{
			final CTRun run = CTRun.ofSend(finalSend);
			pickups.forEach(pickup -> returnPickupRepository.markFinallySent(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID()), run));
		}

		// set by the first successful final send only
		final I_M_Tour_Instance tourInstance = tourInstanceRepository.getById(TourInstanceId.ofRepoId(finalSend.getM_Tour_Instance_ID()));
		if (tourInstance.getCT_FinalSentAt() == null)
		{
			tourInstance.setCT_FinalSentAt(SystemTime.asTimestamp());
			tourInstanceRepository.save(tourInstance);
		}
	}

	/** @return {@code true} if a send's upload still awaits its answer (within {@link #getUploadAwaitingWindow()}) */
	public boolean isUploadAwaitingResponse()
	{
		return sendRepository.hasUploadAwaitingResponse(SystemTime.asInstant().minus(getUploadAwaitingWindow()));
	}

	/** How long an upload awaits its answer: the read timeout of the endpoint (900 s without one) plus a margin. */
	private Duration getUploadAwaitingWindow()
	{
		return exportInvoker.getUploadResponseTimeout().orElse(DEFAULT_UPLOAD_RESPONSE_TIMEOUT).plus(UPLOAD_RESPONSE_MARGIN);
	}
}
