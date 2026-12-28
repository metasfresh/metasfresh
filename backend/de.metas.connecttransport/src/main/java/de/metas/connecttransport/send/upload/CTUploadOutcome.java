package de.metas.connecttransport.send.upload;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import de.metas.common.util.CoalesceUtil;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.util.Check;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.springframework.http.HttpStatus;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * What a failed upload of an order file means for Connect-Transport: the {@link HttpUploadFailure} of the error callback (kind, HTTP status,
 * response body) read with the answers Connect-Transport gives. {@link Kind} is the single place of the classification rules.
 * <p>
 * A failure without an upload failure (the SFTP delivery, a failure while building the file, ...) is a {@link Kind#TRANSPORT} outcome: it keeps
 * its semantics (failed, retried).
 */
@Value
@Builder
public class CTUploadOutcome
{
	public enum Kind
	{
		/** HTTP 5xx, the transient 408 and 429, or any status below 400 that is no success: none at all, a redirect (not "Import failed"): nothing imported, the final send is retried */
		REJECTED_RETRY,
		/** HTTP 4xx other than 408 and 429 (not "Import failed"): nothing imported, not retried */
		REJECTED_FINAL,
		/** HTTP >= 400 with reason "Import failed": the file was imported except the failing steps; counts as sent */
		PARTLY_IMPORTED,
		/** No answer within the read timeout: counts as sent */
		UNKNOWN,
		/** No connection, upload not completed, or any other failure: retried */
		TRANSPORT
	}

	/** One failing step of a partly imported file: an order (with its key) or a tour (with its reference) */
	@Value
	@Builder
	public static class FailedStep
	{
		@Nullable String orderKey;
		@Nullable String tourRef;
		@Nullable String code;
		@NonNull String error;
	}

	/** The column {@code CT_Send.ErrorMsg} has 2000 characters. */
	public static final int MAX_STORED_MESSAGE_LENGTH = 2000;

	/** A reason or a list of failing steps shown to the dispatcher (notice, {@code AD_Issue}) is cut here: a response body can be a whole page. */
	public static final int MAX_TEXT_LENGTH = 1000;

	/** What a failed step list or an excerpt parameter of a notice shows when there is nothing to name */
	private static final String NOTHING = "-";
	private static final String REASON_IMPORT_FAILED = "Import failed";
	/** The text of {@code CT_Send.ErrorMsg} and the {@code AD_Issue} (English, for support); the dispatcher gets the translated notice of its own */
	private static final String REASON_TRANSPORT = "No connection to Connect-Transport, or the upload was not completed";
	private static final ObjectMapper objectMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();

	@NonNull Kind kind;
	@Nullable Integer httpCode;
	/** what Connect-Transport answered; for a TRANSPORT failure (no connection, upload not completed) a readable text; {@code null} for a timeout and without an upload failure */
	@Nullable String reason;
	@NonNull @Builder.Default ImmutableList<FailedStep> failedSteps = ImmutableList.of();
	/** Partly imported without a failing step found in {@code result} (unexpected structure): an excerpt of {@code result} to tell the dispatcher something */
	@Nullable String resultExcerpt;

	/** @param uploadFailure how the upload failed; {@code null} if the failure was no upload failure (the plain message is kept by the caller) */
	@NonNull
	public static CTUploadOutcome of(@Nullable final HttpUploadFailure uploadFailure)
	{
		if (uploadFailure == null)
		{
			return builder().kind(Kind.TRANSPORT).build();
		}

		switch (uploadFailure.getKind())
		{
			case TIMEOUT:
				return builder().kind(Kind.UNKNOWN).build();
			case HTTP_STATUS:
				return parseHttp(CoalesceUtil.coalesceNotNull(uploadFailure.getHttpStatus(), 0), uploadFailure.getResponseBody());
			default:
				return builder().kind(Kind.TRANSPORT).reason(REASON_TRANSPORT).build();
		}
	}

	private static CTUploadOutcome parseHttp(final int httpCode, @NonNull final String body)
	{
		final JsonNode response = readJson(body);
		final String reason = cut(response != null && response.hasNonNull("reason") ? response.get("reason").asText() : body);

		if (REASON_IMPORT_FAILED.equals(reason))
		{
			final ImmutableList<FailedStep> failedSteps = parseFailedSteps(response);
			return builder().kind(Kind.PARTLY_IMPORTED).httpCode(httpCode).reason(reason).failedSteps(failedSteps)
					.resultExcerpt(failedSteps.isEmpty() && response != null && !response.path("result").isMissingNode() ? cut(response.path("result").toString()) : null)
					.build();
		}
		return builder()
				.kind(isRefusedForGood(httpCode) ? Kind.REJECTED_FINAL : Kind.REJECTED_RETRY)
				.httpCode(httpCode)
				.reason(reason)
				.build();
	}

	/** @see Kind#REJECTED_FINAL */
	private static boolean isRefusedForGood(final int httpCode)
	{
		return HttpStatus.Series.resolve(httpCode) == HttpStatus.Series.CLIENT_ERROR
				&& httpCode != HttpStatus.REQUEST_TIMEOUT.value()
				&& httpCode != HttpStatus.TOO_MANY_REQUESTS.value();
	}

	/**
	 * In the answer of Connect-Transport, {@code result} holds, per tour, a list of processing steps; a failing step has an {@code error}. The nesting is walked (arrays and
	 * objects at any depth) and every object with a non-empty {@code error} or {@code code} is a failing step.
	 */
	private static ImmutableList<FailedStep> parseFailedSteps(@Nullable final JsonNode response)
	{
		final ImmutableList.Builder<FailedStep> steps = ImmutableList.builder();
		if (response != null)
		{
			collectFailedSteps(response.path("result"), steps);
		}
		return steps.build();
	}

	private static void collectFailedSteps(@NonNull final JsonNode node, @NonNull final ImmutableList.Builder<FailedStep> steps)
	{
		// a failing step has an `error`; the step of a tour with too many stops carries the `code` MAX_TOUR_STOPS_EXCEEDED, a working one only returncode and message
		if (node.isObject() && (text(node, "error") != null || text(node, "code") != null))
		{
			final String returnCode = text(node, "returncode");
			final String code = text(node, "code");
			steps.add(FailedStep.builder()
					.orderKey(text(node, "order_key"))
					.tourRef(text(node, "tour_ref"))
					.code(returnCode != null && code != null ? returnCode + "/" + code : CoalesceUtil.coalesce(returnCode, code))
					.error(CoalesceUtil.coalesceNotNull(text(node, "error"), code))
					.build());
			return;
		}
		if (node.isContainerNode())
		{
			node.forEach(child -> collectFailedSteps(child, steps));
		}
	}

	/** @return what Connect-Transport answered to a rejected file, e.g. {@code HTTP 400: Invalid token} */
	@NonNull
	public String describeRejection()
	{
		return "HTTP " + httpCode + ": " + reason;
	}

	/** @return {@code true} if failing steps were found in {@code result} of a partly imported file */
	public boolean hasFailedSteps()
	{
		return !failedSteps.isEmpty();
	}

	/** @return the failing orders, each with its key without the {@code A_} / {@code Z_} side prefix and the error text of Connect-Transport; {@code -} if none failed */
	@NonNull
	public String describeFailedOrders()
	{
		return describeSteps(step -> step.getOrderKey() != null, step -> stripSidePrefix(Objects.requireNonNull(step.getOrderKey())));
	}

	/** @return the failing tours (steps without an order key), each with its reference and the error text of Connect-Transport; {@code -} if none failed */
	@NonNull
	public String describeFailedTours()
	{
		return describeSteps(step -> step.getOrderKey() == null, step -> CoalesceUtil.coalesceNotNull(step.getTourRef(), NOTHING));
	}

	/** @return an excerpt of {@code result} of a partly imported file in which no failing step was found; {@code -} without {@code result} */
	@NonNull
	public String describeResultExcerpt()
	{
		return resultExcerpt != null ? resultExcerpt : NOTHING;
	}

	@NonNull
	private String describeSteps(@NonNull final Predicate<FailedStep> filter, @NonNull final Function<FailedStep, String> name)
	{
		final String steps = failedSteps.stream()
				.filter(filter)
				.map(step -> name.apply(step) + (step.getCode() != null ? " (" + step.getCode() + ")" : "") + ": " + step.getError())
				.collect(Collectors.joining("; "));
		return steps.isEmpty() ? NOTHING : cut(steps);
	}

	/** @return {@code true} for an upload without response that did not reach Connect-Transport completely: no connection, or the upload was not completed */
	public boolean isUploadTransportFailure()
	{
		return kind == Kind.TRANSPORT && reason != null;
	}

	/** @return the text stored in {@code CT_Send.ErrorMsg} */
	@NonNull
	public String toStoredMessage()
	{
		final String text;
		switch (kind)
		{
			case REJECTED_FINAL:
			case REJECTED_RETRY:
				text = describeRejection();
				break;
			case PARTLY_IMPORTED:
				text = hasFailedSteps()
						? "Import failed for orders: " + describeFailedOrders() + "; tours: " + describeFailedTours()
						: "Import failed: " + describeResultExcerpt();
				break;
			default:
				text = kind.name();
		}
		return StringUtils.trunc(text, MAX_STORED_MESSAGE_LENGTH);
	}

	/**
	 * @param routeMessage the message of the failed call (e.g. "Connection refused", or the plain message of an SFTP / file-building failure)
	 * @return the text stored in {@code CT_Send.ErrorMsg} for a failure without an answer of Connect-Transport: the readable reason of an upload
	 * without response, followed by the route's message that names the cause; a plain message as it is
	 */
	@NonNull
	public String toStoredMessage(@NonNull final String routeMessage)
	{
		final String text;
		if (reason == null)
		{
			text = routeMessage;
		}
		else if (Check.isBlank(routeMessage))
		{
			text = reason;
		}
		else
		{
			text = reason + " (" + routeMessage + ")";
		}
		return StringUtils.trunc(text, MAX_STORED_MESSAGE_LENGTH);
	}

	@NonNull
	private static String cut(@NonNull final String text)
	{
		return StringUtils.trunc(text, MAX_TEXT_LENGTH);
	}

	@NonNull
	public static String stripSidePrefix(@NonNull final String orderKey)
	{
		return orderKey.startsWith("A_") || orderKey.startsWith("Z_") ? orderKey.substring(2) : orderKey;
	}

	@Nullable
	private static String text(@NonNull final JsonNode node, @NonNull final String field)
	{
		return node.hasNonNull(field) && !Check.isBlank(node.get(field).asText()) ? node.get(field).asText() : null;
	}

	@Nullable
	private static JsonNode readJson(@NonNull final String text)
	{
		try
		{
			final JsonNode node = objectMapper.readTree(text);
			return node != null && node.isObject() ? node : null;
		}
		catch (final JsonProcessingException e)
		{
			// the body of an error page (or any other text) is no JSON: it is then the reason itself
			return null;
		}
	}
}
