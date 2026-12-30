package de.metas.frontend_testing.masterdata.ct_tour;

import de.metas.frontend_testing.masterdata.Identifier;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.util.List;

/**
 * A Connect-Transport tour ({@code CT_Tour}) with its stops, as the carrier's {@code tour_assigned} feedback leaves it.
 */
@Value
@Builder
@Jacksonized
public class JsonCTTourRequest
{
	/**
	 * Completed sales orders whose delivery plannings are the stops of the tour, in stop order. Their shipper must create delivery plannings
	 * ({@code shippers.<id>.isCreateDeliveryPlanning}).
	 */
	@NonNull List<Identifier> salesOrders;

	/**
	 * When true, a waiting result ({@code CT_PendingResult}, not processed) is created for the first stop of the tour, as a finished result waiting for its PDF.
	 * Primitive boolean: an omitted JSON value defaults to false.
	 */
	boolean isWithPendingResult;
}
