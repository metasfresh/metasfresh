package de.metas.connecttransport.pickup.process;

import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupConstants;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupReceiptService;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessPreconditionsResolution;
import lombok.NonNull;
import org.compiere.SpringContextHolder;

/**
 * "Ware erhalten" in the window "Rückholung": creates the customer return of the selected return pickup ({@link ReturnPickupReceiptService}). Offered for
 * one selected picked-up or sent pickup; the rules of a sent one are checked when it runs, with a message why it is refused.
 */
public class M_ReturnPickup_GoodsReceived extends JavaProcess implements IProcessPrecondition
{
	@NonNull private final ReturnPickupReceiptService receiptService = SpringContextHolder.instance.getBean(ReturnPickupReceiptService.class);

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
		if (status != ReturnPickupStatus.PICKED_UP && status != ReturnPickupStatus.SENT)
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason(ReturnPickupConstants.MSG_ReturnPickupNotReceivable);
		}
		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		receiptService.receive(ReturnPickupId.ofRepoId(getRecord(I_M_ReturnPickup.class).getM_ReturnPickup_ID()));
		return MSG_OK;
	}
}
