package de.metas.connecttransport.result.process;

import de.metas.connecttransport.result.CTPendingResultService;
import de.metas.process.JavaProcess;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * Scheduled process (see {@code AD_Scheduler}, every 5 minutes): applies the Connect-Transport results that waited for their proof-of-delivery PDF for longer
 * than {@link CTPendingResultService#SYSCONFIG_PodWaitMinutes}. The PDF is attached when it arrives later.
 */
public class CT_ApplyPendingResults extends JavaProcess
{
	@NonNull private final CTPendingResultService pendingResultService = SpringContextHolder.instance.getBean(CTPendingResultService.class);

	@Override
	protected String doIt()
	{
		final int appliedCount = pendingResultService.applyDue();
		addLog("Applied pending results: {}", appliedCount);
		return MSG_OK;
	}
}
