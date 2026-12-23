package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.IExternalSystemInvocationErrorListener;
import de.metas.process.PInstanceId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Hands a failed external-system invocation to the {@code CT_Send} of its upload file: {@link CTUploadResultService#markFileError} marks the sends of the file
 * by the class of the upload outcome and notifies. Applies to every context and dispatches by {@code PInstanceId}, like
 * {@code ScriptedExportStatusErrorListener}; an unrelated invocation is a no-op.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class CTSendErrorListener implements IExternalSystemInvocationErrorListener
{
	@NonNull private final CTSendLookup sendLookup;
	@NonNull private final CTUploadResultService uploadResults;

	@Override
	public boolean applies(@NonNull final ExternalSystemInvocationContext context)
	{
		return true;
	}

	@Override
	public void onInvocationError(
			@NonNull final PInstanceId pInstanceId,
			@NonNull final ExternalSystemInvocationContext context,
			@NonNull final ExternalSystemInvocationError error)
	{
		final Optional<I_CT_Send> sendOpt = sendLookup.findByPInstanceId(pInstanceId);
		if (!sendOpt.isPresent())
		{
			log.debug("No CT_Send for pInstanceId={}: ignoring the error", pInstanceId);
			return;
		}

		uploadResults.markFileError(sendOpt.get(), error);
	}
}
