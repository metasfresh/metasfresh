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
 * Notifies once per run date and tour type when no active Connect-Transport run tour is configured for the tour type (sysconfig
 * {@link CTTourInstanceRepository#SYSCONFIG_RunTourId_Night} / {@link CTTourInstanceRepository#SYSCONFIG_RunTourId_Day}): such runs are not
 * sent, and the send only logs an error at every tick. Only for a shipper that is scheduled (has an order cut-off time).
 * <p>
 * The scheduler calls this every 5 minutes. Per JVM, in memory (accepted limit, same as {@link CTFinalSendDeadlineMonitor}: a restart can
 * notify once more on the same day).
 */
@Component
@RequiredArgsConstructor
public class CTRunTourConfigMonitor
{
	private final Set<String> notifiedRunDays = ConcurrentHashMap.newKeySet();

	@NonNull private final CTRunCalendar runCalendar;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

	public void notifyIfRunTourNotConfigured(@NonNull final ShipperId shipperId, @NonNull final Instant now)
	{
		if (!runCalendar.isScheduled(shipperId))
		{
			return; // nothing is due for this shipper: reported by CTUnscheduledShipperMonitor
		}

		final LocalDate runDate = runCalendar.getRunDate(now, shipperId);
		for (final CTTourType tourType : CTTourType.values())
		{
			if (tourInstanceRepository.isRunTourConfigured(tourType))
			{
				continue;
			}
			if (!notifiedRunDays.add(runDate + "-" + tourType.getCode()))
			{
				continue; // already notified today
			}
			notifier.notifyRunTourNotConfigured(tourType, CTTourInstanceRepository.getRunTourSysConfigName(tourType));
		}
	}
}
