package de.metas.connecttransport.send.upload;

import com.google.common.base.Strings;
import de.metas.externalsystem.HttpUploadFailure;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The classes of an upload outcome, interpreted from the failure of the upload (kind, HTTP status, response body). */
public class CTUploadOutcomeTest
{
	private static HttpUploadFailure http(final int code, final String body)
	{
		return HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(code).responseBody(body).build();
	}

	@Test
	public void http5xxWithAnotherReason_isRejectedRetry()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(http(503, "{\"reason\":\"Service unavailable\"}"));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		assertThat(outcome.getHttpCode()).isEqualTo(503);
		assertThat(outcome.getReason()).isEqualTo("Service unavailable");
	}

	@Test
	public void http4xxWithAnotherReason_isRejectedFinal()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(http(400, "{\"reason\":\"Invalid token\"}"));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_FINAL);
		assertThat(outcome.getReason()).isEqualTo("Invalid token");
	}

	/** Not a rejection (that starts at HTTP 400): no status at all, or a redirect that is not followed; nothing imported, so it is retried. */
	@Test
	public void statusBelow400_isRejectedRetry()
	{
		for (final int code : new int[] { 0, 301, 302 })
		{
			assertThat(CTUploadOutcome.of(http(code, "")).getKind()).as("HTTP %s", code).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		}
	}

	/** 408 (request timeout) and 429 (too many requests) are transient: the same file can be accepted later, so they are retried like a 5xx. */
	@Test
	public void transient4xx_isRejectedRetry()
	{
		for (final int code : new int[] { 408, 429 })
		{
			assertThat(CTUploadOutcome.of(http(code, "")).getKind()).as("HTTP %s", code).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		}
	}

	/** A body that is no JSON (an HTML error page of a proxy) is a rejection with the cut body as its reason. */
	@Test
	public void bodyThatIsNoJson_isARejectionWithTheBodyAsReason()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(http(502, "<html>Bad gateway</html>"));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		assertThat(outcome.getReason()).isEqualTo("<html>Bad gateway</html>");
	}

	@Test
	public void importFailed_isPartlyImported_withEveryFailingStep()
	{
		final String body = "{\"result\":["
				+ "{\"order_key\":\"A_20261123-N-17-D-0-90001\",\"returncode\":1302,\"error\":\"Unknown ORDER_KEY\"},"
				+ "{\"tour_ref\":\"Tour 4\",\"code\":20015,\"error\":\"TOUR_NAME too long\"},"
				+ "{\"order_key\":\"Z_20261123-N-18-P-0-90002\",\"returncode\":0}"
				+ "],\"reason\":\"Import failed\"}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.PARTLY_IMPORTED);
		assertThat(outcome.getReason()).isEqualTo("Import failed");
		assertThat(outcome.getFailedSteps()).hasSize(2);
		assertThat(outcome.getFailedSteps().get(0).getOrderKey()).isEqualTo("A_20261123-N-17-D-0-90001");
		assertThat(outcome.getFailedSteps().get(0).getCode()).isEqualTo("1302");
		assertThat(outcome.getFailedSteps().get(0).getError()).isEqualTo("Unknown ORDER_KEY");
		assertThat(outcome.getFailedSteps().get(1).getOrderKey()).as("a failing tour has no order key").isNull();
		assertThat(outcome.getFailedSteps().get(1).getTourRef()).isEqualTo("Tour 4");
		assertThat(outcome.getFailedSteps().get(1).getCode()).isEqualTo("20015");
	}

	@Test
	public void partlyImported_listsTheOrderKeysWithoutThePrefix_andTheToursWithTheirErrorText()
	{
		final String body = "{\"result\":["
				+ "{\"order_key\":\"A_20261123-N-17-D-0-90001\",\"returncode\":1302,\"error\":\"Unknown ORDER_KEY\"},"
				+ "{\"tour_ref\":\"Tour 4\",\"code\":20015,\"error\":\"TOUR_NAME too long\"}],\"reason\":\"Import failed\"}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.describeFailedOrders()).isEqualTo("20261123-N-17-D-0-90001 (1302): Unknown ORDER_KEY");
		assertThat(outcome.describeFailedTours()).isEqualTo("Tour 4 (20015): TOUR_NAME too long");
		assertThat(outcome.toStoredMessage()).isEqualTo("Import failed for orders: 20261123-N-17-D-0-90001 (1302): Unknown ORDER_KEY; tours: Tour 4 (20015): TOUR_NAME too long");
	}

	@Test
	public void timeout_isUnknown()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.TIMEOUT).build());

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.UNKNOWN);
	}

	@Test
	public void transportKind_isTransport()
	{
		assertThat(CTUploadOutcome.of(HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.TRANSPORT).build()).getKind())
				.isEqualTo(CTUploadOutcome.Kind.TRANSPORT);
	}

	/** The SFTP path (and any other failure) reports a plain message without an upload failure: it keeps today's semantics. */
	@Test
	public void noUploadFailure_isTransport_withoutAReason()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(null);
		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.TRANSPORT);
		assertThat(outcome.getReason()).as("the plain message is kept by the caller").isNull();
	}

	@Test
	public void storedMessage_isShortEnoughForTheColumn()
	{
		final StringBuilder steps = new StringBuilder();
		for (int i = 0; i < 500; i++)
		{
			steps.append("{\"order_key\":\"K\",\"error\":\"e\"},");
		}
		final String longBody = "{\"result\":[" + steps + "{\"order_key\":\"L\",\"error\":\"e\"}],\"reason\":\"Import failed\"}";

		final String stored = CTUploadOutcome.of(http(500, longBody)).toStoredMessage();

		assertThat(stored.length()).isLessThanOrEqualTo(CTUploadOutcome.MAX_STORED_MESSAGE_LENGTH);
		// that a rejection for good is not retried is state, not text: status R, see CTSendErrorListenerTest#rejected4xx_noRetryNotifiesOnce
	}

	private static final HttpUploadFailure NO_RESPONSE = HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.TRANSPORT).build();

	@Test
	public void storedMessageOfATransportFailure_isTheReasonFollowedByTheRouteMessage()
	{
		assertThat(CTUploadOutcome.of(NO_RESPONSE).toStoredMessage("Connection refused"))
				.isEqualTo("No connection to Connect-Transport, or the upload was not completed (Connection refused)");
	}

	@Test
	public void storedMessageOfATransportFailure_withABlankRouteMessage_isTheReason()
	{
		assertThat(CTUploadOutcome.of(NO_RESPONSE).toStoredMessage(" "))
				.isEqualTo("No connection to Connect-Transport, or the upload was not completed");
	}

	@Test
	public void storedMessageOfATransportFailure_isShortEnoughForTheColumn()
	{
		final String longMessage = Strings.repeat("x", 3 * CTUploadOutcome.MAX_STORED_MESSAGE_LENGTH);

		assertThat(CTUploadOutcome.of(NO_RESPONSE).toStoredMessage(longMessage))
				.hasSizeLessThanOrEqualTo(CTUploadOutcome.MAX_STORED_MESSAGE_LENGTH)
				.startsWith("No connection to Connect-Transport, or the upload was not completed (xxx");
	}

	@Test
	public void storedMessageOfAPlainFailure_isTheRouteMessageAsItIs()
	{
		assertThat(CTUploadOutcome.of(null).toStoredMessage("SFTP connection refused")).isEqualTo("SFTP connection refused");
	}

	/** Connect-Transport answers {@code result} as one list of steps per tour: an array of arrays. */
	@Test
	public void importFailed_resultAsOneListPerTour_isWalked()
	{
		final String body = "{\"status\":\"500 Internal Server Error\",\"reason\":\"Import failed\",\"result\":["
				+ "[{\"tour_ref\":\"Tour A\",\"returncode\":0,\"message\":\"ok\"},{\"order_key\":\"A_K1\",\"returncode\":1302,\"error\":\"Unknown ORDER_KEY\"}],"
				+ "[{\"tour_ref\":\"Tour B\",\"code\":\"MAX_TOUR_STOPS_EXCEEDED\",\"returncode\":20015,\"error\":\"Too many stops\"}]]}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.PARTLY_IMPORTED);
		assertThat(outcome.getFailedSteps()).hasSize(2);
		assertThat(outcome.getFailedSteps().get(0).getOrderKey()).isEqualTo("A_K1");
		assertThat(outcome.getFailedSteps().get(1).getTourRef()).isEqualTo("Tour B");
		assertThat(outcome.getFailedSteps().get(1).getCode()).as("both the numeric and the symbolic code are kept").isEqualTo("20015/MAX_TOUR_STOPS_EXCEEDED");
	}

	@Test
	public void importFailed_resultAsObjectOfLists_isWalked()
	{
		final String body = "{\"reason\":\"Import failed\",\"result\":{\"Tour A\":[{\"order_key\":\"Z_K9\",\"returncode\":1304,\"error\":\"Bad stop\"}]}}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.getFailedSteps()).hasSize(1);
		assertThat(outcome.describeFailedOrders()).isEqualTo("K9 (1304): Bad stop");
		assertThat(outcome.describeFailedTours()).isEqualTo("-");
	}

	/** No failing step found in a structure nobody expected: the notice still says something (an excerpt), not an empty list. */
	@Test
	public void importFailed_withoutAnyFailingStepFound_describesWithAnExcerpt()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, "{\"reason\":\"Import failed\",\"result\":\"unexpected shape\"}"));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.PARTLY_IMPORTED);
		assertThat(outcome.getFailedSteps()).isEmpty();
		assertThat(outcome.hasFailedSteps()).isFalse();
		assertThat(outcome.describeResultExcerpt()).isEqualTo("\"unexpected shape\"");
		assertThat(outcome.toStoredMessage()).isEqualTo("Import failed: \"unexpected shape\"");
	}

	/**
	 * A rejection as Connect-Transport answers it (nothing imported): an HTTP 500 whose reason is not "Import failed". By the outcome rules (a 5xx is retried,
	 * a 4xx other than 408 and 429 is not) it is a rejection that is retried.
	 */
	@Test
	public void specRejectionExample_isARetriedRejection()
	{
		final String body = "{\"status\":\"500 Internal Server Error\",\"reason\":\"Error: Invalid Record Length: columns length is 48, got 47 on line 4\"}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		assertThat(outcome.getReason()).isEqualTo("Error: Invalid Record Length: columns length is 48, got 47 on line 4");
	}

	@Test
	public void texts_areCutToAReasonableLength()
	{
		final StringBuilder longBody = new StringBuilder();
		for (int i = 0; i < 30_000; i++)
		{
			longBody.append("0123456789");
		}

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(502, longBody.toString()));

		assertThat(outcome.getReason().length()).isLessThanOrEqualTo(CTUploadOutcome.MAX_TEXT_LENGTH);
	}

	/** The step of a failed DELETE as Connect-Transport answers it: tour_ref, order_key, a numeric returncode and an error text. */
	@Test
	public void specStepExample_unknownStop1302()
	{
		final String body = "{\"status\":\"500 Internal Server Error\",\"reason\":\"Import failed\",\"data\":{},\"result\":[[{\"tour_ref\":\"Tour 1\",\"returncode\":0,\"message\":\"Der Auftrag wurde angelegt\"}],"
				+ "[{\"tour_ref\":\"A_M0999\",\"order_key\":\"A_M0999\",\"returncode\":1302,\"error\":\"Der Auftrag wurde nicht gefunden\"}]]}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.getKind()).isEqualTo(CTUploadOutcome.Kind.PARTLY_IMPORTED);
		assertThat(outcome.getFailedSteps()).hasSize(1);
		assertThat(outcome.describeFailedOrders()).isEqualTo("M0999 (1302): Der Auftrag wurde nicht gefunden");
	}

	/** The step of a tour that would exceed 2,500 stops carries {@code code = MAX_TOUR_STOPS_EXCEEDED}, possibly without an {@code error}. */
	@Test
	public void specStepExample_tourWithTooManyStops_codeWithoutError()
	{
		final String body = "{\"status\":\"500 Internal Server Error\",\"reason\":\"Import failed\",\"result\":[[{\"tour_ref\":\"Tour 7\",\"code\":\"MAX_TOUR_STOPS_EXCEEDED\"}],"
				+ "[{\"tour_ref\":\"Tour 8\",\"returncode\":0,\"message\":\"Der Auftrag wurde angelegt\"}]]}";

		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, body));

		assertThat(outcome.getFailedSteps()).hasSize(1);
		assertThat(outcome.getFailedSteps().get(0).getTourRef()).isEqualTo("Tour 7");
		assertThat(outcome.describeFailedTours()).isEqualTo("Tour 7 (MAX_TOUR_STOPS_EXCEEDED): MAX_TOUR_STOPS_EXCEEDED");
		assertThat(outcome.describeFailedOrders()).isEqualTo("-");
	}

	@Test
	public void failingStepWithoutOrderKeyAndTourRef_isNamedWithADash()
	{
		final CTUploadOutcome outcome = CTUploadOutcome.of(http(500, "{\"reason\":\"Import failed\",\"result\":[[{\"returncode\":1,\"error\":\"x\"}]]}"));

		assertThat(outcome.describeFailedTours()).isEqualTo("- (1): x");
	}

	/** Any status of the 4xx class other than 408 and 429 is refused for good, also one that has no name (e.g. 499) */
	@Test
	public void unnamed4xxStatus_isRefusedForGood()
	{
		assertThat(CTUploadOutcome.of(http(499, "{\"reason\":\"Client closed request\"}")).getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_FINAL);
		assertThat(CTUploadOutcome.of(http(408, "{\"reason\":\"Timeout\"}")).getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		assertThat(CTUploadOutcome.of(http(429, "{\"reason\":\"Too many\"}")).getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
		assertThat(CTUploadOutcome.of(http(599, "{\"reason\":\"Unnamed\"}")).getKind()).isEqualTo(CTUploadOutcome.Kind.REJECTED_RETRY);
	}

	/** An upload without response that did not reach Connect-Transport completely is a transport failure of the upload; a plain message is not. */
	@Test
	public void isUploadTransportFailure()
	{
		assertThat(CTUploadOutcome.of(NO_RESPONSE).isUploadTransportFailure()).isTrue();
		assertThat(CTUploadOutcome.of(null).isUploadTransportFailure()).isFalse();
	}
}
