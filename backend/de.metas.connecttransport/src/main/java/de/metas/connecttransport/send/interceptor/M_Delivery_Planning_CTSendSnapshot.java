package de.metas.connecttransport.send.interceptor;

import de.metas.connecttransport.send.CTSendRepository;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * A delivery planning stays deletable after a Connect-Transport send recorded it: its rows in the sends' snapshots
 * ({@code CT_Send_Planning}) are removed with it, the same way the planning's allocation history is (core interceptor
 * {@code de.metas.deliveryplanning.interceptor.M_Delivery_Planning}). Paths: the shipment-schedule delete, a user delete in the window.
 * A send whose export is still pending then simply builds its file without the deleted planning.
 */
@Interceptor(I_M_Delivery_Planning.class)
@Component
@RequiredArgsConstructor
public class M_Delivery_Planning_CTSendSnapshot
{
	@NonNull private final CTSendRepository sendRepository;

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_DELETE)
	public void deleteSnapshotRows(@NonNull final I_M_Delivery_Planning planning)
	{
		sendRepository.deleteSnapshotOf(planning);
	}
}
