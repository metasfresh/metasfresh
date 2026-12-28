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
 * A delivery planning stays deletable after its tour labels were created: its labels ({@code CT_TourLabel}) are removed with it, the same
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
}
