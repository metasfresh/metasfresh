package de.metas.frontend_testing.masterdata.pp_order;

import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;
import org.adempiere.ad.trx.api.ITrxManager;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;

/**
 * «Wieder für Produktion freigeben» on a manufacturing order, the way the desktop action {@code PP_Order_ReleaseForProductionAgain}
 * does: through {@link IPPOrderBL#releaseForProductionAgain}, so the same orders are accepted and refused.
 */
@Builder
public class ReleasePPOrderForProductionAgainCommand
{
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);

	@NonNull private final Request request;

	@Value
	@Builder
	@Jacksonized
	public static class Request
	{
		/** {@code PP_Order_ID}, which is also the mobile manufacturing job id */
		int ppOrderId;
	}

	public void execute()
	{
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(request.getPpOrderId());
		trxManager.runInThreadInheritedTrx(() -> ppOrderBL.releaseForProductionAgain(ppOrderId));
	}
}
