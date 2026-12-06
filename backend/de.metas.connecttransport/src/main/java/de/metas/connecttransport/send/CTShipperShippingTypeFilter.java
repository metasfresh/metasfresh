package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.shipping.ShipperId;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Shipper;
import org.springframework.stereotype.Component;

/**
 * Default {@link CTShippingTypeFilter}: the schedule's {@code M_Shipper_ID} points to a shipper with {@code IsCT_Enabled = Y}.
 */
@Component
public class CTShipperShippingTypeFilter implements CTShippingTypeFilter
{
	@Override
	public boolean isCTShippingType(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(shipmentScheduleId, I_M_ShipmentSchedule.class);
		return isCTShippingType(schedule);
	}

	boolean isCTShippingType(@NonNull final I_M_ShipmentSchedule schedule)
	{
		final ShipperId shipperId = ShipperId.ofRepoIdOrNull(schedule.getM_Shipper_ID());
		if (shipperId == null)
		{
			return false;
		}
		return InterfaceWrapperHelper.load(shipperId, I_M_Shipper.class).isCT_Enabled();
	}
}
