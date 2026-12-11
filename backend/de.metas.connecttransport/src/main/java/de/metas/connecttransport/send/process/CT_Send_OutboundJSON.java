package de.metas.connecttransport.send.process;

import com.fasterxml.jackson.core.JsonProcessingException;
import de.metas.JsonObjectMapperHolder;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTSendService;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessPreconditionsResolution;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.SpringContextHolder;
import org.springframework.core.io.ByteArrayResource;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Outbound-data process of the Connect-Transport scripted export: returns the stops of the upload file of the selected {@code CT_Send} (the
 * stops of every send of that file, e.g. of both tour types of one time slot) as a JSON array, one object per stop (see {@link JsonCTStop}).
 * The result is read by the scripted-export service and handed to the export script.
 */
public class CT_Send_OutboundJSON extends JavaProcess
{
	private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);

	@Override
	protected String doIt()
	{
		final CTSendId ctSendId = CTSendId.ofRepoIdOrNull(getRecord_ID());
		if (ctSendId == null)
		{
			throw new AdempiereException(ProcessPreconditionsResolution.MSG_NO_ROWS_SELECTED);
		}

		final List<JsonCTStop> stops = sendService.getFileStopsJson(ctSendId);
		try
		{
			final byte[] json = JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(stops).getBytes(StandardCharsets.UTF_8);
			getResult().setReportData(new ByteArrayResource(json), "CT_Send_" + ctSendId.getRepoId() + ".json", "application/json");
		}
		catch (final JsonProcessingException ex)
		{
			throw AdempiereException.wrapIfNeeded(ex);
		}

		return MSG_OK;
	}
}
