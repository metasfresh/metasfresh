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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.handler.MappedInterceptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyZeroInteractions;

class DebugEndpointsConfigurationTest
{
	private static class ReadableInterceptorRegistry extends InterceptorRegistry
	{
		List<Object> registered()
		{
			return getInterceptors();
		}
	}

	@Test
	void registersTheInterceptorForAllPaths_withoutCreatingTheUserSession()
	{
		@SuppressWarnings("unchecked") final ObjectProvider<de.metas.ui.web.session.UserSession> userSessionProvider = mock(ObjectProvider.class);
		final ReadableInterceptorRegistry registry = new ReadableInterceptorRegistry();

		new DebugEndpointsConfiguration(userSessionProvider).addInterceptors(registry);

		assertThat(registry.registered()).hasSize(1);
		final MappedInterceptor mapped = (MappedInterceptor)registry.registered().get(0);
		assertThat(mapped.getInterceptor()).isInstanceOf(DebugEndpointsInterceptor.class);
		assertThat(mapped.getPathPatterns()).containsExactly("/**");
		verifyZeroInteractions(userSessionProvider);
	}
}
