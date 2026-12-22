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

package de.metas.ui.web.window.model;

import de.metas.copy_with_details.CopyRecordService;
import de.metas.security.IUserRolePermissions;
import org.adempiere.service.IRolePermLoggingBL;
import de.metas.util.Services;
import de.metas.security.RoleId;
import de.metas.security.permissions.ElementPermission;
import de.metas.security.permissions.ElementResource;
import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.window.datatypes.DocumentPath;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.descriptor.factory.DocumentDescriptorFactory;
import de.metas.ui.web.window.events.DocumentWebsocketPublisher;
import de.metas.ui.web.window.exceptions.DocumentNotFoundException;
import de.metas.ui.web.window.exceptions.DocumentPermissionException;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyZeroInteractions;
import static org.mockito.Mockito.when;

/**
 * A user without view access to the window must get the same refusal whether or not the record exists.
 */
class DocumentCollectionAssertCanViewRootDocumentTest
{
	private static final WindowId WINDOW_ID = WindowId.of(143);

	private DocumentDescriptorFactory documentDescriptorFactory;
	private DocumentCollection documentCollection;
	private Object previousStaticUserSession;
	private IUserRolePermissions permissions;
	private IRolePermLoggingBL rolePermLoggingBL;

	@BeforeEach
	void beforeEach() throws Exception
	{
		// capture the previous value first, so that afterEach never overwrites it with null if the setup fails midway
		final Field staticUserSession = UserSession.class.getDeclaredField("_staticUserSession");
		staticUserSession.setAccessible(true);
		previousStaticUserSession = staticUserSession.get(null);

		AdempiereTestHelper.get().init();

		rolePermLoggingBL = mock(IRolePermLoggingBL.class);
		Services.registerService(IRolePermLoggingBL.class, rolePermLoggingBL);

		permissions = mock(IUserRolePermissions.class);
		when(permissions.getName()).thenReturn("testRole");
		when(permissions.getRoleId()).thenReturn(RoleId.ofRepoId(1000000));
		when(permissions.checkWindowPermission(any())).thenReturn(ElementPermission.none(ElementResource.of("AD_Window", 143)));

		final UserSession userSession = mock(UserSession.class);
		when(userSession.getUserRolePermissions()).thenReturn(permissions);

		// UserSession.getCurrentPermissions() resolves the session through a static cache and requires a web thread.
		// Note: mutating this static field is not parallel-safe.
		staticUserSession.set(null, userSession);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));

		documentDescriptorFactory = mock(DocumentDescriptorFactory.class);
		when(documentDescriptorFactory.getDocumentDescriptor(any())).thenThrow(new DocumentNotFoundException(DocumentPath.rootDocumentPath(WINDOW_ID, "999999")));

		documentCollection = new DocumentCollection(
				documentDescriptorFactory,
				userSession,
				mock(DocumentWebsocketPublisher.class),
				mock(CopyRecordService.class));
	}

	@AfterEach
	void afterEach() throws Exception
	{
		final Field staticUserSession = UserSession.class.getDeclaredField("_staticUserSession");
		staticUserSession.setAccessible(true);
		staticUserSession.set(null, previousStaticUserSession);
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	void roleWithoutWindowAccess_nonExistingRecord_isRefused_withoutLoadingTheRecord()
	{
		assertThatThrownBy(() -> documentCollection.assertCanViewRootDocument(DocumentPath.rootDocumentPath(WINDOW_ID, "999999")))
				.isInstanceOf(DocumentPermissionException.class);

		verifyZeroInteractions(documentDescriptorFactory);
	}

	@Test
	void roleWithoutWindowAccess_isRefusedWithoutWritingThePermissionRequestLog()
	{
		assertThatThrownBy(() -> documentCollection.assertCanViewRootDocument(DocumentPath.rootDocumentPath(WINDOW_ID, "999999")))
				.isInstanceOf(DocumentPermissionException.class);

		verifyZeroInteractions(rolePermLoggingBL);
	}

	@Test
	void roleWithWindowAccess_nonExistingRecord_isStillNotFound()
	{
		when(permissions.checkWindowPermission(any())).thenReturn(ElementPermission.ofReadWriteFlag(ElementResource.of("AD_Window", 143), false));

		assertThatThrownBy(() -> documentCollection.assertCanViewRootDocument(DocumentPath.rootDocumentPath(WINDOW_ID, "999999")))
				.hasRootCauseInstanceOf(DocumentNotFoundException.class); // the document cache wraps it
	}
}
