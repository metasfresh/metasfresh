package de.metas.acct.accounts;

import de.metas.acct.AcctSchemaTestHelper;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.tax.api.TaxId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_C_Tax_Acct;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TaxAccountsRepositoryTest
{
	private AcctSchemaId acctSchemaId;
	private TaxAccountsRepository repository;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		acctSchemaId = AcctSchemaTestHelper.newAcctSchema().build();
		repository = new TaxAccountsRepository();
	}

	private TaxId createTaxWithAccounts()
	{
		final I_C_Tax tax = newInstance(I_C_Tax.class);
		saveRecord(tax);

		final I_C_Tax_Acct taxAcct = newInstance(I_C_Tax_Acct.class);
		taxAcct.setC_AcctSchema_ID(acctSchemaId.getRepoId());
		taxAcct.setC_Tax_ID(tax.getC_Tax_ID());
		taxAcct.setT_Due_Acct(1);
		taxAcct.setT_Liability_Acct(2);
		taxAcct.setT_Credit_Acct(3);
		taxAcct.setT_Receivables_Acct(4);
		saveRecord(taxAcct);

		return TaxId.ofRepoId(tax.getC_Tax_ID());
	}

	@Nested
	class UpdateDueAndCreditAccounts
	{
		private TaxDueAndCreditAccountIds accountIds(final int dueRepoId, final int creditRepoId)
		{
			return TaxDueAndCreditAccountIds.builder()
					.dueAccountId(AccountId.ofRepoId(dueRepoId))
					.creditAccountId(AccountId.ofRepoId(creditRepoId))
					.build();
		}

		@Test
		void changesOnlyDueAndCredit_andRepositoryReturnsThem()
		{
			final TaxId taxId = createTaxWithAccounts();
			assertThat(repository.getAccounts(taxId, acctSchemaId).getT_Due_Acct().getAccountId()).isEqualTo(AccountId.ofRepoId(1));

			repository.updateDueAndCreditAccounts(taxId, acctSchemaId, accountIds(10, 11));

			final TaxAccounts accounts = repository.getAccounts(taxId, acctSchemaId);
			assertThat(accounts.getT_Due_Acct().getAccountId()).isEqualTo(AccountId.ofRepoId(10));
			assertThat(accounts.getT_Credit_Acct().getAccountId()).isEqualTo(AccountId.ofRepoId(11));
			assertThat(accounts.getT_Liability_Acct().getAccountId()).isEqualTo(AccountId.ofRepoId(2));
			assertThat(accounts.getT_Receivables_Acct().getAccountId()).isEqualTo(AccountId.ofRepoId(4));
		}

		@Test
		void failsWhenNoTaxAcctRecord()
		{
			final I_C_Tax tax = newInstance(I_C_Tax.class);
			saveRecord(tax);

			assertThatThrownBy(() -> repository.updateDueAndCreditAccounts(TaxId.ofRepoId(tax.getC_Tax_ID()), acctSchemaId, accountIds(10, 11)))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("No Tax accounts defined");
		}
	}
}
