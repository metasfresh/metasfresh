package de.metas.connecttransport.result;

import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.error.IErrorManager;
import de.metas.error.IssueCreateRequest;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Attaches the proof-of-delivery PDF of a stop to every delivery planning of the stop, then applies the result of the stop that waited for it
 * ({@link CTPendingResultService#applyOfStop}). A PDF that arrives after its result was applied (the wait time passed) is attached all the same.
 * <ul>
 * <li>The stop is the key in the file name ({@code A_}/{@code Z_} + key + {@code .pdf}), found with its run date like the stop of an event; a name that is not
 * in the key format and a stop without planning are written to {@code AD_Issue}, the file is not retried.</li>
 * <li>The plannings are read and the PDF attached under the lock of their run ({@link CTRunLock#readUnderRunLocks}); the same file twice attaches once
 * ({@link CTPodAttachments}).</li>
 * </ul>
 * Repository Tables: M_Delivery_Planning (read via CTDeliveryPlanningRepository), AD_AttachmentEntry (via AttachmentEntryService)
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CTPodAttacherImpl implements CTPodAttacher
{
	private static final Pattern FILE_NAME = Pattern.compile("^[AZ]_(.+)\\.pdf$", Pattern.CASE_INSENSITIVE);
	private static final int ISSUE_SUMMARY_MAX_LENGTH = 2000;

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IErrorManager errorManager = Services.get(IErrorManager.class);

	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTPodAttachments podAttachments;
	@NonNull private final CTPendingResultService pendingResultService;

	@Override
	public void attach(@NonNull final String fileName, @NonNull final byte[] content)
	{
		final String stopKey = getStopKeyOrNull(fileName);
		final CTStopKey.Parts keyParts = stopKey != null ? CTStopKey.parse(stopKey).orElse(null) : null;
		if (stopKey == null || keyParts == null)
		{
			reportIssue("proof of delivery " + fileName + " not attached: the file name is not " + "A_/Z_ + a stop key + .pdf");
			return;
		}

		final boolean isAttachedToStop = trxManager.callInNewTrx(() -> {
			final List<I_M_Delivery_Planning> plannings = runLock.readUnderRunLocks(
					() -> planningRepository.getByStopKey(keyParts.getRunDate(), stopKey),
					Function.identity());
			if (plannings.isEmpty())
			{
				reportIssue("proof of delivery " + fileName + " for stop " + stopKey + " has no delivery planning");
				return false;
			}
			podAttachments.attach(plannings, stopKey, fileName, content);
			return true;
		});

		if (isAttachedToStop)
		{
			// after the commit: a result that arrived meanwhile has its row committed too (it was written under the same run lock)
			pendingResultService.applyOfStop(stopKey);
		}
	}

	@Nullable
	private static String getStopKeyOrNull(final String fileName)
	{
		final Matcher matcher = FILE_NAME.matcher(fileName.trim());
		return matcher.matches() && CTStopKey.isOwnFormat(matcher.group(1)) ? matcher.group(1) : null;
	}

	private void reportIssue(final String text)
	{
		final String message = "Connect-Transport " + text;
		log.warn(message);
		try
		{
			errorManager.createIssue(IssueCreateRequest.builder()
					.summary(StringUtils.trunc(message, ISSUE_SUMMARY_MAX_LENGTH))
					.loggerName(CTPodAttacherImpl.class.getName())
					.build());
		}
		catch (final Exception ex)
		{
			log.warn("Failed creating the AD_Issue for: {}", message, ex);
		}
	}
}
