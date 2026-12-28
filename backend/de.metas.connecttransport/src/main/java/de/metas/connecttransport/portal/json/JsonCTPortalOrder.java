package de.metas.connecttransport.portal.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.google.common.collect.ImmutableList;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;

/** A sales order of the portal lookup with its stops: first the stops in the order of their run, then (if any) the part of the order that is on no stop now. */
@Value
@Builder
@Jacksonized
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonCTPortalOrder
{
	/** the metasfresh order no. */
	@NonNull String documentNo;
	/** the customer's order reference ({@code C_Order.POReference}) */
	@Nullable String poReference;
	/** the customer's supplier order reference ({@code C_Order.ExternalId}, from the order candidate's {@code externalHeaderId}) */
	@Nullable String externalId;
	/** the search key of the customer ({@code C_BPartner.Value}): a reference is unique per customer only */
	@NonNull String bpartnerNo;
	@NonNull @Singular ImmutableList<JsonCTPortalStop> stops;
}
