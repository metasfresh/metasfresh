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

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.device.rest.DummyDevicesRestControllerTemplate;
import de.metas.email.rest.DebugMailRestControllerTemplate;
import de.metas.security.IRoleDAO;
import de.metas.security.RoleId;
import de.metas.security.RoleInclude;
import de.metas.ui.web.login.exceptions.DebugAccessDeniedException;
import de.metas.ui.web.login.exceptions.NotLoggedInException;
import de.metas.ui.web.debug.sub.SubPackageMarker;
import de.metas.ui.web.debugother.SiblingPackageMarker;
import de.metas.ui.web.session.UserSession;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.mockito.Mockito;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class DebugEndpointsInterceptorTest
{
	private static final UserId USER_ID = UserId.ofRepoId(100);
	private static final RoleId OTHER_ROLE_ID = RoleId.ofRepoId(1000001);

	private UserSession userSession;
	private ObjectProvider<UserSession> userSessionProvider;
	private IRoleDAO roleDAO;
	private DebugEndpointsInterceptor interceptor;
	private final HttpServletRequest request = mock(HttpServletRequest.class);
	private final HttpServletResponse response = mock(HttpServletResponse.class);

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		roleDAO = mock(IRoleDAO.class);
		Services.registerService(IRoleDAO.class, roleDAO);

		userSession = mock(UserSession.class);
		when(userSession.getLoggedUserId()).thenReturn(USER_ID);

		userSessionProvider = mock(ObjectProvider.class);
		when(userSessionProvider.getObject()).thenReturn(userSession);

		interceptor = new DebugEndpointsInterceptor(userSessionProvider);
	}

	@AfterEach
	void cleanUp()
	{
		Services.clear(); // drop the mocked IRoleDAO again (AdempiereTestHelper.init() clears the services in the same way before each test)
	}

	private void givenAssignedRoles(final RoleId... roleIds)
	{
		when(roleDAO.getUserRoleIds(USER_ID)).thenReturn(ImmutableSet.copyOf(roleIds));
	}

	private HandlerMethod debugHandler() throws NoSuchMethodException
	{
		return new HandlerMethod(Mockito.mock(DebugRestController.class), DebugRestController.class.getMethod("isAllowDeprecatedRestAPI"));
	}

	private HandlerMethod otherHandler() throws NoSuchMethodException
	{
		return new HandlerMethod("a bean outside the debug package", String.class.getMethod("length"));
	}

	/** TC1: a user who has only some other role assigned is rejected before the controller runs. */
	@Test
	void debugHandler_userWithOnlyOtherRole_isRejected() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID);

		assertThatThrownBy(() -> interceptor.preHandle(request, response, debugHandler()))
				.isInstanceOf(DebugAccessDeniedException.class);
	}

	/** TC1: the WebUI role is assigned to the user but the session is logged in with another role: allowed. */
	@Test
	void debugHandler_userWithWebuiRoleAssigned_isAllowed() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID, RoleId.WEBUI);
		when(userSession.getLoggedRoleId()).thenReturn(OTHER_ROLE_ID);

		assertThat(interceptor.preHandle(request, response, debugHandler())).isTrue();
	}

	/** TC1: the System role is assigned: allowed. */
	@Test
	void debugHandler_userWithSystemRoleAssigned_isAllowed() throws Exception
	{
		givenAssignedRoles(RoleId.SYSTEM);

		assertThat(interceptor.preHandle(request, response, debugHandler())).isTrue();
	}

	/** TC1: not logged in gives the existing not-logged-in exception (HTTP 401) and no role is looked up. */
	@Test
	void debugHandler_notLoggedIn_throwsNotLoggedIn() throws Exception
	{
		Mockito.doThrow(new NotLoggedInException()).when(userSession).assertLoggedIn();

		assertThatThrownBy(() -> interceptor.preHandle(request, response, debugHandler()))
				.isInstanceOf(NotLoggedInException.class);
		verifyNoMoreInteractions(roleDAO);
	}

	/** TC1: a handler outside the debug package is not checked at all. */
	@Test
	void otherHandler_isNotChecked() throws Exception
	{
		assertThat(interceptor.preHandle(request, response, otherHandler())).isTrue();

		verifyNoMoreInteractions(roleDAO);
		verifyNoMoreInteractions(userSessionProvider);
	}

	/** An OPTIONS request with pre-flight headers for a debug handler is checked like any other request. */
	@Test
	void preFlightLikeRequest_forDebugHandler_isChecked() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID);
		when(request.getMethod()).thenReturn("OPTIONS");
		when(request.getHeader("Origin")).thenReturn("http://example.invalid");
		when(request.getHeader("Access-Control-Request-Method")).thenReturn("GET");

		assertThatThrownBy(() -> interceptor.preHandle(request, response, debugHandler()))
				.isInstanceOf(DebugAccessDeniedException.class);
	}

	/** The role lookup is the one by assigned roles of the logged user. */
	@Test
	void debugHandler_looksUpRolesOfTheLoggedUser() throws Exception
	{
		givenAssignedRoles(RoleId.SYSTEM);

		interceptor.preHandle(request, response, debugHandler());

		verify(roleDAO).getUserRoleIds(USER_ID);
	}

	/** TC2: every @RestController found in the debug package is recognised, so a controller added later cannot escape the check. */
	@Test
	void everyRestControllerOfTheDebugPackage_isRecognised() throws Exception
	{
		final ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));

		final Set<String> controllerClassNames = scanner.findCandidateComponents(DebugRestController.class.getPackage().getName())
				.stream()
				.map(BeanDefinition::getBeanClassName)
				.collect(Collectors.toSet());

		assertThat(controllerClassNames).contains(DebugRestController.class.getName());
		for (final String className : controllerClassNames)
		{
			assertThat(DebugEndpointsInterceptor.isDebugHandlerType(Class.forName(className)))
					.as("%s is recognised as debug handler", className)
					.isTrue();
		}
		assertThat(DebugEndpointsInterceptor.isDebugHandlerType(UserSession.class)).isFalse();
	}

	private static java.lang.reflect.Method methodNamed(final Class<?> clazz, final String name)
	{
		return java.util.Arrays.stream(clazz.getMethods()).filter(m -> m.getName().equals(name)).findFirst().orElseThrow(() -> new IllegalStateException(name));
	}

	/** The bean type decides, not the class that declares the method: debug controllers inherit endpoint methods from templates in other packages. */
	@Test
	void debugControllerWithInheritedEndpointMethod_isChecked_mail()
	{
		givenAssignedRoles(OTHER_ROLE_ID);
		final HandlerMethod handler = new HandlerMethod(Mockito.mock(de.metas.ui.web.debug.DebugMailRestController.class), methodNamed(DebugMailRestControllerTemplate.class, "sendMail"));

		assertThatThrownBy(() -> interceptor.preHandle(request, response, handler)).isInstanceOf(DebugAccessDeniedException.class);
	}

	@Test
	void debugControllerWithInheritedEndpointMethod_isChecked_dummyDevices()
	{
		givenAssignedRoles(OTHER_ROLE_ID);
		final HandlerMethod handler = new HandlerMethod(Mockito.mock(de.metas.ui.web.debug.DebugDummyDevicesRestController.class), methodNamed(DummyDevicesRestControllerTemplate.class, "getDummyScalesInfo"));

		assertThatThrownBy(() -> interceptor.preHandle(request, response, handler)).isInstanceOf(DebugAccessDeniedException.class);
	}

	@Test
	void subPackageOfTheDebugPackage_isDebug_siblingPackageWithSamePrefix_isNot()
	{
		assertThat(DebugEndpointsInterceptor.isDebugHandlerType(SubPackageMarker.class)).isTrue();
		assertThat(DebugEndpointsInterceptor.isDebugHandlerType(SiblingPackageMarker.class)).isFalse();
		assertThat(DebugEndpointsInterceptor.isDebugHandlerType(DebugRestController.class)).isTrue();
	}

	@Test
	void jsonReportsRoleOnly_isRejected() throws Exception
	{
		givenAssignedRoles(RoleId.JSON_REPORTS);

		assertThatThrownBy(() -> interceptor.preHandle(request, response, debugHandler())).isInstanceOf(DebugAccessDeniedException.class);
	}

	@Test
	void severalRolesIncludingAnAllowedOne_isAllowed() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID, RoleId.JSON_REPORTS, RoleId.WEBUI, RoleId.ofRepoId(1000002));

		assertThat(interceptor.preHandle(request, response, debugHandler())).isTrue();
	}

	/** The allowed role has to be assigned to the user directly: a role that only includes an allowed role does not open the debug endpoints. */
	@Test
	void allowedRoleOnlyViaIncludedRole_isRejected() throws Exception
	{
		givenAssignedRoles(OTHER_ROLE_ID);
		when(roleDAO.retrieveRoleIncludes(OTHER_ROLE_ID)).thenReturn(ImmutableList.of(RoleInclude.builder().childRoleId(RoleId.WEBUI).seqNo(10).build()));

		assertThatThrownBy(() -> interceptor.preHandle(request, response, debugHandler())).isInstanceOf(DebugAccessDeniedException.class);
	}
}
