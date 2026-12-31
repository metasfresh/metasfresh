/*
 * #%L
 * de.metas.util.web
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

package de.metas.util.web.management;

import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.env.EnvironmentEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.health.HealthContributorAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.health.HealthEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.info.InfoEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.jolokia.JolokiaEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.logging.LoggersEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.management.ThreadDumpEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.MetricsAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.MetricsEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.metrics.export.prometheus.PrometheusMetricsExportAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.server.ManagementContextAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.web.servlet.ServletManagementContextAutoConfiguration;
import org.springframework.boot.actuate.endpoint.web.EndpointServlet;
import org.springframework.boot.actuate.endpoint.web.annotation.RestControllerEndpoint;
import org.springframework.boot.actuate.endpoint.web.annotation.ServletEndpoint;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import javax.annotation.Nullable;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs an embedded Tomcat with the real management endpoints, all of them switched on and exposed, i.e. independent of the services' built-in settings.
 * The code under test is picked up by component scan, as in the app server and the WebUI API.
 * There is no database: the check has to work without one.
 * <p>
 * {@code heapdump} and {@code shutdown} stay off here: they run through the same handler as the other endpoints, and the test shall neither write a heap dump nor stop its own server.
 */
class ManagementEndpointsAuthTest
{
	private static final String TOKEN = "test-management-token";

	private ConfigurableApplicationContext context;
	private int port;

	@BeforeEach
	void beforeEach()
	{
		startServerWithToken("/");
	}

	@AfterEach
	void afterEach()
	{
		context.close();
	}

	private void startServerWithToken(final String managementBasePath, final String... additionalProperties)
	{
		startServer(TOKEN, managementBasePath, additionalProperties);
	}

	private void startServer(@Nullable final String configuredToken, final String managementBasePath, final String... additionalProperties)
	{
		startServer(TestConfig.class, configuredToken, managementBasePath, additionalProperties);
	}

	private void startServer(final Class<?> configClass, @Nullable final String configuredToken, final String managementBasePath, final String... additionalProperties)
	{
		if (context != null)
		{
			context.close();
		}

		context = new SpringApplicationBuilder(configClass)
				.web(WebApplicationType.SERVLET)
				.properties(
						"server.port=0",
						"spring.main.banner-mode=off",
						"management.endpoints.web.base-path=" + managementBasePath,
						"management.endpoints.enabled-by-default=true",
						"management.endpoints.web.exposure.include=*",
						"management.endpoint.health.show-components=always",
						"management.endpoint.heapdump.enabled=false",
						"management.endpoint.shutdown.enabled=false")
				.properties(configuredToken != null ? new String[] { "metasfresh.management.token=" + configuredToken } : new String[0])
				.properties(additionalProperties)
				.run();
		port = ((ServletWebServerApplicationContext)context).getWebServer().getPort();
	}

	//
	// No token needed
	//

	@ParameterizedTest
	@ValueSource(strings = { "/health", "/health/ping", "/info", "/test/plain" })
	void noToken_public(final String path)
	{
		assertThat(getStatus(path, null)).isEqualTo(200);
	}

	//
	// Token needed
	//

