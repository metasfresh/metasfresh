package de.metas.frontend_testing.masterdata.ct_tour;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.util.List;

@Value
@Builder
@Jacksonized
public class JsonCTTourResponse
{
	int ctTourId;
	@NonNull String tourRef;
	/** the stops of the tour, in stop order */
	@NonNull List<Integer> deliveryPlanningIds;
}
