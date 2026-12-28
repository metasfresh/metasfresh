package de.metas.connecttransport.rest;

import de.metas.Profiles;
import de.metas.connecttransport.portal.CTPortalLookupService;
import de.metas.util.web.MetasfreshRestAPIConstants;
import io.swagger.annotations.ApiParam;
import io.swagger.annotations.ApiResponse;
import io.swagger.annotations.ApiResponses;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The read API of the customer's portal (AC28): delivery status and proof of delivery of a sales order. Every call needs the token of a metasfresh API user
 * (as all of {@code /api/v2}); there is no anonymous access. An order is looked up by its metasfresh order no., by the customer's reference or by a stop key;
 * the answer has every stop of each order found, or is 404 if no sales order matched.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping(CTPortalRestController.ENDPOINT)
@Profile(Profiles.PROFILE_App)
public class CTPortalRestController
{
	public static final String ENDPOINT = MetasfreshRestAPIConstants.ENDPOINT_API_V2 + "/connecttransport/portal";

	@NonNull private final CTPortalLookupService lookupService;

	@ApiResponses({
			@ApiResponse(code = 200, message = "The sales orders with the number and their stops"),
			@ApiResponse(code = 401, message = "No valid API token"),
			@ApiResponse(code = 404, message = "No sales order with the number") })
	@GetMapping("/orders/byDocumentNo/{documentNo}")
	public ResponseEntity<JsonCTPortalLookupResponse> getByDocumentNo(
			@ApiParam(required = true, value = "metasfresh order no. of the sales order") //
			@PathVariable("documentNo") @NonNull final String documentNo)
	{
		return okOrNotFound(lookupService.getByDocumentNo(documentNo));
	}

	@ApiResponses({
			@ApiResponse(code = 200, message = "The sales orders with the reference and their stops"),
			@ApiResponse(code = 401, message = "No valid API token"),
			@ApiResponse(code = 404, message = "No sales order with the reference") })
	@GetMapping("/orders/byCustomerReference/{customerReference}")
	public ResponseEntity<JsonCTPortalLookupResponse> getByCustomerReference(
			@ApiParam(required = true, value = "the customer's own order reference (POReference of the sales order)") //
			@PathVariable("customerReference") @NonNull final String customerReference)
	{
		return okOrNotFound(lookupService.getByCustomerReference(customerReference));
	}

	@ApiResponses({
			@ApiResponse(code = 200, message = "The sales orders on the stop, each with all its stops"),
			@ApiResponse(code = 401, message = "No valid API token"),
			@ApiResponse(code = 404, message = "No sales order on a stop with the key") })
	@GetMapping("/orders/byOrderKey/{orderKey}")
	public ResponseEntity<JsonCTPortalLookupResponse> getByOrderKey(
			@ApiParam(required = true, value = "ORDER_KEY of the stop, with or without the A_/Z_ prefix") //
			@PathVariable("orderKey") @NonNull final String orderKey)
	{
		return okOrNotFound(lookupService.getByOrderKey(orderKey));
	}

	@ApiResponses({
			@ApiResponse(code = 200, message = "The proof-of-delivery PDF of the stop"),
			@ApiResponse(code = 401, message = "No valid API token"),
			@ApiResponse(code = 404, message = "No proof of delivery for the key") })
	@GetMapping("/stops/{orderKey}/proofOfDelivery")
	public ResponseEntity<byte[]> getProofOfDelivery(
			@ApiParam(required = true, value = "ORDER_KEY of the stop, with or without the A_/Z_ prefix") //
			@PathVariable("orderKey") @NonNull final String orderKey)
	{
		return lookupService.getProofOfDelivery(orderKey)
				.map(pod -> {
					final HttpHeaders headers = new HttpHeaders();
					headers.setContentType(MediaType.APPLICATION_PDF);
					headers.setContentDisposition(ContentDisposition.builder("attachment").filename(pod.getFileName()).build());
					return ResponseEntity.ok().headers(headers).body(pod.getContent());
				})
				.orElseGet(() -> ResponseEntity.notFound().build());
	}

	private static ResponseEntity<JsonCTPortalLookupResponse> okOrNotFound(final JsonCTPortalLookupResponse response)
	{
		return response.getOrders().isEmpty() ? ResponseEntity.notFound().build() : ResponseEntity.ok(response);
	}
}