	@ParameterizedTest
	@ValueSource(strings = { "/metrics", "/metrics/jvm.memory.used", "/prometheus", "/loggers", "/loggers/ROOT", "/threaddump", "/env", "/env/user.home", "/servletendpoint", "/servletendpoint/sub", "/servletendpoint/", "/customendpoint" })
	void noToken_401(final String path)
	{
		assertThat(getStatus(path, null)).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/metrics/", "/metrics;a=b", "//metrics", "/health/../metrics", "/health;/../metrics", "/servletendpoint;a=b/sub", "/%6Detrics" })
	void noToken_otherSpellingOfThePath_notServed(final String path)
	{
		assertThat(getStatus(path, null)).isIn(400, 401, 404);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/metrics", "/prometheus", "/loggers", "/threaddump", "/env", "/servletendpoint/sub", "/customendpoint" })
	void wrongToken_401(final String path)
	{
		assertThat(getStatus(path, "Bearer wrong-token")).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "/metrics", "/prometheus", "/loggers", "/loggers/ROOT", "/threaddump", "/env", "/servletendpoint/sub", "/customendpoint" })
	void correctToken_200(final String path)
	{
		assertThat(getStatus(path, "Bearer " + TOKEN)).isEqualTo(200);
	}

	@Test
	void changeLogLevel()
	{
		final String path = "/loggers/de.metas.util.web.management.test";
		final String body = "{\"configuredLevel\":\"DEBUG\"}";

		assertThat(send("POST", path, null, body).status).isEqualTo(401);
		assertThat(send("POST", path, "Bearer wrong-token", body).status).isEqualTo(401);
		assertThat(send("GET", path, "Bearer " + TOKEN, null).body).doesNotContain("\"configuredLevel\":\"DEBUG\"");

		assertThat(send("POST", path, "Bearer " + TOKEN, body).status).isEqualTo(204);
		assertThat(send("GET", path, "Bearer " + TOKEN, null).body).contains("\"configuredLevel\":\"DEBUG\"");
	}

	@Test
	void head()
	{
		assertThat(send("HEAD", "/health", null, null).status).isEqualTo(200);
		assertThat(send("HEAD", "/metrics", null, null).status).isEqualTo(401);
		assertThat(send("HEAD", "/servletendpoint/sub", null, null).status).isEqualTo(401);
		assertThat(send("HEAD", "/metrics", "Bearer " + TOKEN, null).status).isEqualTo(200);
	}

	/**
	 * {@code OPTIONS} only returns the allowed methods, and it does not call the endpoint. It is kept without a token on purpose; it says nothing about access to the endpoint.
	 */
	@Test
	void options()
	{
		final Response response = send("OPTIONS", "/metrics", null, null);
		assertThat(response.status).isEqualTo(200);
		assertThat(response.body).isEmpty();

		assertThat(send("OPTIONS", "/servletendpoint/sub", null, null).status).isEqualTo(401);
	}

	/**
	 * Browsers send a CORS preflight without credentials, so it does not need the token. It does not call the endpoint either.
	 */
	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void corsPreflight_endpointIsNotCalled(final boolean originAllowed)
	{
		startServerWithToken("/", originAllowed ? new String[] { "management.endpoints.web.cors.allowed-origins=http://example.org" } : new String[0]);
		CustomEndpoint.CALLS.set(0);

		for (final String path : new String[] { "/customendpoint", "/metrics", "/env" })
		{
			final Response preflight = sendRaw(StandardCharsets.US_ASCII, "OPTIONS", path, "Origin: http://example.org", "Access-Control-Request-Method: GET");
			assertThat(preflight.status).as(path).isEqualTo(originAllowed ? 200 : 403);
			assertThat(preflight.body).as(path).isIn("", "Invalid CORS request");
		}
		assertThat(CustomEndpoint.CALLS).hasValue(0);

		assertThat(sendRaw(StandardCharsets.US_ASCII, "GET", "/customendpoint", "Origin: http://example.org").status).isEqualTo(401);
		assertThat(CustomEndpoint.CALLS).hasValue(0);
		assertThat(getStatus("/customendpoint", TOKEN)).isEqualTo(200);
		assertThat(CustomEndpoint.CALLS).hasValue(1);
	}

	//
	// Configured token
	//

	@Test
	void tokenNotConfigured_401()
	{
		startServer(null, "/");
		assertNothingButPublicEndpointsServed();
	}

	@ParameterizedTest
	@ValueSource(strings = { "", " ", "\t \t" })
	void blankTokenConfigured_401(final String configuredToken)
	{
		startServer(configuredToken, "/");
		assertNothingButPublicEndpointsServed();
	}

	private void assertNothingButPublicEndpointsServed()
	{
		assertThat(getStatus("/health", null)).isEqualTo(200);
		assertThat(getStatus("/info", null)).isEqualTo(200);

		for (final String authorization : new String[] { null, "", " ", "Bearer", "Bearer ", "Token ", "Bearer " + TOKEN, "null" })
		{
			assertThat(getStatus("/metrics", authorization)).as("metrics, Authorization=<%s>", authorization).isEqualTo(401);
			assertThat(getStatus("/servletendpoint/sub", authorization)).as("servletendpoint, Authorization=<%s>", authorization).isEqualTo(401);
		}
	}

	@Test
	void whitespaceAroundConfiguredTokenIsIgnored()
	{
		startServer(" " + TOKEN + " ", "/");
		assertThat(getStatus("/metrics", "Bearer " + TOKEN)).isEqualTo(200);
	}

	/**
	 * Such a token is handled like a missing one, so it does not matter how a client encodes it.
	 */
	@Test
	void nonAsciiTokenConfigured_401()
	{
		final String configuredToken = "schl\u00fcssel-token";
		startServer(configuredToken, "/");
		assertNothingButPublicEndpointsServed();

		for (final Charset charset : new Charset[] { StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8 })
		{
			assertThat(sendRaw(charset, "GET", "/metrics", "Authorization: Bearer " + configuredToken).status).as("%s", charset).isEqualTo(401);
			assertThat(sendRaw(charset, "GET", "/servletendpoint/sub", "Authorization: Bearer " + configuredToken).status).as("%s", charset).isEqualTo(401);
		}
	}

	@Test
	void envEndpointMasksTheToken()
	{
		final Response response = send("GET", "/env", "Bearer " + TOKEN, null);
		assertThat(response.status).isEqualTo(200);
		assertThat(response.body).contains("metasfresh.management.token").doesNotContain(TOKEN);
	}

	/**
	 * With the services' built-in settings, only health and info exist. An endpoint that a deployment switches on needs the token.
	 */
	@Test
	void switchOnSingleEndpoint()
	{
		final String[] builtInSettings = { "management.endpoints.enabled-by-default=false", "management.endpoint.health.enabled=true", "management.endpoint.info.enabled=true" };

		startServerWithToken("/", concat(builtInSettings, "management.endpoints.web.exposure.include=health,info"));
		assertThat(getStatus("/health", null)).isEqualTo(200);
		assertThat(getStatus("/info", null)).isEqualTo(200);
		for (final String path : new String[] { "/metrics", "/prometheus", "/loggers", "/threaddump", "/env" })
		{
			assertThat(getStatus(path, null)).as(path).isEqualTo(404);
			assertThat(getStatus(path, TOKEN)).as(path).isEqualTo(404);
		}

		startServerWithToken("/", concat(builtInSettings, "management.endpoint.metrics.enabled=true", "management.endpoints.web.exposure.include=health,info,metrics"));
		assertThat(getStatus("/metrics", null)).isEqualTo(401);
		assertThat(getStatus("/metrics", TOKEN)).isEqualTo(200);
		assertThat(getStatus("/loggers", TOKEN)).isEqualTo(404);
	}

	private static String[] concat(final String[] first, final String... second)
	{
		return Stream.concat(Stream.of(first), Stream.of(second)).toArray(String[]::new);
	}

	/**
	 * Jolokia is no dependency anymore, so its endpoint does not exist, not even if all endpoints are switched on.
	 */
	@Test
	void jolokiaDoesNotExist()
	{
		assertThat(getStatus("/jolokia", "Bearer " + TOKEN)).isEqualTo(404);
		assertThat(getStatus("/jolokia/version", "Bearer " + TOKEN)).isEqualTo(404);
	}

	//
	// How the token is sent
	//

	@ParameterizedTest
	@ValueSource(strings = { "Bearer ", "bearer ", "Token ", "" })
	void acceptedAuthorizationHeaders(final String prefix)
	{
		assertThat(getStatus("/metrics", prefix + TOKEN)).isEqualTo(200);
	}

	@Test
	void basicAuthentication_401()
	{
		final String encoded = Base64.getEncoder().encodeToString(("user:" + TOKEN).getBytes(StandardCharsets.UTF_8));
		assertThat(getStatus("/metrics", "Basic " + encoded)).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "apiKey", "token" })
	void queryParameter_401(final String parameterName)
	{
		assertThat(getStatus("/metrics?" + parameterName + "=" + TOKEN, null)).isEqualTo(401);
	}

