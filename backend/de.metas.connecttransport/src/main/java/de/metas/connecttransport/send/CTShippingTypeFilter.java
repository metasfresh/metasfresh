package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;

/**
 * Decides whether a shipment schedule is a Connect-Transport schedule (its shipping type is the CT one).
 * The default is {@link CTShipperShippingTypeFilter}; a different rule (e.g. the order's shipping type) can replace the bean.
 */
public interface CTShippingTypeFilter
{
	boolean isCTShippingType(@NonNull ShipmentScheduleId shipmentScheduleId);
}
