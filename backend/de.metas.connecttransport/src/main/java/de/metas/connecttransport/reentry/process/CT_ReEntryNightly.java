package de.metas.connecttransport.reentry.process;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.reentry.CTReEntryNightlyResult;
import de.metas.connecttransport.reentry.CTReEntryNightlyService;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.process.JavaProcess;
import de.metas.util.Services;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

import java.time.LocalDate;

/**
 * Scheduled process (see {@code AD_Scheduler}, nightly at 02:00): puts the open orders of past Connect-Transport runs back into the
 * state "never sent" (D27), and notifies about them and about the waiting remainders.
 */
public class CT_ReEntryNightly extends JavaProcess
{
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final CTReEntryNightlyService nightlyService = SpringContextHolder.instance.getBean(CTReEntryNightlyService.class);

	@Override
	protected String doIt()
	{
		final LocalDate today = SystemTime.asLocalDate(orgDAO.getTimeZone(OrgId.ANY));
		final CTReEntryNightlyResult result = nightlyService.reEnterOpenOrdersOfPastRuns(today);
		return "Plannings re-entered: " + result.getResetPlanningCount() + ", waiting remainders: " + result.getWaitingRemainderCount();
	}
}
