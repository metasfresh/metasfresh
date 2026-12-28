package de.metas.connecttransport.send;

import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.util.Check;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;

/** What a stop item is: an order line (its shipment schedule) or a return pickup; exactly one of the two. */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class CTItemRef
{
	@Nullable ShipmentScheduleId shipmentScheduleIdOrNull;
	@Nullable ReturnPickupId returnPickupIdOrNull;

	public static CTItemRef ofSchedule(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		return new CTItemRef(shipmentScheduleId, null);
	}

	public static CTItemRef ofPickup(@NonNull final ReturnPickupId returnPickupId)
	{
		return new CTItemRef(null, returnPickupId);
	}

	public boolean isPickup()
	{
		return returnPickupIdOrNull != null;
	}

	@NonNull
	public ShipmentScheduleId getShipmentScheduleIdNotNull()
	{
		return Check.assumeNotNull(shipmentScheduleIdOrNull, "{} is an order line item", this);
	}

	@NonNull
	public ReturnPickupId getReturnPickupIdNotNull()
	{
		return Check.assumeNotNull(returnPickupIdOrNull, "{} is a return pickup item", this);
	}
}
