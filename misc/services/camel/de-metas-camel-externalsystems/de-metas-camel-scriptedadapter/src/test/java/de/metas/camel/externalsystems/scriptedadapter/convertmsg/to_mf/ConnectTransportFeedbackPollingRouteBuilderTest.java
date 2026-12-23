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

import com.sun.net.httpserver.HttpServer;
import de.metas.camel.externalsystems.common.CamelRoutesGroup;
import de.metas.camel.externalsystems.common.ExternalSystemCamelConstants;
import de.metas.camel.externalsystems.scriptedadapter.sftp.EmbeddedSftpServer;
import de.metas.common.externalsystem.ExternalSystemConstants;
import de.metas.common.externalsystem.JsonExternalSystemName;
import de.metas.common.externalsystem.JsonExternalSystemRequest;
import de.metas.common.rest_api.common.JsonMetasfreshId;
import org.apache.camel.Route;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.mock.MockEndpoint;
import org.apache.camel.test.junit5.CamelTestSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static de.metas.camel.externalsystems.common.ExternalSystemCamelConstants.MF_ERROR_ROUTE_ID;
import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.direct;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Starting and stopping the Connect-Transport feedback poller the way metasfresh does it: an enable / disable request of a scripted-import child.
 * The SFTP server is embedded, metasfresh's REST API is a stub.
 */
class ConnectTransportFeedbackPollingRouteBuilderTest extends CamelTestSupport
{
	private static final String USER = "feedbackuser";
	private static final String PASSWORD = "feedbackpass";
	private static final String ROUTE_KEY = "ScriptedImportConversion-4711";
	private static final String OWN_CSV = "1797537818022_order_finished_driver.one_example.com_Z_20261217-N-1000104-D-0-12345.csv";
	private static final String STATUS_ROUTE = "direct:ctFeedbackTest-externalStatus";

	@TempDir
	Path sftpRoot;

	@TempDir
	Path processedDir;

	private EmbeddedSftpServer sftpServer;
	/** Started before the camel context of the first test, which reads its URL from the properties. */
	private static HttpServer metasfresh;
	private static final List<String> metasfreshCalls = new CopyOnWriteArrayList<>();

	@BeforeEach
	void startSftp() throws Exception
	{
		for (final String folder : new String[] { "CSV", "PDF", "ZIP" })
		{
			Files.createDirectories(sftpRoot.resolve("feedback").resolve(folder));
		}
		sftpServer = new EmbeddedSftpServer(sftpRoot, USER, PASSWORD);
		metasfreshCalls.clear();
	}

	@AfterEach
	void stopSftp() throws IOException
	{
		sftpServer.close();
	}

