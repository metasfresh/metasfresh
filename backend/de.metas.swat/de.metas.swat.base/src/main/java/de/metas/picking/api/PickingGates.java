package de.metas.picking.api;

import com.google.common.collect.ImmutableList;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBuilder;
import org.compiere.SpringContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * All {@link PickingGate}s of the running application; none if no module contributes one.
 */
@Component
public class PickingGates
{
	private static final PickingGates NONE = new PickingGates(Optional.empty());

	@NonNull private final ImmutableList<PickingGate> gates;

	public PickingGates(@NonNull final Optional<List<PickingGate>> gates)
	{
		this.gates = gates.map(ImmutableList::copyOf).orElseGet(ImmutableList::of);
	}

	/** For the code that is not a Spring bean itself ({@link de.metas.picking.api.impl.PackagingDAO}); without an application context there is no gate. */
	@NonNull
	public static PickingGates get()
	{
		final PickingGates pickingGates = SpringContextHolder.instance.getBeanOr(PickingGates.class, NONE);
		return pickingGates != null ? pickingGates : NONE;
	}

	/** Adds the filter of every gate: the query keeps only what no gate holds back. */
	public void addReleasedFilters(@NonNull final IQueryBuilder<I_M_Packageable_V> queryBuilder)
	{
		gates.forEach(gate -> queryBuilder.filter(gate.createReleasedFilter()));
	}

	/** @see PickingGate#assertReleasedForPicking(Set) */
	public void assertReleasedForPicking(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		gates.forEach(gate -> gate.assertReleasedForPicking(shipmentScheduleIds));
	}
}
