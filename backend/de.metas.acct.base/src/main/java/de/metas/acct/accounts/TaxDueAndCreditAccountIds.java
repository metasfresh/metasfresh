package de.metas.acct.accounts;

import de.metas.acct.api.AccountId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * The two VAT accounts of one {@code C_Tax_Acct} row: {@code T_Due_Acct} (output VAT) and {@code T_Credit_Acct} (input VAT).
 */
@Value
@Builder
public class TaxDueAndCreditAccountIds
{
	@NonNull AccountId dueAccountId;
	@NonNull AccountId creditAccountId;
}
