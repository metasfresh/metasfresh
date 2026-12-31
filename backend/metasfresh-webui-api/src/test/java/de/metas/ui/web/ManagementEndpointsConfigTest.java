/*
 * #%L
 * metasfresh-webui-api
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

package de.metas.ui.web;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Pins the management-endpoint settings of this service's built-in {@code application.properties}.
 * <p>
 * The file is packaged into the jar. A deployment may put its own {@code application.properties} next to the jar,
 * and that file wins per property. So the built-in file both limits what is served over HTTP and switches every
 * other endpoint off, which a deployed file does not undo by widening the HTTP exposure alone.
 * That an endpoint needs the management token if a deployment switches it on is tested in {@code de.metas.util.web.management}.
 */
class ManagementEndpointsConfigTest
{
	private static final Properties properties = new Properties();

	@BeforeAll
	static void loadApplicationProperties() throws IOException
	{
		try (final InputStream in = ManagementEndpointsConfigTest.class.getResourceAsStream("/application.properties"))
		{
			assertThat(in).as("application.properties on the classpath").isNotNull();
			properties.load(in);
		}
	}

	@Test
	void onlyHealthAndInfoAreServedOverHttp()
	{
		assertThat(properties.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health,info");
	}

	@Test
	void notServedOverJmx()
	{
		assertThat(properties.getProperty("management.endpoints.jmx.exposure.exclude")).isEqualTo("*");
	}

	@Test
	void allOtherEndpointsAreSwitchedOff()
	{
		assertThat(properties.getProperty("management.endpoints.enabled-by-default")).isEqualTo("false");

		final List<String> enabledEndpoints = properties.stringPropertyNames().stream()
				.filter(name -> name.startsWith("management.endpoint.") && name.endsWith(".enabled"))
				.filter(name -> !"false".equals(properties.getProperty(name)))
				.map(name -> name.substring("management.endpoint.".length(), name.length() - ".enabled".length()))
				.collect(Collectors.toList());
		assertThat(enabledEndpoints).containsExactlyInAnyOrder("health", "info");
	}
}
