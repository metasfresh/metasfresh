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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.metas.camel.externalsystems.common.error.ErrorProcessor;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptRepo;
import de.metas.camel.externalsystems.scriptedadapter.oauth.OAuthTokenManager;
import de.metas.camel.externalsystems.scriptedadapter.oauth2.OAuth2TokenManager;
import de.metas.common.externalsystem.JsonExternalSystemName;
import de.metas.common.externalsystem.JsonExternalSystemRequest;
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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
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
	private final List<String> errorMessages = new CopyOnWriteArrayList<>();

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
				Mockito.mock(OAuthTokenManager.class), Mockito.mock(OAuth2TokenManager.class), new SftpDeliveryProcessor());

		// stands in for the error route of the core service: records the message it would post as JsonError
		final RouteBuilder errorRoute = new RouteBuilder()
		{
			@Override
			public void configure()
			{
				from(direct(MF_ERROR_ROUTE_ID))
						.routeId(MF_ERROR_ROUTE_ID)
						.process(exchange -> errorMessages.add(ErrorProcessor.getErrorItem(exchange).getMessage()));
			}
		};
		return new RouteBuilder[] { routeBuilder, errorRoute };
	}

	@Test
	void httpOk_postsMultipartWithTokenAndUpload_andReportsOk() throws Exception
	{
		receiver.respond(200, "{\"result\":[]}");

		send("ORDER_KEY;NAME\n\u00e4;\u00fc", 900);

		assertThat(errorMessages).isEmpty();
		assertThat(receiver.requests()).hasSize(1);
		final RecordedRequest request = receiver.requests().get(0);
		assertThat(request.method).isEqualTo("POST");
		assertThat(request.path).isEqualTo("/sil-import/test?output=json");
		assertThat(request.headers.get("Authorization")).isNull();
		assertThat(request.headers.get("Content-Type")).startsWith("multipart/form-data;").contains("boundary=");

		final String bodyLatin1 = new String(request.body, StandardCharsets.ISO_8859_1);
		assertThat(bodyLatin1).containsPattern("name=\"token\"\r\n(Content-Type: [^\r]*\r\n)?\r\n" + TOKEN + "\r\n");
		assertThat(bodyLatin1).containsPattern("name=\"upload\"; filename=\"[^\"]+\\.csv\"");
		assertThat(bodyLatin1).containsIgnoringCase("Content-Type: text/plain");
		// the bytes are written in the endpoint charset (ISO-8859-1): a single 0xE4 / 0xFC, not the UTF-8 pairs
		assertThat(bodyLatin1).contains("ORDER_KEY;NAME\n\u00e4;\u00fc");

		assertThat(metasfresh.requests()).extracting(r -> r.method + " " + r.path)
				.contains("POST /api/v2/externalstatus/4711/ok?httpResponseCode=200");
	}

	@Test
	void http500ImportFailed_raisesTheEnvelopeWithKindHttp() throws Exception
	{
		final String responseBody = "{\"result\":[{\"order_key\":\"K1\",\"error\":\"bad\"}],\"reason\":\"Import failed\"}";
		receiver.respond(500, responseBody);

		send("A;B", 900);

		assertEnvelope(500, responseBody, "HTTP");
		assertThat(metasfresh.requests()).noneMatch(r -> r.path.contains("/ok"));
	}

	@Test
	void http500OtherReason_raisesTheEnvelopeWithKindHttp() throws Exception
	{
		final String responseBody = "{\"reason\":\"Internal error\"}";
		receiver.respond(500, responseBody);

		send("A;B", 900);

		assertEnvelope(500, responseBody, "HTTP");
	}

	@Test
	void http400_raisesTheEnvelopeWithKindHttp() throws Exception
	{
		final String responseBody = "{\"reason\":\"Invalid token\"}";
		receiver.respond(400, responseBody);

		send("A;B", 900);

		assertEnvelope(400, responseBody, "HTTP");
	}

	@Test
	void responseBodyIsCutAt200000Characters() throws Exception
	{
		receiver.respond(500, "x".repeat(250_000));

		send("A;B", 900);

		assertThat(errorMessages).hasSize(1);
		final JsonNode envelope = objectMapper.readTree(errorMessages.get(0));
		assertThat(envelope.get("body").asText()).hasSize(200_000);
	}

	@Test
	void noResponseWithinTheReadTimeout_raisesTheEnvelopeWithKindTimeout() throws Exception
	{
		receiver.respondAfter(3_000, 200, "late");

		send("A;B", 1);

		assertThat(errorMessages).hasSize(1);
		final JsonNode envelope = objectMapper.readTree(errorMessages.get(0));
		assertThat(envelope.get("ctUpload").asInt()).isEqualTo(1);
		assertThat(envelope.get("kind").asText()).isEqualTo("TIMEOUT");
		assertThat(envelope.get("httpCode").isNull()).isTrue();
		assertThat(metasfresh.requests()).noneMatch(r -> r.path.contains("/ok"));
	}

	@Test
	void connectionRefused_raisesTheEnvelopeWithKindTransport() throws Exception
	{
		final int closedPort;
		try (final ServerSocket socket = new ServerSocket(0))
		{
			closedPort = socket.getLocalPort();
		}

		send("A;B", 900, closedPort);

		assertThat(errorMessages).hasSize(1);
		final JsonNode envelope = objectMapper.readTree(errorMessages.get(0));
		assertThat(envelope.get("ctUpload").asInt()).isEqualTo(1);
		assertThat(envelope.get("kind").asText()).isEqualTo("TRANSPORT");
		assertThat(envelope.get("httpCode").isNull()).isTrue();
	}

	/** A configuration error, not a transport failure: nothing is sent and the message names the conflicting flag. */
	@Test
	void isFileUploadOnAFormTokenEndpoint_isRejectedWithAClearMessage() throws Exception
	{
		send("A;B", 900, receiver.getPort(), true);

		assertThat(receiver.requests()).isEmpty();
		assertThat(errorMessages).hasSize(1);
		assertThat(errorMessages.get(0)).contains("IsFileUpload").contains("FormToken");
		assertThat(errorMessages.get(0)).doesNotContain("ctUpload");
	}

	private void assertEnvelope(final int httpCode, final String body, final String kind) throws IOException
	{
		assertThat(errorMessages).hasSize(1);
		final JsonNode expected = objectMapper.readTree(objectMapper.writeValueAsString(
				Map.of("ctUpload", 1, "kind", kind, "httpCode", httpCode, "body", body)));
		assertThat(objectMapper.readTree(errorMessages.get(0))).isEqualTo(expected);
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
								  "endpointUrl" : "http://localhost:%d/sil-import/test?output=json",
								  "method" : "POST",
								  "authType" : "FormToken",
								  "token" : "%s",
								  "sftpCharset" : "%s",
								  "httpReadTimeoutSec" : %d,
								  "isFileUpload" : %b
								}""".formatted(receiverPort, TOKEN, charset, readTimeoutSec, isFileUpload))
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
