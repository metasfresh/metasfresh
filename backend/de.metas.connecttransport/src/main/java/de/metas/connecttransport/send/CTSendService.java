package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.lock.api.ILock;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Executes one due Connect-Transport send: creates the {@code CT_Send}, writes the stop lifecycle onto the delivery
 * plannings, then starts the scripted export.
 * <p>
 * The snapshot is written in one transaction of its own that commits <b>before</b> the export is invoked, so that the outbound
 * process ({@code CT_Send_OutboundJSON}) reads committed data. The outcome of the export (process instance, failure) is stored in a
 * second transaction.
 * <p>
 * One upload file per time slot: the runs due in one slot are sent by {@link #sendInOneFile}, one {@code CT_Send} per run (each created in a
 * transaction of its own under its own run's lock, so no transaction holds two run locks), all linked by {@code CT_FileSend_ID} to the
 * first send of the file, which is the only one exported; its file carries the stops of every send of the file. The upload result
 * ({@link #markFileSuccess}, {@link #markFileError}) applies to every send of the file, each in its own transaction under its own run's lock.
 * A manual send (send final now, re-upload) is a file of its own.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTSendService
{
	public static final AdMessageKey MSG_ExportFailed = AdMessageKey.of("de.metas.connecttransport.ExportFailed");
	/**
	 * How long an upload is awaited when the endpoint has no read timeout of its own: an import of Connect-Transport takes up to 900 s. The HTTP
	 * client then uses its own timeouts (camel-http 4.10 defaults: no response timeout, a socket timeout of 3 minutes for blocking I/O); a client that gives up earlier
	 * reports a timeout, which marks the send result unknown right away. This window only bounds the wait when neither an answer nor a failure
	 * arrives (e.g. the integration service is down). Set the endpoint's read timeout to 900 s so the client waits as long as the import takes.
	 */
	static final Duration DEFAULT_UPLOAD_RESPONSE_TIMEOUT = Duration.ofSeconds(900);
	/** The time after the read timeout for the answer to be applied. */
	static final Duration UPLOAD_RESPONSE_MARGIN = Duration.ofSeconds(60);

	/** A manual send is refused while an upload still awaits the answer of Connect-Transport: it takes one file at a time. */
	public static final AdMessageKey MSG_UploadAwaitsResponse = AdMessageKey.of("de.metas.connecttransport.UploadAwaitsResponse");

	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IMsgBL msgBL = Services.get(IMsgBL.class);

	@NonNull private final CTScheduleSelector scheduleSelector;
	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTExportInvoker exportInvoker;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTStopJsonMapper stopJsonMapper;
	@NonNull private final CTFinalSends finalSends;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTMasterDataLoader masterDataLoader;
	@NonNull private final CTSendRepository sendRepository;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final PickingJobRepository pickingJobRepository;
	@NonNull private final CTStopBuilder stopBuilder;
	@NonNull private final CTUploadLock uploadLock;

	/** Sends the given run in an upload file of its own (send final now, tests). */
	public CTSendResult send(@NonNull final CTDueSend dueSend)
	{
		return sendInOwnFile(dueSend, false);
	}

	/**
	 * Re-uploads a finally sent run in an upload file of its own: a final send that ignores the lock and carries every open order of the run
	 * except those that left it.
	 *
	 * @throws AdempiereException if the run has no successful final send yet, or once picking started for one of its finally sent orders
	 *                            (both checked under the run's lock)
	 */
	public CTSendResult reUpload(@NonNull final CTDueSend dueSend)
	{
		Check.assume(dueSend.isFinal(), "a re-upload is a final send: {}", dueSend);
		return sendInOwnFile(dueSend, true);
	}

	/**
	 * Sends the runs due in one time slot in one upload file: one {@code CT_Send} per run (run date and tour type), the first one created is
	 * the file's send. Several due sends of the same run (e.g. of two shippers with different slot settings) are sent once: as the final send
	 * if one of them is final, else as the first one. A run whose send cannot be created is logged and counted; the other runs still go into
	 * the file. Nothing is exported if no send was created (all superseded or failed), nor if the file has no data rows (see {@link #exportFile}).
	 */
	public CTFileSendResult sendInOneFile(@NonNull final List<CTDueSend> dueSends)
	{
		// Connect-Transport takes the next file only after the response to the previous one. Nothing is created here, so the due sends are
		// still due, and are sent by the next tick that finds no upload awaiting its answer.
		return underUploadLock(
				() -> skipDueSends(dueSends),
				() -> sendInOneFileUnderUploadLock(dueSends));
	}

	private static CTFileSendResult skipDueSends(@NonNull final List<CTDueSend> dueSends)
	{
		log.info("Skipping the due sends {}: an upload is being sent or still awaits the response of Connect-Transport", dueSends);
		return new CTFileSendResult(0, 0);
	}

	private CTFileSendResult sendInOneFileUnderUploadLock(@NonNull final List<CTDueSend> dueSends)
	{
		CTSendId fileSendId = null;
		int sendCount = 0;
		int failedCount = 0;
		for (final CTDueSend dueSend : oneDueSendPerRun(dueSends))
		{
			final CTSendId fileSendIdSoFar = fileSendId;
			try
			{
				final CTSendResult result = trxManager.callInNewTrx(() -> createSend(dueSend, false, fileSendIdSoFar));
				if (result.isSuperseded())
				{
					continue;
				}
				sendCount++;
				if (fileSendId == null)
				{
					fileSendId = result.getSendId();
				}
			}
			catch (final CTRunDeliveryDateTakenException ex)
			{
				failedCount++;
				notifyRunDeliveryDateTaken(ex, dueSend);
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to create the send of {}; the other runs of the slot still go into the file", dueSend, ex);
			}
		}

		if (fileSendId != null)
		{
			exportFile(fileSendId);
		}
		return new CTFileSendResult(sendCount, failedCount);
	}

	/**
	 * @return one due send per run (run date and tour type), in the order the runs first occur: the first final one of the run, else its first one
	 */
	private static ImmutableList<CTDueSend> oneDueSendPerRun(final List<CTDueSend> dueSends)
	{
		final Map<RunKey, CTDueSend> byRun = new LinkedHashMap<>();
		for (final CTDueSend dueSend : dueSends)
		{
			final RunKey run = new RunKey(dueSend.getRunDate(), dueSend.getTourType());
			final CTDueSend kept = byRun.get(run);
			if (kept == null || (dueSend.isFinal() && !kept.isFinal()))
			{
				byRun.put(run, dueSend);
			}
		}
		return ImmutableList.copyOf(byRun.values());
	}

	@Value
	private static class RunKey
	{
		@NonNull LocalDate runDate;
		@NonNull CTTourType tourType;
	}

	/**
	 * Builds the upload file the given send is part of: the stops of every send of the file, in send order, each built from that send's own
	 * snapshot and run ({@link #getStopsJson}). A planning whose schedule is left out of the file (nothing to deliver when the file is built)
	 * is removed from its send's snapshot and the send's {@code CT_StopCount} is set to the stops actually in the file, in a transaction of its
	 * own: the success of a final send then marks and locks exactly what was in the file, and the left-out schedule stays open for a later run.
	 */
	public List<JsonCTStop> getFileStopsJson(@NonNull final CTSendId ctSendId)
	{
		final List<JsonCTStop> stops = new ArrayList<>();
		for (final CTSendId sendIdOfFile : sendRepository.getSendIdsOfFile(sendRepository.getById(ctSendId)))
		{
			stops.addAll(toJson(sendIdOfFile, buildStopsOfFile(sendIdOfFile)));
		}
		return stops;
	}

	/**
	 * Builds the stops of every send of the file as {@link #getFileStopsJson} does (removing the left-out schedules from the snapshots), without
	 * mapping them.
	 *
	 * @return the number of stops in the file; 0: the file has no data rows
	 */
	private int prepareFile(@NonNull final CTSendId fileSendId)
	{
		int stopCount = 0;
		for (final CTSendId sendIdOfFile : sendRepository.getSendIdsOfFile(sendRepository.getById(fileSendId)))
		{
			stopCount += buildStopsOfFile(sendIdOfFile).size();
		}
		return stopCount;
	}

	/** @return the stops of the given send that go into its file; the schedules left out are removed from the send's snapshot */
	private List<CTStop> buildStopsOfFile(@NonNull final CTSendId sendIdOfFile)
	{
		final SendStops sendStops = buildStops(sendIdOfFile);
		if (!sendStops.getLeftOutScheduleIds().isEmpty())
		{
			trxManager.runInNewTrx(() -> removeFromSnapshot(sendIdOfFile, sendStops.getLeftOutScheduleIds(), sendStops.getStops().size()));
		}
		return sendStops.getStops();
	}

	/**
	 * Under the run's lock: removes the left-out plannings from the send's snapshot, sets the send's stop count to the stops in its file, and
	 * takes the left-out plannings this send keyed off the run (as {@link #clearDroppedStops} does for the next send), so no stop key of the run
	 * stays on them after a final send. If the send has no stop left, its run is not in the file: the orders CT keeps are notified.
	 */
	private void removeFromSnapshot(final CTSendId ctSendId, final Set<ShipmentScheduleId> scheduleIds, final int stopCountInFile)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		lockRunOf(send);
		sendRepository.refresh(send);
		final ImmutableList<I_M_Delivery_Planning> leftOut = planningRepository.getPlanningsOfFile(send).stream()
				.filter(planning -> scheduleIds.contains(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID())))
				.collect(ImmutableList.toImmutableList());
		sendRepository.deleteSnapshotLines(send, leftOut.stream().map(planning -> DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())).collect(ImmutableList.toImmutableList()));
		leftOut.stream()
				// not if a later send of the run keyed it meanwhile; never a delivered or finally sent planning
				.filter(planning -> planning.getCT_Send_ID() == send.getCT_Send_ID())
				.filter(planning -> !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()) && !planning.isCT_FinalSent())
				.forEach(this::clearStop);
		send.setCT_StopCount(stopCountInFile);
		sendRepository.save(send);

		if (stopCountInFile == 0)
		{
			notifyOrdersRemainingInCT(send, toDueSend(send));
		}
	}

	private CTSendResult sendInOwnFile(@NonNull final CTDueSend dueSend, final boolean isReUpload)
	{
		return underUploadLock(
				() -> {
					throw new AdempiereException(MSG_UploadAwaitsResponse);
				},
				() -> sendInOwnFileUnderUploadLock(dueSend, isReUpload));
	}

	private CTSendResult sendInOwnFileUnderUploadLock(@NonNull final CTDueSend dueSend, final boolean isReUpload)
	{
		final CTSendResult result;
		try
		{
			result = trxManager.callInNewTrx(() -> createSend(dueSend, isReUpload, null));
		}
		catch (final CTRunDeliveryDateTakenException ex)
		{
			notifyRunDeliveryDateTaken(ex, dueSend);
			throw ex;
		}
		if (!result.isSuperseded())
		{
			exportFile(Check.assumeNotNull(result.getSendId(), "a not superseded send has an id: {}", result));
		}
		return result;
	}

	/**
	 * Runs the given upload under the upload lock: Connect-Transport takes the next file only after the response to the previous one.
	 *
	 * @param whenBusy what to do instead if another caller holds the lock or an upload still awaits its response
	 */
	private <T> T underUploadLock(@NonNull final Supplier<T> whenBusy, @NonNull final Supplier<T> upload)
	{
		markExpiredUploadsResultUnknown();
		// without a configured export there is no endpoint to lock (and nothing is uploaded)
		final ExternalSystemEndpointId endpointId = exportInvoker.getUploadEndpointId().orElse(null);
		final ILock lock = endpointId != null ? uploadLock.tryLock(endpointId).orElse(null) : null;
		try
		{
			final boolean isLockedByAnother = endpointId != null && lock == null;
			return isLockedByAnother || isUploadAwaitingResponse() ? whenBusy.get() : upload.get();
		}
		finally
		{
			unlock(lock);
		}
	}

	private static void unlock(@Nullable final ILock lock)
	{
		if (lock != null)
		{
			lock.unlockAll();
		}
	}

	private boolean isUploadAwaitingResponse()
	{
		return sendRepository.hasUploadAwaitingResponse(SystemTime.asInstant().minus(getUploadAwaitingWindow()));
	}

	/** How long an upload awaits its answer: the read timeout of the endpoint (900 s without one) plus a margin. */
	private Duration getUploadAwaitingWindow()
	{
		return exportInvoker.getUploadResponseTimeout().orElse(DEFAULT_UPLOAD_RESPONSE_TIMEOUT).plus(UPLOAD_RESPONSE_MARGIN);
	}

	private void notifyRunDeliveryDateTaken(final CTRunDeliveryDateTakenException ex, final CTDueSend dueSend)
	{
		// in a transaction of its own: a notification goes out on commit, and the caller's transaction (a process) rolls back when rethrown
		trxManager.runInNewTrx(() -> notifier.notifyRunDeliveryDateTaken(ex.getRun(), ex.getOtherRun(), dueSend.getSlotStart()));
	}

	/** Exports the file of the given file send and stores the outcome on every send of the file. */
	private void exportFile(@NonNull final CTSendId fileSendId)
	{
		// CT rejects a file without data rows: such a file is not uploaded. There is nothing to deliver to CT, so every send of the file is
		// marked succeeded right away; a final send then still counts as its run's final send (CT_FinalSentAt, no deadline notice).
		final int stopCountOfFile;
		try
		{
			stopCountOfFile = prepareFile(fileSendId);
		}
		catch (final Exception ex)
		{
			// the file is built here as the export builds it: a failure is an export failure (error status, notice, retry of a final send)
			log.warn("Building the file of CT_Send_ID={} failed", fileSendId.getRepoId(), ex);
			final String errorMsg = CoalesceUtil.coalesceNotNull(StringUtils.trimBlankToNull(ex.getMessage()), () -> msgBL.getMsg(Env.getCtx(), MSG_ExportFailed));
			exportInvoker.recordExportFailed(fileSendId, errorMsg);
			markFileError(sendRepository.getById(fileSendId), errorMsg);
			return;
		}
		if (stopCountOfFile == 0)
		{
			exportInvoker.recordNotExported(fileSendId);
			markFileSuccess(sendRepository.getById(fileSendId));
			return;
		}

		final CTExportOutcome outcome = invokeExport(fileSendId);
		final ImmutableList<CTSendId> sendIdsOfFile = sendRepository.getSendIdsOfFile(sendRepository.getById(fileSendId));
		trxManager.runInNewTrx(() -> sendIdsOfFile.forEach(sendId -> applyOutcome(sendId, outcome)));
		if (outcome.isFailed())
		{
			// marked in transactions of their own, so the E status is durable even if the surrounding process aborts later
			markFileError(
					sendRepository.getById(fileSendId),
					CoalesceUtil.coalesceNotNull(outcome.getErrorMsg(), () -> msgBL.getMsg(Env.getCtx(), MSG_ExportFailed)));
		}
	}

	private CTExportOutcome invokeExport(final CTSendId ctSendId)
	{
		try
		{
			return exportInvoker.export(ctSendId);
		}
		catch (final Exception ex)
		{
			log.warn("Export of CT_Send_ID={} failed", ctSendId.getRepoId(), ex);
			return CTExportOutcome.failed(null, ex.getMessage());
		}
	}

	/**
	 * Applies the failure answer of an upload to every send of its file, by the class of the outcome ({@link CTUploadOutcome}): partly imported -> sent
	 * ({@code S}, the run is locked); no answer in time -> result unknown ({@code U}); rejected for good (an HTTP 4xx other than 408 and 429, or any
	 * rejection that arrived after the result was declared unknown) -> {@code R}, not retried; rejected (any other status), transport error or a plain message (SFTP, file building) -> errored ({@code E}, retried). The dispatcher is notified once for the file
	 * (naming its first marked send).
	 * <p>
	 * Only a pending send ({@code P}) is marked: the same failure can be reported twice (synchronously and by the
	 * external-system error callback), and a late error must not undo a success. The one exception is a real answer (partly imported or rejected) that
	 * arrives after the send was marked result unknown ({@code U}): it is applied and the dispatcher is told that a late answer came
	 * ({@link CTNotifier#notifyUploadLateAnswer}); a repeated "no answer" or a transport error leaves {@code U} alone. Like {@link #markFileSuccess}, each send's status is re-read
	 * under its run's lock in a transaction of its own, so an error that races the success callback of the same send sees the committed success.
	 * The notice goes out after those transactions committed. A send that cannot be marked does not stop the others of the file; the first such
	 * failure is rethrown after the notice, the further ones are attached to it as suppressed.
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
						.lateAnswerDetail(outcome.describeFailedSteps())
						.notice(marked -> notifier.notifyUploadPartlyImported(marked.get(0), outcome))
						.build());
				return;
			case UNKNOWN:
				markFile(sendOfFile, resultUnknown());
				return;
			case REJECTED_FINAL:
				// nothing imported and a retry cannot change that (HTTP 4xx other than 408 and 429): status R, not retried (CTFinalSends)
				markFile(sendOfFile, rejection(outcome)
						.status(CTSendStatus.REJECTED)
						.notice(marked -> notifier.notifyUploadRejected(marked.get(0), outcome))
						.build());
				return;
			case REJECTED_RETRY:
				// nothing imported, and a retry can help: failed, retried at every tick; the dispatcher is told about a failure that repeats once, not at every retry
				markFile(sendOfFile, rejection(outcome)
						.status(CTSendStatus.ERROR)
						.notice(marked -> notifyRejectedUnlessRepeated(marked.get(0), sendOfFile, outcome))
						.build());
				return;
			default:
				// transport error, or a plain message (SFTP, file building): failed, retried
				markFile(sendOfFile, FileResult.builder()
						.status(CTSendStatus.ERROR)
						// an upload without any response has a readable reason; a plain message is kept as it is
						.errorMsg(CoalesceUtil.coalesceNotNull(outcome.getReason(), errorMessage))
						.notice(marked -> notifier.notifyUploadFailed(marked.get(0)))
						.build());
		}
	}

	/** A failure that is no upload failure (SFTP delivery, building the file): failed and retried, the message is kept as it is */
	public void markFileError(@NonNull final I_CT_Send sendOfFile, @NonNull final String errorMessage)
	{
		markFileError(sendOfFile, ExternalSystemInvocationError.ofMessage(errorMessage));
	}

	private void notifyRejectedUnlessRepeated(@NonNull final I_CT_Send markedSend, @NonNull final I_CT_Send sendOfFile, @NonNull final CTUploadOutcome outcome)
	{
		if (!sendRepository.hasEarlierFailedSendWithMessage(sendOfFile, outcome.toStoredMessage()))
		{
			notifier.notifyUploadRejected(markedSend, outcome);
		}
	}

	private static FileResult.FileResultBuilder rejection(@NonNull final CTUploadOutcome outcome)
	{
		return FileResult.builder()
				.errorMsg(outcome.toStoredMessage())
				.lateAnswer(CTLateAnswer.REJECTED_RUN_LOCKED)
				.lateAnswerDetail(outcome.describeRejection());
	}

	private FileResult resultUnknown()
	{
		return FileResult.builder()
				.status(CTSendStatus.RESULT_UNKNOWN)
				.notice(marked -> notifier.notifyUploadResultUnknown(marked.get(0)))
				.build();
	}

	/** A final send that was imported is reported once per file */
	private void notifyFinalImportedOnce(@NonNull final List<I_CT_Send> markedSends)
	{
		markedSends.stream()
				.filter(I_CT_Send::isCT_Final)
				.findFirst()
				.ifPresent(notifier::notifyFinalImported);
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
		@Nullable String lateAnswerDetail;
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
		final List<I_CT_Send> markedSends = new ArrayList<>();
		final Set<CTSendId> lateSendIds = new LinkedHashSet<>();
		final RuntimeException failure = forEachSendOfFile(sendOfFile,
				ctSendId -> Optional.ofNullable(markSend(ctSendId, result, lateSendIds)).ifPresent(markedSends::add));

		sendRepository.refresh(sendOfFile);
		noticeOfMarkedSends(markedSends, lateSendIds, result);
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

	/**
	 * Only a pending send ({@code P}) is acted upon: the callback can arrive twice, and a late answer must not undo an error or a success. A send
	 * declared result unknown ({@code U}) also takes a real answer ({@code FileResult#isAnswer()}); it is then reported in {@code lateSendIds}.
	 *
	 * @return the send if it is now marked, else {@code null}
	 */
	@Nullable
	private I_CT_Send markSend(
			@NonNull final CTSendId ctSendId,
			@NonNull final FileResult result,
			@NonNull final Set<CTSendId> lateSendIds)
	{
		// own transaction: the status and the lock of a final send are durable and succeed or fail together;
		// a failure is logged by forEachSendOfFile (the external-system dispatcher only logs listener exceptions)
		return trxManager.callInNewTrx(() -> markSendInTrx(ctSendId, result, lateSendIds));
	}

	@Nullable
	private I_CT_Send markSendInTrx(
			@NonNull final CTSendId ctSendId,
			@NonNull final FileResult result,
			@NonNull final Set<CTSendId> lateSendIds)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		// same lock order as the send transaction (tour instance first), so overlapping sends of a run cannot deadlock
		lockRunOf(send);
		sendRepository.refresh(send);
		if (!isPendingOrAwaitingLateAnswer(send, result.isAnswer()))
		{
			log.debug("CT_Send_ID={} is not pending (status={}): ignoring the upload result", ctSendId.getRepoId(), send.getCT_SendStatus());
			return null;
		}

		final boolean isLate = CTSendStatus.ofCode(send.getCT_SendStatus()).isResultUnknown();
		if (isLate)
		{
			lateSendIds.add(ctSendId);
		}
		if (result.getStatus().isFailed())
		{
			storeFailed(send, result, isLate);
		}
		else
		{
			storeSent(send, result);
		}
		return send;
	}

	private void storeFailed(@NonNull final I_CT_Send send, @NonNull final FileResult result, final boolean isLate)
	{
		// a late rejection is never retried (whatever its class): a final send already locked the run as sent when it was declared unknown
		send.setCT_SendStatus((isLate ? CTSendStatus.REJECTED : result.getStatus()).getCode());
		send.setErrorMsg(result.getErrorMsg());
		sendRepository.save(send);
	}

	/**
	 * Marks the send as sent ({@code S} or {@code U}). A <b>final</b> send additionally locks the run: its plannings get {@code IsCT_FinalSent = Y},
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
		}
	}

	/** A pending send takes its answer; so does a send declared result unknown ({@code U}) when a real answer arrives late */
	private static boolean isPendingOrAwaitingLateAnswer(@NonNull final I_CT_Send send, final boolean isLateAnswer)
	{
		final CTSendStatus status = CTSendStatus.ofCode(send.getCT_SendStatus());
		return status.isPending() || (isLateAnswer && status.isResultUnknown());
	}

	/** A late answer has a notice of its own (once per file); the other marked sends get the regular one */
	private void noticeOfMarkedSends(
			@NonNull final List<I_CT_Send> markedSends,
			@NonNull final Set<CTSendId> lateSendIds,
			@NonNull final FileResult result)
	{
		final List<I_CT_Send> regular = new ArrayList<>();
		// the noticed late send is the first final one (its run is locked), else the first late one, like the regular notice of markFileSuccess
		I_CT_Send noticedLate = null;
		for (final I_CT_Send send : markedSends)
		{
			if (!lateSendIds.contains(CTSendId.ofRepoId(send.getCT_Send_ID())))
			{
				regular.add(send);
			}
			else if (noticedLate == null || (send.isCT_Final() && !noticedLate.isCT_Final()))
			{
				noticedLate = send;
			}
		}
		if (!regular.isEmpty())
		{
			result.getNotice().accept(regular);
		}
		final CTLateAnswer lateAnswer = result.getLateAnswer();
		if (noticedLate != null && lateAnswer != null)
		{
			notifier.notifyUploadLateAnswer(noticedLate, resolveLateAnswer(lateAnswer, noticedLate), result.getLateAnswerDetail());
		}
	}

	/** A late rejection reads differently for a final send (the run is locked as sent) and an hourly one (nothing is locked) */
	private static CTLateAnswer resolveLateAnswer(@NonNull final CTLateAnswer answer, @NonNull final I_CT_Send send)
	{
		if (answer == CTLateAnswer.REJECTED_RUN_LOCKED && !send.isCT_Final())
		{
			return CTLateAnswer.REJECTED_NOT_LOCKED;
		}
		return answer;
	}

	private void lockRunOf(final I_CT_Send send)
	{
		runLock.lockById(TourInstanceId.ofRepoId(send.getM_Tour_Instance_ID()));
	}

	/**
	 * Marks every send of the upload file of the given send as succeeded, see {@link #markSend}; one after the other, in send order. A send
	 * that cannot be marked (it stays pending) does not stop the others of the file; the first such failure is rethrown afterwards. A final send
	 * that was imported notifies the dispatcher once per file.
	 */
	public void markFileSuccess(@NonNull final I_CT_Send sendOfFile)
	{
		markFile(sendOfFile, FileResult.builder()
				.status(CTSendStatus.SENT)
				.lateAnswer(CTLateAnswer.IMPORTED)
				.notice(this::notifyFinalImportedOnce)
				.build());
	}

	/**
	 * A send whose upload got no answer within the read timeout (plus a margin, {@link #getUploadAwaitingWindow()}) is a result-unknown send ({@code U}):
	 * it counts as sent and locks the run, is not retried, and the dispatcher checks the state of the orders in Connect-Transport. A real answer that arrives later is still applied ({@link #markFileError}, {@link #markFileSuccess}). Called at every scheduler tick
	 * and before a send; safe to call concurrently (only a pending send is marked).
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
	 * The lock covers exactly the file of the final send: the plannings of its snapshot ({@link CTDeliveryPlanningRepository#getPlanningsOfFile}), even if an overlapping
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

		// set by the first successful final send only
		final I_M_Tour_Instance tourInstance = tourInstanceRepository.getById(TourInstanceId.ofRepoId(finalSend.getM_Tour_Instance_ID()));
		if (tourInstance.getCT_FinalSentAt() == null)
		{
			tourInstance.setCT_FinalSentAt(SystemTime.asTimestamp());
			tourInstanceRepository.save(tourInstance);
		}
	}

	/**
	 * Called under the run's lock. Once picking started for an order of the run (a picking job line exists for one of its finally sent schedules),
	 * the warehouse works on the run's last file: the run is not re-uploaded any more.
	 *
	 * @throws AdempiereException {@link CTFinalSendNow#MSG_ReUploadPickingStarted} with the document numbers of those orders
	 */
	private void assertNoPickingStarted(final CTDueSend dueSend)
	{
		final ImmutableList<ShipmentScheduleId> finallySentScheduleIds = planningRepository.getFinallySentScheduleIds(dueSend.getRunDate(), dueSend.getTourType());
		final List<ShipmentScheduleId> scheduleIdsInPicking = ImmutableList.copyOf(pickingJobRepository.retrieveScheduleIdsWithPickingJobLine(finallySentScheduleIds));
		if (!scheduleIdsInPicking.isEmpty())
		{
			throw new AdempiereException(CTFinalSendNow.MSG_ReUploadPickingStarted, String.join(", ", getOrderDocumentNos(scheduleIdsInPicking)));
		}
	}

	private void applyOutcome(final CTSendId ctSendId, final CTExportOutcome outcome)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		final PInstanceId pInstanceId = outcome.getPInstanceId();
		if (pInstanceId != null)
		{
			send.setAD_PInstance_ID(pInstanceId.getRepoId());
			// from now on the upload awaits the answer of Connect-Transport
			send.setCT_ExportedAt(SystemTime.asTimestamp());
		}
		sendRepository.save(send);
	}

	// ------------------------------------------------------------------ the send transaction

	/**
	 * @param fileSendId the send of the upload file this send goes into; {@code null}: this send starts a file of its own and is the one exported
	 */
	private CTSendResult createSend(final CTDueSend dueSend, final boolean isReUpload, @Nullable final CTSendId fileSendId)
	{
		final I_M_Tour_Instance tourInstance = tourInstanceRepository.getOrCreateByRun(dueSend.getRun());

		// One send of a run at a time: the due check ran outside this transaction, so an hourly send that was due when the
		// scheduler looked may only start now, after "send final now" committed. Such a send must not take the plannings away from the final send.
		runLock.lock(tourInstance);
		if (!dueSend.isFinal() && finalSends.exists(dueSend.getRun()))
		{
			log.info("Skipping the hourly send of run {} / {}: the run already has its final send", dueSend.getRunDate(), dueSend.getTourType());
			return CTSendResult.superseded();
		}
		// same for a final send: "send final now" passed its check while the first final send was still pending; if that one succeeded
		// meanwhile, the run is finally sent and only the re-upload sends again (this send would carry only the orders entered since)
		if (dueSend.isFinal() && !isReUpload && tourInstance.getCT_FinalSentAt() != null)
		{
			log.info("Skipping the final send of run {} / {}: the run was finally sent meanwhile", dueSend.getRunDate(), dueSend.getTourType());
			return CTSendResult.superseded();
		}

		if (isReUpload && tourInstance.getCT_FinalSentAt() == null)
		{
			throw new AdempiereException(CTFinalSendNow.MSG_ReUploadNotAllowed);
		}
		if (isReUpload)
		{
			assertNoPickingStarted(dueSend);
		}

		final CTSelection selection = isReUpload ? selectForReUpload(dueSend) : scheduleSelector.select(dueSend);

		// only the final send reports; hourly sends see the same selection but must not notify
		if (dueSend.isFinal() && !selection.getOnToursOfBothTourTypes().isEmpty())
		{
			notifier.notifyOnToursOfBothTourTypes(dueSend, getOrderDocumentNos(selection.getOnToursOfBothTourTypes()));
		}
		if (dueSend.isFinal() && !selection.getUnsupportedTourFrequency().isEmpty())
		{
			notifier.notifyOnTourWithUnsupportedFrequency(dueSend, getOrderDocumentNos(selection.getUnsupportedTourFrequency()));
		}
		if (dueSend.isFinal() && !selection.getWarehouseWithoutPlaceId().isEmpty())
		{
			notifier.notifyWarehouseWithoutPlaceId(dueSend, getOrderDocumentNos(selection.getWarehouseWithoutPlaceId()));
		}
		if (dueSend.isFinal() && !selection.getWithoutTourType().isEmpty())
		{
			notifier.notifyWithoutTourType(dueSend, getOrderDocumentNos(selection.getWithoutTourType()));
		}

		final List<CTStop> builtStops = stopBuilder.build(selection.getSelected());
		// CT does not truncate: a stop with a longer name or address would not be created there (and its earlier version deleted), so it is
		// left out here, neither keyed nor in the snapshot (thus never locked), and stays open for a later send once the master data is fixed
		final CTStopJsonMapper.StopsOverLimit overLimit = stopJsonMapper.getStopsOverLimit(builtStops);
		if (dueSend.isFinal() && !overLimit.getNameTooLong().isEmpty())
		{
			notifier.notifyNameTooLong(dueSend, getOrderDocumentNos(getScheduleIds(overLimit.getNameTooLong())), CTStopJsonMapper.MAX_NAME_LENGTH);
		}
		if (dueSend.isFinal() && !overLimit.getAddressTooLong().isEmpty())
		{
			notifier.notifyAddressTooLong(dueSend, getOrderDocumentNos(getScheduleIds(overLimit.getAddressTooLong())), CTStopJsonMapper.MAX_ADDRESS_LENGTH);
		}
		final List<CTStop> stops = builtStops.stream().filter(stop -> !overLimit.contains(stop)).collect(ImmutableList.toImmutableList());
		// not held back, but the dispatcher is told: the place ID of such a stop is the customer number only
		if (dueSend.isFinal())
		{
			final List<String> withoutPostal = stopJsonMapper.describeStopsWithoutPostal(stops);
			if (!withoutPostal.isEmpty())
			{
				notifier.notifyPostalMissing(dueSend, withoutPostal);
			}
		}

		final I_CT_Send send = sendRepository.createPending(tourInstance, dueSend, stops.size(), fileSendId);
		final CTSendId sendId = CTSendId.ofRepoId(send.getCT_Send_ID());
		if (stops.isEmpty())
		{
			notifyOrdersRemainingInCT(send, dueSend);
		}

		final Set<DeliveryPlanningId> keyedPlanningIds = writeStops(stops, dueSend, sendId);
		clearDroppedStops(dueSend, keyedPlanningIds);
		// the snapshot of this send, under the run's lock: the export runs after this transaction committed, and a later send of the run may
		// re-key the plannings by then; the file and the lock of a successful final send are derived from it
		sendRepository.saveSnapshot(send, keyedPlanningIds);

		if (fileSendId == null)
		{
			// only the file's send is exported
			exportInvoker.recordPending(sendId);
		}

		return new CTSendResult(sendId, selection);
	}

	private static ImmutableList<ShipmentScheduleId> getScheduleIds(final List<CTStop> stops)
	{
		return stops.stream()
				.flatMap(stop -> stop.getItems().stream())
				.map(CTStopItem::getShipmentScheduleId)
				.distinct()
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * Called for a send of the run whose file has no stop of the run: one file per time slot, so the run's TOUR_NAME is not in the file, and CT
	 * removes a missing order only if its tour is in the file. So CT keeps the orders of the last file of the run it received, i.e. of the
	 * run's latest succeeded send before this one; if that send had stops, the dispatcher is told to remove those orders by hand (except those
	 * CT reported delivered). If it had none, or an empty send of the run came after it (whatever its upload status), they were
	 * reported then: each run is reported once per time it becomes empty. An
	 * order whose sends never reached CT (upload failed) is in no succeeded send, so it is not reported.
	 */
	private void notifyOrdersRemainingInCT(@NonNull final I_CT_Send emptySend, @NonNull final CTDueSend run)
	{
		final I_CT_Send lastFileInCT = sendRepository.getLatestSucceededBefore(emptySend).orElse(null);
		if (lastFileInCT == null || lastFileInCT.getCT_StopCount() <= 0)
		{
			return;
		}
		// an empty send of the run since then (e.g. one whose shared file failed to upload) already reported these orders
		if (sendRepository.hasEmptySendBetween(lastFileInCT, emptySend))
		{
			return;
		}
		final ImmutableList<ShipmentScheduleId> remainingInCT = planningRepository.getPlanningsOfSnapshot(lastFileInCT).stream()
				.filter(planning -> !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()))
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());
		if (!remainingInCT.isEmpty())
		{
			notifier.notifyOrdersRemainInCT(run, getOrderDocumentNos(remainingInCT));
		}
	}

	private List<String> getOrderDocumentNos(final List<ShipmentScheduleId> shipmentScheduleIds)
	{
		final Set<OrderId> orderIds = new LinkedHashSet<>();
		for (final I_M_ShipmentSchedule schedule : shipmentScheduleBL.getByIds(ImmutableSet.copyOf(shipmentScheduleIds)).values())
		{
			final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
			if (orderId != null)
			{
				orderIds.add(orderId);
			}
		}

		final Set<String> documentNos = new LinkedHashSet<>();
		for (final I_C_Order order : orderDAO.getByIds(orderIds))
		{
			documentNos.add(order.getDocumentNo());
		}
		return new ArrayList<>(documentNos);
	}

	/**
	 * The file of a re-upload: the run's still open finally sent orders with what is available for delivery now (ignoring the lock) plus every
	 * order now due for the run, deduplicated
	 * by shipment schedule, without the orders that left this run and those CT reported delivered.
	 */
	private CTSelection selectForReUpload(final CTDueSend dueSend)
	{
		final Map<ShipmentScheduleId, CTScheduleLine> lines = new LinkedHashMap<>();
		final Set<ShipmentScheduleId> warehouseWithoutPlaceId = new LinkedHashSet<>();

		final ImmutableList<ShipmentScheduleId> finallySentScheduleIds = planningRepository.getFinallySentScheduleIds(dueSend.getRunDate(), dueSend.getTourType());

		final CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> finallySentSchedules = masterDataLoader.getShipmentSchedulesByIds(finallySentScheduleIds);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> finallySentCurrentPlannings = planningEnsurer.getCurrentPlannings(finallySentScheduleIds);
		final ImmutableList<ShipmentScheduleId> stillOpen = finallySentScheduleIds.stream()
				.filter(scheduleId -> isScheduleOpen(finallySentSchedules.getOrNull(scheduleId)))
				.filter(scheduleId -> isInReUpload(finallySentCurrentPlannings.get(scheduleId), dueSend))
				.collect(ImmutableList.toImmutableList());
		final ImmutableMap<ShipmentScheduleId, CTScheduleLine> stillOpenLines = scheduleSelector.getLines(stillOpen, dueSend);
		for (final ShipmentScheduleId scheduleId : stillOpen)
		{
			final CTScheduleLine line = stillOpenLines.get(scheduleId);
			if (line != null)
			{
				lines.putIfAbsent(scheduleId, line);
			}
			else
			{
				warehouseWithoutPlaceId.add(scheduleId);
			}
		}

		// the selector already skips finally sent and CT-delivered plannings and those that left this run
		final CTSelection due = scheduleSelector.select(dueSend);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> dueCurrentPlannings = planningEnsurer.getCurrentPlannings(
				due.getSelected().stream().map(CTScheduleLine::getShipmentScheduleId).collect(ImmutableList.toImmutableList()));
		due.getSelected().stream()
				.filter(line -> isInReUpload(dueCurrentPlannings.get(line.getShipmentScheduleId()), dueSend))
				.forEach(line -> lines.putIfAbsent(line.getShipmentScheduleId(), line));

		warehouseWithoutPlaceId.addAll(due.getWarehouseWithoutPlaceId());

		return new CTSelection(ImmutableList.copyOf(lines.values()), due.getOnToursOfBothTourTypes(), ImmutableList.copyOf(warehouseWithoutPlaceId), due.getWithoutTourType(), due.getUnsupportedTourFrequency());
	}

	/** Same criteria as the normal selection ({@link CTScheduleSelector}): not processed, not closed and a quantity available for delivery &gt; 0. */
	private boolean isScheduleOpen(@Nullable final I_M_ShipmentSchedule schedule)
	{
		if (schedule == null)
		{
			throw new AdempiereException("Shipment schedule of a finally sent planning not found");
		}
		return !schedule.isProcessed()
				&& !schedule.isClosed()
				&& scheduleSelector.computeQtyToDeliver(schedule).signum() > 0;
	}

	/**
	 * @param currentPlanning the current planning of the schedule, {@code null} if it has none
	 * @return {@code false} if the current planning was reported delivered by CT, or left this run (released, CT cancel / failure).
	 */
	private static boolean isInReUpload(@Nullable final I_M_Delivery_Planning currentPlanning, final CTDueSend dueSend)
	{
		if (currentPlanning == null)
		{
			return true;
		}

		if (CTPlanningStatus.isDeliveredCode(currentPlanning.getCT_Status()))
		{
			return false;
		}

		return !CTScheduleSelector.hasLeftRun(currentPlanning, dueSend);
	}

	// ------------------------------------------------------------------ stop lifecycle

	/** @return the ids of the plannings that carry a stop key after this send */
	private Set<DeliveryPlanningId> writeStops(final List<CTStop> stops, final CTDueSend dueSend, final CTSendId ctSendId)
	{
		final Timestamp runDate = TimeUtil.asTimestamp(dueSend.getRunDate());
		final Set<DeliveryPlanningId> keyedPlanningIds = new LinkedHashSet<>();

		// read once per send, inside the send transaction after the run's lock was taken (fresh state), not per stop item
		final ImmutableList<ShipmentScheduleId> scheduleIds = getScheduleIds(stops);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> plannings = planningEnsurer.ensureCurrentPlannings(scheduleIds);

		for (final CTStop stop : stops)
		{
			for (final CTStopItem item : stop.getItems())
			{
				final I_M_Delivery_Planning planning = plannings.get(item.getShipmentScheduleId());
				final DeliveryPlanningId planningId = DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID());

				// a planning sent for another run (or whose stop changed) starts without the status of the old one
				final boolean sentBefore = planning.getCT_StopKey() != null;
				final boolean sameStop = sentBefore
						&& stop.getKey().getAsString().equals(planning.getCT_StopKey())
						&& runDate.equals(planning.getCT_RunDate());
				// a delivered planning is never reset (same guard as clearDroppedStops)
				if (sentBefore && !sameStop && !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()))
				{
					planning.setCT_Status(null);
				}

				planning.setCT_StopKey(stop.getKey().getAsString());
				planning.setCT_RunDate(runDate);
				planning.setCT_DeliveryDate(TimeUtil.asTimestamp(stop.getDeliveryDate()));
				planning.setCT_TourType(stop.getTourType().getCode());
				planning.setCT_Send_ID(ctSendId.getRepoId());
				planning.setCT_ReEntryFromRunDate(null); // keyed again: whatever run it left before, it is in this one now
				if (StringUtils.trimBlankToNull(planning.getCT_Status()) == null)
				{
					planning.setCT_Status(CTPlanningStatus.WAITING_FOR_TOUR.getCode());
				}
				planningRepository.save(planning);
				keyedPlanningIds.add(planningId);
			}
		}
		return keyedPlanningIds;
	}

	/**
	 * Plannings of the same run date and tour type that carried a stop key before but are not in this snapshot lose all their
	 * CT stop fields. Delivered and finally sent plannings are never touched.
	 */
	private void clearDroppedStops(final CTDueSend dueSend, final Set<DeliveryPlanningId> keyedPlanningIds)
	{
		planningRepository.streamKeyedNotFinallySent(dueSend.getRunDate(), dueSend.getTourType())
				.filter(planning -> !keyedPlanningIds.contains(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())))
				.filter(planning -> !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()))
				.forEach(this::clearStop);
	}

	/** The planning leaves the run: it loses all its CT stop fields. */
	private void clearStop(@NonNull final I_M_Delivery_Planning planning)
	{
		planning.setCT_StopKey(null);
		planning.setCT_RunDate(null);
		planning.setCT_DeliveryDate(null);
		planning.setCT_TourType(null);
		planning.setCT_Send_ID(CTSendId.toRepoId(null));
		planning.setCT_Status(null);
		planningRepository.save(planning);
	}

	// ------------------------------------------------------------------ outbound JSON

	/**
	 * @return the stops of the file of the {@code CT_Send}: built from the plannings of its snapshot ({@link CTDeliveryPlanningRepository#getPlanningsOfFile}), so a
	 * later send of the same run that re-keys the plannings before this send's export runs does not shrink it; a schedule with nothing to deliver at export time is not in it
	 */
	public List<JsonCTStop> getStopsJson(@NonNull final CTSendId ctSendId)
	{
		return toJson(ctSendId, buildStops(ctSendId).getStops());
	}

	private List<JsonCTStop> toJson(@NonNull final CTSendId ctSendId, @NonNull final List<CTStop> stops)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		final I_M_Tour_Instance tourInstance = tourInstanceRepository.getById(TourInstanceId.ofRepoId(send.getM_Tour_Instance_ID()));
		return stopJsonMapper.toJson(stops, TourId.ofRepoId(tourInstance.getM_Tour_ID()));
	}

	private SendStops buildStops(@NonNull final CTSendId ctSendId)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		final CTDueSend dueSend = toDueSend(send);

		final ImmutableList<ShipmentScheduleId> scheduleIds = planningRepository.getScheduleIdsOfFile(send);
		// built from the current schedules: a schedule with nothing to deliver any more (e.g. after a recompute) is left out, as the selection would
		final ImmutableList<CTScheduleLine> lines = scheduleSelector.getLines(scheduleIds, dueSend).values().stream()
				.filter(line -> line.getQtyToDeliver().signum() > 0)
				.collect(ImmutableList.toImmutableList());
		final Set<ShipmentScheduleId> inFile = lines.stream().map(CTScheduleLine::getShipmentScheduleId).collect(ImmutableSet.toImmutableSet());

		return new SendStops(
				stopBuilder.build(lines),
				scheduleIds.stream().filter(scheduleId -> !inFile.contains(scheduleId)).collect(ImmutableSet.toImmutableSet()));
	}

	private static CTDueSend toDueSend(@NonNull final I_CT_Send send)
	{
		return CTDueSend.builder()
				.runDate(TimeUtil.asLocalDate(send.getCT_RunDate()))
				.deliveryDate(TimeUtil.asLocalDate(send.getDeliveryDate()))
				.tourType(CTTourType.ofCode(send.getCT_TourType()))
				.isFinal(send.isCT_Final())
				.slotStart(send.getCT_SlotStart() != null ? send.getCT_SlotStart().toInstant() : Instant.EPOCH)
				.build();
	}

	@Value
	private static class SendStops
	{
		@NonNull List<CTStop> stops;
		@NonNull ImmutableSet<ShipmentScheduleId> leftOutScheduleIds;
	}
}
