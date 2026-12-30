package de.metas.frontend_testing.masterdata.org;

import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;

/**
 * Creates a per-run {@code AD_Org}. A sales order is created in it through
 * {@link de.metas.frontend_testing.masterdata.sales_order.JsonSalesOrderCreateRequest#getOrganisation()}.
 */
@Value
@Builder
@Jacksonized
public class JsonCreateOrgRequest
{
	/**
	 * {@code AD_Org.Name}/{@code Value}, uniquified per run. Defaults to the request's map-key identifier.
	 */
	@Nullable String name;
}
