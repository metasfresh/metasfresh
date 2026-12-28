/*
 * #%L
 * de.metas.business.rest-api-impl
 * %%
 * Copyright (C) 2021 metas GmbH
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

import com.google.common.annotations.VisibleForTesting;
import de.metas.JsonObjectMapperHolder;
import de.metas.RestUtils;
import de.metas.common.externalsystem.JsonESRuntimeParameterUpsertRequest;
import de.metas.common.externalsystem.JsonExternalSystemInfo;
import de.metas.common.externalsystem.JsonInvokeExternalSystemParams;
import de.metas.common.externalsystem.JsonRuntimeParameterUpsertItem;
import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import de.metas.common.externalsystem.status.JsonExternalStatusResponse;
import de.metas.common.rest_api.common.JsonMetasfreshId;
import de.metas.common.rest_api.v2.CreatePInstanceLogRequest;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.common.rest_api.v2.JsonErrorItem;
import de.metas.common.rest_api.v2.JsonPInstanceLog;
import de.metas.common.rest_api.v2.issue.JsonCreateIssueResponse;
import de.metas.common.rest_api.v2.issue.JsonCreateIssueResponseItem;
import de.metas.error.AdIssueId;
import de.metas.error.IErrorManager;
import de.metas.error.InsertRemoteIssueRequest;
import de.metas.externalsystem.ExternalSystem;
import de.metas.externalsystem.ExternalSystemConfigRepository;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.ExternalSystemParentConfig;
import de.metas.externalsystem.ExternalSystemParentConfigId;
import de.metas.externalsystem.ExternalSystemProcesses;
import de.metas.externalsystem.ExternalSystemRepository;
import de.metas.externalsystem.ExternalSystemType;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.externalsystem.IExternalSystemInvocationErrorListener;
import de.metas.externalsystem.IExternalSystemInvocationSuccessListener;
import de.metas.externalsystem.audit.CreateExportAuditRequest;
import de.metas.externalsystem.audit.ExternalSystemExportAudit;
import de.metas.externalsystem.audit.ExternalSystemExportAuditRepo;
import de.metas.externalsystem.externalservice.ExternalServices;
import de.metas.externalsystem.externalservice.status.StoreExternalSystemStatusRequest;
import de.metas.externalsystem.process.runtimeparameters.RuntimeParamUniqueKey;
import de.metas.externalsystem.process.runtimeparameters.RuntimeParameterUpsertRequest;
import de.metas.externalsystem.process.runtimeparameters.RuntimeParametersRepository;
import de.metas.logging.LogManager;
import de.metas.process.AdProcessId;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.IADProcessDAO;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessCalledFrom;
import de.metas.process.ProcessExecutionResult;
import de.metas.process.ProcessInfo;
import de.metas.process.ProcessInfoLog;
import de.metas.rest_api.v2.externlasystem.dto.InvokeExternalSystemProcessRequest;
import de.metas.util.Services;
import de.metas.util.web.exception.MissingResourceException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.slf4j.Logger;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static de.metas.externalsystem.process.InvokeExternalSystemProcess.PARAM_CHILD_CONFIG_ID;
import static de.metas.externalsystem.process.InvokeExternalSystemProcess.PARAM_EXTERNAL_REQUEST;

@Service
@RequiredArgsConstructor
public class ExternalSystemService
{
	private static final Logger logger = LogManager.getLogger(ExternalSystemService.class);
	private static final String DEFAULT_ISSUE_SUMMARY = "No summary provided.";

	private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	private final IADPInstanceDAO adPInstanceDAO = Services.get(IADPInstanceDAO.class);
	private final IErrorManager errorManager = Services.get(IErrorManager.class);
	private final IADPInstanceDAO instanceDAO = Services.get(IADPInstanceDAO.class);

	@NonNull private final ExternalSystemConfigRepository externalSystemConfigRepository;
	@NonNull private final ExternalSystemExportAuditRepo externalSystemExportAuditRepo;
	@NonNull private final RuntimeParametersRepository runtimeParametersRepository;
	@NonNull private final ExternalServices externalServices;
	@NonNull private final JsonExternalSystemRetriever jsonRetriever;
	@NonNull private final ExternalSystemRepository externalSystemRepository;
	@NonNull private final List<IExternalSystemInvocationErrorListener> externalSystemInvocationErrorListeners;
	@NonNull private final List<IExternalSystemInvocationSuccessListener> externalSystemInvocationSuccessListeners;

	@VisibleForTesting
	public static ExternalSystemService newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(ExternalSystemService.class, () -> new ExternalSystemService(
				ExternalSystemConfigRepository.newInstanceForUnitTesting(),
				ExternalSystemExportAuditRepo.newInstanceForUnitTesting(),
				new RuntimeParametersRepository(),
				ExternalServices.newInstanceForUnitTesting(),
				new JsonExternalSystemRetriever(),
				new ExternalSystemRepository(),
				Collections.emptyList(),
				Collections.emptyList()));
	}

	@NonNull
	public ProcessExecutionResult invokeExternalSystem(@NonNull final InvokeExternalSystemProcessRequest invokeExternalSystemProcessRequest)
	{
		final ExternalSystemParentConfig externalSystemParentConfig =
				externalSystemConfigRepository.getByTypeAndValue(invokeExternalSystemProcessRequest.getExternalSystemType(),
								invokeExternalSystemProcessRequest.getChildSystemConfigValue())
						.orElseThrow(() -> new AdempiereException("ExternalSystemParentConfig @NotFound@")
								.appendParametersToMessage()
								.setParameter("invokeExternalSystemProcessRequest", invokeExternalSystemProcessRequest));

		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClassIfUnique(
				ExternalSystemProcesses.getExternalSystemProcessClassName(invokeExternalSystemProcessRequest.getExternalSystemType()
		));

		// note: when the AD_PInstance is created by the schedule, it's also stored as string
		final String configIdAsString = Integer.toString(externalSystemParentConfig.getChildConfig().getId().getRepoId());

		final ProcessInfo.ProcessInfoBuilder processInfoBuilder = ProcessInfo.builder()
				.setProcessCalledFrom(ProcessCalledFrom.API);
		processInfoBuilder.setAD_Process_ID(processId.getRepoId());
		processInfoBuilder.addParameter(PARAM_EXTERNAL_REQUEST, invokeExternalSystemProcessRequest.getRequest());
		processInfoBuilder.addParameter(PARAM_CHILD_CONFIG_ID, configIdAsString);

		final JsonInvokeExternalSystemParams externalSystemParams = invokeExternalSystemProcessRequest.getJsonInvokeExternalSystemParams();
		if (externalSystemParams != null)
		{
			externalSystemParams.getParams().forEach(processInfoBuilder::addParameter);
		}

		processInfoBuilder.setRecord(externalSystemParentConfig.getTableRecordReference());

		final ProcessExecutionResult processExecutionResult = processInfoBuilder
				.buildAndPrepareExecution()
				.executeSync()
				.getResult();

		adPInstanceDAO.unlockAndSaveResult(processExecutionResult);

		return processExecutionResult;
	}

	@NonNull
	public JsonCreateIssueResponse createIssue(final @NonNull JsonError jsonError, final @NonNull PInstanceId pInstanceId)
	{
		final List<JsonCreateIssueResponseItem> adIssueIds = jsonError
				.getErrors()
				.stream()
				.map(error -> createInsertRemoteIssueRequest(error, pInstanceId))
				.map(errorManager::insertRemoteIssue)
				.map(id -> JsonCreateIssueResponseItem.builder().issueId(JsonMetasfreshId.of(id.getRepoId())).build())
				.collect(Collectors.toList());

		// Notify error listeners with error context from the first error item
		jsonError.getErrors().stream()
				.filter(error -> error.getErrorContext() != null)
				.findFirst()
				.ifPresent(error -> {
					final ExternalSystemInvocationContext errorContext = ExternalSystemInvocationContext.ofCodeOrUnknown(error.getErrorContext());
					notifyExternalSystemErrorListeners(pInstanceId, errorContext, buildInvocationError(jsonError));
				});

		return JsonCreateIssueResponse.builder()
				.ids(adIssueIds)
				.build();
	}

	/** @return the messages of all items, and the failure of an outbound HTTP upload that the first such item carries */
	@NonNull
	private static ExternalSystemInvocationError buildInvocationError(@NonNull final JsonError jsonError)
	{
		return ExternalSystemInvocationError.builder()
				.message(jsonError.getErrors()
						.stream()
						.map(JsonErrorItem::getMessage)
						.collect(Collectors.joining("; ")))
				.httpUploadFailure(jsonError.getErrors()
						.stream()
						.map(ExternalSystemService::readUploadFailureOrNull)
						.filter(Objects::nonNull)
						.findFirst()
						.map(ExternalSystemService::toHttpUploadFailure)
						.orElse(null))
				.build();
	}

	/** @return {@code null} if the item carries no failure, or one this side cannot read, e.g. of an unknown kind */
	@Nullable
	private static JsonHttpUploadFailure readUploadFailureOrNull(@NonNull final JsonErrorItem item)
	{
		try
		{
			return JsonHttpUploadFailure.ofErrorItemOrNull(item, JsonObjectMapperHolder.sharedJsonObjectMapper());
		}
		catch (final IllegalArgumentException e)
		{
			logger.warn("Unreadable HTTP upload failure: the error listeners get the message only", e);
			return null;
		}
	}

	/** @return {@code null} for a kind this side does not know: the listeners then get the message only, and the issue is stored all the same */
	@Nullable
	private static HttpUploadFailure toHttpUploadFailure(@NonNull final JsonHttpUploadFailure json)
	{
		final HttpUploadFailure.Kind kind = toHttpUploadFailureKindOrNull(json.getKind());
		if (kind == null)
		{
			logger.warn("Unknown kind of HTTP upload failure {}: the error listeners get the message only", json.getKind());
			return null;
		}
		return HttpUploadFailure.builder()
				.kind(kind)
				.httpStatus(json.getHttpStatus())
				.responseBody(json.getResponseBody())
				.build();
	}

	@VisibleForTesting
	@Nullable
	static HttpUploadFailure.Kind toHttpUploadFailureKindOrNull(@NonNull final JsonHttpUploadFailure.Kind kind)
	{
		switch (kind)
		{
			case HTTP_STATUS:
				return HttpUploadFailure.Kind.HTTP_STATUS;
			case TIMEOUT:
				return HttpUploadFailure.Kind.TIMEOUT;
			case TRANSPORT:
				return HttpUploadFailure.Kind.TRANSPORT;
			default:
				return null;
		}
	}

	public void storeExternalPinstanceLog(@NonNull final CreatePInstanceLogRequest request, @NonNull final PInstanceId pInstanceId)
	{
		try
		{
			final List<ProcessInfoLog> processInfoLogList = request.getLogs()
					.stream()
					.map(JsonPInstanceLog::getMessage)
					.map(ProcessInfoLog::ofMessage)
					.collect(Collectors.toList());

			instanceDAO.saveProcessInfoLogs(pInstanceId, processInfoLogList);
		}
		catch (final Exception e)
		{
			final AdIssueId issueId = Services.get(IErrorManager.class).createIssue(e);
			logger.error("Could not save the given model; message={}; AD_Issue_ID={}", e.getLocalizedMessage(), issueId);
			throw e;
		}
	}

	private void notifyExternalSystemErrorListeners(
			@NonNull final PInstanceId pInstanceId,
			@NonNull final ExternalSystemInvocationContext errorContext,
			@NonNull final ExternalSystemInvocationError error)
	{
		try
		{
			for (final IExternalSystemInvocationErrorListener listener : externalSystemInvocationErrorListeners)
			{
				if (!listener.applies(errorContext))
				{
					continue;
				}

				try
				{
					listener.onInvocationError(pInstanceId, errorContext, error);
				}
				catch (final Exception e)
				{
					logger.warn("Error listener {} threw exception while handling error for PInstance {}",
							listener.getClass().getSimpleName(), pInstanceId, e);
				}
			}
		}
		catch (final Exception e)
		{
			logger.error("Failed to notify error listeners for PInstance {}", pInstanceId, e);
		}
	}

	public void handleExportSuccess(@NonNull final PInstanceId pInstanceId, final int httpResponseCode)
	{
		notifyExternalSystemSuccessListeners(pInstanceId, ExternalSystemInvocationContext.UNKNOWN, HttpStatus.valueOf(httpResponseCode));
	}

	private void notifyExternalSystemSuccessListeners(
			@NonNull final PInstanceId pInstanceId,
			@NonNull final ExternalSystemInvocationContext context,
			@NonNull final HttpStatus httpStatus)
	{
		try
		{
			for (final IExternalSystemInvocationSuccessListener listener : externalSystemInvocationSuccessListeners)
			{
				if (!listener.applies(context))
				{
					continue;
				}

				try
				{
					listener.onInvocationSuccess(pInstanceId, context, httpStatus);
				}
				catch (final Exception e)
				{
					logger.warn("Success listener {} threw exception while handling success for PInstance {}",
							listener.getClass().getSimpleName(), pInstanceId, e);
				}
			}
		}
		catch (final Exception e)
		{
			logger.error("Failed to notify success listeners for PInstance {}", pInstanceId, e);
		}
	}

	public void upsertRuntimeParameters(@NonNull final JsonESRuntimeParameterUpsertRequest request)
	{
		try
		{
			final Function<JsonRuntimeParameterUpsertItem, RuntimeParameterUpsertRequest> json2UpsertRequestMapper = (jsonItem) ->
			{
				final ExternalSystemParentConfigId externalSystemParentConfigId = ExternalSystemParentConfigId.ofRepoId(jsonItem.getExternalSystemParentConfigId().getValue());
				final RuntimeParamUniqueKey uniqueKey = RuntimeParamUniqueKey.builder()
						.externalSystemParentConfigId(externalSystemParentConfigId)
						.request(jsonItem.getRequest())
						.name(jsonItem.getName())
						.build();

				return RuntimeParameterUpsertRequest.builder()
						.runtimeParamUniqueKey(uniqueKey)
						.value(jsonItem.getValue())
						.build();
			};

			request.getRuntimeParameterUpsertItems()
					.stream()
					.map(json2UpsertRequestMapper)
					.forEach(runtimeParametersRepository::upsertRuntimeParameter);
		}
		catch (final Exception e)
		{
			final AdIssueId issueId = Services.get(IErrorManager.class).createIssue(e);
			logger.error("Could not save the given model; message={}; AD_Issue_ID={}", e.getLocalizedMessage(), issueId);
			throw e;
		}
	}

	@NonNull
	public Optional<ExternalSystemParentConfig> getByTypeAndValue(@NonNull final ExternalSystemType type, @NonNull final String childConfigValue)
	{
		return externalSystemConfigRepository.getByTypeAndValue(type, childConfigValue);
	}

	@NonNull
	public Optional<ExternalSystemExportAudit> getMostRecentByTableReferenceAndSystem(
			@NonNull final TableRecordReference tableRecordReference,
			@NonNull final ExternalSystemType externalSystemType)
	{
		return externalSystemExportAuditRepo.getMostRecentByTableReferenceAndSystem(tableRecordReference, externalSystemType);
	}

	@NonNull
	public ExternalSystemExportAudit createESExportAudit(@NonNull final CreateExportAuditRequest request)
	{
		return externalSystemExportAuditRepo.createESExportAudit(request);
	}

	public void storeExternalSystemStatus(@NonNull final StoreExternalSystemStatusRequest request)
	{
		final ExternalSystemParentConfig externalSystemParentConfig = externalSystemConfigRepository
				.getByTypeAndValue(request.getSystemType(), request.getChildSystemConfigValue())
				.orElseThrow(() -> new AdempiereException("No external system found by given type and value!")
						.appendParametersToMessage()
						.setParameter("externalSystemType", request.getSystemType())
						.setParameter("externalSystemChildValue", request.getChildSystemConfigValue()));

		externalServices.storeExternalSystemStatus(externalSystemParentConfig.getId(), request);
	}

	@NonNull
	public JsonExternalStatusResponse getStatusInfo(@NonNull final ExternalSystemType externalSystemType)
	{
		return JsonExternalStatusResponse.builder()
				.externalStatusResponses(externalServices.getStatusInfo(externalSystemType))
				.build();
	}

	@NonNull
	public JsonExternalSystemInfo getExternalSystemInfo(@NonNull final ExternalSystemType externalSystemType, @NonNull final String childConfigValue)
	{
		final Optional<ExternalSystemParentConfig> parentConfig = getByTypeAndValue(externalSystemType, childConfigValue);

		if (!parentConfig.isPresent())
		{
			throw MissingResourceException.builder()
					.resourceName("ExternalSystemConfig")
					.resourceIdentifier("ExternalSystemType=" + externalSystemType + "; childConfigValue=" + childConfigValue)
					.build();
		}

		return jsonRetriever.retrieveExternalSystemInfo(parentConfig.get());
	}

	@NonNull
	private InsertRemoteIssueRequest createInsertRemoteIssueRequest(final JsonErrorItem jsonErrorItem, final PInstanceId pInstanceId)
	{
		return InsertRemoteIssueRequest.builder()
				.issueCategory(jsonErrorItem.getIssueCategory())
				.issueSummary(StringUtils.isEmpty(jsonErrorItem.getMessage()) ? DEFAULT_ISSUE_SUMMARY : jsonErrorItem.getMessage())
				.sourceClassName(jsonErrorItem.getSourceClassName())
				.sourceMethodName(jsonErrorItem.getSourceMethodName())
				.stacktrace(jsonErrorItem.getStackTrace())
				.errorCode(jsonErrorItem.getErrorCode())
				.pInstance_ID(pInstanceId)
				.orgId(RestUtils.retrieveOrgIdOrDefault(jsonErrorItem.getOrgCode()))
				.build();
	}

	@Nullable
	public ExternalSystemType getExternalSystemTypeByCodeOrNameOrNull(@Nullable final String value)
	{
		final ExternalSystem externalSystem = value != null
				? externalSystemRepository.getByLegacyCodeOrValueOrNull(value)
				: null;

		return externalSystem != null
				? externalSystem.getType()
				: null;
	}
}
