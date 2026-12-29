package de.metas.frontend_testing.packing;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

/** The values before the change, to restore them afterwards. */
@Value
@Builder
@Jacksonized
public class JsonSetPackingFlagsResponse
{
	int huPIItemProductId;
	Boolean isDefaultForProduct;
}
