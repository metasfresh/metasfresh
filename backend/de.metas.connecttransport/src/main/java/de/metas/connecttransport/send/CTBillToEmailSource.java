package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerId;
import lombok.NonNull;
import org.compiere.util.DB;
import org.adempiere.ad.trx.api.ITrx;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;

/**
 * Same value as the virtual column {@code C_BPartner.Invoice_Email} (ColumnSQL {@code get_bill_to_email(C_BPartner_ID)}): the e-mail of the
 * default bill-to contact, else of the first bill-to location. Read through the SQL function itself, because the model getter loads lazily.
 */
@Component
public class CTBillToEmailSource implements CTInvoiceEmailSource
{
	@Override
	@Nullable
	public String getInvoiceEmail(@NonNull final BPartnerId bpartnerId)
	{
		return DB.getSQLValueStringEx(ITrx.TRXNAME_ThreadInherited, "SELECT get_bill_to_email(?)", bpartnerId.getRepoId());
	}
}
