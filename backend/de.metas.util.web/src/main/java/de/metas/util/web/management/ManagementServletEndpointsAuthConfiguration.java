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

import com.google.common.collect.ImmutableSet;
import lombok.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.autoconfigure.web.ManagementContextConfiguration;
import org.springframework.boot.actuate.endpoint.web.ServletEndpointRegistrar;
import org.springframework.boot.actuate.endpoint.web.annotation.ServletEndpointsSupplier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Puts the {@link ManagementServletEndpointsAuthFilter} in front of the management endpoints that are plain servlets.
 * <p>
 * It is listed in {@code META-INF/spring.factories}, so that it is also applied if the management endpoints have a port of their own ({@code management.server.port}):
 * they then run in a second web server, which does not get the filters of the application's web server.
 * The component scan finds it, too; on the application's port the filter then just has nothing to do.
 * <p>
 * It imports {@link ManagementEndpointsAuthConfiguration}, so that an application without this package on its component scan has the complete check, too.
 */
@ManagementContextConfiguration
@ConditionalOnWebApplication(type = Type.SERVLET)
@Import(ManagementEndpointsAuthConfiguration.class)
public class ManagementServletEndpointsAuthConfiguration
{
	/** How Spring Boot names the servlet of an endpoint, see {@link ServletEndpointRegistrar}. */
	private static final String SERVLET_NAME_SUFFIX = "-actuator-endpoint";

	/**
	 * The filter is mapped to the servlets by their names, so that it does not depend on the settings the URLs are made of (e.g. {@code spring.mvc.servlet.path}).
	 */
	@Bean
	public FilterRegistrationBean<ManagementServletEndpointsAuthFilter> managementServletEndpointsAuthFilter(
			@NonNull final ManagementEndpointsAuthenticator authenticator,
			@NonNull final ObjectProvider<ServletEndpointsSupplier> servletEndpointsProvider)
	{
		final ImmutableSet<String> servletNames = servletEndpointsProvider.orderedStream()
				.flatMap(supplier -> supplier.getEndpoints().stream())
				.map(endpoint -> endpoint.getEndpointId().toLowerCaseString() + SERVLET_NAME_SUFFIX)
				.collect(ImmutableSet.toImmutableSet());

		final FilterRegistrationBean<ManagementServletEndpointsAuthFilter> registrationBean = new FilterRegistrationBean<>(new ManagementServletEndpointsAuthFilter(authenticator));
		registrationBean.setServletNames(servletNames);
		registrationBean.setEnabled(!servletNames.isEmpty()); // without servlet names the filter would be mapped to all requests
		return registrationBean;
	}
}
