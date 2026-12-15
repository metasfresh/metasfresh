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
import de.metas.ui.web.config.WebuiExceptionHandler;
import de.metas.ui.web.login.exceptions.NotLoggedInException;
import de.metas.ui.web.other.OtherPackageTestController;
import de.metas.ui.web.session.UserSession;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.handler.MappedInterceptor;
import org.springframework.web.servlet.mvc.annotation.ResponseStatusExceptionResolver;
import org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;

/**
 * HTTP-level test (standalone MockMvc, no Spring context, no database): the interceptor exactly as {@link DebugEndpointsConfiguration} registers it,
 * in front of real controller mappings, with the application's {@link WebuiExceptionHandler} first and Spring's default resolvers after it.
 */
class DebugEndpointsMockMvcTest
{
	private static final UserId USER_ID = UserId.ofRepoId(100);
	private static final RoleId OTHER_ROLE_ID = RoleId.ofRepoId(1000001);

	private static class ReadableInterceptorRegistry extends InterceptorRegistry
	{
		List<Object> registered()
		{
			return getInterceptors();
		}
	}

	private IRoleDAO roleDAO;
	private UserSession userSession;
	private MockMvc mockMvc;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		DebugPackageTestController.invocations.set(0);

		roleDAO = mock(IRoleDAO.class);
		Services.registerService(IRoleDAO.class, roleDAO);

		userSession = mock(UserSession.class);
		when(userSession.getLoggedUserId()).thenReturn(USER_ID);
		@SuppressWarnings("unchecked") final ObjectProvider<UserSession> userSessionProvider = mock(ObjectProvider.class);
		when(userSessionProvider.getObject()).thenReturn(userSession);

		final ReadableInterceptorRegistry registry = new ReadableInterceptorRegistry();
		new DebugEndpointsConfiguration(userSessionProvider).addInterceptors(registry);
		final MappedInterceptor registered = (MappedInterceptor)registry.registered().get(0);

		mockMvc = MockMvcBuilders
				.standaloneSetup(new DebugPackageTestController(), new OtherPackageTestController())
				.addMappedInterceptors(registered.getPathPatterns(), registered.getInterceptor())
				.setHandlerExceptionResolvers(new WebuiExceptionHandler(), new ResponseStatusExceptionResolver(), new DefaultHandlerExceptionResolver())
				.build();
	}

	/** MockMvc leaves the request attributes on the thread; UserSession.isWebuiThread() looks at them, so other tests would see a "web thread". */
	@AfterEach
	void cleanUp()
	{
		RequestContextHolder.resetRequestAttributes();
	}

	private void givenAssignedRoles(final RoleId... roleIds)
	{
		when(roleDAO.getUserRoleIds(USER_ID)).thenReturn(ImmutableSet.copyOf(roleIds));
	}

	private int status(final MockHttpServletRequestBuilder request) throws Exception
	{
		return mockMvc.perform(request).andReturn().getResponse().getStatus();
	}

	@Test
	void userWithoutTheRoles_gets403_andControllerIsNotInvoked() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID);

		assertThat(status(get("/test-debug/x"))).isEqualTo(403);
		assertThat(DebugPackageTestController.invocations.get()).isZero();
	}

	@Test
	void notLoggedIn_gets401_andControllerIsNotInvoked() throws Exception
	{
		Mockito.doThrow(new NotLoggedInException()).when(userSession).assertLoggedIn();

		assertThat(status(get("/test-debug/x"))).isEqualTo(401);
		assertThat(DebugPackageTestController.invocations.get()).isZero();
	}

	@Test
	void userWithWebuiRole_gets200_andControllerIsInvoked() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID, RoleId.WEBUI);

		assertThat(status(get("/test-debug/x"))).isEqualTo(200);
		assertThat(DebugPackageTestController.invocations.get()).isEqualTo(1);
	}

	@Test
	void controllerOutsideTheDebugPackage_gets200_withoutRoleLookup() throws Exception
	{
		assertThat(status(get("/test-other/x"))).isEqualTo(200);

		verifyNoMoreInteractions(roleDAO);
	}

	/**
	 * Spring answers a pre-flight request with its own PreFlightHandler, not with the controller. The standalone MockMvc has no adapter for that handler type
	 * and fails with a ServletException, so no HTTP status can be observed here; what the test shows is that the controller is not invoked.
	 */
	@Test
	void preFlightRequest_isHandledByPreFlightHandler_andNeverInvokesTheDebugController() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID);

		assertThatThrownBy(() -> status(options("/test-debug/x")
				.header("Origin", "http://example.invalid")
				.header("Access-Control-Request-Method", "GET")))
				.hasMessageContaining("PreFlightHandler");
		assertThat(DebugPackageTestController.invocations.get()).isZero();
	}

	/** Differently written URLs that Spring still routes to the debug controller are checked too; the ones it does not route give 404. Never 200. */
	@Test
	void urlVariants_neverGiveAccessToTheUserWithoutTheRoles() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID);

		for (final String url : new String[] { "/test-debug/x;a=b", "/test-debug/x/", "/test-debug//x", "//test-debug/x", "/test-debug/x;a=b/" })
		{
			final int status = status(get(url));
			assertThat(status).as(url).isIn(403, 404);
		}
		assertThat(DebugPackageTestController.invocations.get()).isZero();
	}
}
