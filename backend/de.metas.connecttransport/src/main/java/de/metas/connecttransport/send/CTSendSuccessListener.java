package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.IExternalSystemInvocationSuccessListener;
import de.metas.process.PInstanceId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Marks the {@code CT_Send}s of the upload file behind a successful external-system invocation as {@code S}; a final send also locks its run.
 * Applies to every context and dispatches by {@code PInstanceId}, like {@code ScriptedExportStatusSuccessListener}; an unrelated
 * invocation is a no-op.
 * <p>
 * The terminal-aware marking and the lock live in {@link CTUploadResultService#markFileSuccess}.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class CTSendSuccessListener implements IExternalSystemInvocationSuccessListener
{
	@NonNull private final CTSendLookup sendLookup;
	@NonNull private final CTUploadResultService uploadResults;

	@Override
	public boolean applies(@NonNull final ExternalSystemInvocationContext context)
	{
		return true;
	}

	@Override
	public void onInvocationSuccess(
			@NonNull final PInstanceId pInstanceId,
			@NonNull final ExternalSystemInvocationContext context,
			@NonNull final HttpStatus httpStatus)
	{
		final Optional<I_CT_Send> sendOpt = sendLookup.findByPInstanceId(pInstanceId);
		if (!sendOpt.isPresent())
		{
			log.debug("No CT_Send for pInstanceId={}: ignoring the success", pInstanceId);
			return;
		}

		uploadResults.markFileSuccess(sendOpt.get());
	}
}
