package de.metas.banking.service.impl;

import de.metas.banking.BankAccountId;
import de.metas.banking.BankStatementId;
import de.metas.document.engine.IDocument;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BankStatement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class BankStatementDAO_LatestAfterDayUpToTest
{
	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
	private static final LocalDate DAY = LocalDate.of(2026, 12, 4);
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);
	private static final BankAccountId BANK_ACCOUNT_ID = BankAccountId.ofRepoId(1);

	private BankStatementDAO dao;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		dao = new BankStatementDAO();
	}

	private BankStatementId statement(final int bankAccountId, final LocalDateTime statementDate, final String docStatus)
	{
		final I_C_BankStatement record = newInstance(I_C_BankStatement.class);
		record.setC_BP_BankAccount_ID(bankAccountId);
		record.setStatementDate(Timestamp.from(ZonedDateTime.of(statementDate, ZONE).toInstant()));
		record.setDocStatus(docStatus);
		saveRecord(record);
		return BankStatementId.ofRepoId(record.getC_BankStatement_ID());
	}

	private Optional<Integer> findId()
	{
		return dao.getLatestActiveStatementAfterDayUpTo(BANK_ACCOUNT_ID, DAY, TODAY, ZONE).map(I_C_BankStatement::getC_BankStatement_ID);
	}

	@Test
	void lowerBoundIsStartOfNextDayInclusive_dayItselfIsNotFound()
	{
		statement(1, DAY.atTime(23, 59), IDocument.STATUS_Drafted);
		assertThat(findId()).isEmpty();

		final BankStatementId atStart = statement(1, DAY.plusDays(1).atStartOfDay(), IDocument.STATUS_Drafted);
		assertThat(findId()).contains(atStart.getRepoId());
	}

	@Test
	void upperBoundIsStartOfDayAfterTodayExclusive()
	{
		final BankStatementId endOfToday = statement(1, TODAY.atTime(23, 59), IDocument.STATUS_Drafted);
		statement(1, TODAY.plusDays(1).atStartOfDay(), IDocument.STATUS_Drafted);
		assertThat(findId()).contains(endOfToday.getRepoId());
	}

	@Test
	void emptyWhenOnlyFutureDatedExist()
	{
		statement(1, TODAY.plusDays(1).atTime(10, 0), IDocument.STATUS_Drafted);
		statement(1, TODAY.plusDays(3).atTime(10, 0), IDocument.STATUS_Completed);
		assertThat(findId()).isEmpty();
	}

	@Test
	void ignoresVoidedReversedAndOtherBankAccount()
	{
		statement(1, DAY.plusDays(1).atTime(10, 0), IDocument.STATUS_Voided);
		statement(1, DAY.plusDays(1).atTime(11, 0), IDocument.STATUS_Reversed);
		statement(2, DAY.plusDays(1).atTime(12, 0), IDocument.STATUS_Drafted);
		assertThat(findId()).isEmpty();
	}

	@Test
	void returnsLatestStatementDateThenHighestId()
	{
		statement(1, DAY.plusDays(1).atTime(10, 0), IDocument.STATUS_Completed);
		final BankStatementId latestDate = statement(1, DAY.plusDays(2).atTime(10, 0), IDocument.STATUS_Drafted);
		statement(1, DAY.plusDays(1).atTime(20, 0), IDocument.STATUS_Drafted);
		assertThat(findId()).contains(latestDate.getRepoId());

		final BankStatementId sameDateHigherId = statement(1, DAY.plusDays(2).atTime(10, 0), IDocument.STATUS_Completed);
		assertThat(findId()).contains(sameDateHigherId.getRepoId());
	}
}
