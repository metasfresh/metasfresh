package de.metas.connecttransport.result;

import com.fasterxml.jackson.core.JsonProcessingException;
import de.metas.JsonObjectMapperHolder;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * Applies the results that waited for their proof of delivery: when the PDF arrived ({@link #applyOfStop}), or when it did not come within
 * {@value #SYSCONFIG_PodWaitMinutes} minutes ({@link #applyDue}, run by the scheduler process {@code CT_ApplyPendingResults}).
 * <p>
 * Applying is idempotent ({@link CTEventApplier}); a row is marked processed after its event was applied, so a failure in between applies it again, which
 * changes nothing.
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

	/** Applies the open results of the stop: its PDF arrived. */
	public void applyOfStop(@NonNull final String stopKey)
	{
		for (final I_CT_PendingResult row : repository.getOpenByStopKey(stopKey))
		{
			apply(row);
		}
	}

	/**
	 * Applies the open results that waited for the configured time. One that cannot be applied does not keep the others back.
	 *
	 * @return the number of results applied
	 * @throws AdempiereException after all were tried, if some failed (they stay open and are tried again at the next run)
	 */
	public int applyDue()
	{
		final int waitMinutes = Math.max(0, sysConfigBL.getIntValue(SYSCONFIG_PodWaitMinutes, DEFAULT_PodWaitMinutes));
		final Timestamp receivedAtOrBefore = new Timestamp(SystemTime.millis() - waitMinutes * 60_000L);

		int applied = 0;
		final List<Exception> failures = new ArrayList<>();
		for (final I_CT_PendingResult row : repository.getOpenReceivedAtOrBefore(receivedAtOrBefore))
		{
			try
			{
				apply(row);
				applied++;
			}
			catch (final Exception ex)
			{
				log.warn("Failed applying the pending Connect-Transport result {} of stop {}", row.getCT_PendingResult_ID(), row.getCT_StopKey(), ex);
				failures.add(ex);
			}
		}

		if (!failures.isEmpty())
		{
			throw new AdempiereException(failures.size() + " pending Connect-Transport results could not be applied (" + applied + " were): " + failures.get(0).getMessage(), failures.get(0));
		}
		return applied;
	}

	private void apply(final I_CT_PendingResult row)
	{
		applier.applyWithoutWaitingForPod(toEvent(row));
		repository.markProcessed(row);
	}

	@NonNull
	public static String toPayload(@NonNull final JsonCTEvent event)
	{
		try
		{
			return JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(event);
		}
		catch (final JsonProcessingException ex)
		{
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}

	@NonNull
	private static JsonCTEvent toEvent(final I_CT_PendingResult row)
	{
		try
		{
			return JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(row.getEventPayload(), JsonCTEvent.class);
		}
		catch (final JsonProcessingException ex)
		{
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}
}
