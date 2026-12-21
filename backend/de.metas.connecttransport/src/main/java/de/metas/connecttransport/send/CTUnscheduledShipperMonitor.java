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
 * Notifies once per run date when a Connect-Transport shipper has no {@code OrderCutOffTime}: such a shipper is not scheduled, so its orders
 * are not transmitted; without this notice it would be skipped silently.
 * <p>
 * The scheduler calls this every 5 minutes. Per JVM, in memory (accepted limit, same as {@link CTFinalSendDeadlineMonitor}: a restart can
 * notify a shipper once more on the same day).
 */
@Component
@RequiredArgsConstructor
public class CTUnscheduledShipperMonitor
{
	private final Set<String> notifiedShipperDays = ConcurrentHashMap.newKeySet();

	@NonNull private final CTRunCalendar runCalendar;
	@NonNull private final CTNotifier notifier;
	@NonNull private final CTMasterDataRepository masterDataRepository;

	public void notifyIfNotScheduled(@NonNull final ShipperId shipperId, @NonNull final Instant now)
	{
		if (runCalendar.isScheduled(shipperId))
		{
			return;
		}

		final LocalDate runDate = runCalendar.getRunDate(now, shipperId);
		if (!notifiedShipperDays.add(shipperId.getRepoId() + "-" + runDate))
		{
			return; // already notified today
		}

		notifier.notifyShipperWithoutOrderCutOffTime(masterDataRepository.getShipperOutOfTrx(shipperId).getName());
	}
}
