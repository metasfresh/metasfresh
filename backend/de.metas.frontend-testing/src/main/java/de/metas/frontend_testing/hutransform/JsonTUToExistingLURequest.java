package de.metas.frontend_testing.hutransform;

import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.JsonCreateMasterdataResponse;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Request to pack an existing TU onto an existing LU, i.e. the HU-editor "Transform" action
 * "put a TU onto an existing LU" ({@code HUTransformService#tuToExistingLU}).
 * Both HUs are given as masterdata identifiers (e.g. a {@code handlingUnits} key, or {@code lu1} registered by an expectation).
 */
@Value
@Builder
@Jacksonized
public class JsonTUToExistingLURequest
{
	@NonNull Identifier tu;
	@NonNull Identifier lu;
	@Nullable JsonCreateMasterdataResponse masterdata;
	@Nullable Map<String, Object> context;
}
