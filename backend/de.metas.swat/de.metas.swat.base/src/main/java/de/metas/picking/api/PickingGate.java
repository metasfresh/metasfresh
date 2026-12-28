package de.metas.picking.api;

import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryFilter;

import java.util.Set;

/**
 * Holds shipment schedules back from picking until something else released them, e.g. a transport planning system that has to plan the
 * delivery first. Implementations are Spring beans; all of them apply ({@link PickingGates}).
 */
public interface PickingGate
{
	/**
	 * @return the filter on {@code M_Packageable_V} that keeps the rows this gate does not hold back
	 */
	@NonNull
	IQueryFilter<I_M_Packageable_V> createReleasedFilter();

	/**
	 * Called right before a picking job is created for the given schedules: the list the picker chose from may be older than the gate's state.
	 *
	 * @throws org.adempiere.exceptions.AdempiereException a user validation error telling the picker why, if this gate holds back one of the given schedules
	 */
	void assertReleasedForPicking(@NonNull Set<ShipmentScheduleId> shipmentScheduleIds);
}
