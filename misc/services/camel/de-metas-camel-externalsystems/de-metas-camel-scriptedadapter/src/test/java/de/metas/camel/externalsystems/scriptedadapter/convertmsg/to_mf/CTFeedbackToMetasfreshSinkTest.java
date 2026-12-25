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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.to_mf;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import de.metas.camel.externalsystems.common.ExternalSystemCamelConstants;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptExecutorService;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptRepo;
import org.apache.camel.CamelContext;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.spi.CamelEvent;
import org.apache.camel.support.EventNotifierSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The Camel side of the feedback files: the REST client for the backend and the sink that feeds it, against a stubbed HTTP endpoint.
 */
class CTFeedbackToMetasfreshSinkTest
{
	private static final String OWN_CSV_NAME = "1796152215069_order_finished_driver.one_example.com_Z_20261201-N-1000101-D-0-12345.csv";
	private static final String ENDPOINT_NAME = "ct-feedback-test";
	private static final String IMPORTEUR_TOKEN = "importeur-token";
	private static final Instant MODIFIED = Instant.parse("2026-12-01T10:00:00Z");

	@TempDir
	Path stateDir;

	private final ObjectMapper objectMapper = new ObjectMapper();
	private HttpServer server;
	private CamelContext camelContext;
	private ProducerTemplate producerTemplate;
	private final List<Call> calls = new CopyOnWriteArrayList<>();
	private final Map<String, Integer> statusByPath = new ConcurrentHashMap<>();
	private final Map<String, String> responseByPath = new ConcurrentHashMap<>();
	private CTMetasfreshFeedbackClient client;
	private CTFeedbackToMetasfreshSink sink;

