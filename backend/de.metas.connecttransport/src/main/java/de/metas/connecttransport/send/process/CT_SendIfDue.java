package de.metas.connecttransport.send.process;

import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTSendService;
import de.metas.process.JavaProcess;
import de.metas.shipping.ShipperId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Shipper;

import java.time.Instant;
import java.util.List;

/**
 * Scheduled process (see {@code AD_Scheduler}, every 5 minutes): for every Connect-Transport shipper, sends whatever is due now.
 */
public class CT_SendIfDue extends JavaProcess
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final CTRunCalendar runCalendar = SpringContextHolder.instance.getBean(CTRunCalendar.class);
	@NonNull private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);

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
		for (final ShipperId shipperId : shipperIds)
		{
			for (final CTDueSend dueSend : runCalendar.getDueSends(now, shipperId))
			{
				sendService.send(dueSend);
				sendCount++;
			}
		}

		return "Shippers: " + shipperIds.size() + ", sends processed: " + sendCount;
	}
}
