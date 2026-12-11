package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import de.metas.bpartner.BPartnerId;
import lombok.NonNull;

import java.util.Set;

/**
 * Reads the invoice e-mails of business partners: the last source of the stop's {@code Z_EMAIL}.
 */
public interface CTInvoiceEmailSource
{
	/** @return the invoice e-mail per partner, same value as {@code C_BPartner.Invoice_Email}; partners without one are absent */
	@NonNull ImmutableMap<BPartnerId, String> getInvoiceEmails(@NonNull Set<BPartnerId> bpartnerIds);
}
