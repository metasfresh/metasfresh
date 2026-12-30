package de.metas.connecttransport.result.async;

import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.async.spi.WorkpackageProcessorAdapter;
import de.metas.connecttransport.result.CTShipmentAttachmentService;
import de.metas.inout.InOutId;
import lombok.NonNull;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_InOut;

import javax.annotation.Nullable;

/**
 * Links the proof of delivery and the delivery note of a stop to a shipment that was completed after the stop was reported
 * ({@link CTShipmentAttachmentService#linkToCompletedShipment}). The work package's element is the shipment; a failure fails the work package, which stays
 * in the queue with its error.
 */
public class CTShipmentLinkWorkpackageProcessor extends WorkpackageProcessorAdapter
{
	@NonNull private final CTShipmentAttachmentService shipmentAttachmentService = SpringContextHolder.instance.getBean(CTShipmentAttachmentService.class);

	@Override
	public Result processWorkPackage(@NonNull final I_C_Queue_WorkPackage workPackage, @Nullable final String localTrxName)
	{
		for (final I_M_InOut shipment : retrieveItems(I_M_InOut.class))
		{
			shipmentAttachmentService.linkToCompletedShipment(InOutId.ofRepoId(shipment.getM_InOut_ID()));
		}
		return Result.SUCCESS;
	}
}
