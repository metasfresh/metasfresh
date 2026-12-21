package de.metas.connecttransport.send;

import de.metas.connecttransport.notify.CTNotifier;
import de.metas.shipping.ShipperId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Notifies once per run when its final send has not succeeded before the deadline (order cut-off time + {@link CTRunCalendar#SYSCONFIG_FinalSendDeadlineMinutes}):
 * the run exists (its tour instance), has no {@code CT_FinalSentAt}, and the deadline has passed.
 * <p>
 * The deadline is the shipper's, so the notified runs are remembered per shipper, run date and tour type (tour instances themselves
 * carry no shipper). The scheduler calls this every 5 minutes. Per JVM, in memory (accepted limit, same as the
 * fetch-failed window of {@link CTNotifier}: a restart can notify a run once more).
 */
@Component
@RequiredArgsConstructor
public class CTFinalSendDeadlineMonitor
{
	private final Set<String> notifiedRuns = ConcurrentHashMap.newKeySet();

	@NonNull private final CTRunCalendar runCalendar;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

	public void notifyIfDeadlinePassed(@NonNull final ShipperId shipperId, @NonNull final Instant now)
	{
		final LocalDate runDate = runCalendar.getRunDate(now, shipperId);
		if (!runCalendar.isFinalSendDeadlinePassed(shipperId, runDate, now))
		{
			return;
		}

		for (final CTTourType tourType : CTTourType.values())
		{
			if (!tourInstanceRepository.hasInstanceWithoutFinalSend(runDate, tourType))
			{
				continue;
			}

			if (!notifiedRuns.add(shipperId.getRepoId() + "-" + runDate + "-" + tourType.getCode()))
			{
				continue; // already notified
			}

			notifier.notifyFinalSendDeadlinePassed(CTDueSend.builder()
					.runDate(runDate)
					.deliveryDate(runCalendar.getDeliveryDate(runDate, tourType))
					.tourType(tourType)
					.isFinal(true)
					.slotStart(now)
					.build());
		}
	}
}
