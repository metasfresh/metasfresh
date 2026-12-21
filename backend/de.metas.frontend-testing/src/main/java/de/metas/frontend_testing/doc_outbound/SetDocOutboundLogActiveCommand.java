package de.metas.frontend_testing.doc_outbound;

import com.fasterxml.jackson.annotation.JsonProperty;
import de.metas.document.archive.DocOutboundLogId;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.adempiere.exceptions.AdempiereException;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Sets {@code C_Doc_Outbound_Log.IsActive} of existing rows.
 */
@Builder
public class SetDocOutboundLogActiveCommand
{
	@NonNull private final IDocOutboundDAO docOutboundDAO;

	@NonNull private final Request request;

	@Value
	@Builder
	@Jacksonized
	public static class Request
	{
		@NonNull List<DocOutboundLogId> docOutboundLogIds;
		@JsonProperty("active") boolean isActive;
	}

	public void execute()
	{
		final List<DocOutboundLogId> ids = request.getDocOutboundLogIds();
		final List<I_C_Doc_Outbound_Log> logs = docOutboundDAO.streamByIdsInOrder(ids).collect(Collectors.toList());

		final Set<DocOutboundLogId> missingIds = new HashSet<>(ids);
		logs.forEach(log -> missingIds.remove(DocOutboundLogId.ofRepoId(log.getC_Doc_Outbound_Log_ID())));
		if (!missingIds.isEmpty())
		{
			throw new AdempiereException("No C_Doc_Outbound_Log found for the IDs " + missingIds);
		}

		for (final I_C_Doc_Outbound_Log log : logs)
		{
			log.setIsActive(request.isActive());
			docOutboundDAO.save(log);
		}
	}
}
