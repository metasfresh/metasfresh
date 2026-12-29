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

import lombok.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.endpoint.web.PathMappedEndpoints;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.web.servlet.handler.MappedInterceptor;

/**
 * Puts the {@link ManagementEndpointsAuthInterceptor} in front of the management endpoints of the app server and the WebUI API.
 */
@Configuration
public class ManagementEndpointsAuthConfiguration
{
	/**
	 * If the management endpoints have a port of their own, then this configuration is applied to the application and to the management context, which is a child of it. The child uses the instance of the application.
	 */
	@Bean
	@ConditionalOnMissingBean
	public ManagementEndpointsAuthenticator managementEndpointsAuthenticator(@NonNull final Environment environment)
	{
		return new ManagementEndpointsAuthenticator(environment);
	}

	/**
	 * It has to be a {@link MappedInterceptor} bean: the handler mapping of the management endpoints does not see the interceptors that are added via {@code WebMvcConfigurer}.
	 * <p>
	 * If the management endpoints have a port of their own, then the application and the management context have one interceptor each. The bean names are equal, so the management context only uses its own one, and each request is checked once.
	 */
	@Bean
	public MappedInterceptor managementEndpointsAuthInterceptor(
			@NonNull final ManagementEndpointsAuthenticator authenticator,
			@NonNull final ObjectProvider<PathMappedEndpoints> pathMappedEndpointsProvider)
	{
		return new MappedInterceptor(null, new ManagementEndpointsAuthInterceptor(authenticator, pathMappedEndpointsProvider));
	}
}
