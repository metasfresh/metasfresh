package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Shipper;
import org.springframework.stereotype.Component;

import java.util.Collection;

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
		return retainCTShippingType(ImmutableList.of(schedule)).contains(shipmentScheduleId);
	}

	/** Loads the shippers of all given schedules with one query. */
	@Override
	public ImmutableSet<ShipmentScheduleId> retainCTShippingType(@NonNull final Collection<I_M_ShipmentSchedule> schedules)
	{
		final ImmutableMap<Integer, I_M_Shipper> shippersById = CTBulkLoader.loadByIds(
				schedules.stream().map(I_M_ShipmentSchedule::getM_Shipper_ID).collect(ImmutableSet.toImmutableSet()),
				I_M_Shipper.class);

		return schedules.stream()
				.filter(schedule -> {
					final I_M_Shipper shipper = shippersById.get(schedule.getM_Shipper_ID());
					return shipper != null && shipper.isCT_Enabled();
				})
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.collect(ImmutableSet.toImmutableSet());
	}
}
