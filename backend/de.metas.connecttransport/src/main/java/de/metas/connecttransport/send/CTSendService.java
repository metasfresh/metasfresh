package de.metas.connecttransport.send;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupMarkSentRequest;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupSendRule;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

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
 * ({@link CTUploadResultService}) applies to every send of the file, each in its own transaction under its own run's lock.
 * A manual send (send final now, re-upload) is a file of its own.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTSendService
{
	public static final AdMessageKey MSG_ExportFailed = AdMessageKey.of("de.metas.connecttransport.ExportFailed");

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
	@NonNull private final CTPickingStartedChecker pickingStartedChecker;
	@NonNull private final CTStopBuilder stopBuilder;
	@NonNull private final CTUploadLock uploadLock;
	@NonNull private final CTUploadResultService uploadResults;
	@NonNull private final CTRunTours runTours;
	@NonNull private final CTPickupSelector pickupSelector;
	@NonNull private final ReturnPickupRepository returnPickupRepository;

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

	/** @return the stops of the given send that go into its file; the schedules left out, and the pickups that went with them, are removed from the send's snapshot */
	private List<CTStop> buildStopsOfFile(@NonNull final CTSendId sendIdOfFile)
	{
		final SendStops sendStops = buildStops(sendIdOfFile);
		if (!sendStops.getLeftOutScheduleIds().isEmpty() || !sendStops.getLeftOutPickupIds().isEmpty())
		{
			trxManager.runInNewTrx(() -> removeFromSnapshot(sendIdOfFile, sendStops.getLeftOutScheduleIds(), sendStops.getLeftOutPickupIds(), sendStops.getStops().size()));
		}
		return sendStops.getStops();
	}

	/**
	 * Under the run's lock: removes the left-out plannings from the send's snapshot, sets the send's stop count to the stops in its file, and
	 * takes the left-out plannings this send keyed off the run (as {@link #clearDroppedStops} does for the next send), so no stop key of the run
	 * stays on them after a final send; the left-out pickups likewise go back to open. If the send has no stop left, its run is not in the file:
	 * the orders CT keeps are notified.
	 */
	private void removeFromSnapshot(final CTSendId ctSendId, final Set<ShipmentScheduleId> scheduleIds, final Set<ReturnPickupId> pickupIds, final int stopCountInFile)
	{
		final I_CT_Send send = sendRepository.getById(ctSendId);
		runLock.lockRunOf(send);
		sendRepository.refresh(send);
		final ImmutableList<I_M_Delivery_Planning> leftOut = planningRepository.getPlanningsOfFile(send).stream()
				.filter(planning -> scheduleIds.contains(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID())))
				.collect(ImmutableList.toImmutableList());
		sendRepository.deleteSnapshotLines(send, leftOut.stream().map(planning -> DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())).collect(ImmutableList.toImmutableList()));
		clearStops(leftOut.stream()
				// not if a later send of the run keyed it meanwhile; never a delivered or finally sent planning
				.filter(planning -> planning.getCT_Send_ID() == send.getCT_Send_ID())
				.filter(planning -> !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()) && !planning.isCT_FinalSent()));
		// the same for the pickups that went with a left-out delivery
		sendRepository.deleteSnapshotLinesOfPickups(send, pickupIds);
		// not if a later send of the run keyed it meanwhile; a finally sent pickup only if this (final) send carried it
		final CTRun run = toDueSend(send).getRun();
		pickupIds.forEach(pickupId -> {
			if (!returnPickupRepository.leaveRun(pickupId, run, ctSendId) && send.isCT_Final())
			{
				// a finally sent pickup the re-upload carried
				returnPickupRepository.leaveFinallySentRun(pickupId, run, ctSendId);
			}
		});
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
			final CTSendId sendId = Check.assumeNotNull(result.getSendId(), "a not superseded send has an id: {}", result);
			if (dueSend.isFinal())
			{
				// "send final now" and the re-upload are sends of their own: a rejection they get is told even if an earlier final send of the
				// run was rejected with the same HTTP status
				notifier.forgetRetriedRejectionsOfFinalSend(sendRepository.getById(sendId));
			}
			exportFile(sendId);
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
		uploadResults.markExpiredUploadsResultUnknown();
		// without a configured export there is no endpoint to lock (and nothing is uploaded)
		final ExternalSystemEndpointId endpointId = exportInvoker.getUploadEndpointId().orElse(null);
		final ILock lock = endpointId != null ? uploadLock.tryLock(endpointId).orElse(null) : null;
		try
		{
			final boolean isLockedByAnother = endpointId != null && lock == null;
			return isLockedByAnother || uploadResults.isUploadAwaitingResponse() ? whenBusy.get() : upload.get();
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


	private void notifyRunDeliveryDateTaken(final CTRunDeliveryDateTakenException ex, final CTDueSend dueSend)
	{
		// in a transaction of its own: a notification goes out on commit, and the caller's transaction (a process) rolls back when rethrown
		trxManager.runInNewTrx(() -> notifier.notifyRunDeliveryDateTaken(ex.getRun(), ex.getOtherRun(), dueSend.getSlotStart()));
	}

	/** Exports the file of the given file send and stores the outcome on every send of the file. */
	private void exportFile(@NonNull final CTSendId fileSendId)
	{
		// CT rejects a file without data rows: such a file is not uploaded. There is nothing to deliver to CT, so every send of the file is
		// marked sent right away; a final send then still counts as its run's final send (CT_FinalSentAt, no deadline notice), but nothing
		// was imported, so the dispatcher gets no "final send imported" notice.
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
			uploadResults.markFileError(sendRepository.getById(fileSendId), errorMsg);
			return;
		}
		if (stopCountOfFile == 0)
		{
			exportInvoker.recordNotExported(fileSendId);
			uploadResults.markFileNotUploaded(sendRepository.getById(fileSendId));
			return;
		}

		final CTExportOutcome outcome = invokeExport(fileSendId);
		final ImmutableList<CTSendId> sendIdsOfFile = sendRepository.getSendIdsOfFile(sendRepository.getById(fileSendId));
		trxManager.runInNewTrx(() -> sendIdsOfFile.forEach(sendId -> applyOutcome(sendId, outcome)));
		if (outcome.isFailed())
		{
			// marked in transactions of their own, so the E status is durable even if the surrounding process aborts later
			uploadResults.markFileError(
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
	 * Called under the run's lock. Once picking started for an order of the run (a picking job line exists for one of its finally sent schedules),
	 * the warehouse works on the run's last file: the run is not re-uploaded any more.
	 *
	 * @throws AdempiereException {@link CTFinalSendNow#MSG_ReUploadPickingStarted} with the document numbers of those orders
	 */
	private void assertNoPickingStarted(final CTDueSend dueSend)
	{
		final ImmutableList<ShipmentScheduleId> finallySentScheduleIds = planningRepository.getFinallySentScheduleIds(dueSend.getRunDate(), dueSend.getTourType());
		final List<ShipmentScheduleId> scheduleIdsInPicking = ImmutableList.copyOf(pickingStartedChecker.getScheduleIdsInPicking(finallySentScheduleIds));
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
		final CTStopJsonMapper.StopsCheck stopsCheck = stopJsonMapper.checkStops(builtStops);
		final CTStopJsonMapper.StopsOverLimit overLimit = stopsCheck.getOverLimit();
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
		if (dueSend.isFinal() && !stopsCheck.getAddressesWithoutPostal().isEmpty())
		{
			notifier.notifyPostalMissing(dueSend, stopsCheck.getAddressesWithoutPostal());
		}

		// return pickups go only with a delivery stop of this send to their address; one changed since it was read is left out.
		// The re-upload carries the run's finally sent pickups as they are (key and final flag), as it does the finally sent orders.
		// If the address is delivered from another depot now, the pickup goes with that depot, as the order does.
		final List<CTScheduleLine> carriedFinallySent = isReUpload ? carryFinallySentPickups(dueSend, stops) : ImmutableList.of();
		final List<CTScheduleLine> pickupLines = Stream.concat(
						carriedFinallySent.stream(),
						pickupSelector.select(dueSend, stops).stream()
								.filter(line -> returnPickupRepository.markSent(
										ReturnPickupMarkSentRequest.builder()
												.returnPickupId(line.getItemRef().getReturnPickupIdNotNull())
												.updatedAsRead(Check.assumeNotNull(line.getPickupUpdatedAsRead(), "a pickup line carries the Updated it was read with: {}", line))
												.stopKey(CTStopBuilder.keyOf(line))
												.run(dueSend.getRun())
												.build(),
										stored -> ReturnPickupSendRule.isSendable(stored, dueSend.getRun()))))
				.collect(ImmutableList.toImmutableList());
		final List<CTStop> allStops = ImmutableList.<CTStop>builder().addAll(stops).addAll(stopBuilder.build(pickupLines)).build();

		final I_CT_Send send = sendRepository.createPending(tourInstance, dueSend, allStops.size(), fileSendId);
		final CTSendId sendId = CTSendId.ofRepoId(send.getCT_Send_ID());
		if (allStops.isEmpty())
		{
			notifyOrdersRemainingInCT(send, dueSend);
		}

		final Map<DeliveryPlanningId, CTStopKey> stopKeysByPlanningId = writeStops(stops, dueSend, sendId);
		final Set<DeliveryPlanningId> keyedPlanningIds = stopKeysByPlanningId.keySet();
		clearDroppedStops(dueSend, keyedPlanningIds);
		final Map<ReturnPickupId, CTStopKey> stopKeysByPickupId = writePickupStops(pickupLines, sendId);
		clearDroppedPickups(dueSend, stopKeysByPickupId.keySet(), isReUpload);
		// the snapshot of this send, under the run's lock: the export runs after this transaction committed, and a later send of the run may
		// re-key the plannings by then; the file and the lock of a successful final send are derived from it
		sendRepository.saveSnapshot(send, stopKeysByPlanningId);
		sendRepository.saveSnapshotOfPickups(send, stopKeysByPickupId);

		if (fileSendId == null)
		{
			// only the file's send is exported
			exportInvoker.recordPending(sendId);
		}

		return new CTSendResult(sendId, selection);
	}

	/** @return the shipment schedules of the stops' order line items; return pickup items have none */
	@VisibleForTesting
	static ImmutableList<ShipmentScheduleId> getScheduleIds(final List<CTStop> stops)
	{
		return stops.stream()
				.flatMap(stop -> stop.getItems().stream())
				.filter(item -> !item.getItemRef().isPickup())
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

	/** @return the stop key the send issued, per planning that carries it after this send */
	private Map<DeliveryPlanningId, CTStopKey> writeStops(final List<CTStop> stops, final CTDueSend dueSend, final CTSendId ctSendId)
	{
		final Timestamp runDate = TimeUtil.asTimestamp(dueSend.getRunDate());
		final Map<DeliveryPlanningId, CTStopKey> stopKeysByPlanningId = new LinkedHashMap<>();

		// read once per send, inside the send transaction after the run's lock was taken (fresh state), not per stop item
		final ImmutableList<ShipmentScheduleId> scheduleIds = getScheduleIds(stops);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> plannings = planningEnsurer.ensureCurrentPlannings(scheduleIds);

		final Set<CTTourId> leftTourIds = new HashSet<>();
		for (final CTStop stop : stops)
		{
			for (final CTStopItem item : stop.getItems())
			{
				if (item.getItemRef().isPickup())
				{
					continue; // a return pickup has no delivery planning
				}
				final I_M_Delivery_Planning planning = plannings.get(item.getShipmentScheduleId());
				final DeliveryPlanningId planningId = DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID());

				// a planning sent for another run (or whose stop changed) starts without the status of the old one
				final boolean sentBefore = planning.getCT_StopKey() != null;
				final boolean sameStop = sentBefore
						&& stop.getKey().getAsString().equals(planning.getCT_StopKey())
						&& runDate.equals(planning.getCT_RunDate());
				// a delivered planning is never reset (same guard as clearDroppedStops); the others leave the tour of their old stop
				if (sentBefore && !sameStop && !CTPlanningStatus.isDeliveredCode(planning.getCT_Status()))
				{
					planning.setCT_Status(null);
					CTRunTours.leaveTour(planning, leftTourIds);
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
				stopKeysByPlanningId.put(planningId, stop.getKey());
			}
		}
		runTours.deactivateToursWithoutStopInRun(leftTourIds);
		return stopKeysByPlanningId;
	}

	/**
	 * Plannings of the same run date and tour type that carried a stop key before but are not in this snapshot lose all their
	 * CT stop fields. Delivered and finally sent plannings are never touched.
	 */
	private void clearDroppedStops(final CTDueSend dueSend, final Set<DeliveryPlanningId> keyedPlanningIds)
	{
		clearStops(planningRepository.streamKeyedNotFinallySent(dueSend.getRunDate(), dueSend.getTourType())
				.filter(planning -> !keyedPlanningIds.contains(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())))
				.filter(planning -> !CTPlanningStatus.isDeliveredCode(planning.getCT_Status())));
	}

	/** @return the lines of the run's active finally sent pickups whose address has a delivery stop in the re-upload; a changed key is stored first */
	private List<CTScheduleLine> carryFinallySentPickups(final CTDueSend dueSend, final List<CTStop> deliveryStops)
	{
		final List<I_M_ReturnPickup> finallySent = returnPickupRepository.getFinallySentOfRun(dueSend.getRunDate(), dueSend.getTourType()).stream()
				.filter(I_M_ReturnPickup::isActive)
				.collect(ImmutableList.toImmutableList());
		final Map<Integer, String> storedKeyByPickupId = finallySent.stream()
				.collect(ImmutableMap.toImmutableMap(I_M_ReturnPickup::getM_ReturnPickup_ID, I_M_ReturnPickup::getCT_StopKey));
		return pickupSelector.getLinesForReUpload(finallySent, dueSend, deliveryStops).stream()
				.filter(line -> {
					final ReturnPickupId pickupId = line.getItemRef().getReturnPickupIdNotNull();
					final CTStopKey key = CTStopBuilder.keyOf(line);
					return key.getAsString().equalsIgnoreCase(storedKeyByPickupId.get(pickupId.getRepoId()))
							|| returnPickupRepository.reKeyFinallySent(pickupId, dueSend.getRun(), key);
				})
				.collect(ImmutableList.toImmutableList());
	}

	/** @return the stop key of each sent pickup; the pickups remember this send (on the row {@code markSent} wrote, not on the selector's copy) */
	private Map<ReturnPickupId, CTStopKey> writePickupStops(final List<CTScheduleLine> sentPickupLines, final CTSendId ctSendId)
	{
		final Map<ReturnPickupId, CTStopKey> stopKeysByPickupId = new LinkedHashMap<>();
		for (final CTScheduleLine line : sentPickupLines)
		{
			final ReturnPickupId pickupId = line.getItemRef().getReturnPickupIdNotNull();
			returnPickupRepository.setSendId(pickupId, ctSendId);
			stopKeysByPickupId.put(pickupId, CTStopBuilder.keyOf(line));
		}
		return stopKeysByPickupId;
	}

	/**
	 * Sent pickups of the same run that are not in this send (their address has no delivery in it any more, or they changed since they were read)
	 * leave the run: back to open, so a later delivery to their address takes them. Finally sent pickups leave it only with the re-upload.
	 */
	private void clearDroppedPickups(final CTDueSend dueSend, final Set<ReturnPickupId> sentPickupIds, final boolean isReUpload)
	{
		if (isReUpload)
		{
			returnPickupRepository.getFinallySentOfRun(dueSend.getRunDate(), dueSend.getTourType()).stream()
					.map(pickup -> ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID()))
					.filter(pickupId -> !sentPickupIds.contains(pickupId))
					.forEach(pickupId -> returnPickupRepository.leaveFinallySentRun(pickupId, dueSend.getRun(), null));
		}

		final ImmutableList<I_M_ReturnPickup> dropped;
		try (final Stream<I_M_ReturnPickup> keyed = returnPickupRepository.streamSentNotFinallySent(dueSend.getRunDate(), dueSend.getTourType()))
		{
			dropped = keyed.filter(pickup -> !sentPickupIds.contains(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID())))
					.collect(ImmutableList.toImmutableList());
		}
		dropped.forEach(pickup -> returnPickupRepository.leaveRun(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID()), dueSend.getRun(), null));
	}

	/** The plannings leave the run: they lose all their CT stop fields and their tour; a tour left without a stop is deactivated. */
	private void clearStops(@NonNull final Stream<I_M_Delivery_Planning> plannings)
	{
		final Set<CTTourId> leftTourIds = new HashSet<>();
		plannings.forEach(planning -> {
			planning.setCT_StopKey(null);
			planning.setCT_RunDate(null);
			planning.setCT_DeliveryDate(null);
			planning.setCT_TourType(null);
			planning.setCT_Send_ID(CTSendId.toRepoId(null));
			planning.setCT_Status(null);
			CTRunTours.leaveTour(planning, leftTourIds);
			planningRepository.save(planning);
		});
		runTours.deactivateToursWithoutStopInRun(leftTourIds);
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
		final List<CTStop> deliveryStops = stopBuilder.build(lines);

		// the pickups of the snapshot go with a delivery to their address that is still in the file
		final List<I_M_ReturnPickup> pickupsOfSnapshot = returnPickupRepository.getPickupsOfFile(send);
		final List<CTScheduleLine> pickupLines = pickupSelector.getLinesOfFile(pickupsOfSnapshot, dueSend, deliveryStops);
		final Set<ReturnPickupId> pickupsInFile = pickupLines.stream().map(line -> line.getItemRef().getReturnPickupIdNotNull()).collect(ImmutableSet.toImmutableSet());

		return new SendStops(
				ImmutableList.<CTStop>builder().addAll(deliveryStops).addAll(stopBuilder.build(pickupLines)).build(),
				scheduleIds.stream().filter(scheduleId -> !inFile.contains(scheduleId)).collect(ImmutableSet.toImmutableSet()),
				pickupsOfSnapshot.stream()
						.map(pickup -> ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID()))
						.filter(pickupId -> !pickupsInFile.contains(pickupId))
						.collect(ImmutableSet.toImmutableSet()));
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
		@NonNull ImmutableSet<ReturnPickupId> leftOutPickupIds;
	}
}
