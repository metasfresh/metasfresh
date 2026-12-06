package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.IExternalSystemInvocationErrorListener;
import de.metas.process.PInstanceId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.model.InterfaceWrapperHelper;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Marks the {@code CT_Send} behind a failed external-system invocation as {@code E} and notifies. Applies to every context and
 * dispatches by {@code PInstanceId}, like {@code ScriptedExportStatusErrorListener}; an unrelated invocation is a no-op.
 * <p>
 * Only a pending send ({@code P}) moves to {@code E}: the same failure can be reported twice, and a late error must not undo a
 * success.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class CTSendErrorListener implements IExternalSystemInvocationErrorListener
{
	@NonNull private final CTSendLookup sendLookup;
	@NonNull private final CTNotifier notifier;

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

		final I_CT_Send send = sendOpt.get();
		if (!X_CT_Send.CT_SENDSTATUS_P.equals(send.getCT_SendStatus()))
		{
			log.debug("CT_Send_ID={} is not pending (status={}): ignoring the error for pInstanceId={}", send.getCT_Send_ID(), send.getCT_SendStatus(), pInstanceId);
			return;
		}

		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_E);
		send.setErrorMsg(errorMessage);
		InterfaceWrapperHelper.saveRecord(send);

		notifier.notifyUploadFailed(send);
	}
}
