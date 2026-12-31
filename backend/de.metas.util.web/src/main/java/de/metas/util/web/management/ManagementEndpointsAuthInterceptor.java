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
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.autoconfigure.web.servlet.ManagementErrorEndpoint;
import org.springframework.boot.actuate.endpoint.EndpointId;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.web.PathMappedEndpoints;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;

/**
 * Lets requests that are handled by a management endpoint pass only if {@link ManagementEndpointsAuthenticator} agrees; only the {@link #PUBLIC_ENDPOINT_IDS} are open for everyone.
 * <p>
 * Whether a request goes to a management endpoint is decided by the handler class, not by the request URL.
 * So every endpoint is protected by default, also those that a deployment switches on or maps to another path.
 * <p>
 * Endpoints that are plain servlets ({@code @ServletEndpoint}) do not come along here, see {@link ManagementServletEndpointsAuthFilter}.
 */
@RequiredArgsConstructor
public class ManagementEndpointsAuthInterceptor implements HandlerInterceptor
{
	private static final String ACTUATOR_PACKAGE_NAME = "org.springframework.boot.actuate";

	/** Health checks and version checks read them without a token. */
	private static final ImmutableSet<EndpointId> PUBLIC_ENDPOINT_IDS = ImmutableSet.of(EndpointId.of("health"), EndpointId.of("info"));

	@NonNull private final ManagementEndpointsAuthenticator authenticator;
	@NonNull private final ObjectProvider<PathMappedEndpoints> pathMappedEndpointsProvider;

	@Override
	public boolean preHandle(@NonNull final HttpServletRequest request, @NonNull final HttpServletResponse response, @NonNull final Object handler) throws IOException
	{
		return !isManagementEndpoint(handler)
				|| isPublicEndpoint(request)
				|| authenticator.checkAccess(request, response);
	}

	private static boolean isManagementEndpoint(@NonNull final Object handler)
	{
		final Class<?> handlerType = handler instanceof HandlerMethod ? ((HandlerMethod)handler).getBeanType() : handler.getClass();
		if (ManagementErrorEndpoint.class.isAssignableFrom(handlerType))
		{
			return false; // just the error page that is used if the management endpoints have a port of their own
		}

		final String packageName = ClassUtils.getPackageName(handlerType);
		return packageName.equals(ACTUATOR_PACKAGE_NAME)
				|| packageName.startsWith(ACTUATOR_PACKAGE_NAME + ".")
				|| AnnotatedElementUtils.hasAnnotation(handlerType, Endpoint.class); // an endpoint that is a controller itself (@RestControllerEndpoint)
	}

	/**
	 * Compares the path pattern the handler is registered with, not the request URL.
	 * Only the endpoint's own patterns count, because another endpoint might be mapped to a path below it.
	 */
	private boolean isPublicEndpoint(@NonNull final HttpServletRequest request)
	{
		final Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
		final PathMappedEndpoints endpoints = pathMappedEndpointsProvider.getIfAvailable();
		if (pattern == null || endpoints == null)
		{
			return false;
		}

		return PUBLIC_ENDPOINT_IDS.stream()
				.map(endpoints::getPath)
				.filter(Objects::nonNull) // null if the endpoint is not exposed
				.anyMatch(path -> pattern.equals(path)
						|| pattern.equals(path + "/")
						|| pattern.equals(path + "/**")); // the components of the health endpoint
	}
}
