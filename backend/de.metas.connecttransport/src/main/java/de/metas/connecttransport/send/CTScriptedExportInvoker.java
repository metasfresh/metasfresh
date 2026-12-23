package de.metas.connecttransport.send;

import de.metas.externalsystem.ExternalSystemExportStatus;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointRepository;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemExportStatusService;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemInvocationResult;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionConfig;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionConfigId;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionRepository;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionService;
import de.metas.externalsystem.scriptedexportconversion.ScriptedExportConversionStatus;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.Optional;

/**
 * Exports a {@code CT_Send} through the scripted-export config named by sysconfig {@value #SYSCONFIG_ScriptedExportConfigId}.
 * <p>
 * {@code CT_Send} is no document, so the complete-time trigger never fires for it; the export-status row is recorded here and the
 * export is invoked explicitly.
 */
@Component
@RequiredArgsConstructor
public class CTScriptedExportInvoker implements CTExportInvoker
{
	public static final String SYSCONFIG_ScriptedExportConfigId = "de.metas.connecttransport.ScriptedExportConfigId";

	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	@NonNull private final ExternalSystemScriptedExportConversionService conversionService;
	@NonNull private final ExternalSystemScriptedExportConversionRepository configRepository;
	@NonNull private final ExternalSystemExportStatusService exportStatusService;
	@NonNull private final ExternalSystemEndpointRepository endpointRepository;

	@Override
	@NonNull
	public Optional<Duration> getUploadResponseTimeout()
	{
		return getUploadEndpointId().map(endpointId -> endpointRepository.getById(endpointId).getFormTokenReadTimeout());
	}

	@Override
	@NonNull
	public Optional<ExternalSystemEndpointId> getUploadEndpointId()
	{
		return getConfig().map(ExternalSystemScriptedExportConversionConfig::getExternalSystemEndpointId);
	}

	@Override
	public void recordPending(@NonNull final CTSendId ctSendId)
	{
		getConfig().ifPresent(config -> conversionService.recordPendingForConfig(config, ctSendId.getRepoId()));
	}

	@Override
	public void recordNotExported(@NonNull final CTSendId ctSendId)
	{
		getConfig().ifPresent(config -> exportStatusService.recordDontSend(config.getId(), TableRecordReference.of(config.getTableId(), ctSendId.getRepoId())));
	}

	@Override
	public void recordExportFailed(@NonNull final CTSendId ctSendId, @Nullable final String errorMsg)
	{
		getConfig().ifPresent(config -> exportStatusService.markInvalidByRecord(config.getId(), TableRecordReference.of(config.getTableId(), ctSendId.getRepoId()), errorMsg));
	}

	@Override
	@NonNull
	public CTExportOutcome export(@NonNull final CTSendId ctSendId)
	{
		final Optional<ExternalSystemScriptedExportConversionConfig> config = getConfig();
		if (!config.isPresent())
		{
			return CTExportOutcome.failed(null, "Sysconfig " + SYSCONFIG_ScriptedExportConfigId + " is not set to a valid config id: no scripted export is configured for Connect-Transport");
		}

		final ExternalSystemInvocationResult result = conversionService.executeInvokeScriptedExportConversionActionAndGetResult(
				config.get(), ctSendId.getRepoId(), ExternalSystemInvocationContext.UNKNOWN);

		// executeSync() does not throw on a process error: the service then marks the status row Invalid but still returns success
		final Optional<ScriptedExportConversionStatus> invalidRow = exportStatusService
				.getLatestStatusesBySourceRecord(TableRecordReference.of(config.get().getTableId(), ctSendId.getRepoId()))
				.stream()
				.filter(row -> row.getConfigId().equals(config.get().getId()) && row.getStatus() == ExternalSystemExportStatus.Invalid)
				.findFirst();

		if (result.isSuccess() && !invalidRow.isPresent())
		{
			return CTExportOutcome.ok(result.getPInstanceId());
		}

		final String errorMsg;
		if (!result.getExceptions().isEmpty())
		{
			errorMsg = result.getExceptions().get(0).getMessage();
		}
		else if (invalidRow.isPresent())
		{
			errorMsg = invalidRow.get().getStatusMessage();
		}
		else
		{
			errorMsg = "The scripted export did not return a process instance";
		}
		return CTExportOutcome.failed(result.getPInstanceId(), errorMsg);
	}

	private Optional<ExternalSystemScriptedExportConversionConfig> getConfig()
	{
		return getConfiguredConfigId(sysConfigBL).map(configRepository::getById);
	}

	/**
	 * @return the id of the scripted-export config Connect-Transport sends through; empty when sysconfig
	 * {@value #SYSCONFIG_ScriptedExportConfigId} is blank or malformed (that must not crash the send transaction)
	 */
	@NonNull
	static Optional<ExternalSystemScriptedExportConversionConfigId> getConfiguredConfigId(@NonNull final ISysConfigBL sysConfigBL)
	{
		final String value = StringUtils.trimBlankToNull(sysConfigBL.getValue(SYSCONFIG_ScriptedExportConfigId, ""));
		return Optional.ofNullable(parseConfigId(value));
	}

	@Nullable
	private static ExternalSystemScriptedExportConversionConfigId parseConfigId(@Nullable final String value)
	{
		if (value == null)
		{
			return null;
		}
		try
		{
			return ExternalSystemScriptedExportConversionConfigId.ofRepoIdOrNull(Integer.parseInt(value));
		}
		catch (final NumberFormatException e)
		{
			return null;
		}
	}
}
