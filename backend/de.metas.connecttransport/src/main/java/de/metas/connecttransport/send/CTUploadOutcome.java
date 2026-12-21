package de.metas.connecttransport.send;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import de.metas.util.Check;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.util.stream.Collectors;

/**
 * How an upload of an order file ended, as the Camel route reports it: the message of the error callback is the envelope
 * {@code {"ctUpload":1,"kind":"HTTP"|"TIMEOUT"|"TRANSPORT","httpCode":<int or null>,"body":"<response body>"}}.
 * <p>
 * Any other message (the SFTP delivery, a failure while building the file, ...) is a {@link Kind#TRANSPORT} outcome: it keeps its semantics
 * (failed, retried).
 */
@Value
@Builder
public class CTUploadOutcome
{
	public enum Kind
	{
		/** HTTP 5xx (not "Import failed"): nothing imported, the final send is retried */
		REJECTED_RETRY,
		/** HTTP 4xx (not "Import failed"): nothing imported, not retried */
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

	private static final int ENVELOPE_VERSION = 1;
	private static final String REASON_IMPORT_FAILED = "Import failed";
	private static final String STORED_PREFIX_REJECTED_FINAL = "[REJECTED] ";
	private static final ObjectMapper objectMapper = new ObjectMapper();

	@NonNull Kind kind;
	@Nullable Integer httpCode;
	@Nullable String reason;
	@NonNull @Builder.Default ImmutableList<FailedStep> failedSteps = ImmutableList.of();

	@NonNull
	public static CTUploadOutcome parse(@NonNull final String errorMessage)
	{
		final JsonNode envelope = readJson(errorMessage);
		if (envelope == null || envelope.path("ctUpload").asInt(-1) != ENVELOPE_VERSION)
		{
			return builder().kind(Kind.TRANSPORT).build();
		}

		switch (envelope.path("kind").asText(""))
		{
			case "TIMEOUT":
				return builder().kind(Kind.UNKNOWN).build();
			case "HTTP":
				return parseHttp(envelope.path("httpCode").asInt(0), envelope.path("body").asText(""));
			default:
				return builder().kind(Kind.TRANSPORT).build();
		}
	}

	private static CTUploadOutcome parseHttp(final int httpCode, @NonNull final String body)
	{
		final JsonNode response = readJson(body);
		final String reason = response != null && response.hasNonNull("reason") ? response.get("reason").asText() : body;

		if (REASON_IMPORT_FAILED.equals(reason))
		{
			return builder().kind(Kind.PARTLY_IMPORTED).httpCode(httpCode).reason(reason).failedSteps(parseFailedSteps(response)).build();
		}
		return builder()
				.kind(httpCode >= 500 ? Kind.REJECTED_RETRY : Kind.REJECTED_FINAL)
				.httpCode(httpCode)
				.reason(reason)
				.build();
	}

	private static ImmutableList<FailedStep> parseFailedSteps(@Nullable final JsonNode response)
	{
		final ImmutableList.Builder<FailedStep> steps = ImmutableList.builder();
		if (response != null)
		{
			for (final JsonNode entry : response.path("result"))
			{
				final String error = text(entry, "error");
				if (error == null)
				{
					continue; // a step that worked
				}
				steps.add(FailedStep.builder()
						.orderKey(text(entry, "order_key"))
						.tourRef(text(entry, "tour_ref"))
						.code(text(entry, "returncode") != null ? text(entry, "returncode") : text(entry, "code"))
						.error(error)
						.build());
			}
		}
		return steps.build();
	}

	/** @return the failing steps for the dispatcher: the order keys without the {@code A_} / {@code Z_} side prefix, the tours, each with the error text of Connect-Transport */
	@NonNull
	public String describeFailedSteps()
	{
		return failedSteps.stream()
				.map(step -> (step.getOrderKey() != null ? stripSidePrefix(step.getOrderKey()) : "tour " + step.getTourRef())
						+ (step.getCode() != null ? " (" + step.getCode() + ")" : "")
						+ ": " + step.getError())
				.collect(Collectors.joining("; "));
	}

	/** @return the text stored in {@code CT_Send.ErrorMsg}; rejections that are not retried are marked, see {@link #isRejectedFinal} */
	@NonNull
	public String toStoredMessage()
	{
		final String text;
		switch (kind)
		{
			case REJECTED_FINAL:
				text = STORED_PREFIX_REJECTED_FINAL + "HTTP " + httpCode + ": " + reason;
				break;
			case REJECTED_RETRY:
				text = "HTTP " + httpCode + ": " + reason;
				break;
			case PARTLY_IMPORTED:
				text = "Import failed for: " + describeFailedSteps();
				break;
			default:
				text = kind.name();
		}
		return text.length() > MAX_STORED_MESSAGE_LENGTH ? text.substring(0, MAX_STORED_MESSAGE_LENGTH) : text;
	}

	/** @return {@code true} if the stored message of a failed send says the file was rejected in a way a retry cannot change (HTTP 4xx) */
	public static boolean isRejectedFinal(@Nullable final String storedMessage)
	{
		return storedMessage != null && storedMessage.startsWith(STORED_PREFIX_REJECTED_FINAL);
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
		catch (final Exception e)
		{
			return null;
		}
	}
}
