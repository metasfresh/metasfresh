package de.metas.connecttransport.result.async;

import de.metas.async.processor.IWorkPackageQueueFactory;
import de.metas.connecttransport.result.CTShipmentAttachmentService;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_InOut;
import org.springframework.stereotype.Component;

/**
 * Enqueues the work package that links the entries of a stop to a shipment, in the transaction of the caller: it exists only if that transaction commits.
 * Nothing is enqueued for a shipment that belongs to no stop ({@link CTShipmentAttachmentService#isShipmentOfAStop}): there is nothing to link, and every
 * completed shipment would otherwise cost a persistent work package.
 */
@Component
@RequiredArgsConstructor
public class CTShipmentLinkEnqueuer
{
	@NonNull private final IWorkPackageQueueFactory workPackageQueueFactory = Services.get(IWorkPackageQueueFactory.class);

	@NonNull private final CTShipmentAttachmentService shipmentAttachmentService;

	public void enqueue(@NonNull final I_M_InOut shipment)
	{
		if (!shipmentAttachmentService.isShipmentOfAStop(shipment))
		{
			return;
		}
		workPackageQueueFactory.getQueueForEnqueuing(InterfaceWrapperHelper.getCtx(shipment), CTShipmentLinkWorkpackageProcessor.class)
				.newWorkPackage()
				.bindToThreadInheritedTrx()
				.addElement(shipment)
				.buildAndEnqueue();
	}
}
