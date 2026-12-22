package de.metas.connecttransport.result.interceptor;

import de.metas.connecttransport.result.CTShipmentAttachmentService;
import de.metas.inout.InOutId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.DocValidate;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.compiere.model.I_M_InOut;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * A completed shipment gets the proof of delivery and the delivery note of its stop when the stop was reported before the shipment existed
 * ({@link CTShipmentAttachmentService#linkToCompletedShipment}). The linking runs after the commit of the completing transaction: it takes the lock of the
 * stop's run, which must not be awaited while the completion holds its own locks, and a failure of it must not fail the completion.
 */
@Interceptor(I_M_InOut.class)
@Component
@RequiredArgsConstructor
public class M_InOut_CTStopAttachments
{
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final CTShipmentAttachmentService shipmentAttachmentService;

	@DocValidate(timings = ModelValidator.TIMING_AFTER_COMPLETE)
	public void linkStopAttachments(@NonNull final I_M_InOut shipment)
	{
		if (!shipment.isSOTrx())
		{
			return;
		}
		final InOutId shipmentId = InOutId.ofRepoId(shipment.getM_InOut_ID());
		trxManager.runAfterCommit(() -> shipmentAttachmentService.linkToCompletedShipment(shipmentId));
	}
}
