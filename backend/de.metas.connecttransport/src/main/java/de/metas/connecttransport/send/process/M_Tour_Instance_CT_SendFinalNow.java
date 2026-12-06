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
 * Sends the final snapshot of the selected run now; see {@link CTFinalSendNow} for when this is allowed.
 */
public class M_Tour_Instance_CT_SendFinalNow extends JavaProcess implements IProcessPrecondition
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
		if (!finalSendNow.isAllowed(tourInstance))
		{
			return ProcessPreconditionsResolution.reject(CTFinalSendNow.MSG_FinalResendNotPossible);
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		// the precondition is re-checked inside: the state can change between offering and running
		finalSendNow.sendNow(getRecord(I_M_Tour_Instance.class));
		return MSG_OK;
	}
}
