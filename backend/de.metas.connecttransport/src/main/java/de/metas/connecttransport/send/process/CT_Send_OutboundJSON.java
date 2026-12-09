package de.metas.connecttransport.send.process;

import de.metas.connecttransport.send.CTSendService;
import de.metas.process.JavaProcess;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.SpringContextHolder;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;

/**
 * Outbound-data process of the Connect-Transport scripted export: returns the file snapshot of the selected {@code CT_Send}, a JSON array,
 * one object per stop (see {@link de.metas.connecttransport.send.json.JsonCTStop}). The result is read by the scripted-export service and handed to the export script.
 */
public class CT_Send_OutboundJSON extends JavaProcess
{
	private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);

	@Override
	protected String doIt()
	{
		final int ctSendId = getRecord_ID();
		if (ctSendId <= 0)
		{
			throw new AdempiereException("No CT_Send selected");
		}

		// the file snapshot written by the send itself (see CTSendService#getStopsJsonString)
		final byte[] json = sendService.getStopsJsonString(ctSendId).getBytes(StandardCharsets.UTF_8);
		getResult().setReportData(new ByteArrayResource(json), "CT_Send_" + ctSendId + ".json", "application/json");

		return MSG_OK;
	}
}
