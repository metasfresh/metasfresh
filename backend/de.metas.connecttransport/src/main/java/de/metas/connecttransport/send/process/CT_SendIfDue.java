package de.metas.connecttransport.send.process;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.send.CTSendDueResult;
import de.metas.connecttransport.send.CTSendScheduler;
import de.metas.i18n.AdMessageKey;
import de.metas.process.JavaProcess;
import lombok.NonNull;
import org.compiere.SpringContextHolder;
import org.compiere.util.Env;

/**
 * Scheduled process (see {@code AD_Scheduler}, every 5 minutes): for every Connect-Transport shipper, sends whatever is due now
 * ({@link CTSendScheduler#sendDue}).
 */
public class CT_SendIfDue extends JavaProcess
{
	public static final AdMessageKey MSG_Result = AdMessageKey.of("de.metas.connecttransport.SendIfDueResult");

	@NonNull private final CTSendScheduler sendScheduler = SpringContextHolder.instance.getBean(CTSendScheduler.class);

	@Override
	protected String doIt()
	{
		final CTSendDueResult result = sendScheduler.sendDue(SystemTime.asInstant());
		return msgBL.getTranslatableMsgText(MSG_Result, result.getShipperCount(), result.getSendCount(), result.getFailedCount())
				.translate(Env.getADLanguageOrBaseLanguage());
	}
}
