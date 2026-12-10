package de.metas.connecttransport.lock;

import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.springframework.stereotype.Repository;

/** Connect-Transport reads of {@code M_ShipmentSchedule}. */
@Repository
public class CTShipmentScheduleRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/** @return {@code true} if an active shipment schedule of the order was ever put into a Connect-Transport file ({@code IsCT_Relevant = Y}) */
	public boolean hasCTRelevantSchedule(@NonNull final OrderId orderId)
	{
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsCT_Relevant, true)
				.create()
				.anyMatch();
	}
}