	@ParameterizedTest
	@ValueSource(strings = { "Bearer", "Bearer ", "Token ", " " })
	void headerWithoutToken_401(final String authorization)
	{
		assertThat(getStatus("/metrics", authorization)).isEqualTo(401);
	}

	//
	// Other paths and ports
	//

	@Test
	void otherBasePath()
	{
		startServerWithToken("/actuator");

		assertThat(getStatus("/actuator/health", null)).isEqualTo(200);
		assertThat(getStatus("/actuator/info", null)).isEqualTo(200);
		assertThat(getStatus("/actuator/metrics", null)).isEqualTo(401);
		assertThat(getStatus("/actuator/servletendpoint/sub", null)).isEqualTo(401);
		assertThat(getStatus("/actuator", null)).as("index of all endpoints").isEqualTo(401);
		assertThat(getStatus("/actuator/metrics", TOKEN)).isEqualTo(200);
		assertThat(getStatus("/actuator/servletendpoint/sub", TOKEN)).isEqualTo(200);
	}

	@Test
	void servletEndpointOnOtherPath()
	{
		startServerWithToken("/", "management.endpoints.web.path-mapping.servletendpoint=servletendpoint/");
		assertThat(getStatus("/servletendpoint/sub", null)).isEqualTo(401);
		assertThat(getStatus("/servletendpoint/sub", TOKEN)).isEqualTo(200);
	}

