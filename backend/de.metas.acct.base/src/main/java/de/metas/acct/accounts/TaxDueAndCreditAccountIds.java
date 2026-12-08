package de.metas.acct.accounts;

import de.metas.acct.api.AccountId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * The two VAT accounts of one {@code C_Tax_Acct} row that {@link TaxAccountsRepository#updateDueAndCreditAccounts} sets.
 */
@Value
@Builder
public class TaxDueAndCreditAccountIds
{
	@NonNull AccountId dueAccountId;
	@NonNull AccountId creditAccountId;
}
