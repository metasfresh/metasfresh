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
import lombok.RequiredArgsConstructor;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Same as {@link ManagementEndpointsAuthInterceptor}, but for the management endpoints that are plain servlets ({@code @ServletEndpoint}), which no interceptor sees.
 * <p>
 * The services have no such endpoint at the moment. The filter is there so that one that is added later, e.g. by a dependency, needs the management token from the start.
 */
@RequiredArgsConstructor
public class ManagementServletEndpointsAuthFilter implements Filter
{
	@NonNull private final ManagementEndpointsAuthenticator authenticator;

	@Override
	public void init(final FilterConfig filterConfig)
	{
	}

	@Override
	public void destroy()
	{
	}

	@Override
	public void doFilter(final ServletRequest request, final ServletResponse response, final FilterChain chain) throws IOException, ServletException
	{
		if (authenticator.checkAccess((HttpServletRequest)request, (HttpServletResponse)response))
		{
			chain.doFilter(request, response);
		}
	}
}
