package de.metas.connecttransport.send.process;

import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTFinalSendDeadlineMonitor;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTSendService;
import de.metas.process.JavaProcess;
import de.metas.shipping.ShipperId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Shipper;

import java.time.Instant;
import java.util.List;

/**
 * Scheduled process (see {@code AD_Scheduler}, every 5 minutes): for every Connect-Transport shipper, sends whatever is due now.
 */
@Slf4j
public class CT_SendIfDue extends JavaProcess
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final CTRunCalendar runCalendar = SpringContextHolder.instance.getBean(CTRunCalendar.class);
	@NonNull private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);
	@NonNull private final CTFinalSendDeadlineMonitor deadlineMonitor = SpringContextHolder.instance.getBean(CTFinalSendDeadlineMonitor.class);

	@Override
	protected String doIt()
	{
		final Instant now = Instant.now();

		final List<ShipperId> shipperIds = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_IsCT_Enabled, true)
				.create()
				.listIds(ShipperId::ofRepoId);

		int sendCount = 0;
		int failedCount = 0;
		for (final ShipperId shipperId : shipperIds)
		{
			final List<CTDueSend> dueSends;
			try
			{
				dueSends = runCalendar.getDueSends(now, shipperId);
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to determine the due sends of shipperId={}; continuing with the next shipper", shipperId.getRepoId(), ex);
				continue;
			}

			try
			{
				deadlineMonitor.notifyIfDeadlinePassed(shipperId, now);
			}
			catch (final Exception ex)
			{
				failedCount++;
				log.error("Failed to check the final-send deadline of shipperId={}; continuing", shipperId.getRepoId(), ex);
			}

			for (final CTDueSend dueSend : dueSends)
			{
				try
				{
					if (!sendService.send(dueSend).isSuperseded())
					{
						sendCount++;
					}
				}
				catch (final Exception ex)
				{
					failedCount++;
					log.error("Failed to send shipperId={}, dueSend={}; continuing with the next send", shipperId.getRepoId(), dueSend, ex);
				}
			}
		}

		return "Shippers: " + shipperIds.size() + ", sends succeeded: " + sendCount + ", failed: " + failedCount;
	}
}
