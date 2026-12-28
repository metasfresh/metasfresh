package de.metas.connecttransport.pickup.process;

import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupCancelService;
import de.metas.connecttransport.pickup.ReturnPickupConstants;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessPreconditionsResolution;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * "Stornieren" in the window "Rückholung": cancels the selected return pickup ({@link ReturnPickupCancelService}). Offered for one selected
 * open or sent pickup; the rules of a sent one are checked when it runs, with a message why it is refused.
 */
public class M_ReturnPickup_Cancel extends JavaProcess implements IProcessPrecondition
{
	@NonNull private final ReturnPickupCancelService cancelService = SpringContextHolder.instance.getBean(ReturnPickupCancelService.class);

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
		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(context.getSelectedModel(I_M_ReturnPickup.class).getReturnPickupStatus());
		if (!ReturnPickupCancelService.isCancellableStatus(status))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason(ReturnPickupConstants.MSG_ReturnPickupNotCancellable);
		}
		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		cancelService.cancel(ReturnPickupId.ofRepoId(getRecord(I_M_ReturnPickup.class).getM_ReturnPickup_ID()));
		return MSG_OK;
	}
}
