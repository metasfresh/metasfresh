package de.metas.connecttransport.send;

import de.metas.connecttransport.notify.CTNotifier;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.IQuery;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Notifies once per run when its final send has not succeeded before the deadline ({@code cut-off + CT_FinalSendDeadlineMin}):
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
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final Set<String> notifiedRuns = ConcurrentHashMap.newKeySet();

	@NonNull private final CTRunCalendar runCalendar;
	@NonNull private final CTNotifier notifier;

	public void notifyIfDeadlinePassed(@NonNull final ShipperId shipperId, @NonNull final Instant now)
	{
		final LocalDate runDate = runCalendar.getRunDate(now, shipperId);
		if (!runCalendar.isFinalSendDeadlinePassed(shipperId, runDate, now))
		{
			return;
		}

		for (final CTTourType tourType : CTTourType.values())
		{
			if (!hasRunWithoutFinalSend(runDate, tourType))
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

	private boolean hasRunWithoutFinalSend(final LocalDate runDate, final CTTourType tourType)
	{
		final IQuery<I_M_Tour> toursOfType = queryBL.createQueryBuilder(I_M_Tour.class)
				.addEqualsFilter(I_M_Tour.COLUMNNAME_CT_TourType, tourType.getCode())
				.create();
		return queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, TimeUtil.asTimestamp(runDate)) // keyed by the run date (D21)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_CT_FinalSentAt, null)
				.addInSubQueryFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, I_M_Tour.COLUMNNAME_M_Tour_ID, toursOfType)
				.create()
				.anyMatch();
	}
}
