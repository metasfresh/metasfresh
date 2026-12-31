package de.metas.ui.web.window.controller;

import com.google.common.collect.ImmutableMap;
import de.metas.ui.web.login.exceptions.NotLoggedInException;
import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.window.datatypes.DocumentPath;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.exceptions.DocumentPermissionException;
import de.metas.ui.web.window.exceptions.DocumentPermissionException.DocumentPermission;
import de.metas.ui.web.window.model.DocumentCollection;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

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

class WindowRecordAccessInterceptorTest
{
	private UserSession userSession;
	private DocumentCollection documentCollection;
	private WindowRecordAccessInterceptor interceptor;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		userSession = mock(UserSession.class);
		documentCollection = mock(DocumentCollection.class);

		final ObjectProvider<UserSession> userSessionProvider = mock(ObjectProvider.class);
		when(userSessionProvider.getObject()).thenReturn(userSession);
		final ObjectProvider<DocumentCollection> documentCollectionProvider = mock(ObjectProvider.class);
		when(documentCollectionProvider.getObject()).thenReturn(documentCollection);

		interceptor = new WindowRecordAccessInterceptor(userSessionProvider, documentCollectionProvider);
	}

	private boolean preHandle(final Map<String, String> pathVariables)
	{
		final HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE)).thenReturn(pathVariables);
		return interceptor.preHandle(request, mock(HttpServletResponse.class), mock(HandlerMethod.class));
	}

	@Test
	void existingRecord_viewAllowed()
	{
		assertThat(preHandle(ImmutableMap.of("windowId", "143", "documentId", "1000123"))).isTrue();

		verify(userSession).assertLoggedIn();
		verify(documentCollection).assertCanViewRootDocument(DocumentPath.rootDocumentPath(WindowId.fromJson("143"), "1000123"));
	}

	@Test
	void existingRecord_viewNotAllowed()
	{
		doThrow(DocumentPermissionException.noAccess(DocumentPermission.WindowAccess))
				.when(documentCollection).assertCanViewRootDocument(any());

		assertThatThrownBy(() -> preHandle(ImmutableMap.of("windowId", "143", "documentId", "1000123", "tabId", "AD_Tab-186")))
				.isInstanceOf(DocumentPermissionException.class);
	}

	@Test
	void existingRecord_notLoggedIn()
	{
		doThrow(new NotLoggedInException()).when(userSession).assertLoggedIn();

		assertThatThrownBy(() -> preHandle(ImmutableMap.of("windowId", "143", "documentId", "1000123")))
				.isInstanceOf(NotLoggedInException.class);
		verifyNoMoreInteractions(documentCollection);
	}

	@Test
	void newRecord_onlyLoginIsChecked()
	{
		assertThat(preHandle(ImmutableMap.of("windowId", "143", "documentId", "NEW"))).isTrue();

		verify(userSession).assertLoggedIn();
		verifyNoMoreInteractions(documentCollection);
	}

	/** {@code -1} is the other way to write "new record". */
	@Test
	void newRecord_writtenAsMinusOne_onlyLoginIsChecked()
	{
		assertThat(preHandle(ImmutableMap.of("windowId", "143", "documentId", "-1"))).isTrue();

		verify(userSession).assertLoggedIn();
		verifyNoMoreInteractions(documentCollection);
	}

	@Test
	void asyncDispatch_notCheckedAgain()
	{
		final HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getDispatcherType()).thenReturn(DispatcherType.ASYNC);
		when(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE)).thenReturn(ImmutableMap.of("windowId", "143", "documentId", "1000123"));

		assertThat(interceptor.preHandle(request, mock(HttpServletResponse.class), mock(HandlerMethod.class))).isTrue();

		verifyNoMoreInteractions(userSession, documentCollection);
	}

	@Test
	void handlerIsNotAControllerMethod_notChecked()
	{
		final HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE)).thenReturn(ImmutableMap.of("windowId", "143", "documentId", "1000123"));

		assertThat(interceptor.preHandle(request, mock(HttpServletResponse.class), new Object())).isTrue();

		verifyNoMoreInteractions(userSession, documentCollection);
	}

	@Test
	void requestWithoutPathVariables_notChecked()
	{
		assertThat(interceptor.preHandle(mock(HttpServletRequest.class), mock(HttpServletResponse.class), mock(HandlerMethod.class))).isTrue();

		verifyNoMoreInteractions(userSession, documentCollection);
	}

	@Test
	void noRecordAddressed_notChecked()
	{
		assertThat(preHandle(ImmutableMap.of("windowId", "143"))).isTrue();
		assertThat(preHandle(ImmutableMap.of("viewId", "143-abc"))).isTrue();

		verifyNoMoreInteractions(userSession, documentCollection);
	}
}
