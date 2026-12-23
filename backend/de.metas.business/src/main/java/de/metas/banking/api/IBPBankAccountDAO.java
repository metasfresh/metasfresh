package de.metas.banking.api;

import de.metas.banking.BankAccount;
import de.metas.banking.BankAccountId;
import de.metas.banking.BankId;
import de.metas.bpartner.BPartnerId;
import de.metas.money.CurrencyId;
import lombok.NonNull;

import javax.annotation.Nullable;
import java.util.Optional;

public interface IBPBankAccountDAO extends de.metas.bpartner.service.IBPBankAccountDAO
{
	BankAccount getById(final BankAccountId bankAccountId);

	Optional<BankAccountId> retrieveByBPartnerAndCurrencyAndIBAN(
			@NonNull BPartnerId bpartnerId,
			@NonNull CurrencyId currencyId,
			@NonNull String iban);

	@Nullable
	BankId getBankId(@NonNull BankAccountId bankAccountId);

	Optional<BankAccount> getDefaultBankAccount(BPartnerId bPartnerId);

	Optional<BankAccountId> getBankAccountId(@NonNull BankId bankId, @NonNull String accountNo);

	@NonNull Optional<BankAccountId> getBankAccountIdByIBAN(@NonNull String iban);

	/**
	 * Locks the {@code C_BP_BankAccount} row ({@code FOR NO KEY UPDATE}), so that concurrent transactions that lock the same bank account run one after the other.
	 * <p>
	 * Must be called inside a transaction (the thread-inherited one): the lock is held until that transaction commits or rolls back.
	 * Does not block readers or inserts that merely reference the bank account (foreign key checks), unlike {@code FOR UPDATE}.
	 */
	void lockBankAccount(@NonNull BankAccountId bankAccountId);
}
