package de.metas.connecttransport.send;

import lombok.NonNull;
import lombok.Value;

import java.math.BigDecimal;

@Value
public class CTStopItem
{
	int shipmentScheduleId;
	@NonNull String orderNo;
	@NonNull String productNo;
	@NonNull String productName;
	@NonNull BigDecimal qty;
	/** Per-unit gross weight in kg. */
	@NonNull BigDecimal weightKg;
}
