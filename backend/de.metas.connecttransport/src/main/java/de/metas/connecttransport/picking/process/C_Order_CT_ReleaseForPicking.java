package de.metas.connecttransport.picking.process;

import de.metas.connecttransport.lock.CTLockService;
import de.metas.connecttransport.picking.CTPickingReleaseService;
import de.metas.order.OrderId;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.Param;
import de.metas.process.ProcessPreconditionsResolution;
import lombok.NonNull;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Order;

/**
 * Releases the selected sales order for picking without Connect-Transport (back office). The mandatory parameter {@code CT_PickingReleaseNote}
 * makes the process show its dialog, whose text (the process description) is the confirmation; the note ends up in the comment that
 * {@link CTPickingReleaseService#releaseForPicking} writes on the order.
 */
public class C_Order_CT_ReleaseForPicking extends JavaProcess implements IProcessPrecondition
{
	private static final String PARAM_CT_PickingReleaseNote = "CT_PickingReleaseNote";

	@NonNull private final CTPickingReleaseService releaseService = SpringContextHolder.instance.getBean(CTPickingReleaseService.class);

	@Param(parameterName = PARAM_CT_PickingReleaseNote, mandatory = true)
	private String note;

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
		final I_C_Order order = context.getSelectedModel(I_C_Order.class);
		if (!order.isSOTrx())
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason(CTLockService.MSG_OrderNotCTRelevant);
		}
		final OrderId orderId = OrderId.ofRepoIdOrNull(order.getC_Order_ID());
		if (orderId == null || !releaseService.hasOpenCTSchedule(orderId))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason(CTLockService.MSG_OrderNotCTRelevant);
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt()
	{
		// re-checked inside the service: the state can change between offering and running
		releaseService.releaseForPicking(OrderId.ofRepoId(getRecord_ID()), note);
		return MSG_OK;
	}
}
