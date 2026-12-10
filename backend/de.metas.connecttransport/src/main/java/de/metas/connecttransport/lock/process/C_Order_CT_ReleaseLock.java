package de.metas.connecttransport.lock.process;

import de.metas.connecttransport.lock.CTLockService;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.Param;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Order;

/**
 * Takes the selected sales order off the Connect-Transport tour (back-office). The mandatory parameter {@code CT_ReleaseReason}
 * makes the process show its dialog, whose text (the process description) is the confirmation; the reason ends up in the comment
 * that {@link CTLockService#releaseByBackOffice} writes on the order.
 */
public class C_Order_CT_ReleaseLock extends JavaProcess implements IProcessPrecondition
{
	private static final String PARAM_CT_ReleaseReason = "CT_ReleaseReason";

	@NonNull private final CTLockService lockService = SpringContextHolder.instance.getBean(CTLockService.class);

	@Param(parameterName = PARAM_CT_ReleaseReason, mandatory = true)
	private String reason;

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
			return ProcessPreconditionsResolution.rejectWithInternalReason("not a sales order");
		}
		final OrderId orderId = OrderId.ofRepoIdOrNull(order.getC_Order_ID());
		if (orderId == null || !hasCTRelevantSchedule(orderId))
		{
			return ProcessPreconditionsResolution.rejectWithInternalReason("no shipment schedule of the order is Connect-Transport relevant");
		}

		return ProcessPreconditionsResolution.accept();
	}

	private boolean hasCTRelevantSchedule(@NonNull final OrderId orderId)
	{
		return Services.get(IQueryBL.class)
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsCT_Relevant, true)
				.create()
				.anyMatch();
	}

	@Override
	protected String doIt()
	{
		// the cases (iii) / (iv) are re-checked inside the service: the state can change between offering and running
		lockService.releaseByBackOffice(OrderId.ofRepoId(getRecord_ID()), reason);
		return MSG_OK;
	}
}
