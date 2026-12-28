package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.send.CTDirection;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Attaches the proof-of-delivery PDF of a stop to every delivery planning of the stop, then applies the result of the stop that waited for it
 * ({@link CTPendingResultService#applyOfStop}). A PDF that arrives after its result was applied (the wait time passed) is attached all the same.
 * <ul>
 * <li>The file name is {@code A_}/{@code Z_} + key + {@code .pdf}. Only the customer-side file ({@code Z_} for a delivery, {@code A_} for a pickup) is the
 * proof of delivery; the other one is the confirmation of the depot leg: it is kept, tagged as such, and neither counts as a proof nor releases a waiting
 * result.</li>
 * <li>The stop is the key of the file name with its run date; a waiting result that names the file (the carrier encodes some characters of the place id in
 * the file name) gives the key instead. A name that is not in that format, an empty file and a stop without planning are written to {@code AD_Issue},
 * the file is not retried.</li>
 * <li>The plannings are read and the PDF attached under the lock of their run ({@link CTRunLock#readStopPlanningsUnderRunLocks}); the same file twice attaches once
 * ({@link CTPodAttachments}).</li>
 * <li>The proof of delivery is linked to the shipments of the stop as well ({@link CTShipmentAttachmentService}), so a PDF that arrives after its result
 * was applied, or a new PDF of a stop finished again, reaches the shipment.</li>
 * <li>A return pickup stop ({@code -P-} key): the customer-side PDF ({@code A_}) is the confirmation of the pickup, attached as its proof to the stop's
 * return pickups under the lock of their run; no result waits for it and it is linked to no shipment. The depot-side PDF is ignored without an issue; a
 * key without a return pickup is written to {@code AD_Issue}.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CTPodAttacherImpl implements CTPodAttacher
{
	private static final Pattern FILE_NAME = Pattern.compile("^([AZ])_(.+)\\.pdf$", Pattern.CASE_INSENSITIVE);

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final CTRunLock runLock;
	@NonNull private final CTPodAttachments podAttachments;
	@NonNull private final CTPendingResultService pendingResultService;
	@NonNull private final CTIssueReporter issueReporter;
	@NonNull private final CTShipmentAttachmentService shipmentAttachmentService;
	@NonNull private final ReturnPickupRepository returnPickupRepository;

	@Override
	public void attach(@NonNull final String fileName, @NonNull final byte[] content)
	{
		if (content.length == 0)
		{
			issueReporter.report(CTPodAttacherImpl.class, "proof of delivery " + fileName + " not attached: the file is empty");
			return;
		}
		final Matcher nameMatcher = FILE_NAME.matcher(fileName.trim());
		if (!nameMatcher.matches())
		{
			issueReporter.report(CTPodAttacherImpl.class, "proof of delivery " + fileName + " not attached: the file name is not A_/Z_ + a stop key + .pdf");
			return;
		}
		final String stopKey = getStopKey(fileName.trim(), nameMatcher.group(2));
		final CTStopKey.Parts keyParts = CTStopKey.isOwnFormat(stopKey) ? CTStopKey.parse(stopKey).orElse(null) : null;
		if (keyParts == null)
		{
			issueReporter.report(CTPodAttacherImpl.class, "proof of delivery " + fileName + " not attached: the file name does not hold a stop key");
			return;
		}

		final boolean isCustomerSide = keyParts.getDirection().isCustomerSide(nameMatcher.group(1));
		if (keyParts.getDirection() == CTDirection.PICKUP)
		{
			attachToReturnPickups(fileName, content, stopKey, keyParts, isCustomerSide);
			return;
		}
		final String docKind = isCustomerSide ? CTPodAttachments.DOC_POD : CTPodAttachments.DOC_DEPOT_POC;

		final boolean isAttachedToStop = trxManager.callInNewTrx(() -> {
			final List<I_M_Delivery_Planning> plannings = runLock.readStopPlanningsUnderRunLocks(keyParts.getRunDate(), stopKey);
			if (plannings.isEmpty())
			{
				issueReporter.report(CTPodAttacherImpl.class, "proof of delivery " + fileName + " for stop " + stopKey + " has no delivery planning");
				return false;
			}
			podAttachments.attach(plannings, CTPodAttachments.StopDocument.builder()
					.stopKey(stopKey)
					.fileName(fileName)
					.content(content)
					.docKind(docKind)
					.build());
			if (isCustomerSide)
			{
				shipmentAttachmentService.linkPodToShipments(plannings, stopKey);
			}
			return true;
		});

		if (!isCustomerSide)
		{
			log.debug("Connect-Transport file {} is the depot leg of stop {}: kept, not the proof of delivery", fileName, stopKey);
		}
		else if (isAttachedToStop)
		{
			// after the commit: a result that arrived meanwhile has its row committed too (it was written under the same run lock)
			pendingResultService.applyOfStop(stopKey);
		}
	}

	/**
	 * The customer-side PDF of a pickup stop is the confirmation of the pickup: attached to the stop's return pickups as their proof, under the lock of
	 * their run. Their result is applied without waiting for it. The depot-side PDF is the delivery of the goods at the depot: kept by the poller only.
	 */
	private void attachToReturnPickups(
			final String fileName,
			final byte[] content,
			final String stopKey,
			final CTStopKey.Parts keyParts,
			final boolean isCustomerSide)
	{
		if (!isCustomerSide)
		{
			log.debug("Connect-Transport file {} is the depot leg of pickup stop {}: kept, not the confirmation of the pickup", fileName, stopKey);
			return;
		}
		trxManager.runInNewTrx(() -> {
			final List<I_M_ReturnPickup> pickups = runLock.readPickupsUnderRunLocks(() -> returnPickupRepository.getByStopKey(keyParts.getRunDate(), stopKey));
			if (pickups.isEmpty())
			{
				issueReporter.report(CTPodAttacherImpl.class, "confirmation " + fileName + " for stop " + stopKey + " has no return pickup");
				return;
			}
			podAttachments.attach(pickups, CTPodAttachments.StopDocument.builder()
					.stopKey(stopKey)
					.fileName(fileName)
					.content(content)
					.docKind(CTPodAttachments.DOC_POD)
					.build());
		});
	}

	/** The key of the waiting result that names this file, else the one the file name holds */
	private String getStopKey(final String fileName, final String keyOfFileName)
	{
		return pendingResultService.getWaitingStopKeyByPdfFileName(fileName).orElse(keyOfFileName);
	}
}
