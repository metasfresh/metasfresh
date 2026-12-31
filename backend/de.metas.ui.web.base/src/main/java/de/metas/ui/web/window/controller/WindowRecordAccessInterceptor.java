package de.metas.ui.web.window.controller;

import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.window.datatypes.DocumentId;
import de.metas.ui.web.window.datatypes.DocumentPath;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.ui.web.window.model.DocumentCollection;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import javax.annotation.Nullable;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;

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

/**
 * Every request that addresses an existing record of a window (its URI template has both {@code windowId} and {@code documentId})
 * is refused unless the caller is logged in and may view that record, i.e. may open it in the window.
 * <p>
 * So an endpoint that hangs below a record (attachments, comments, change log, ...) cannot be reached for a record the user may not open,
 * also when the endpoint itself does not check. Stricter checks of an endpoint (e.g. edit access when saving) stay as they are.
 * <p>
 * A not yet existing record ({@code NEW}) is not checked here: creating a record has its own check.
 */
@RequiredArgsConstructor
public class WindowRecordAccessInterceptor implements HandlerInterceptor
{
	static final String PATHVAR_WindowId = "windowId";
	static final String PATHVAR_DocumentId = "documentId";

	// looked up only when a matching request arrives, so that this interceptor does not pull the session and the documents into early start-up
	@NonNull private final ObjectProvider<UserSession> userSessionProvider;
	@NonNull private final ObjectProvider<DocumentCollection> documentCollectionProvider;

	@Override
	public boolean preHandle(@NonNull final HttpServletRequest request, @NonNull final HttpServletResponse response, @NonNull final Object handler)
	{
		if (!(handler instanceof HandlerMethod))
		{
			return true;
		}
		if (request.getDispatcherType() == DispatcherType.ASYNC)
		{
			return true; // the server continues a request (e.g. a download, a stream) that was checked when it arrived
		}

		final String windowIdStr = getPathVariable(request, PATHVAR_WindowId);
		final String documentIdStr = getPathVariable(request, PATHVAR_DocumentId);
		if (windowIdStr == null || documentIdStr == null)
		{
			return true; // does not address a record of a window
		}

		userSessionProvider.getObject().assertLoggedIn();

		if (DocumentId.of(documentIdStr).isNew())
		{
			return true; // the record does not exist yet
		}

		final DocumentPath documentPath = DocumentPath.rootDocumentPath(WindowId.fromJson(windowIdStr), documentIdStr);
		documentCollectionProvider.getObject().assertCanViewRootDocument(documentPath);
		return true;
	}

	@Nullable
	private static String getPathVariable(@NonNull final HttpServletRequest request, @NonNull final String name)
	{
		final Object pathVariables = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		if (!(pathVariables instanceof Map))
		{
			return null;
		}
		final Object value = ((Map<?, ?>)pathVariables).get(name);
		return value != null ? value.toString() : null;
	}
}
