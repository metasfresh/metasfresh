package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSet;
import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.compiere.model.I_M_Delivery_Planning;

import java.util.Collection;
import java.util.Objects;

/** What is read off a set of delivery plannings without a query */
@UtilityClass
public class CTDeliveryPlannings
{
	/** @return the shipment schedules of the plannings, each once; a planning without one is skipped */
	public static ImmutableSet<ShipmentScheduleId> getScheduleIds(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream()
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
	}
}