	@BeforeEach
	void setUp() throws Exception
	{
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/v2/connecttransport", exchange -> {
			final String path = exchange.getRequestURI().getPath().substring("/api/v2/connecttransport".length());
			final byte[] body;
			try (InputStream in = exchange.getRequestBody())
			{
				body = in.readAllBytes();
			}
			calls.add(new Call(exchange.getRequestMethod(), path, new String(body, StandardCharsets.UTF_8), exchange.getRequestHeaders().getFirst("Content-Type"),
					exchange.getRequestHeaders().getFirst("Authorization")));
			final byte[] response = responseByPath.getOrDefault(path, "").getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(statusByPath.getOrDefault(path, 200), response.length == 0 ? -1 : response.length);
			if (response.length > 0)
			{
				exchange.getResponseBody().write(response);
			}
			exchange.close();
		});
		server.start();

		camelContext = new DefaultCamelContext();
		// stands in for the camel core's MetasfreshAuthorizationTokenNotifier: the explicit token of an exchange becomes its Authorization header
		camelContext.getManagementStrategy().addEventNotifier(new EventNotifierSupport()
		{
			@Override
			public void notify(final CamelEvent event)
			{
				final Exchange exchange = ((CamelEvent.ExchangeSendingEvent)event).getExchange();
				final String token = exchange.getProperty(ExternalSystemCamelConstants.PROPERTY_MF_AUTH_TOKEN, String.class);
				if (token != null)
				{
					exchange.getIn().setHeader("Authorization", token);
				}
			}

			@Override
			public boolean isEnabled(final CamelEvent event)
			{
				return event instanceof CamelEvent.ExchangeSendingEvent;
			}
		});
		camelContext.start();
		producerTemplate = camelContext.createProducerTemplate();
		client = new CTMetasfreshFeedbackClient(producerTemplate, "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v2", ENDPOINT_NAME, IMPORTEUR_TOKEN);
		sink = newSink();
	}

	private CTFeedbackToMetasfreshSink newSink()
	{
		return newSink("ct2m_events");
	}

	private CTFeedbackToMetasfreshSink newSink(final String scriptIdentifier)
	{
		return new CTFeedbackToMetasfreshSink(
				client,
				new JavaScriptRepo(Paths.get(System.getProperty("user.dir")).resolve("javascript_connecttransport").toString()),
				new JavaScriptExecutorService(),
				scriptIdentifier,
				stateDir);
	}

	@AfterEach
	void tearDown() throws Exception
	{
		camelContext.stop();
		server.stop(0);
	}

	// ---- sink ----

	@Test
	void csv_isRunThroughTheScript_andPostedToEvents() throws Exception
	{
		sink.accept(file("CSV", OWN_CSV_NAME, fixture("CSV/" + OWN_CSV_NAME), MODIFIED));

		assertThat(calls).hasSize(1);
		assertThat(calls.get(0).method).isEqualTo("POST");
		assertThat(calls.get(0).path).isEqualTo("/events");
		assertThat(calls.get(0).contentType).startsWith("application/json");
		final JsonNode events = objectMapper.readTree(calls.get(0).body).get("events");
		assertThat(events).hasSize(1);
		assertThat(events.get(0).get("orderKey").asText()).isEqualTo("20261201-N-1000101-D-0-12345");
		assertThat(events.get(0).get("eventType").asText()).isEqualTo("order_finished");
	}

	@Test
	void csv_isDecodedAsIso88591()
	{
		final String csv = "\"ORDER_KEY\";\"EVENT_TYPE\";\"ORDER_RESULT_TEXT\"\r\n\"Z_20261201-N-1-D-0\";\"order_finished\";\"Gr\u00fc\u00dfe\"";

		sink.accept(file("CSV", "x.csv", csv.getBytes(StandardCharsets.ISO_8859_1), MODIFIED));

		assertThat(calls.get(0).body).contains("Gr\u00fc\u00dfe");
	}

	@Test
	void csvWithoutEvents_postsNothing()
	{
		sink.accept(file("CSV", "x.csv", "\"ORDER_KEY\";\"EVENT_TYPE\"".getBytes(StandardCharsets.ISO_8859_1), MODIFIED));

		assertThat(calls).isEmpty();
	}

	@Test
	void pdf_isPostedToPod() throws Exception
	{
		sink.accept(file("PDF", "Z_20261217-N-1000104-D-0-12345.pdf", new byte[] { 37, 80, 68, 70, (byte)0xFF }, MODIFIED));

		assertThat(calls).hasSize(1);
		assertThat(calls.get(0).path).isEqualTo("/pod");
		final JsonNode body = objectMapper.readTree(calls.get(0).body);
		assertThat(body.get("fileName").asText()).isEqualTo("Z_20261217-N-1000104-D-0-12345.pdf");
		assertThat(body.get("content").binaryValue()).containsExactly(37, 80, 68, 70, (byte)0xFF);
	}

	@Test
	void zip_isArchivedOnly_nothingPosted()
	{
		sink.accept(file("ZIP", "export.zip", new byte[] { 80, 75 }, MODIFIED));

		assertThat(calls).isEmpty();
	}

	@Test
	void scriptError_postsImportErrorOnce_perFile_notPerPoll()
	{
		final CTFeedbackFile broken = file("CSV", "broken.csv", "\"ORDER_KEY\";\"EVENT_TYPE\"\r\n\"unterminated".getBytes(StandardCharsets.ISO_8859_1), MODIFIED);

		// the poller calls the sink again at every poll while the file stays on the server
		for (int poll = 0; poll < 3; poll++)
		{
			assertThatThrownBy(() -> sink.accept(broken)).isInstanceOf(CTFeedbackImportFailedException.class);
		}

		assertThat(calls).hasSize(1);
		assertThat(calls.get(0).path).isEqualTo("/importError");
		final JsonNode body = parse(calls.get(0).body);
		assertThat(body.get("endpointName").asText()).isEqualTo(ENDPOINT_NAME);
		assertThat(body.get("fileName").asText()).isEqualTo("CSV/broken.csv");
		assertThat(body.get("errorText").asText()).isNotEmpty();
		assertThat(calls.get(0).body).doesNotContain("unterminated");
	}

	@Test
	void theConfiguredScriptIsRun()
	{
		final CTFeedbackToMetasfreshSink sinkWithAnotherScript = newSink("no_such_feedback_script");

		assertThatThrownBy(() -> sinkWithAnotherScript.accept(file("CSV", OWN_CSV_NAME, fixture("CSV/" + OWN_CSV_NAME), MODIFIED)))
				.isInstanceOf(CTFeedbackImportFailedException.class);

		assertThat(calls).extracting(c -> c.path).containsExactly("/importError");
		assertThat(parse(calls.get(0).body).get("errorText").asText()).contains("no_such_feedback_script");
	}

	@Test
	void importErrorNotice_isNotRepeatedAfterARestart()
	{
		final CTFeedbackFile broken = file("CSV", "broken.csv", "\"ORDER_KEY\"\r\n\"unterminated".getBytes(StandardCharsets.ISO_8859_1), MODIFIED);
		assertThatThrownBy(() -> sink.accept(broken)).isInstanceOf(CTFeedbackImportFailedException.class);

		final CTFeedbackToMetasfreshSink afterRestart = newSink();
		assertThatThrownBy(() -> afterRestart.accept(broken)).isInstanceOf(CTFeedbackImportFailedException.class);

		assertThat(calls).extracting(c -> c.path).containsExactly("/importError");
	}

	@Test
	void sameNameWithNewIdentity_isANewFile_andNotifiedAgain()
	{
		final byte[] content = "\"ORDER_KEY\";\"EVENT_TYPE\"\r\n\"unterminated".getBytes(StandardCharsets.ISO_8859_1);

		assertThatThrownBy(() -> sink.accept(file("CSV", "broken.csv", content, MODIFIED))).isInstanceOf(CTFeedbackImportFailedException.class);
		assertThatThrownBy(() -> sink.accept(file("CSV", "broken.csv", content, MODIFIED.plusSeconds(60)))).isInstanceOf(CTFeedbackImportFailedException.class);

		assertThat(calls).extracting(c -> c.path).containsExactly("/importError", "/importError");
	}

	@Test
	void failedImportErrorPost_isRetriedAtTheNextPoll()
	{
		final CTFeedbackFile broken = file("CSV", "broken.csv", "\"ORDER_KEY\"\r\n\"unterminated".getBytes(StandardCharsets.ISO_8859_1), MODIFIED);
		statusByPath.put("/importError", 500);

		// the script error is thrown, not the failed report; the report failure rides along
		assertThatThrownBy(() -> sink.accept(broken))
				.isInstanceOf(CTFeedbackImportFailedException.class)
				.satisfies(e -> assertThat(e.getSuppressed()).hasSize(1));
		statusByPath.put("/importError", 200);
		assertThatThrownBy(() -> sink.accept(broken)).isInstanceOf(CTFeedbackImportFailedException.class);
		assertThatThrownBy(() -> sink.accept(broken)).isInstanceOf(CTFeedbackImportFailedException.class);

		assertThat(calls).extracting(c -> c.path).containsExactly("/importError", "/importError");
	}

	@Test
	void backendFailureOnEvents_isRetried_andIsNotAnImportError()
	{
		statusByPath.put("/events", 500);

		assertThatThrownBy(() -> sink.accept(file("CSV", OWN_CSV_NAME, fixture("CSV/" + OWN_CSV_NAME), MODIFIED))).isInstanceOf(RuntimeException.class);

		assertThat(calls).extracting(c -> c.path).containsExactly("/events");
	}

	// ---- client ----

	@Test
	void everyCall_carriesTheImporteurToken()
	{
		responseByPath.put("/fetchConfig", "{\"fetchFrom\":null}");
		responseByPath.put("/fileVerdict", "{\"verdict\":\"FOREIGN\"}");

		client.getFetchFrom();
		client.getVerdict(file("CSV", "x.csv", new byte[] { 1 }, MODIFIED));
		client.postEvents("{\"events\":[]}");
		client.postPod("Z_x.pdf", new byte[] { 1 });
		client.reportFetchFailure(null, "poll failed");

		assertThat(calls).hasSize(5).allSatisfy(call -> assertThat(call.authorization).isEqualTo(IMPORTEUR_TOKEN));
	}

	@Test
	void failedPoll_isReportedAsImportErrorWithoutFileName()
	{
		client.reportFetchFailure(null, "Feedback poll failed: Auth fail");

		assertThat(calls).extracting(c -> c.path).containsExactly("/importError");
		final JsonNode body = parse(calls.get(0).body);
		assertThat(body.get("endpointName").asText()).isEqualTo(ENDPOINT_NAME);
		assertThat(body.get("fileName") == null || body.get("fileName").isNull()).isTrue();
		assertThat(body.get("errorText").asText()).isEqualTo("Feedback poll failed: Auth fail");
	}

	@Test
	void fetchConfig_isParsed()
	{
		responseByPath.put("/fetchConfig", "{\"fetchFrom\":\"2027-01-18T14:40:00Z\"}");

		assertThat(client.getFetchFrom()).isEqualTo(Instant.parse("2027-01-18T14:40:00Z"));
		assertThat(calls.get(0).method).isEqualTo("GET");
	}

	@Test
	void fetchConfig_notConfigured_meansNeverFetch()
	{
		responseByPath.put("/fetchConfig", "{\"fetchFrom\":null}");

		assertThat(client.getFetchFrom()).isEqualTo(Instant.MAX);
	}

	@Test
	void verdict_isPostedWithBase64Content_andParsed() throws Exception
	{
		responseByPath.put("/fileVerdict", "{\"verdict\":\"OWN\"}");
		final byte[] content = { 1, 2, (byte)0xFE };

		assertThat(client.getVerdict(file("ZIP", "e.zip", content, MODIFIED))).isEqualTo(CTFeedbackVerdict.OWN);

		final JsonNode body = objectMapper.readTree(calls.get(0).body);
		assertThat(body.get("folder").asText()).isEqualTo("ZIP");
		assertThat(body.get("name").asText()).isEqualTo("e.zip");
		assertThat(body.get("content").binaryValue()).containsExactly(content);
	}

	@Test
	void verdict_foreign_andUnknownAnswerIsNeverOwn()
	{
		responseByPath.put("/fileVerdict", "{\"verdict\":\"FOREIGN\"}");
		assertThat(client.getVerdict(file("CSV", "x.csv", new byte[] { 1 }, MODIFIED))).isEqualTo(CTFeedbackVerdict.FOREIGN);

		responseByPath.put("/fileVerdict", "{\"verdict\":\"???\"}");
		assertThatThrownBy(() -> client.getVerdict(file("CSV", "x.csv", new byte[] { 1 }, MODIFIED))).isInstanceOf(RuntimeException.class);
	}

	@Test
	void wrappedAnswers_areUnwrapped()
	{
		responseByPath.put("/fetchConfig", "{\"requestId\":1,\"endpointResponse\":{\"fetchFrom\":\"2027-01-18T14:40:00Z\"}}");
		responseByPath.put("/fileVerdict", "{\"requestId\":2,\"endpointResponse\":{\"verdict\":\"OWN\"}}");

		assertThat(client.getFetchFrom()).isEqualTo(Instant.parse("2027-01-18T14:40:00Z"));
		assertThat(client.getVerdict(file("CSV", "x.csv", new byte[] { 1 }, MODIFIED))).isEqualTo(CTFeedbackVerdict.OWN);
	}

	@Test
	void unexpectedFetchConfigShape_failsLoudly_itNeverMeansNeverFetch()
	{
		for (final String answer : new String[] { "{}", "{\"requestId\":1,\"somethingElse\":{}}", "[]", "not json", "" })
		{
			responseByPath.put("/fetchConfig", answer);

			assertThatThrownBy(() -> client.getFetchFrom()).as(answer).isInstanceOf(RuntimeException.class);
		}
	}

	@Test
	void unexpectedVerdictShape_failsLoudly()
	{
		responseByPath.put("/fileVerdict", "{\"requestId\":1,\"somethingElse\":{}}");

		assertThatThrownBy(() -> client.getVerdict(file("CSV", "x.csv", new byte[] { 1 }, MODIFIED))).isInstanceOf(RuntimeException.class);
	}

	// ---- helpers ----

	private JsonNode parse(final String json)
	{
		try
		{
			return objectMapper.readTree(json);
		}
		catch (final IOException e)
		{
			throw new IllegalStateException(e);
		}
	}

	private static CTFeedbackFile file(final String folder, final String name, final byte[] content, final Instant modified)
	{
		return CTFeedbackFile.of(CTFeedbackFolder.valueOf(folder), name, content, modified);
	}

	private byte[] fixture(final String relativePath) throws IOException
	{
		try (InputStream in = getClass().getClassLoader().getResourceAsStream("connecttransport/ct19/" + relativePath))
		{
			assertThat(in).as(relativePath).isNotNull();
			return in.readAllBytes();
		}
	}

	private static final class Call
	{
		final String method;
		final String path;
		final String body;
		final String contentType;
		final String authorization;

		Call(final String method, final String path, final String body, final String contentType, final String authorization)
		{
			this.method = method;
			this.path = path;
			this.body = body;
			this.contentType = contentType;
			this.authorization = authorization;
		}
	}
}