	@Test
	void applicationOnOtherPath()
	{
		startServerWithToken("/", "spring.mvc.servlet.path=/app");

		assertThat(getStatus("/app/health", null)).isEqualTo(200);
		assertThat(getStatus("/app/metrics", null)).isEqualTo(401);
		assertThat(getStatus("/app/metrics", TOKEN)).isEqualTo(200);
		assertThat(getStatus("/app/servletendpoint/sub", null)).isEqualTo(401);
		assertThat(getStatus("/app/servletendpoint/sub", TOKEN)).isEqualTo(200);
	}

	@Test
	void otherEndpointBelowThePathOfPublicEndpoint_401()
	{
		startServerWithToken("/", "management.endpoints.web.path-mapping.env=health/env");
		assertThat(getStatus("/health/env", null)).isEqualTo(401);
		assertThat(getStatus("/health/env/user.home", null)).isEqualTo(401);
		assertThat(getStatus("/health/ping", null)).isEqualTo(200);
	}

	/**
	 * With a port of their own, the management endpoints run in a second web server that has its own servlets, filters and error page.
	 */
	@Test
	void separateManagementPort()
	{
		startServerWithToken("/", "management.server.port=0");
		useManagementPort();

		assertThat(getStatus("/health", null)).isEqualTo(200);
		assertThat(getStatus("/info", null)).isEqualTo(200);
		assertThat(getStatus("/metrics", null)).isEqualTo(401);
		assertThat(getStatus("/servletendpoint/sub", null)).isEqualTo(401);
		assertThat(getStatus("/metrics", TOKEN)).isEqualTo(200);
		assertThat(getStatus("/servletendpoint/sub", TOKEN)).isEqualTo(200);
	}

	@Test
	void separateManagementPort_errorPageNeedsNoToken()
	{
		startServerWithToken("/", "management.server.port=0");
		useManagementPort();

		assertThat(getStatus("/error", null)).isEqualTo(200);
		assertThat(getStatus("/no-such-path", null)).isEqualTo(404);
		assertThat(send("POST", "/health", null, "{}").status).isEqualTo(405);
	}

	/**
	 * The check is also there if an application has this module as dependency, but does not have its package on the component scan.
	 */
	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void withoutComponentScan(final boolean separateManagementPort)
	{
		startServer(WithoutComponentScanConfig.class, TOKEN, "/", separateManagementPort ? new String[] { "management.server.port=0" } : new String[0]);
		if (separateManagementPort)
		{
			useManagementPort();
		}

		assertThat(getStatus("/health", null)).isEqualTo(200);
		assertThat(getStatus("/metrics", null)).isEqualTo(401);
		assertThat(getStatus("/servletendpoint/sub", null)).isEqualTo(401);
		assertThat(getStatus("/metrics", TOKEN)).isEqualTo(200);
		assertThat(getStatus("/servletendpoint/sub", TOKEN)).isEqualTo(200);
	}

	/**
	 * E.g. the Swing client: it has the package on its component scan, too, but no web server.
	 */
	@Test
	void applicationWithoutWebServer_noFilter()
	{
		try (final ConfigurableApplicationContext nonWebContext = new SpringApplicationBuilder(NonWebConfig.class)
				.web(WebApplicationType.NONE)
				.properties("spring.main.banner-mode=off")
				.run())
		{
			assertThat(nonWebContext.getBeanNamesForType(FilterRegistrationBean.class)).isEmpty();
		}
	}

	private void useManagementPort()
	{
		final int applicationPort = port;
		port = context.getEnvironment().getRequiredProperty("local.management.port", Integer.class);
		assertThat(port).isNotEqualTo(applicationPort);
	}

	//
	// Helpers
	//

	private int getStatus(final String path, @Nullable final String authorization)
	{
		return send("GET", path, authorization, null).status;
	}

