package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import lombok.NonNull;
import lombok.Value;

import java.math.BigDecimal;
import java.time.LocalDate;

@Value
public class CTStop
{
	@NonNull String key;
	@NonNull LocalDate runDate;
	@NonNull LocalDate deliveryDate;
	@NonNull CTTourType tourType;
	@NonNull CTDirection direction;
	int bpartnerLocationId;
	int warehouseId;
	@NonNull ImmutableList<CTStopItem> items;
	/** ORDER_WEIGHT in kg, capped at {@link CTStopBuilder#MAX_WEIGHT_KG}. */
	@NonNull BigDecimal weightKg;
	/** Space, capped at {@link CTStopBuilder#MAX_SPACE}; 0 for pickups. */
	@NonNull BigDecimal space;
}
