/*
 * #%L
 * de.metas.ui.web.base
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

package de.metas.ui.web.debug;

import com.google.common.collect.ImmutableSet;
import de.metas.security.IRoleDAO;
import de.metas.security.RoleId;
import de.metas.ui.web.login.exceptions.DebugAccessDeniedException;
import de.metas.ui.web.session.UserSession;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.ClassUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lets requests that are handled by a controller of the debug package (the package of {@link DebugRestController}) pass only
 * if the user is logged in and has one of the {@link #ALLOWED_ROLE_IDS} assigned (regardless of the role the session is logged in with).
 * The decision is made by the handler class, not by the request URL.
 * <p>
 * Only roles that are assigned to the user directly count (the active {@code AD_User_Roles} rows, see {@link IRoleDAO#getUserRoleIds}).
 * A role the user only gets through a role include ({@code AD_Role_Included}) does not count: otherwise every user of a role that includes one of the allowed roles could use the debug endpoints.
 * A user who needs the debug endpoints gets one of the allowed roles assigned directly.
 */
@RequiredArgsConstructor
public class DebugEndpointsInterceptor implements HandlerInterceptor
{
	// roles whose holders may use the debug endpoints
	private static final ImmutableSet<RoleId> ALLOWED_ROLE_IDS = ImmutableSet.of(RoleId.SYSTEM, RoleId.WEBUI);

	private static final String DEBUG_PACKAGE_NAME = DebugRestController.class.getPackage().getName();

	@NonNull private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	// UserSession is looked up only when a request for a debug endpoint arrives, so that this configuration does not pull UserSession and its dependencies into early start-up
	@NonNull private final ObjectProvider<UserSession> userSessionProvider;

	@Override
	public boolean preHandle(@NonNull final HttpServletRequest request, @NonNull final HttpServletResponse response, @NonNull final Object handler)
	{
		if (!isDebugHandler(handler))
		{
			return true;
		}

		final UserSession userSession = userSessionProvider.getObject();
		userSession.assertLoggedIn();
		if (!hasAllowedRole(userSession))
		{
			throw new DebugAccessDeniedException();
		}

		return true;
	}

	private boolean hasAllowedRole(@NonNull final UserSession userSession)
	{
		return roleDAO.getUserRoleIds(userSession.getLoggedUserId())
				.stream()
				.anyMatch(ALLOWED_ROLE_IDS::contains);
	}

	private static boolean isDebugHandler(@NonNull final Object handler)
	{
		return handler instanceof HandlerMethod
				&& isDebugHandlerType(((HandlerMethod)handler).getBeanType());
	}

	static boolean isDebugHandlerType(@NonNull final Class<?> handlerType)
	{
		final String packageName = ClassUtils.getPackageName(handlerType);
		return packageName.equals(DEBUG_PACKAGE_NAME) || packageName.startsWith(DEBUG_PACKAGE_NAME + ".");
	}
}
