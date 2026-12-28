package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSet;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;

import java.util.Collection;

/**
 * Decides whether a shipment schedule is a Connect-Transport schedule (its shipping type is the CT one).
 * The default is {@link CTShipperShippingTypeFilter}; a different rule (e.g. the order's shipping type) can replace the bean.
 * <p>
 * The selector calls {@link #retainCTShippingType(Collection)} with the schedules it has already loaded, so that an implementation can
 * load what it needs once for all of them. The picking gate ({@code CTPickingGateRepository}) runs inside a query and uses
 * {@link #toSqlCondition(String)}: send, manual release and picking gate decide with the same bean.
 */
public interface CTShippingTypeFilter
{
	boolean isCTShippingType(@NonNull ShipmentScheduleId shipmentScheduleId);

	/**
	 * @param shipmentScheduleAlias the alias of {@code M_ShipmentSchedule} in the query the condition goes into
	 * @return the same decision as {@link #isCTShippingType(ShipmentScheduleId)}, as an SQL condition on that schedule
	 */
	CTSqlCondition toSqlCondition(@NonNull String shipmentScheduleAlias);

	/**
	 * @return the ids of those of the given (already loaded) schedules that are Connect-Transport schedules; same decision as
	 * {@link #isCTShippingType(ShipmentScheduleId)} for each of them
	 */
	default ImmutableSet<ShipmentScheduleId> retainCTShippingType(@NonNull final Collection<I_M_ShipmentSchedule> schedules)
	{
		return schedules.stream()
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.filter(this::isCTShippingType)
				.collect(ImmutableSet.toImmutableSet());
	}
}
