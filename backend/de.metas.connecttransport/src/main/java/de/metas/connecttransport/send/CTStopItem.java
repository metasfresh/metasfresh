package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import de.metas.product.ProductId;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.math.BigDecimal;

@Value
public class CTStopItem
{
	@NonNull CTItemRef itemRef;
	/** {@code null}: the product of the item's shipment schedule */
	@Nullable ProductId productId;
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

	/** @return the shipment schedule of an order line item; fails for a return pickup item */
	@NonNull
	public ShipmentScheduleId getShipmentScheduleId()
	{
		return itemRef.getShipmentScheduleIdNotNull();
	}
}
