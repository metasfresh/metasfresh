package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.IExternalSystemInvocationErrorListener;
import de.metas.process.PInstanceId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Marks the {@code CT_Send}s of the upload file behind a failed external-system invocation as {@code E} and notifies once. Applies to every context and
 * dispatches by {@code PInstanceId}, like {@code ScriptedExportStatusErrorListener}; an unrelated invocation is a no-op.
 * <p>
 * The terminal-aware marking lives in {@link CTSendService#markFileError}.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class CTSendErrorListener implements IExternalSystemInvocationErrorListener
{
	@NonNull private final CTSendLookup sendLookup;
	@NonNull private final CTSendService sendService;

	@Override
	public boolean applies(@NonNull final ExternalSystemInvocationContext context)
	{
		return true;
	}

	@Override
	public void onInvocationError(
			@NonNull final PInstanceId pInstanceId,
			@NonNull final ExternalSystemInvocationContext context,
			@NonNull final String errorMessage)
	{
		final Optional<I_CT_Send> sendOpt = sendLookup.findByPInstanceId(pInstanceId);
		if (!sendOpt.isPresent())
		{
			log.debug("No CT_Send for pInstanceId={}: ignoring the error", pInstanceId);
			return;
		}

		sendService.markFileError(sendOpt.get(), errorMessage);
	}
}
