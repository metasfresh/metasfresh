package de.metas.connecttransport.reentry.process;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.reentry.CTReEntryNightlyResult;
import de.metas.connecttransport.reentry.CTReEntryNightlyService;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.i18n.AdMessageKey;
import de.metas.process.JavaProcess;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

import java.time.LocalDate;
import org.compiere.util.Env;

/**
 * Scheduled process (see {@code AD_Scheduler}, nightly at 02:00): puts the open orders of past Connect-Transport runs back into the
 * state "never sent", and notifies about them and about the waiting remainders.
 */
public class CT_ReEntryNightly extends JavaProcess
{
	public static final AdMessageKey MSG_Result = AdMessageKey.of("de.metas.connecttransport.ReEntryNightlyResult");

	@NonNull private final CTReEntryNightlyService nightlyService = SpringContextHolder.instance.getBean(CTReEntryNightlyService.class);
	@NonNull private final CTRunCalendar runCalendar = SpringContextHolder.instance.getBean(CTRunCalendar.class);

	@Override
	protected String doIt()
	{
		// the same day bound as the run calendar: today in the Connect-Transport shipper's org time zone
		final LocalDate today = runCalendar.getToday(SystemTime.asInstant());
		final CTReEntryNightlyResult result = nightlyService.reEnterOpenOrdersOfPastRuns(today);
		return msgBL.getTranslatableMsgText(MSG_Result, result.getResetPlanningCount(), result.getWaitingRemainderCount())
				.translate(Env.getADLanguageOrBaseLanguage());
	}
}
