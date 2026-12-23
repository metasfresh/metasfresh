package de.metas.banking.service.impl;

import de.metas.banking.BankAccountId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CashStatementBLTest
{
	private static final BankAccountId BANK_ACCOUNT_ID = BankAccountId.ofRepoId(123);

	@Test
	void cashBoxName_isTheName()
	{
		assertThat(CashStatementBL.toCashBoxName("Hauptkasse", "4711", BANK_ACCOUNT_ID)).isEqualTo("Hauptkasse");
	}

	@Test
	void cashBoxName_blankName_isTheAccountNo()
	{
		assertThat(CashStatementBL.toCashBoxName("  ", "4711", BANK_ACCOUNT_ID)).isEqualTo("4711");
		assertThat(CashStatementBL.toCashBoxName(null, "4711", BANK_ACCOUNT_ID)).isEqualTo("4711");
	}

	@Test
	void cashBoxName_blankNameAndAccountNo_isTheId()
	{
		assertThat(CashStatementBL.toCashBoxName("", " ", BANK_ACCOUNT_ID)).isEqualTo("123");
		assertThat(CashStatementBL.toCashBoxName(null, null, BANK_ACCOUNT_ID)).isEqualTo("123");
	}
}
