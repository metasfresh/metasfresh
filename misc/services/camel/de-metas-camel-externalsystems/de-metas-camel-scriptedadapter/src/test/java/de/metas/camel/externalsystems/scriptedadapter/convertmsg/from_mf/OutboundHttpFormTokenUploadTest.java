/*
 * #%L
 * de-metas-camel-scriptedadapter
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.metas.camel.externalsystems.common.error.ErrorProcessor;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptRepo;
import de.metas.camel.externalsystems.scriptedadapter.oauth.OAuthTokenManager;
import de.metas.camel.externalsystems.scriptedadapter.oauth2.OAuth2TokenManager;
import de.metas.common.externalsystem.JsonExternalSystemName;
import de.metas.common.externalsystem.JsonExternalSystemRequest;
import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import de.metas.common.rest_api.v2.JsonErrorItem;
import de.metas.common.rest_api.common.JsonMetasfreshId;
import lombok.NonNull;
import org.apache.camel.Exchange;
import org.apache.camel.builder.AdviceWith;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.support.DefaultExchange;
import org.apache.camel.test.junit5.CamelContextConfiguration;
import org.apache.camel.test.junit5.CamelTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static de.metas.camel.externalsystems.common.ExternalSystemCamelConstants.HEADER_PINSTANCE_ID;
import static de.metas.camel.externalsystems.common.ExternalSystemCamelConstants.MF_ATTACHMENT_ROUTE_ID;
import static de.metas.camel.externalsystems.common.ExternalSystemCamelConstants.MF_ERROR_ROUTE_ID;
import static de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf.ScriptedAdapterConvertMsgFromMFRouteBuilder.PROPERTY_SCRIPTING_REPO_BASE_DIR;
import static de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf.ScriptedAdapterConvertMsgFromMFRouteBuilder.ScriptedExportConversion_ConvertMsgFromMF_ROUTE_ID;
import static de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf.ScriptedAdapterConvertMsgFromMFRouteBuilder.ScriptedExportConversion_OkCallback_EP_ID;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_FROM_MF_METASFRESH_INPUT;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_JAVASCRIPT_IDENTIFIER;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_OUTBOUND_ENDPOINT_PARAMETERS;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_OUTBOUND_RECORD_ID;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_OUTBOUND_RECORD_TABLE_NAME;
import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.direct;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The {@code FormToken} auth type: an HTTPS {@code multipart/form-data} upload with the form field {@code token}
 * and the file field {@code upload}, run through the real route against embedded HTTP servers (one standing in for
 * the receiving system, one for metasfresh' status callbacks).
 */
class OutboundHttpFormTokenUploadTest extends CamelTestSupport
{
	private static final String TOKEN = "form-token-value";
	private static final ObjectMapper objectMapper = new ObjectMapper();

	// static: configureContext() runs inside the CamelTestSupport constructor, before instance fields are initialised
	private static final String SCRIPT_IDENTIFIER = "formTokenTestScript";
	private static final RecordingServer receiver = new RecordingServer();
	private static final RecordingServer metasfresh = new RecordingServer();
	private static String scriptBaseDir = "";
	private final List<JsonErrorItem> errorItems = new CopyOnWriteArrayList<>();

	@AfterEach
	void resetServers()
	{
		receiver.reset();
		metasfresh.reset();
	}

	@AfterAll
	static void stopServers() throws IOException
	{
		// the script repo writes into the module directory (as the other route tests do): leave nothing behind
		Files.deleteIfExists(Paths.get(scriptBaseDir, SCRIPT_IDENTIFIER + ".js"));
		receiver.stop();
		metasfresh.stop();
	}

	@Override
	public void configureContext(@NonNull final CamelContextConfiguration camelContextConfiguration)
	{
		super.configureContext(camelContextConfiguration);
		testConfiguration().withUseAdviceWith(true);

		final Properties properties = new Properties();
		try
		{
			properties.load(OutboundHttpFormTokenUploadTest.class.getClassLoader().getResourceAsStream("application.properties"));
		}
		catch (final IOException e)
		{
			throw new RuntimeException(e);
		}
		camelContextConfiguration.withUseOverridePropertiesWithPropertiesComponent(properties);
	}

