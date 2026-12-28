package de.metas.frontend_testing.process;

import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;

/**
 * Runs the process of a {@link JsonRunProcessRequest} synchronously on its record; a process error is thrown as it is.
 */
@Builder
public class RunProcessCommand
{
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final JsonRunProcessRequest request;

	public void execute()
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue(request.getProcessValue());
		if (processId == null)
		{
			throw new AdempiereException("AD_Process not found: " + request.getProcessValue());
		}

		final ProcessInfo.ProcessInfoBuilder processInfo = ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.setRecord(TableRecordReference.of(request.getTableName(), request.getRecordId()));
		request.getParamsNotNull().forEach(processInfo::addParameter);

		processInfo.buildAndPrepareExecution()
				.executeSync()
				.getResult()
				.propagateErrorIfAny();
	}
}
