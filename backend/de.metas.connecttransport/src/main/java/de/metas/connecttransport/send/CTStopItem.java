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
	/** See {@link CTScheduleLine#getOrderReference()}. */
	@NonNull String orderReference;
	@NonNull String productNo;
	@NonNull String productName;
	@NonNull BigDecimal qty;
	/** Per-unit gross weight in kg. */
	@NonNull BigDecimal weightKg;
	/** Quantity that counts as space: the sent quantity of a delivery line of a non-excluded category, else 0. */
	@NonNull BigDecimal spaceQty;
}
