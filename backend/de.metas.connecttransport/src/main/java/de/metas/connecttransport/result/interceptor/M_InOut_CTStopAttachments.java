package de.metas.connecttransport.result.interceptor;

import de.metas.connecttransport.result.async.CTShipmentLinkEnqueuer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.DocValidate;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.compiere.model.I_M_InOut;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * A completed shipment gets the proof of delivery and the delivery note of its stop when the stop was reported before the shipment existed: the link is
 * enqueued as a work package in the completing transaction ({@link CTShipmentLinkEnqueuer}). It runs after the commit and takes the lock of the stop's run,
 * which the completion must not wait for while it holds its own locks; a failure of it neither fails the completion nor gets lost.
 */
@Interceptor(I_M_InOut.class)
@Component
@RequiredArgsConstructor
public class M_InOut_CTStopAttachments
{
	@NonNull private final CTShipmentLinkEnqueuer linkEnqueuer;

	@DocValidate(timings = ModelValidator.TIMING_AFTER_COMPLETE)
	public void linkStopAttachments(@NonNull final I_M_InOut shipment)
	{
		if (shipment.isSOTrx())
		{
			linkEnqueuer.enqueue(shipment);
		}
	}
}
