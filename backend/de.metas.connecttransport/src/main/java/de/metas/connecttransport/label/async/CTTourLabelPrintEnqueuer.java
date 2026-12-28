package de.metas.connecttransport.label.async;

import de.metas.async.processor.IWorkPackageQueueFactory;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Component;

/**
 * Enqueues the print of the due tour labels of a stop as a work package (its element: a planning of the stop), so the trigger - the start of a
 * picking job, the import of a tour assignment - does not wait for the report renders, and a failure does not fail the trigger. Enqueued with the
 * current transaction's commit, if there is one.
 */
@Component
public class CTTourLabelPrintEnqueuer
{
	@NonNull private final IWorkPackageQueueFactory workPackageQueueFactory = Services.get(IWorkPackageQueueFactory.class);

	public void enqueue(@NonNull final I_M_Delivery_Planning planningOfStop)
	{
		workPackageQueueFactory.getQueueForEnqueuing(InterfaceWrapperHelper.getCtx(planningOfStop), CTTourLabelPrintWorkpackageProcessor.class)
				.newWorkPackage()
				.bindToThreadInheritedTrx()
				.addElement(planningOfStop)
				.buildAndEnqueue();
	}
}
