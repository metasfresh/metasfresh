package de.metas.connecttransport.send.process;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.send.CTSendScheduler;
import de.metas.process.JavaProcess;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * Scheduled process (see {@code AD_Scheduler}, every 5 minutes): for every Connect-Transport shipper, sends whatever is due now
 * ({@link CTSendScheduler#sendDue}).
 */
public class CT_SendIfDue extends JavaProcess
{
	@NonNull private final CTSendScheduler sendScheduler = SpringContextHolder.instance.getBean(CTSendScheduler.class);

	@Override
	protected String doIt()
	{
		return sendScheduler.sendDue(SystemTime.asInstant()).getSummary();
	}
}