	@Override
	protected RouteBuilder[] createRouteBuilders()
	{
		final ScriptedAdapterConvertMsgFromMFRouteBuilder routeBuilder = new ScriptedAdapterConvertMsgFromMFRouteBuilder(
				Mockito.mock(OAuthTokenManager.class), Mockito.mock(OAuth2TokenManager.class), new SftpDeliveryProcessor(), new FormTokenUploadProcessor());

		// stands in for the error route of the core service: records the error item it would post as JsonError
		final RouteBuilder errorRoute = new RouteBuilder()
		{
			@Override
			public void configure()
			{
				from(direct(MF_ERROR_ROUTE_ID))
						.routeId(MF_ERROR_ROUTE_ID)
						.process(exchange -> errorItems.add(ErrorProcessor.getErrorItem(exchange)));
			}
		};
		return new RouteBuilder[] { routeBuilder, errorRoute };
	}

	@Test
	void httpOk_postsMultipartWithTokenAndUpload_andReportsOk() throws Exception
	{
		receiver.respond(200, "{\"result\":[]}");

		send("ORDER_KEY;NAME\n\u00e4;\u00fc", 900);

		assertThat(errorItems).isEmpty();
		assertThat(receiver.requests()).hasSize(1);
		final RecordedRequest request = receiver.requests().get(0);
		assertThat(request.method).isEqualTo("POST");
		assertThat(request.path).isEqualTo("/sil-import/test?output=json");
		assertThat(request.headers.get("Authorization")).isNull();
		assertThat(request.headers.get("Content-Type")).startsWith("multipart/form-data;").contains("boundary=");

		final String bodyLatin1 = new String(request.body, StandardCharsets.ISO_8859_1);
		assertThat(bodyLatin1).containsPattern("name=\"token\"\r\n(Content-Type: [^\r]*\r\n)?\r\n" + TOKEN + "\r\n");
		assertThat(bodyLatin1).containsPattern("name=\"upload\"; filename=\"[^\"]+\\.csv\"");
		assertThat(bodyLatin1).containsPattern("name=\"upload\"; filename=\"[^\"]+\"\r\nContent-Type: text/plain\r\n");
		// without upload settings: UTF-8 and the default file name; the SFTP charset and file name pattern of the endpoint do not apply to an HTTP upload
		assertThat(new String(request.body, StandardCharsets.UTF_8)).contains("ORDER_KEY;NAME\n\u00e4;\u00fc");
		assertThat(bodyLatin1).containsPattern("name=\"upload\"; filename=\"C_Order_42_[^\"]+\\.csv\"");

		assertThat(metasfresh.requests()).extracting(r -> r.method + " " + r.path)
				.contains("POST /api/v2/externalstatus/4711/ok?httpResponseCode=200");
	}

	/** The endpoint's upload settings decide the file name, the charset of the file and the content type of its part. */
	@Test
	void configuredFilenamePatternCharsetAndContentType_reachTheUpload() throws Exception
	{
		receiver.respond(200, "{\"result\":[]}");

		sendWithUploadSettings("ORDER_KEY;NAME\n\u00e4;\u00fc", """
				"httpFilenamePattern" : "orders_{table}_{recordid}.txt",
				"httpCharset" : "windows-1252",
				"contentType" : "text/csv",
				""");

		assertThat(errorItems).isEmpty();
		assertThat(receiver.requests()).hasSize(1);
		final byte[] body = receiver.requests().get(0).body;
		final String bodyLatin1 = new String(body, StandardCharsets.ISO_8859_1);
		assertThat(bodyLatin1).contains("name=\"upload\"; filename=\"orders_C_Order_42.txt\"");
		assertThat(bodyLatin1).containsPattern("name=\"upload\"; filename=\"[^\"]+\"\r\nContent-Type: text/csv\r\n");
		// windows-1252 writes ä and ü as one byte each (0xE4, 0xFC); UTF-8 would write two
		assertThat(bodyLatin1).contains("ORDER_KEY;NAME\n\u00e4;\u00fc");
		assertThat(new String(body, StandardCharsets.UTF_8)).doesNotContain("\u00e4;\u00fc");
		// the token field keeps its own content type
		assertThat(bodyLatin1).containsPattern("name=\"token\"\r\n(Content-Type: text/plain[^\r]*\r\n)?\r\n" + TOKEN + "\r\n");
	}

