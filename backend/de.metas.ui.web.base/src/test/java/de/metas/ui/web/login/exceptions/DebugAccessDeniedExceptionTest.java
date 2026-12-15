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

package de.metas.ui.web.login.exceptions;

import de.metas.ui.web.config.WebuiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.annotation.ResponseStatusExceptionResolver;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DebugAccessDeniedExceptionTest
{
	/**
	 * TC3: the exception handler chain of the application (WebuiExceptionHandler first, it does not set a status, then Spring's ResponseStatusExceptionResolver)
	 * ends the request with HTTP 403.
	 */
	@Test
	void isMappedToHttp403() throws Exception
	{
		final HttpServletRequest request = mock(HttpServletRequest.class);
		final HttpServletResponse response = mock(HttpServletResponse.class);
		final Exception exception = new DebugAccessDeniedException();

		new WebuiExceptionHandler().resolveException(request, response, new Object(), exception);
		new ResponseStatusExceptionResolver().resolveException(request, response, new Object(), exception);

		verify(response).sendError(org.mockito.ArgumentMatchers.eq(403), anyString());
	}
}
