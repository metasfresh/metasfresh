package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import lombok.Value;

import java.math.BigDecimal;

@Value
public class CTStopItem
{
	@NonNull ShipmentScheduleId shipmentScheduleId;
	@NonNull String orderNo;
	@NonNull String productNo;
	@NonNull String productName;
	@NonNull BigDecimal qty;
	/** Per-unit gross weight in kg. */
	@NonNull BigDecimal weightKg;
}
