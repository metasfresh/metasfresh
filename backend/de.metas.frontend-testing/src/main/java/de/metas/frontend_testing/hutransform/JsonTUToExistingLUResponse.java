package de.metas.frontend_testing.hutransform;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.util.List;

@Value
@Builder
@Jacksonized
public class JsonTUToExistingLUResponse
{
	@NonNull String luHuId;
	/** {@code M_HU_ID}s of the TUs that now sit under the LU because of this call */
	@NonNull List<String> addedTuHuIds;
}
