package de.metas.document.archive.mailrecipient;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.service.IBPartnerBL;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.user.UserId;
import de.metas.util.Check;
import de.metas.util.Loggables;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Send-time re-check of the recipients stored in a {@link I_C_Doc_Outbound_Log}: a contact or location
 * might have been deactivated after the recipients were resolved.
 */
@Service
@RequiredArgsConstructor
public class DocOutboundLogRecipientRecheckService
{
	@NonNull private final DocOutboundLogMailRecipientRegistry registry;
	@NonNull private final DocOutBoundRecipientService recipientService;
	@NonNull private final IBPartnerBL bpartnerBL;
	// Services.get (not constructor-injected): routes the record save through the DAO so the
	// no-direct-InterfaceWrapperHelper-outside-DAO architecture rule holds; also keeps the existing
	// 3-arg constructor (Lombok excludes an initialized final field) so no Spring bean / test change is needed.
	private final IDocOutboundDAO docOutboundDAO = Services.get(IDocOutboundDAO.class);

	/**
	 * Re-resolves the log's recipients if they are stale (inactive contact or e-mail of inactive data only).
	 *
	 * @return {@code true} if the log has a usable e-mail address to send to
	 */
	public boolean prepareForSending(@NonNull final I_C_Doc_Outbound_Log log)
	{
		final BPartnerId bpartnerId = BPartnerId.ofRepoIdOrNull(log.getC_BPartner_ID());

		final String staleReason = getStaleReasonOrNull(log, bpartnerId);
		if (staleReason != null)
		{
			Loggables.addLog("C_Doc_Outbound_Log_ID={}: recipients are stale ({}) => re-resolving", log.getC_Doc_Outbound_Log_ID(), staleReason);
			reResolve(log);
		}

		return Check.isNotBlank(log.getCurrentEMailAddress())
				&& recipientService.toUsableEMailOrNull(bpartnerId, log.getCurrentEMailAddress()) != null;
	}

	@Nullable
	private String getStaleReasonOrNull(@NonNull final I_C_Doc_Outbound_Log log, @Nullable final BPartnerId bpartnerId)
	{
		if (isInactiveContact(log.getCurrentEMailRecipient_ID()))
		{
			return "To contact is inactive";
		}
		if (isInactiveContact(log.getCurrentEMailCCRecipient_ID()))
		{
			return "CC contact is inactive";
		}
		if (isUnusableEMail(bpartnerId, log.getCurrentEMailAddress()))
		{
			return "To e-mail address belongs to inactive data only";
		}
		if (isUnusableEMail(bpartnerId, log.getCurrentEMailAddressCC()))
		{
			return "CC e-mail address belongs to inactive data only";
		}
		return null;
	}

	private boolean isInactiveContact(final int userRepoId)
	{
		final UserId userId = UserId.ofRepoIdOrNull(userRepoId);
		return userId != null && !bpartnerBL.isActiveContact(userId);
	}

	private boolean isUnusableEMail(@Nullable final BPartnerId bpartnerId, @Nullable final String eMail)
	{
		return Check.isNotBlank(eMail) && recipientService.toUsableEMailOrNull(bpartnerId, eMail) == null;
	}

	private void reResolve(@NonNull final I_C_Doc_Outbound_Log log)
	{
		DocOutboundLogRecipientUpdater.clearRecipients(log);

		final Optional<DocOutBoundRecipients> recipients = registry.getRecipient(DocOutboundLogRecipientUpdater.toRecipientRequest(log));
		recipients.ifPresent(r -> DocOutboundLogRecipientUpdater.updateRecordWithRecipient(log, r));

		// 1st save: the interceptor fires on the changed recipient-id and recomputes the address
		docOutboundDAO.save(log);

		if (recipients.isPresent())
		{
			// 2nd save: restore the provider's addresses; the recipient-id is unchanged, so the interceptor does not fire again
			DocOutboundLogRecipientUpdater.updateRecordWithRecipient(log, recipients.get());
			docOutboundDAO.save(log);
		}
	}
}
