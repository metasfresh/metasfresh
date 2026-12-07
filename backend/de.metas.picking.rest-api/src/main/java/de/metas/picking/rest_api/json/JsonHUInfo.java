package de.metas.picking.rest_api.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.metas.common.handlingunits.JsonHUQRCode;
import de.metas.common.handlingunits.JsonHUType;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.math.BigDecimal;

@Value
@Builder
@Jacksonized
public class JsonHUInfo
{
	@Nullable String id;
	@NonNull JsonHUType unitType;
	@Nullable @JsonInclude(JsonInclude.Include.NON_NULL) Integer qtyTUs;
	@Nullable JsonHUQRCode huQRCode;

	// Product info for overdelivery detection (see PickLineScanScreen)
	@Nullable @JsonInclude(JsonInclude.Include.NON_NULL) String productNo;
	@Nullable @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal productQty;
	@Nullable @JsonInclude(JsonInclude.Include.NON_NULL) String productUom;
	/** {@link #productQty} converted to the UOM of the picking job line the request was made for; set only if the request asks for it, names a line, and that line's job limits a pick to the HU qty */
	@Nullable @JsonInclude(JsonInclude.Include.NON_NULL) BigDecimal productQtyInLineUom;
}