	private Response send(final String method, final String path, @Nullable final String authorization, @Nullable final String jsonBody)
	{
		try
		{
			final HttpURLConnection connection = (HttpURLConnection)new URL("http://localhost:" + port + path).openConnection();
			connection.setRequestMethod(method);
			if (authorization != null)
			{
				connection.setRequestProperty("Authorization", authorization);
			}
			if (jsonBody != null)
			{
				connection.setRequestProperty("Content-Type", "application/json");
				connection.setDoOutput(true);
				connection.getOutputStream().write(jsonBody.getBytes(StandardCharsets.UTF_8));
			}

			final int status = connection.getResponseCode();
			try (final InputStream in = status < 400 ? connection.getInputStream() : connection.getErrorStream())
			{
				return new Response(status, in != null ? readFully(in) : "");
			}
		}
		catch (final IOException e)
		{
			throw new RuntimeException(e);
		}
	}

	/**
	 * Sends the request as given, i.e. also with headers that {@link HttpURLConnection} does not send.
	 */
	private Response sendRaw(final Charset charset, final String method, final String path, final String... headers)
	{
		final String request = method + " " + path + " HTTP/1.0\r\nHost: localhost\r\n"
				+ Stream.of(headers).map(header -> header + "\r\n").collect(Collectors.joining())
				+ "\r\n";
		try (final Socket socket = new Socket("localhost", port))
		{
			socket.setSoTimeout(10_000);
			socket.getOutputStream().write(request.getBytes(charset));
			final String response = readFully(socket.getInputStream());
			return new Response(Integer.parseInt(response.split(" ")[1]), response.substring(response.indexOf("\r\n\r\n") + 4));
		}
		catch (final IOException e)
		{
			throw new RuntimeException(e);
		}
	}

	private static String readFully(final InputStream in) throws IOException
	{
		final ByteArrayOutputStream result = new ByteArrayOutputStream();
		final byte[] buffer = new byte[8192];
		int read;
		while ((read = in.read(buffer)) != -1)
		{
			result.write(buffer, 0, read);
		}
		return new String(result.toByteArray(), StandardCharsets.UTF_8);
	}

	@RequiredArgsConstructor
	private static class Response
	{
		final int status;
		final String body;
	}

	@Configuration
	@EnableWebMvc
	@ImportAutoConfiguration({
			ServletWebServerFactoryAutoConfiguration.class,
			DispatcherServletAutoConfiguration.class,
			ErrorMvcAutoConfiguration.class,
			EndpointAutoConfiguration.class,
			WebEndpointAutoConfiguration.class,
			ManagementContextAutoConfiguration.class,
			ServletManagementContextAutoConfiguration.class,
			HealthContributorAutoConfiguration.class,
			HealthEndpointAutoConfiguration.class,
			InfoEndpointAutoConfiguration.class,
			MetricsAutoConfiguration.class,
			CompositeMeterRegistryAutoConfiguration.class,
			PrometheusMetricsExportAutoConfiguration.class,
			MetricsEndpointAutoConfiguration.class,
			LoggersEndpointAutoConfiguration.class,
			ThreadDumpEndpointAutoConfiguration.class,
			EnvironmentEndpointAutoConfiguration.class,
			JolokiaEndpointAutoConfiguration.class,
	})
	static class ServerConfig
	{
	}

	@Configuration
	@ComponentScan("de.metas.util.web.management")
	@Import(ServerConfig.class)
	static class TestConfig
	{
	}

	/** Not a {@code @Configuration}, so that {@link TestConfig} does not find it. */
	@Import({ ServerConfig.class, ServletBasedEndpoint.class })
	static class WithoutComponentScanConfig
	{
	}

	/** Without the configurations of this test, because they need a web server. */
	@ComponentScan(basePackages = "de.metas.util.web.management", excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*ManagementEndpointsAuthTest.*"))
	static class NonWebConfig
	{
	}

	@RestController
	static class PlainController
	{
		@GetMapping("/test/plain")
		public String get() {return "plain";}
	}

	/** A management endpoint that is a plain servlet, i.e. it is not called via Spring's handler mappings. */
	@Component
	@ServletEndpoint(id = "servletendpoint")
	static class ServletBasedEndpoint implements Supplier<EndpointServlet>
	{
		@Override
		public EndpointServlet get()
		{
			return new EndpointServlet(new HttpServlet()
			{
				@Override
				protected void doGet(final HttpServletRequest request, final HttpServletResponse response) throws IOException
				{
					response.getWriter().write("servlet");
				}
			});
		}
	}

	/** A management endpoint whose handler is not in Spring Boot's own package. */
	@Component
	@RestControllerEndpoint(id = "customendpoint")
	static class CustomEndpoint
	{
		static final AtomicInteger CALLS = new AtomicInteger();

		@GetMapping("")
		public String get()
		{
			CALLS.incrementAndGet();
			return "custom";
		}
	}
}
