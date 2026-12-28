package de.metas.connecttransport.send.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.math.BigDecimal;

/** One item (order line) of a {@link JsonCTStop}, as handed to the Connect-Transport export script. */
@Value
@Builder
@Jacksonized
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonCTStopItem
{
	/** the shipment schedule of an order line; {@code null} for a return pickup */
	@Nullable Integer shipmentScheduleId;
	/** the return pickup ({@code M_ReturnPickup_ID}) of a pickup item; {@code null} for an order line */
	@Nullable Integer returnPickupId;
	@NonNull String orderNo;
	/** the order reference {@code ITEM_DESCRIPTION} starts with: the customer's order reference ({@code C_Order.POReference}) if the order has one, else {@link #orderNo} */
	@NonNull String orderReference;
	/** the quantity sent: what is available for delivery at the warehouse (effective QtyToDeliver of the shipment schedule) */
	@NonNull BigDecimal qty;
	@NonNull String productNo;
	@NonNull String productName;
	/** {@code M_Product.Manufacturer_ID} partner name */
	@Nullable String brand;
	@Nullable String gtin;
	/** per-unit gross weight in kg */
	@NonNull BigDecimal unitGrossWeightKg;
	@NonNull BigDecimal spaceQty;
	/** {@code C_OrderLine.PriceActual} */
	@Nullable BigDecimal priceActual;
	/** {@code C_OrderLine.EndCustomerReference} */
	@Nullable String endCustomerReference;
}
