package de.metas.connecttransport.send.process;

import de.metas.connecttransport.send.CTFinalSendNow;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.Param;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * "Connect-Transport re-upload" of the selected run after its final send: ignores the lock and sends every open Connect-Transport order of
 * the run; see {@link de.metas.connecttransport.send.CTSendService#reUpload}. The dispatcher confirms with the parameter {@value #PARAM_IsPlanningNotStarted} that planning in Connect-Transport has not started yet.
 */
public class M_Tour_Instance_CT_ReUpload extends JavaProcess implements IProcessPrecondition
{
	private static final String PARAM_IsPlanningNotStarted = "IsPlanningNotStarted";

	@NonNull private final CTFinalSendNow finalSendNow = SpringContextHolder.instance.getBean(CTFinalSendNow.class);

	@Param(parameterName = PARAM_IsPlanningNotStarted, mandatory = true)
	private boolean planningNotStarted;

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable(@NonNull final IProcessPreconditionsContext context)
	{
		if (context.isNoSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}
		if (!context.isSingleSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNotSingleSelection();
		}

		final I_M_Tour_Instance tourInstance = context.getSelectedModel(I_M_Tour_Instance.class);
		if (!finalSendNow.isCTTourInstance(tourInstance))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason(CTFinalSendNow.MSG_NotACTTourInstance);
		}
		if (!finalSendNow.isReUploadAllowed(tourInstance))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason(CTFinalSendNow.MSG_ReUploadNotAllowed);
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		// the precondition is re-checked inside: the state can change between offering and running
		finalSendNow.reUpload(getRecord(I_M_Tour_Instance.class), planningNotStarted);
		return MSG_OK;
	}
}
