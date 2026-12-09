package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerId;
import lombok.NonNull;

import javax.annotation.Nullable;

/**
 * Reads the invoice e-mail of a business partner: the last source of the stop's {@code Z_EMAIL}.
 * Behind an interface because the real read is an SQL function ({@link CTBillToEmailSource}) that a POJO test cannot run.
 */
public interface CTInvoiceEmailSource
{
	/** @return the partner's invoice e-mail (as {@code C_BPartner.Invoice_Email}), or {@code null} if it has none */
	@Nullable String getInvoiceEmail(@NonNull BPartnerId bpartnerId);
}
