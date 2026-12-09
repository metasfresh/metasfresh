package de.metas.connecttransport.send.process;

import de.metas.connecttransport.send.CTFinalSendNow;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * "Connect-Transport re-upload" of the selected run after its final send: ignores the lock and sends every open Connect-Transport order of
 * the run (AC36); see {@link de.metas.connecttransport.send.CTSendService#reUpload}. The confirmation is the process dialog text.
 */
public class M_Tour_Instance_CT_ReUpload extends JavaProcess implements IProcessPrecondition
{
	@NonNull private final CTFinalSendNow finalSendNow = SpringContextHolder.instance.getBean(CTFinalSendNow.class);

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
			return ProcessPreconditionsResolution.rejectWithInternalReason("not a Connect-Transport tour instance");
		}
		if (!finalSendNow.isReUploadAllowed(tourInstance))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason("the run has no successful final send yet");
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		// the precondition is re-checked inside: the state can change between offering and running
		finalSendNow.reUpload(getRecord(I_M_Tour_Instance.class));
		return MSG_OK;
	}
}
