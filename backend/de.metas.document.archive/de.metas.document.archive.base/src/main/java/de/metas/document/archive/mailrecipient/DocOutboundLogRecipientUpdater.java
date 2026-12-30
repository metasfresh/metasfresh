package de.metas.document.archive.mailrecipient;

import de.metas.adempiere.model.I_C_Invoice;
import de.metas.document.DocTypeId;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.organization.OrgId;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.service.ClientId;
import org.adempiere.util.lang.impl.TableRecordReference;

/**
 * Maps between a {@link I_C_Doc_Outbound_Log} record and its mail recipients.
 */
@UtilityClass
public class DocOutboundLogRecipientUpdater
{
	public static DocOutboundLogMailRecipientRequest toRecipientRequest(@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord)
	{
		return DocOutboundLogMailRecipientRequest.builder()
				.recordRef(TableRecordReference.ofOrNull(docOutboundLogRecord.getAD_Table_ID(), docOutboundLogRecord.getRecord_ID()))
				.clientId(ClientId.ofRepoId(docOutboundLogRecord.getAD_Client_ID()))
				.orgId(OrgId.ofRepoId(docOutboundLogRecord.getAD_Org_ID()))
				.docTypeId(DocTypeId.ofRepoIdOrNull(docOutboundLogRecord.getC_DocType_ID()))
				.build();
	}

	public static void updateRecordWithRecipient(
			@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord,
			@NonNull final DocOutBoundRecipients recipients)
	{
		final String tableName = TableRecordReference.ofReferenced(docOutboundLogRecord).getTableName();
		final boolean isInvoiceEmailEnabled = I_C_Invoice.Table_Name.equals(tableName) && recipients.isInvoiceAsEmail();
		docOutboundLogRecord.setIsInvoiceEmailEnabled(isInvoiceEmailEnabled);

		if (recipients.getTo() != null)
		{
			// an email-only recipient (e.g. the bill-to location fallback) has no AD_User => toRepoId returns -1
			docOutboundLogRecord.setCurrentEMailRecipient_ID(DocOutBoundRecipientId.toRepoId(recipients.getTo().getId()));
			docOutboundLogRecord.setCurrentEMailAddress(recipients.getTo().getEmailAddress());
		}

		if (recipients.getCc() != null)
		{
			docOutboundLogRecord.setCurrentEMailCCRecipient_ID(recipients.getCc().getId().getRepoId());
			docOutboundLogRecord.setCurrentEMailAddressCC(recipients.getCc().getEmailAddress());
		}
	}

	public static void clearRecipients(@NonNull final I_C_Doc_Outbound_Log docOutboundLogRecord)
	{
		docOutboundLogRecord.setCurrentEMailRecipient_ID(-1);
		docOutboundLogRecord.setCurrentEMailCCRecipient_ID(-1);
		docOutboundLogRecord.setCurrentEMailAddress(null);
		docOutboundLogRecord.setCurrentEMailAddressCC(null);
	}
}