	@BeforeAll
	static void startMetasfreshStub() throws IOException
	{
		metasfresh = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		metasfresh.createContext("/api/v2/connecttransport", exchange -> {
			final String path = exchange.getRequestURI().getPath().substring("/api/v2/connecttransport".length());
			try (InputStream in = exchange.getRequestBody())
			{
				in.readAllBytes();
			}
			metasfreshCalls.add(path);
			final String answer;
			switch (path)
			{
				case "/fetchConfig":
					answer = "{\"fetchFrom\":\"2020-01-01T00:00:00Z\"}";
					break;
				case "/fileVerdict":
					answer = "{\"verdict\":\"OWN\"}";
					break;
				default:
					answer = "";
			}
			final byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, bytes.length == 0 ? -1 : bytes.length);
			if (bytes.length > 0)
			{
				exchange.getResponseBody().write(bytes);
			}
			exchange.close();
		});
		metasfresh.start();
	}

	@AfterAll
	static void stopMetasfreshStub()
	{
		metasfresh.stop(0);
	}

	@Override
	public boolean isUseAdviceWith()
	{
		return true;
	}

	@Override
	protected RouteBuilder[] createRouteBuilders()
	{
		return new RouteBuilder[] {
				new ConnectTransportFeedbackPollingRouteBuilder(context().createProducerTemplate()),
				new RouteBuilder()
				{
					@Override
					public void configure()
					{
						from(STATUS_ROUTE).to("mock:externalStatus");
						from(direct(MF_ERROR_ROUTE_ID)).to("mock:errorRoute");
					}
				} };
	}

	@Override
	protected Properties useOverridePropertiesWithPropertiesComponent()
	{
		final Properties properties = new Properties();
		properties.put("metasfresh.api.v2.baseurl", "http://127.0.0.1:" + metasfresh.getAddress().getPort() + "/api/v2");
		properties.put("metasfresh.scriptedadapter.repo.baseDir", Paths.get(System.getProperty("user.dir")).resolve("javascript_connecttransport").toString());
		properties.put(ExternalSystemCamelConstants.MF_CREATE_EXTERNAL_SYSTEM_STATUS_V2_CAMEL_URI, STATUS_ROUTE);
		return properties;
	}

	@Test
	void enable_startsThePollerOnTheEndpoint_whichImportsItsFiles() throws Exception
	{
		placeOwnCsv();
		final MockEndpoint externalStatus = getMockEndpoint("mock:externalStatus");
		externalStatus.expectedMessageCount(1);
		context.start();

		template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.ENABLE_ROUTE_ID, request("enableConnectTransportFeedbackPolling", parameters()));

		final Route route = context.getRoute(ROUTE_KEY);
		assertThat(route).isNotNull();
		assertThat(route.getGroup()).isEqualTo(CamelRoutesGroup.START_ON_DEMAND.getCode());
		assertThat(route.getEndpoint().getEndpointUri()).contains("period=120000");
		awaitUntil(() -> metasfreshCalls.contains("/events"), Duration.ofSeconds(15));
		assertThat(metasfreshCalls).containsSubsequence("/fetchConfig", "/fileVerdict", "/events");
		awaitUntil(() -> !Files.exists(remoteOwnCsv()), Duration.ofSeconds(5));
		assertThat(remoteOwnCsv()).doesNotExist();
		externalStatus.assertIsSatisfied();
	}

	@Test
	void disable_stopsAndRemovesThePoller() throws Exception
	{
		context.start();
		template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.ENABLE_ROUTE_ID, request("enableConnectTransportFeedbackPolling", parameters()));
		assertThat(context.getRoute(ROUTE_KEY)).isNotNull();

		template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.DISABLE_ROUTE_ID, request("disableConnectTransportFeedbackPolling", parameters()));

		assertThat(context.getRoute(ROUTE_KEY)).isNull();
	}

	@Test
	void enableAgain_replacesTheRunningPoller() throws Exception
	{
		context.start();
		template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.ENABLE_ROUTE_ID, request("enableConnectTransportFeedbackPolling", parameters()));
		final Map<String, String> changed = parameters();
		changed.put(ExternalSystemConstants.PARAM_SFTP_POLLING_INTERVAL_MS, "300000");

		template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.ENABLE_ROUTE_ID, request("enableConnectTransportFeedbackPolling", changed));

		assertThat(context.getRoutes()).filteredOn(r -> r.getId().equals(ROUTE_KEY)).hasSize(1);
		assertThat(context.getRoute(ROUTE_KEY).getEndpoint().getEndpointUri()).contains("period=300000");
	}

	@Test
	void enable_withoutTheImporteurToken_fails_andStartsNothing()
	{
		context.start();
		final Map<String, String> params = parameters();
		params.remove(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_TOKEN);

		assertThatThrownBy(() -> template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.ENABLE_ROUTE_ID, request("enableConnectTransportFeedbackPolling", params)))
				.hasRootCauseMessage("Parameter 'token' (the Importeur's WEBUI token) is required!");

		assertThat(context.getRoute(ROUTE_KEY)).isNull();
		assertThat(getMockEndpoint("mock:errorRoute").getReceivedCounter()).isEqualTo(1);
	}

	@Test
	void enable_withAPeriodBelowOneMinute_isRefused()
	{
		context.start();
		final Map<String, String> params = parameters();
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_INTERVAL_MS, "59999");

		assertThatThrownBy(() -> template.sendBody("direct:" + ConnectTransportFeedbackPollingRouteBuilder.ENABLE_ROUTE_ID, request("enableConnectTransportFeedbackPolling", params)))
				.hasRootCauseInstanceOf(IllegalArgumentException.class);

		assertThat(context.getRoute(ROUTE_KEY)).isNull();
	}

	// ---------------------------------------------------------------- helpers

	private Map<String, String> parameters()
	{
		final Map<String, String> params = new HashMap<>();
		params.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY, ROUTE_KEY);
		params.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ENDPOINT_NAME, "ct-feedback");
		params.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_SCRIPT_IDENTIFIER, ExternalSystemConstants.SCRIPTEDADAPTER_CONNECT_TRANSPORT_FEEDBACK_SCRIPT_IDENTIFIER);
		params.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_TOKEN, "importeur-token");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST, "localhost");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PORT, String.valueOf(sftpServer.getPort()));
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME, USER);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD, PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE, ExternalSystemConstants.SFTP_AUTH_TYPE_PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_REMOTE_PATH, "feedback");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_INTERVAL_MS, "120000");
		params.put(ExternalSystemConstants.PARAM_PROCESSED_DIR, processedDir.toString());
		return params;
	}

	private static JsonExternalSystemRequest request(final String command, final Map<String, String> parameters)
	{
		return JsonExternalSystemRequest.builder()
				.orgCode("001")
				.externalSystemName(JsonExternalSystemName.of("ScriptedImportConversion"))
				.command(command)
				.externalSystemConfigId(JsonMetasfreshId.of(1))
				.parameters(parameters)
				.traceId("trace")
				.externalSystemChildConfigValue("CT-FEEDBACK")
				.build();
	}

	private void placeOwnCsv() throws IOException, URISyntaxException
	{
		final Path fixtures = Paths.get(getClass().getResource("/connecttransport/ct19/README.md").toURI()).getParent();
		Files.copy(fixtures.resolve("CSV").resolve(OWN_CSV), remoteOwnCsv());
	}

	private Path remoteOwnCsv()
	{
		return sftpRoot.resolve("feedback").resolve("CSV").resolve(OWN_CSV);
	}

	private static void awaitUntil(final BooleanSupplier condition, final Duration timeout) throws InterruptedException
	{
		final long deadline = System.nanoTime() + timeout.toNanos();
		while (!condition.getAsBoolean() && System.nanoTime() < deadline)
		{
			Thread.sleep(50);
		}
	}
}
