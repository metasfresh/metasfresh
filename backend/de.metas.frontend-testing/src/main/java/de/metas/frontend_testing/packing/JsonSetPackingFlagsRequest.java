package de.metas.frontend_testing.packing;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;

@Value
@Builder
@Jacksonized
public class JsonSetPackingFlagsRequest
{
	/** {@code M_HU_PI_Item_Product_ID} */
	int huPIItemProductId;

	/** {@code M_HU_PI_Item_Product.IsDefaultForProduct}; {@code null} leaves it unchanged. */
	@Nullable Boolean isDefaultForProduct;
}
