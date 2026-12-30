package de.metas.connecttransport.result;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.util.Services;
import de.metas.util.collections.IteratorUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;

/**
 * Applies the results that waited for their proof of delivery: when the PDF arrived ({@link #applyOfStop}), or when it did not come within
 * {@value #SYSCONFIG_PodWaitMinutes} minutes ({@link #applyDue}, run by the scheduler process {@code CT_ApplyPendingResults}).
 * <p>
 * Applying is idempotent ({@link CTEventApplier}); a row is marked processed after its event was applied, so a failure in between applies it again, which
 * changes nothing. A row that cannot be applied stays open and is tried again at the next run; the process reports it as an error (the run's
 * {@code AD_PInstance} and {@code AD_Issue}); nothing else shows a waiting row.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CTPendingResultService
{
	public static final String SYSCONFIG_PodWaitMinutes = "de.metas.connecttransport.PodWaitMinutes";
	private static final int DEFAULT_PodWaitMinutes = 30;

	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	@NonNull private final CTPendingResultRepository repository;
	@NonNull private final CTEventApplier applier;

	/** @return the key of the stop whose waiting result named this PDF file (the carrier encodes some characters of the place id in the file name) */
	@NonNull
	public Optional<String> getWaitingStopKeyByPdfFileName(@NonNull final String pdfFileName)
	{
		return repository.getOpenByPdfFileName(pdfFileName).stream()
				.map(I_CT_PendingResult::getCT_StopKey)
				.findFirst();
	}

	/** Applies the open results of the stop: its PDF arrived. */
	public void applyOfStop(@NonNull final String stopKey)
	{
		repository.getOpenByStopKey(stopKey).forEach(this::apply);
	}

	/**
	 * Applies the open results that waited for the configured time. One that cannot be applied does not keep the others back.
	 *
	 * @return the number of results applied
	 * @throws AdempiereException after all were tried, if some failed (they stay open)
	 */
	public int applyDue()
	{
		final int waitMinutes = Math.max(0, sysConfigBL.getIntValue(SYSCONFIG_PodWaitMinutes, DEFAULT_PodWaitMinutes));
		final Timestamp receivedAtOrBefore = new Timestamp(SystemTime.millis() - waitMinutes * 60_000L);

		int applied = 0;
		final List<Exception> failures = new ArrayList<>();
		final Iterator<I_CT_PendingResult> dueRows = repository.iterateOpenReceivedAtOrBefore(receivedAtOrBefore);
		try
		{
			while (dueRows.hasNext())
			{
				final I_CT_PendingResult row = dueRows.next();
				if (row.isProcessed())
				{
					continue; // processed after the snapshot of the due rows, by its PDF, by a cancel or by a newer tour_assigned
				}
				try
				{
					apply(row);
					applied++;
				}
				catch (final Exception ex)
				{
					log.warn("Failed applying the pending Connect-Transport result {}", row.getCT_PendingResult_ID(), ex);
					failures.add(ex);
				}
			}
		}
		finally
		{
			IteratorUtils.close(dueRows);
		}

		if (!failures.isEmpty())
		{
			throw new AdempiereException(failures.size() + " pending Connect-Transport results could not be applied (" + applied + " were): " + failures.get(0).getMessage(), failures.get(0));
		}
		return applied;
	}

	private void apply(final I_CT_PendingResult row)
	{
		applier.applyWithoutWaitingForPod(CTEventJson.fromJson(row.getEventPayload()));
		repository.markProcessed(row);
	}
}
