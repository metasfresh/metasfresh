package de.metas.connecttransport.label.interceptor;

import de.metas.connecttransport.label.CTTourLabelRepository;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * The tour labels of a delivery planning follow it. A delivery planning stays deletable after its tour labels were created: its labels ({@code CT_TourLabel}) are removed with it, the same
 * way its rows in the send snapshots are ({@link de.metas.connecttransport.send.interceptor.M_Delivery_Planning_CTSendSnapshot}).
 * Paths: the shipment-schedule delete, a user delete in the window.
 */
@Interceptor(I_M_Delivery_Planning.class)
@Component
@RequiredArgsConstructor
public class M_Delivery_Planning_CTTourLabel
{
	@NonNull private final CTTourLabelRepository labelRepository;

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_DELETE)
	public void deleteLabels(@NonNull final I_M_Delivery_Planning planning)
	{
		labelRepository.deleteLabelsOf(planning);
	}

	/**
	 * The planning left its tour or its run (re-entry, a send that drops it or keys it for another run): its stop in a later run is a new stop. Its
	 * printed labels are due again and print with their label IDs when that stop is assigned and picked. Labels never printed stay with their IDs
	 * (a paper label printed meanwhile keeps its record); they print at the new stop's assignment if the planning's picking job is not voided. A move
	 * to another tour keeps the labels printed (the dispatcher gets the "labels outdated" notice).
	 */
	@ModelChange(timings = ModelValidator.TYPE_AFTER_CHANGE, ifColumnsChanged = { I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID, I_M_Delivery_Planning.COLUMNNAME_CT_StopKey })
	public void onLeavingTourOrRun(@NonNull final I_M_Delivery_Planning planning)
	{
		if (planning.getCT_Tour_ID() <= 0 || planning.getCT_StopKey() == null)
		{
			labelRepository.markDueAgain(planning);
		}
	}
}
