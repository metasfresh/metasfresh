package de.metas.frontend_testing.masterdata.pp_order;

import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.adempiere.ad.trx.api.ITrxManager;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderPlanningStatus;

/**
 * Changes the planning status of a manufacturing order the way the desktop actions «Status: Planung» / «Status: Fertig»
 * do ({@code WEBUI_PP_Order_ChangePlanningStatus_Template}): through {@link IHUPPOrderBL#processPlanning}, so the same
 * transitions are allowed and refused.
 */
@Builder
public class SetPPOrderPlanningStatusCommand
{
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);

	@NonNull private final Request request;

	@Value
	@Builder
	@Jacksonized
	public static class Request
	{
		/** {@code PP_Order_ID}, which is also the mobile manufacturing job id */
		int ppOrderId;
		/** {@code PP_Order.PlanningStatus} code: {@code P} (planning), {@code R} (review) or {@code C} (complete) */
		@NonNull String planningStatus;
	}

	public void execute()
	{
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(request.getPpOrderId());
		final PPOrderPlanningStatus targetPlanningStatus = PPOrderPlanningStatus.ofCode(request.getPlanningStatus());
		trxManager.runInThreadInheritedTrx(() -> huPPOrderBL.processPlanning(targetPlanningStatus, ppOrderId));
	}
}