	/** A file name with an umlaut (from the pattern or from a placeholder) is sent in ISO-8859-1, the charset of the part headers -- not as '?'. */
	@Test
	void umlautInTheFileName_isSentInIso88591() throws Exception
	{
		receiver.respond(200, "{\"result\":[]}");

		sendWithUploadSettings("A;B", """
				"httpFilenamePattern" : "Auftr\u00e4ge_{recordid}.csv",
				""");

		assertThat(errorItems).isEmpty();
		assertThat(new String(receiver.requests().get(0).body, StandardCharsets.ISO_8859_1))
				.contains("name=\"upload\"; filename=\"Auftr\u00e4ge_42.csv\"");
	}

	/** A file name with a character beyond ISO-8859-1 cannot be sent as it is: reported before anything is sent, not sent with a '?'. */
	@Test
	void fileNameBeyondIso88591_isRejectedWithAClearMessage() throws Exception
	{
		sendWithUploadSettings("A;B", """
				"httpFilenamePattern" : "\u0141odz_{recordid}.csv",
				""");

		assertThat(receiver.requests()).isEmpty();
		assertThat(errorItems).hasSize(1);
		assertThat(errorItems.get(0).getMessage()).contains("\u0141odz_42.csv");
	}

	/** A character the configured charset cannot write is a configuration error, reported before anything is sent -- not a silent '?'. */
	@Test
	void characterTheCharsetCannotWrite_isRejectedWithAClearMessage() throws Exception
	{
		sendWithUploadSettings("price;\u20ac", """
				"httpCharset" : "ISO-8859-1",
				""");

		assertThat(receiver.requests()).isEmpty();
		assertThat(errorItems).hasSize(1);
		assertThat(errorItems.get(0).getMessage()).contains("ISO-8859-1");
	}

	/** Blank settings are no settings: the upload keeps its defaults. */
	@Test
	void blankUploadSettings_giveTheDefaultFormat() throws Exception
	{
		receiver.respond(200, "{\"result\":[]}");

		sendWithUploadSettings("A;\u00e4", """
				"httpFilenamePattern" : " ",
				"httpCharset" : " ",
				"contentType" : " ",
				""");

		assertThat(errorItems).isEmpty();
		final byte[] body = receiver.requests().get(0).body;
		final String bodyLatin1 = new String(body, StandardCharsets.ISO_8859_1);
		assertThat(bodyLatin1).containsPattern("name=\"upload\"; filename=\"C_Order_42_\\d{8}_\\d{6}\\.csv\"\r\nContent-Type: text/plain\r\n");
		assertThat(new String(body, StandardCharsets.UTF_8)).contains("A;\u00e4");
	}

	/** An unknown charset name is a configuration error, reported as such before anything is sent. */
	@Test
	void unknownCharset_isRejectedWithAClearMessage() throws Exception
	{
		sendWithUploadSettings("A;B", """
				"httpCharset" : "no-such-charset",
				""");

		assertThat(receiver.requests()).isEmpty();
		assertThat(errorItems).hasSize(1);
		assertThat(errorItems.get(0).getMessage()).contains("no-such-charset");
		assertThat(JsonHttpUploadFailure.ofErrorItemOrNull(errorItems.get(0), objectMapper)).as("no upload failure").isNull();
	}

	/** The upload succeeded; a failure of the success callback to metasfresh afterwards is no failure of the upload. */
	@Test
	void httpOk_failingOkCallback_isNoUploadFailure() throws Exception
	{
		receiver.respond(200, "{\"result\":[]}");
		metasfresh.respond(503, "metasfresh is down");

		send("A;B", 900);

		assertThat(receiver.requests()).hasSize(1);
		assertThat(errorItems).hasSize(1);
		assertThat(JsonHttpUploadFailure.ofErrorItemOrNull(errorItems.get(0), objectMapper)).as("no upload failure").isNull();
	}

