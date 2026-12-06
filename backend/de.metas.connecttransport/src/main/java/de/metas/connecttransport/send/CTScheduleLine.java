package de.metas.connecttransport.send;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One open shipment schedule line, as input of {@link CTStopBuilder}.
 */
@Value
@Builder
public class CTScheduleLine
{
	int shipmentScheduleId;
	@NonNull String orderNo;
	@NonNull String customerNo;
	int bpartnerLocationId;
	/** {@code CT_PlaceId} of the address, e.g. {@code 0-88486}; part of the stop key. */
	@NonNull String ctPlaceId;
	@NonNull CTDirection direction;
	int warehouseId;
	@NonNull CTTourType tourType;
	@NonNull LocalDate runDate;
	@NonNull LocalDate deliveryDate;
	@NonNull String productNo;
	@NonNull String productName;
	@Nullable String productCategoryName;
	/** Open quantity (effective QtyOrdered minus QtyDelivered). */
	@NonNull BigDecimal openQty;
	/** Per-unit gross weight in kg ({@code M_Product.GrossWeight}). */
	@NonNull BigDecimal unitGrossWeightKg;
}
