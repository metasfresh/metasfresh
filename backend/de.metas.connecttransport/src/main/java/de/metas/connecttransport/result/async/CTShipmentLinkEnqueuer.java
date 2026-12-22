package de.metas.connecttransport.result.async;

import de.metas.async.processor.IWorkPackageQueueFactory;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_InOut;
import org.springframework.stereotype.Component;

/** Enqueues the work package that links the entries of a stop to a shipment, in the transaction of the caller: it exists only if that transaction commits. */
@Component
public class CTShipmentLinkEnqueuer
{
	@NonNull private final IWorkPackageQueueFactory workPackageQueueFactory = Services.get(IWorkPackageQueueFactory.class);

	public void enqueue(@NonNull final I_M_InOut shipment)
	{
		workPackageQueueFactory.getQueueForEnqueuing(InterfaceWrapperHelper.getCtx(shipment), CTShipmentLinkWorkpackageProcessor.class)
				.newWorkPackage()
				.bindToThreadInheritedTrx()
				.addElement(shipment)
				.buildAndEnqueue();
	}
}
