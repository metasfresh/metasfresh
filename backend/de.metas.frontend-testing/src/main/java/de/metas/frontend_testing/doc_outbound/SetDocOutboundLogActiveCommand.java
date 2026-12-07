package de.metas.frontend_testing.doc_outbound;

import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sets {@code C_Doc_Outbound_Log.IsActive} of existing rows, e.g. to prepare test data for the mass-print process.
 */
@Builder
public class SetDocOutboundLogActiveCommand
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final Request request;

	@Value
	@Builder
	@Jacksonized
	public static class Request
	{
		@NonNull List<Integer> docOutboundLogIds;
		boolean active;
	}

	public void execute()
	{
		final List<Integer> ids = request.getDocOutboundLogIds();
		final List<I_C_Doc_Outbound_Log> logs = queryBL.createQueryBuilder(I_C_Doc_Outbound_Log.class)
				.addInArrayFilter(I_C_Doc_Outbound_Log.COLUMNNAME_C_Doc_Outbound_Log_ID, ids)
				.create()
				.list();

		final Set<Integer> missingIds = new HashSet<>(ids);
		logs.forEach(log -> missingIds.remove(log.getC_Doc_Outbound_Log_ID()));
		if (!missingIds.isEmpty())
		{
			throw new AdempiereException("No C_Doc_Outbound_Log found for the IDs " + missingIds);
		}

		for (final I_C_Doc_Outbound_Log log : logs)
		{
			log.setIsActive(request.isActive());
			InterfaceWrapperHelper.saveRecord(log);
		}
	}
}
