package de.metas.connecttransport.rest;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.math.BigDecimal;

/** A product of the order on a stop: its search key and the planned quantity of the delivery planning */
@Value
@Builder
@Jacksonized
public class JsonCTPortalProduct
{
	/** {@code M_Product.Value} */
	@NonNull String productNo;
	@NonNull BigDecimal qty;
	/** X12DE355 of the quantity's unit */
	@NonNull String uomCode;
}
