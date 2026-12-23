package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.warehouse.WarehouseId;

import java.math.BigDecimal;
import java.time.LocalDate;

@Value
public class CTStop
{
	@NonNull CTStopKey key;
	@NonNull LocalDate runDate;
	@NonNull LocalDate deliveryDate;
	@NonNull CTTourType tourType;
	@NonNull CTDirection direction;
	@NonNull BPartnerLocationId bpartnerLocationId;
	@NonNull WarehouseId warehouseId;
	@NonNull ImmutableList<CTStopItem> items;
	/** ORDER_WEIGHT in kg, capped at {@link CTStopBuilder#MAX_WEIGHT_KG}. */
	@NonNull BigDecimal weightKg;
	/** Space, capped at {@link CTStopBuilder#MAX_SPACE}; 0 for pickups. */
	@NonNull BigDecimal space;
}
