package de.metas.ui.web.window.controller;

import com.google.common.collect.ImmutableSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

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
 * {@link WindowRecordAccessInterceptor} recognizes a request for a record by the names of the URI template variables.
 * So an endpoint below {@link WindowRestController#ENDPOINT} that names them differently would not be checked.
 * This test looks at all controllers of this module (package {@code de.metas.ui.web}) and fails for such an endpoint.
 */
class WindowRecordEndpointsNamingTest
{
	private static final String WINDOW_ID = "/{" + WindowRecordAccessInterceptor.PATHVAR_WindowId + "}";
	private static final String WINDOW_AND_RECORD_PREFIX = WindowRestController.ENDPOINT + WINDOW_ID + "/{" + WindowRecordAccessInterceptor.PATHVAR_DocumentId + "}";

	/** The endpoints below {@link WindowRestController#ENDPOINT} that address no single record and therefore are not checked by the interceptor. */
	private static final ImmutableSet<String> ENDPOINTS_WithoutRecord = ImmutableSet.of(
			WindowRestController.ENDPOINT + WINDOW_ID, // delete several records; each one is checked when it is deleted
			WindowRestController.ENDPOINT + WINDOW_ID + "/layout",
			WindowRestController.ENDPOINT + WINDOW_ID + "/{tabId}/layout",
			WindowRestController.ENDPOINT + "/health");

	@Test
	void endpointsBelowTheWindowEndpoint_addressTheRecordWithTheExpectedVariableNames() throws Exception
	{
		final TreeSet<String> windowEndpoints = getEndpointsStartingWith(WindowRestController.ENDPOINT);
		assertThat(windowEndpoints).as("controllers found").hasSizeGreaterThan(ENDPOINTS_WithoutRecord.size());

		final TreeSet<String> notChecked = new TreeSet<>();
		for (final String endpoint : windowEndpoints)
		{
			if (!endpoint.equals(WINDOW_AND_RECORD_PREFIX) && !endpoint.startsWith(WINDOW_AND_RECORD_PREFIX + "/"))
			{
				notChecked.add(endpoint);
			}
		}

		assertThat(notChecked)
				.as("endpoints that are not checked by " + WindowRecordAccessInterceptor.class.getSimpleName())
				.containsExactlyInAnyOrderElementsOf(ENDPOINTS_WithoutRecord);
	}

	private static TreeSet<String> getEndpointsStartingWith(final String prefix) throws ClassNotFoundException
	{
		final ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class)); // also finds @RestController

		final TreeSet<String> endpoints = new TreeSet<>();
		for (final BeanDefinition controller : scanner.findCandidateComponents("de.metas.ui.web"))
		{
			final Class<?> controllerClass = ClassUtils.forName(controller.getBeanClassName(), WindowRecordEndpointsNamingTest.class.getClassLoader());
			final RequestMapping classMapping = AnnotatedElementUtils.findMergedAnnotation(controllerClass, RequestMapping.class);
			final String[] classPaths = classMapping != null && classMapping.path().length > 0 ? classMapping.path() : new String[] { "" };

			final Map<Method, RequestMapping> methodMappings = MethodIntrospector.selectMethods(
					controllerClass,
					(MethodIntrospector.MetadataLookup<RequestMapping>)method -> AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class)); // also the inherited ones
			for (final RequestMapping methodMapping : methodMappings.values())
			{
				final String[] methodPaths = methodMapping.path().length > 0 ? methodMapping.path() : new String[] { "" };

				for (final String classPath : classPaths)
				{
					for (final String methodPath : methodPaths)
					{
						final String endpoint = classPath + methodPath;
						if (endpoint.startsWith(prefix))
						{
							endpoints.add(endpoint);
						}
					}
				}
			}
		}
		return endpoints;
	}
}
