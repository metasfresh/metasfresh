package de.metas.ui.web.window.controller;

import de.metas.ui.web.session.UserSession;
import de.metas.ui.web.window.model.DocumentCollection;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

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

/** Puts the {@link WindowRecordAccessInterceptor} in front of all requests; it decides by the URI template of the request whether it is responsible. */
@Configuration
@RequiredArgsConstructor
public class WindowRecordAccessConfiguration implements WebMvcConfigurer
{
	@NonNull private final ObjectProvider<UserSession> userSessionProvider;
	@NonNull private final ObjectProvider<DocumentCollection> documentCollectionProvider;

	@Override
	public void addInterceptors(@NonNull final InterceptorRegistry registry)
	{
		registry.addInterceptor(new WindowRecordAccessInterceptor(userSessionProvider, documentCollectionProvider)).addPathPatterns("/**");
	}
}