	@Test
	void http500ImportFailed_raisesTheFailureWithItsStatusAndBody() throws Exception
	{
		final String responseBody = "{\"result\":[{\"order_key\":\"K1\",\"error\":\"bad\"}],\"reason\":\"Import failed\"}";
		receiver.respond(500, responseBody);

		send("A;B", 900);

		assertHttpStatusFailure(500, responseBody);
		assertThat(metasfresh.requests()).noneMatch(r -> r.path.contains("/ok"));
	}

	@Test
	void http500OtherReason_raisesTheFailureWithItsStatusAndBody() throws Exception
	{
		final String responseBody = "{\"reason\":\"Internal error\"}";
		receiver.respond(500, responseBody);

		send("A;B", 900);

		assertHttpStatusFailure(500, responseBody);
	}

	@Test
	void http400_raisesTheFailureWithItsStatusAndBody() throws Exception
	{
		final String responseBody = "{\"reason\":\"Invalid token\"}";
		receiver.respond(400, responseBody);

		send("A;B", 900);

		assertHttpStatusFailure(400, responseBody);
	}

	/** The receiver gets the response body for its own interpretation; the readable message (the AD_Issue summary) carries an excerpt only. */
	@Test
	void responseBodyIsCutAt200000Characters_andTheMessageCarriesAnExcerpt() throws Exception
	{
		receiver.respond(500, "x".repeat(250_000));

		send("A;B", 900);

		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0)).getResponseBody()).hasSize(200_000);
		assertThat(errorItems.get(0).getMessage()).isEqualTo("HTTP 500: " + "x".repeat(1000));
	}

	@Test
	void noResponseWithinTheReadTimeout_raisesATimeoutFailure() throws Exception
	{
		receiver.respondAfter(3_000, 200, "late");

		send("A;B", 1);

		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0))).isEqualTo(JsonHttpUploadFailure.ofTimeout());
		assertThat(errorItems.get(0).getMessage()).isEqualTo("The upload got no response within the read timeout");
		// the stack trace of the AD_Issue is the one of the timeout, not only of the wrapper
		assertThat(errorItems.get(0).getStackTrace()).contains("SocketTimeoutException");
		assertThat(metasfresh.requests()).noneMatch(r -> r.path.contains("/ok"));
	}

	@Test
	void connectionRefused_raisesATransportFailure() throws Exception
	{
		final int closedPort;
		try (final ServerSocket socket = new ServerSocket(0))
		{
			closedPort = socket.getLocalPort();
		}

		send("A;B", 900, closedPort);

		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0))).isEqualTo(JsonHttpUploadFailure.ofTransport());
		assertThat(errorItems.get(0).getMessage()).startsWith("The upload failed without a response: ");
		assertThat(errorItems.get(0).getStackTrace()).contains("Connect");
	}

	/**
	 * A connection that closes after the whole request was sent, without a response, is a TIMEOUT (the receiver may still process the upload, so
	 * its result is unknown), not a TRANSPORT failure (nothing reached the receiver).
	 */
	@Test
	void connectionClosedAfterTheUploadWasSent_raisesATimeoutFailure() throws Exception
	{
		try (final ServerSocket server = new ServerSocket(0))
		{
			final Thread closer = new Thread(() -> readTheWholeRequestThenClose(server));
			closer.start();

			send("A;B", 900, server.getLocalPort());
			closer.join(10_000);
		}

		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0))).isEqualTo(JsonHttpUploadFailure.ofTimeout());
		assertThat(errorItems.get(0).getMessage()).startsWith("The upload was sent completely, but got no response: ");
	}

	/**
	 * A 503 / 429 is retried by the send slots only, never by the HTTP client within the same upload: the client's own resend (after Retry-After,
	 * with the full read timeout again) could outlast the upload guard, so a definite answer would become "result unknown" and the next file would
	 * go out while the resend is still in flight. The 503 is reported once, as the answer it is.
	 */
	@Test
	void http503_isReportedOnce_withoutAResendByTheHttpClient() throws Exception
	{
		final ServerSocket server = new ServerSocket(0);
		final int port = server.getLocalPort();
		final AtomicInteger requests = new AtomicInteger();
		final Thread answerer = new Thread(() -> {
			try
			{
				try (final Socket socket = server.accept())
				{
					requests.incrementAndGet();
					readTheWholeRequest(socket.getInputStream());
					socket.getOutputStream().write("HTTP/1.1 503 Service Unavailable\r\nRetry-After: 1\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
					socket.getOutputStream().flush();
				}
				// a resend of the client would be accepted and counted here
				server.setSoTimeout(3_000);
				try (final Socket resend = server.accept())
				{
					requests.incrementAndGet();
				}
			}
			catch (final SocketTimeoutException expected)
			{
				// no resend
			}
			catch (final IOException e)
			{
				throw new RuntimeException(e);
			}
			finally
			{
				try
				{
					server.close();
				}
				catch (final IOException ignored)
				{
				}
			}
		});
		answerer.start();

		send("A;B", 900, port);
		answerer.join(10_000);

		assertThat(requests.get()).as("the HTTP client does not resend the upload").isEqualTo(1);
		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0)).getKind()).isEqualTo(JsonHttpUploadFailure.Kind.HTTP_STATUS);
		assertThat(failureOf(errorItems.get(0)).getHttpStatus()).isEqualTo(503);
	}

	/** A TLS handshake that breaks off: nothing of the upload reached the receiver, so it is a TRANSPORT failure (retried), never "result unknown" */
	@Test
	void tlsHandshakeFailure_raisesATransportFailure() throws Exception
	{
		try (final ServerSocket server = new ServerSocket(0))
		{
			final Thread resetter = new Thread(() -> {
				try (final Socket socket = server.accept())
				{
					// read a part of the ClientHello, then break the connection off
					socket.getInputStream().read(new byte[16]);
					socket.setSoLinger(true, 0);
				}
				catch (final IOException e)
				{
					throw new RuntimeException(e);
				}
			});
			resetter.start();

			sendTo("A;B", 900, "https://localhost:" + server.getLocalPort() + "/sil-import/test?output=json");
			resetter.join(10_000);
		}

		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0))).isEqualTo(JsonHttpUploadFailure.ofTransport());
	}

	private static void readTheWholeRequest(final InputStream in) throws IOException
	{
		final StringBuilder head = new StringBuilder();
		while (!head.toString().endsWith("\r\n\r\n"))
		{
			final int b = in.read();
			if (b < 0)
			{
				return;
			}
			head.append((char)b);
		}
		final Matcher contentLength = Pattern.compile("(?i)content-length:\\s*(\\d+)").matcher(head);
		long remaining = contentLength.find() ? Long.parseLong(contentLength.group(1)) : 0;
		while (remaining > 0 && in.read() >= 0)
		{
			remaining--;
		}
	}

	/** Reads the request head and its body (Content-Length bytes), then closes the connection without any response */
	private static void readTheWholeRequestThenClose(final ServerSocket server)
	{
		try (final Socket socket = server.accept())
		{
			readTheWholeRequest(socket.getInputStream());
		}
		catch (final IOException e)
		{
			throw new RuntimeException(e);
		}
	}

	/** A configuration error, not a transport failure: nothing is sent and the message names the conflicting flag. */
	@Test
	void isFileUploadOnAFormTokenEndpoint_isRejectedWithAClearMessage() throws Exception
	{
		send("A;B", 900, receiver.getPort(), true);

		assertThat(receiver.requests()).isEmpty();
		assertThat(errorItems).hasSize(1);
		assertThat(errorItems.get(0).getMessage()).contains("IsFileUpload").contains("FormToken");
		assertThat(errorItems.get(0).getErrorCode()).as("no upload failure").isNull();
	}

	/** One FormToken upload is one file: an endpoint configured to fan out a JSON array is refused with a message that names the cause. */
	@Test
	void arrayFanOutOnAFormTokenEndpoint_isRejectedWithAClearMessage() throws Exception
	{
		send("[{\"a\":1},{\"a\":2}]", 900, receiver.getPort(), false, true);

		assertThat(receiver.requests()).isEmpty();
		assertThat(errorItems).hasSize(1);
		assertThat(errorItems.get(0).getMessage()).contains("IsArrayFanOut").contains("FormToken");
	}

	private void assertHttpStatusFailure(final int httpStatus, final String body)
	{
		assertThat(errorItems).hasSize(1);
		assertThat(failureOf(errorItems.get(0))).isEqualTo(JsonHttpUploadFailure.ofHttpStatus(httpStatus, body));
		assertThat(errorItems.get(0).getMessage()).isEqualTo("HTTP " + httpStatus + ": " + body);
	}

	@NonNull
	private static JsonHttpUploadFailure failureOf(@NonNull final JsonErrorItem errorItem)
	{
		final JsonHttpUploadFailure failure = JsonHttpUploadFailure.ofErrorItemOrNull(errorItem, objectMapper);
		assertThat(failure).as("upload failure of %s", errorItem).isNotNull();
		return failure;
	}

	private void send(@NonNull final String csv, final int readTimeoutSec) throws Exception
	{
		send(csv, readTimeoutSec, receiver.getPort());
	}

	private void send(@NonNull final String csv, final int readTimeoutSec, final int receiverPort) throws Exception
	{
		send(csv, readTimeoutSec, receiverPort, false);
	}

	private void send(@NonNull final String csv, final int readTimeoutSec, final int receiverPort, final boolean isFileUpload) throws Exception
	{
		send(csv, readTimeoutSec, receiverPort, isFileUpload, false);
	}

	private void send(@NonNull final String csv, final int readTimeoutSec, final int receiverPort, final boolean isFileUpload, final boolean isArrayFanOut) throws Exception
	{
		send(csv, readTimeoutSec, "http://localhost:" + receiverPort + "/sil-import/test?output=json", isFileUpload, isArrayFanOut);
	}

	private void sendTo(@NonNull final String csv, final int readTimeoutSec, @NonNull final String endpointUrl) throws Exception
	{
		send(csv, readTimeoutSec, endpointUrl, false, false);
	}

	private void send(@NonNull final String csv, final int readTimeoutSec, @NonNull final String endpointUrl, final boolean isFileUpload, final boolean isArrayFanOut) throws Exception
	{
		send(csv, readTimeoutSec, endpointUrl, isFileUpload, isArrayFanOut, "");
	}

	/** @param uploadSettings further endpoint fields as JSON members, each followed by a comma; empty for none */
	private void sendWithUploadSettings(@NonNull final String csv, @NonNull final String uploadSettings) throws Exception
	{
		send(csv, 900, "http://localhost:" + receiver.getPort() + "/sil-import/test?output=json", false, false, uploadSettings);
	}

	private void send(
			@NonNull final String csv,
			final int readTimeoutSec,
			@NonNull final String endpointUrl,
			final boolean isFileUpload,
			final boolean isArrayFanOut,
			@NonNull final String uploadSettings) throws Exception
	{
		final JavaScriptRepo javaScriptRepo = new JavaScriptRepo(context.resolvePropertyPlaceholders("{{" + PROPERTY_SCRIPTING_REPO_BASE_DIR + "}}"));
		scriptBaseDir = context.resolvePropertyPlaceholders("{{" + PROPERTY_SCRIPTING_REPO_BASE_DIR + "}}");
		javaScriptRepo.save(SCRIPT_IDENTIFIER, "function transform(m) { return " + objectMapper.writeValueAsString(csv) + "; }");

		final String charset = "ISO-8859-1";
		final Exchange exchange = new DefaultExchange(context);
		exchange.getIn().setHeader(HEADER_PINSTANCE_ID, "4711");
		exchange.getIn().setBody(
				JsonExternalSystemRequest.builder()
						.orgCode("orgCode")
						.externalSystemName(JsonExternalSystemName.of("ScriptedAdapter"))
						.command("ConvertMsgFromMF")
						.externalSystemConfigId(JsonMetasfreshId.of(1))
						.traceId("test-trace-form-token")
						.externalSystemChildConfigValue("testConfig")
						.parameter(PARAM_SCRIPTEDADAPTER_FROM_MF_METASFRESH_INPUT, "{}")
						.parameter(PARAM_SCRIPTEDADAPTER_JAVASCRIPT_IDENTIFIER, SCRIPT_IDENTIFIER)
						.parameter(PARAM_SCRIPTEDADAPTER_OUTBOUND_ENDPOINT_PARAMETERS, """
								{
								  "value" : "form-token-endpoint",
								  "transportType" : "HTTP",
								  "endpointUrl" : "%s",
								  "method" : "POST",
								  "authType" : "FormToken",
								  "token" : "%s",
								  "sftpCharset" : "%s",
								  "sftpFilenamePattern" : "sftp_{recordid}.txt",
								  "formTokenReadTimeoutSec" : %d,
								  %s
								  "isFileUpload" : %b,
								  "arrayFanOut" : %b
								}""".formatted(endpointUrl, TOKEN, charset, readTimeoutSec, uploadSettings, isFileUpload, isArrayFanOut))
						.parameter(PARAM_SCRIPTEDADAPTER_OUTBOUND_RECORD_TABLE_NAME, "C_Order")
						.parameter(PARAM_SCRIPTEDADAPTER_OUTBOUND_RECORD_ID, "42")
						.build());

		AdviceWith.adviceWith(context, ScriptedExportConversion_ConvertMsgFromMF_ROUTE_ID, advice -> {
			// the route resets its properties component to the classpath application.properties, so aim the
			// status callback at the embedded metasfresh server here instead
			advice.weaveById(ScriptedExportConversion_OkCallback_EP_ID)
					.replace()
					.toD("http://localhost:" + metasfresh.getPort() + "/api/v2/externalstatus/${header." + HEADER_PINSTANCE_ID + "}/ok?httpResponseCode=${header.CamelHttpResponseCode}");
			advice.interceptSendToEndpoint("direct:" + MF_ATTACHMENT_ROUTE_ID)
					.skipSendToOriginalEndpoint()
					.to("mock:AttachmentEndpoint");
		});
		context.start();

		template.send("direct:" + ScriptedExportConversion_ConvertMsgFromMF_ROUTE_ID, exchange);
	}

	private static final class RecordedRequest
	{
		String method;
		String path;
		Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		byte[] body;
	}

	/** Embedded HTTP server recording every request; the response is configured per test. */
	private static final class RecordingServer
	{
		private final HttpServer server;
		private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
		private volatile Consumer<HttpExchange> responder = ex -> respond(ex, 200, "");

		RecordingServer()
		{
			try
			{
				server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			}
			catch (final IOException e)
			{
				throw new RuntimeException(e);
			}
			server.createContext("/", exchange -> {
				final RecordedRequest r = new RecordedRequest();
				r.method = exchange.getRequestMethod();
				r.path = exchange.getRequestURI().toString();
				exchange.getRequestHeaders().forEach((k, v) -> r.headers.put(k, v.get(0)));
				r.body = readAll(exchange.getRequestBody());
				requests.add(r);
				responder.accept(exchange);
			});
			server.start();
		}

		int getPort() {return server.getAddress().getPort();}

		List<RecordedRequest> requests() {return requests;}

		void respond(final int status, final String body) {responder = ex -> RecordingServer.respond(ex, status, body);}

		void respondAfter(final long delayMillis, final int status, final String body)
		{
			responder = ex -> {
				try
				{
					Thread.sleep(delayMillis);
				}
				catch (final InterruptedException e)
				{
					Thread.currentThread().interrupt();
				}
				RecordingServer.respond(ex, status, body);
			};
		}

		void stop() {server.stop(0);}

		void reset()
		{
			requests.clear();
			responder = ex -> respond(ex, 200, "");
		}

		private static void respond(final HttpExchange exchange, final int status, final String body)
		{
			try
			{
				final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
				if (bytes.length > 0)
				{
					exchange.getResponseBody().write(bytes);
				}
				exchange.close();
			}
			catch (final IOException e)
			{
				// the client may have given up (timeout test)
			}
		}

		private static byte[] readAll(final InputStream in)
		{
			try (final ByteArrayOutputStream out = new ByteArrayOutputStream())
			{
				in.transferTo(out);
				return out.toByteArray();
			}
			catch (final IOException e)
			{
				throw new RuntimeException(e);
			}
		}
	}
}
