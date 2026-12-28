package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerLocationId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.product.ProductId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.warehouse.WarehouseId;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;

/**
 * One open shipment schedule line or one return pickup, as input of {@link CTStopBuilder}.
 */
@Value
@Builder
public class CTScheduleLine
{
	/** the order line (shipment schedule) or the return pickup the line is for */
	@NonNull CTItemRef itemRef;
	/** the line's product; {@code null}: the product of the shipment schedule */
	@Nullable ProductId productId;
	@NonNull String orderNo;
	/** The order reference {@code ITEM_DESCRIPTION} starts with: the customer's order reference ({@code C_Order.POReference}) if the order has one, else {@link #orderNo}. */
	@NonNull String orderReference;
	@NonNull String customerNo;
	@NonNull BPartnerLocationId bpartnerLocationId;
	/** {@code M_Warehouse.CarrierPlaceId} of the schedule's warehouse, e.g. {@code 0-55500}; part of the stop key. */
	@NonNull String ctPlaceId;
	@NonNull CTDirection direction;
	@NonNull WarehouseId warehouseId;
	@NonNull CTTourType tourType;
	@NonNull LocalDate runDate;
	@NonNull LocalDate deliveryDate;
	@NonNull String productNo;
	@NonNull String productName;
	@Nullable String productCategoryName;
	/** The quantity sent: the effective QtyToDeliver of the schedule, i.e. what is available for delivery at its warehouse. */
	@NonNull BigDecimal qtyToDeliver;
	/** Per-unit gross weight in kg ({@code M_Product.GrossWeight}). */
	@NonNull BigDecimal unitGrossWeightKg;
	/** of a return pickup line: the pickup's {@code Updated} as selected; the send keys the pickup only if it was not changed since */
	@Nullable Timestamp pickupUpdatedAsRead;

	/** @return the shipment schedule of an order line; fails for a return pickup line */
	@NonNull
	public ShipmentScheduleId getShipmentScheduleId()
	{
		return itemRef.getShipmentScheduleIdNotNull();
	}

	public static class CTScheduleLineBuilder
	{
		/** an order line: the line is for this shipment schedule */
		public CTScheduleLineBuilder shipmentScheduleId(@NonNull final ShipmentScheduleId shipmentScheduleId)
		{
			return itemRef(CTItemRef.ofSchedule(shipmentScheduleId));
		}
	}
}
