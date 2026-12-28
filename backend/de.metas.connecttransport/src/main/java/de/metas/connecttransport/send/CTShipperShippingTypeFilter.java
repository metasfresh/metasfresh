package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.shipping.ShipperId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_M_Shipper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Objects;

/**
 * Default {@link CTShippingTypeFilter}: the schedule's {@code M_Shipper_ID} points to a Connect-Transport shipper ({@link CTShipperGateway}).
 */
@Component
@RequiredArgsConstructor
public class CTShipperShippingTypeFilter implements CTShippingTypeFilter
{
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	@NonNull private final CTMasterDataLoader masterDataLoader;

	@Override
	public boolean isCTShippingType(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		final I_M_ShipmentSchedule schedule = shipmentScheduleBL.getById(shipmentScheduleId);
		return retainCTShippingType(ImmutableList.of(schedule)).contains(shipmentScheduleId);
	}

	@Override
	public CTSqlCondition toSqlCondition(@NonNull final String shipmentScheduleAlias)
	{
		return CTSqlCondition.of(
				"EXISTS (SELECT 1 FROM M_Shipper ct_sh WHERE ct_sh.M_Shipper_ID = " + shipmentScheduleAlias + ".M_Shipper_ID AND ct_sh.ShipperGateway = ?)",
				ImmutableList.of(CTShipperGateway.ID.toJson()));
	}

	/** Loads the shippers of all given schedules with one query. */
	@Override
	public ImmutableSet<ShipmentScheduleId> retainCTShippingType(@NonNull final Collection<I_M_ShipmentSchedule> schedules)
	{
		final CTRecordsById<ShipperId, I_M_Shipper> shippers = masterDataLoader.getShippersByIds(
				schedules.stream().map(schedule -> ShipperId.ofRepoIdOrNull(schedule.getM_Shipper_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()));

		return schedules.stream()
				.filter(schedule -> {
					final I_M_Shipper shipper = shippers.getOrNull(ShipperId.ofRepoIdOrNull(schedule.getM_Shipper_ID()));
					return shipper != null && CTShipperGateway.isCTShipper(shipper);
				})
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.collect(ImmutableSet.toImmutableSet());
	}
}
