package de.metas.elementvalue;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccountTypeTest
{
	@Test
	void isRevenue()
	{
		assertThat(AccountType.Revenue.isRevenue()).isTrue();
		assertThat(AccountType.Expense.isRevenue()).isFalse();
		assertThat(AccountType.Asset.isRevenue()).isFalse();
	}

	@Test
	void isExpense()
	{
		assertThat(AccountType.Expense.isExpense()).isTrue();
		assertThat(AccountType.Revenue.isExpense()).isFalse();
		assertThat(AccountType.Liability.isExpense()).isFalse();
	}
}
