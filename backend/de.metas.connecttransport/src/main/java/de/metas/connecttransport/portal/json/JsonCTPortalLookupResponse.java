package de.metas.connecttransport.portal.json;

import com.google.common.collect.ImmutableList;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

/** The answer of a portal lookup: every sales order that matched, each with all its stops. */
@Value
@Builder
@Jacksonized
public class JsonCTPortalLookupResponse
{
	@NonNull @Singular ImmutableList<JsonCTPortalOrder> orders;
}
