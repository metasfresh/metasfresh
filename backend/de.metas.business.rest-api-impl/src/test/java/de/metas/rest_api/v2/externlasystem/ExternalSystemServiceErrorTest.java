/*
 * #%L
 * de.metas.business.rest-api-impl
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

package de.metas.rest_api.v2.externlasystem;

import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.common.rest_api.v2.JsonErrorItem;
import de.metas.externalsystem.ExternalSystemConfigRepository;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.ExternalSystemRepository;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.externalsystem.IExternalSystemInvocationErrorListener;
import de.metas.externalsystem.audit.ExternalSystemExportAuditRepo;
import de.metas.externalsystem.externalservice.ExternalServices;
import de.metas.externalsystem.process.runtimeparameters.RuntimeParametersRepository;
import de.metas.process.PInstanceId;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests for the error-listener wiring in {@link ExternalSystemService#createIssue}: the listeners get the readable message and, for a failed
 * upload, its structured failure.
 */
public class ExternalSystemServiceErrorTest
{
	private IExternalSystemInvocationErrorListener listener;
	private ExternalSystemService service;

	@BeforeEach
	void setUp()
	{
		AdempiereTestHelper.get().init();
		listener = mock(IExternalSystemInvocationErrorListener.class);
		when(listener.applies(Mockito.any())).thenReturn(true);
		service = new ExternalSystemService(
				ExternalSystemConfigRepository.newInstanceForUnitTesting(),
				ExternalSystemExportAuditRepo.newInstanceForUnitTesting(),
				new RuntimeParametersRepository(),
				ExternalServices.newInstanceForUnitTesting(),
				new JsonExternalSystemRetriever(),
				new ExternalSystemRepository(),
				Collections.singletonList(listener),
				Collections.emptyList());
	}

	@Test
	void failedUpload_listenerGetsTheStructuredFailure()
	{
		final PInstanceId pInstanceId = PInstanceId.ofRepoId(4001);
		service.createIssue(JsonError.ofSingleItem(JsonHttpUploadFailure.ofHttpStatus(400, "{\"reason\":\"Invalid token\"}")
				.toErrorItem()
				.message("HTTP 400: {\"reason\":\"Invalid token\"}")
				.errorContext(ExternalSystemInvocationContext.UNKNOWN.getCode())
				.build()), pInstanceId);

		final ExternalSystemInvocationError error = captureError(pInstanceId);
		assertThat(error.getMessage()).isEqualTo("HTTP 400: {\"reason\":\"Invalid token\"}");
		assertThat(error.getHttpUploadFailure()).contains(HttpUploadFailure.builder()
				.kind(HttpUploadFailure.Kind.HTTP_STATUS)
				.httpStatus(400)
				.responseBody("{\"reason\":\"Invalid token\"}")
				.build());
	}

	@Test
	void otherError_listenerGetsTheMessageOnly()
	{
		final PInstanceId pInstanceId = PInstanceId.ofRepoId(4002);
		service.createIssue(JsonError.ofSingleItem(JsonErrorItem.builder()
				.message("SFTP connection refused")
				.errorContext(ExternalSystemInvocationContext.UNKNOWN.getCode())
				.build()), pInstanceId);

		final ExternalSystemInvocationError error = captureError(pInstanceId);
		assertThat(error.getMessage()).isEqualTo("SFTP connection refused");
		assertThat(error.getHttpUploadFailure()).isEmpty();
	}

	/** A sender that knows a kind this side lacks: the issue is stored and the listeners run all the same. */
	@Test
	void unknownKindOfUploadFailure_listenerGetsTheMessageOnly()
	{
		final PInstanceId pInstanceId = PInstanceId.ofRepoId(4003);
		service.createIssue(JsonError.ofSingleItem(JsonErrorItem.builder()
				.errorCode(JsonHttpUploadFailure.ERROR_CODE)
				.parameter(JsonHttpUploadFailure.PARAMETER_NAME, Collections.singletonMap("kind", "X"))
				.message("upload failed")
				.errorContext(ExternalSystemInvocationContext.UNKNOWN.getCode())
				.build()), pInstanceId);

		final ExternalSystemInvocationError error = captureError(pInstanceId);
		assertThat(error.getMessage()).isEqualTo("upload failed");
		assertThat(error.getHttpUploadFailure()).isEmpty();
	}

	private ExternalSystemInvocationError captureError(final PInstanceId pInstanceId)
	{
		final ArgumentCaptor<ExternalSystemInvocationError> captor = ArgumentCaptor.forClass(ExternalSystemInvocationError.class);
		verify(listener).onInvocationError(Mockito.eq(pInstanceId), Mockito.eq(ExternalSystemInvocationContext.UNKNOWN), captor.capture());
		return captor.getValue();
	}
}
