package de.metas.connecttransport.portal.json;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.google.common.collect.ImmutableList;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.time.Instant;
import java.time.LocalDate;

/**
 * A delivery (stop) of a sales order as Connect-Transport reported it, with the products of this order on it. An entry without {@code orderKey} is the part of
 * the order that is on no stop now: not sent yet, or back after a red stop (then with the result of that stop) until the next run takes it. A stop the order
 * left (red stop, cancelled tour, not delivered by the end of the day) stays listed as {@link JsonCTPortalStopStatus#FAILED}, with the time and the delivery
 * note of its result.
 */
@Value
@Builder
@Jacksonized
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JsonCTPortalStop
{
	/** the stop key metasfresh sent as {@code ORDER_KEY} (without the {@code A_}/{@code Z_} prefix); the key of the proof-of-delivery download */
	@Nullable String orderKey;
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
	@Nullable LocalDate runDate;
	@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
	@Nullable LocalDate deliveryDate;
	/** empty if the order part was never sent */
	@Nullable JsonCTPortalStopStatus status;
	/** the Connect-Transport tour ({@code TOUR_REF}) of the last {@code tour_assigned} */
	@Nullable String tourRef;
	/** the position of the stop on its tour ({@code NR}) */
	@Nullable Integer stopNo;
	/** {@code ETA_ARRIVED} of the last {@code tour_assigned} */
	@JsonFormat(shape = JsonFormat.Shape.STRING)
	@Nullable Instant expectedArrival;
	/** {@code ETA_DONE} of the last {@code tour_assigned} */
	@JsonFormat(shape = JsonFormat.Shape.STRING)
	@Nullable Instant expectedDone;
	/** {@code ORDER_RESULT_CODE} of the result of a delivered or cancelled stop; empty for a stop the order left (then the code is in its delivery note, if the result had one) */
	@Nullable Integer resultCode;
	/** the text of the result code as spec 1.9 lists it; empty for a code not in the list */
	@Nullable String resultCodeText;
	/** when the stop was finished or cancelled */
	@JsonFormat(shape = JsonFormat.Shape.STRING)
	@Nullable Instant resultAt;
	/** the delivery note of the last result (result, time, the driver's text, signee), as attached to the shipment */
	@Nullable String deliveryNote;
	/** true if the proof-of-delivery PDF can be downloaded with {@code orderKey} */
	boolean proofOfDeliveryAvailable;
	@NonNull @Singular ImmutableList<JsonCTPortalProduct> products;
}
