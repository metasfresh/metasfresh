package de.metas.connecttransport.rest;

import de.metas.Profiles;
import de.metas.connecttransport.portal.CTPortalLookupService;
import de.metas.util.StringUtils;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * The read API of the customer's portal (AC28): delivery status and proof of delivery of a sales order. Every call needs the token of a metasfresh API user
 * (as all of {@code /api/v2}); there is no anonymous access. An order is looked up by its metasfresh order no., by the customer's reference or by a stop key;
 * the answer has every stop of each completed, closed or reactivated sales order found, or is 404 if none matched. Like all of {@code /connecttransport/**} the calls bypass the API audit
 * (migration 5841800): the audit would keep the answers, with the delivery notes and the PDFs.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping(CTPortalRestController.ENDPOINT)
@Profile(Profiles.PROFILE_App)
public class CTPortalRestController
{
	public static final String ENDPOINT = MetasfreshRestAPIConstants.ENDPOINT_API_V2 + "/connecttransport/portal";

	@NonNull private final CTPortalLookupService lookupService;

	/**
	 * Exactly one of the parameters: query parameters, not path variables, because a customer reference may contain {@code /}.
	 */
	@ApiResponses({
			@ApiResponse(code = 200, message = "The sales orders found, each with all its stops"),
			@ApiResponse(code = 400, message = "Not exactly one of documentNo, customerReference, orderKey"),
			@ApiResponse(code = 401, message = "No valid API token"),
			@ApiResponse(code = 404, message = "No completed, closed or reactivated sales order matched") })
	@GetMapping("/orders")
	public ResponseEntity<JsonCTPortalLookupResponse> getOrders(
			@ApiParam("metasfresh order no. of the sales order") //
			@RequestParam(name = "documentNo", required = false) @Nullable final String documentNo,
			@ApiParam("the customer's own order reference: POReference or ExternalId (externalHeaderId of the order candidate) of the sales order") //
			@RequestParam(name = "customerReference", required = false) @Nullable final String customerReference,
			@ApiParam("ORDER_KEY of a stop, with or without the A_/Z_ prefix; also the key of a stop the order left") //
			@RequestParam(name = "orderKey", required = false) @Nullable final String orderKey)
	{
		final String documentNoNorm = StringUtils.trimBlankToNull(documentNo);
		final String customerReferenceNorm = StringUtils.trimBlankToNull(customerReference);
		final String orderKeyNorm = StringUtils.trimBlankToNull(orderKey);
		final long given = Stream.of(documentNoNorm, customerReferenceNorm, orderKeyNorm).filter(Objects::nonNull).count();
		if (given != 1)
		{
			return ResponseEntity.badRequest().build();
		}
		if (documentNoNorm != null)
		{
			return okOrNotFound(lookupService.getByDocumentNo(documentNoNorm));
		}
		if (customerReferenceNorm != null)
		{
			return okOrNotFound(lookupService.getByCustomerReference(customerReferenceNorm));
		}
		return okOrNotFound(lookupService.getByOrderKey(orderKeyNorm));
	}

	@ApiResponses({
			@ApiResponse(code = 200, message = "The proof-of-delivery PDF of the stop"),
			@ApiResponse(code = 401, message = "No valid API token"),
			@ApiResponse(code = 404, message = "No proof of delivery for the key") })
	@GetMapping("/proofOfDelivery")
	public ResponseEntity<byte[]> getProofOfDelivery(
			@ApiParam(required = true, value = "ORDER_KEY of the stop, with or without the A_/Z_ prefix") //
			@RequestParam("orderKey") @NonNull final String orderKey)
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
