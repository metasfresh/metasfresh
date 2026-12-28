package de.metas.connecttransport.label.async;

import de.metas.async.model.I_C_Queue_WorkPackage;
import de.metas.async.spi.WorkpackageProcessorAdapter;
import de.metas.connecttransport.label.CTTourLabelService;
import de.metas.deliveryplanning.DeliveryPlanningId;
import lombok.NonNull;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Delivery_Planning;

import javax.annotation.Nullable;

/**
 * Prints the due tour labels of the stop of each planning of the work package ({@link CTTourLabelService#printDueLabelsOfStop}); a print failure is
 * notified to the dispatcher there and does not fail the work package.
 */
public class CTTourLabelPrintWorkpackageProcessor extends WorkpackageProcessorAdapter
{
	@NonNull private final CTTourLabelService tourLabelService = SpringContextHolder.instance.getBean(CTTourLabelService.class);

	@Override
	public Result processWorkPackage(@NonNull final I_C_Queue_WorkPackage workPackage, @Nullable final String localTrxName)
	{
		for (final I_M_Delivery_Planning planning : retrieveItems(I_M_Delivery_Planning.class))
		{
			tourLabelService.printDueLabelsOfStop(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID()));
		}
		return Result.SUCCESS;
	}
}
