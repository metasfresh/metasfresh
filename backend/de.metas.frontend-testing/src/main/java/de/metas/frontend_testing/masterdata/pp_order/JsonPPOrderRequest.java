package de.metas.frontend_testing.masterdata.pp_order;

import de.metas.frontend_testing.masterdata.Identifier;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Map;

@Value
@Builder
@Jacksonized
public class JsonPPOrderRequest
{
	@NonNull Identifier warehouse;
	@NonNull Identifier product;
	@NonNull BigDecimal qty;
	@NonNull ZonedDateTime datePromised;
	@Nullable Identifier salesOrderLine;
	@Nullable Identifier lutuConfigurationTU;
	@Nullable Identifier piItemProduct;

	/**
	 * {@code PP_Order.PlanningStatus} code to move the new order to, through the «Produzieren» dialog's transition
	 * ({@code IHUPPOrderBL.processPlanning}): {@code R} (review) or {@code C} (complete, i.e. «Verarbeiten»); unset keeps planning
	 */
	@Nullable String planningStatus;

	/** true: close the order after it is created (document action Close, which completes the planning first) */
	@Nullable Boolean close;

	@Nullable Map<String, Line> lines;

	//
	//
	//

	@Value
	@Builder
	@Jacksonized
	public static class Line
	{
		@NonNull Identifier product;
		@Nullable String expectedPickingInstruction;

		/** Set raw (not trimmed) on the matched PP_Order_BOMLine before {@link #expectedPickingInstruction} is checked. */
		@Nullable String pickingInstruction;
	}
}
