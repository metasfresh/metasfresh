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

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class BankStatementDAO_ActiveStatementOfDayTest
{
	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
	private static final LocalDate DAY = LocalDate.of(2026, 12, 4);
	private static final BankAccountId BANK_ACCOUNT_ID = BankAccountId.ofRepoId(1);

	private BankStatementDAO dao;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		dao = new BankStatementDAO();
	}

	private BankStatementId statement(final int bankAccountId, final LocalDateTime statementDate, final String docStatus, final boolean processed)
	{
		final I_C_BankStatement record = newInstance(I_C_BankStatement.class);
		record.setC_BP_BankAccount_ID(bankAccountId);
		record.setStatementDate(Timestamp.from(ZonedDateTime.of(statementDate, ZONE).toInstant()));
		record.setDocStatus(docStatus);
		record.setProcessed(processed);
		saveRecord(record);
		return BankStatementId.ofRepoId(record.getC_BankStatement_ID());
	}

	@Test
	void findsStatementAtTheBoundariesOfTheDayInTheGivenZone()
	{
		final BankStatementId first = statement(1, DAY.atStartOfDay(), IDocument.STATUS_Drafted, false);
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY, ZONE, null)).get().extracting(I_C_BankStatement::getC_BankStatement_ID).isEqualTo(first.getRepoId());

		final BankStatementId last = statement(2, DAY.atTime(23, 59), IDocument.STATUS_Drafted, false);
		assertThat(dao.getActiveStatementOfDay(BankAccountId.ofRepoId(2), DAY, ZONE, null)).get().extracting(I_C_BankStatement::getC_BankStatement_ID).isEqualTo(last.getRepoId());

		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY.minusDays(1), ZONE, null)).isEmpty();
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY.plusDays(1), ZONE, null)).isEmpty();
	}

	@Test
	void ignoresVoidedReversedOtherBankAccountAndExcluded()
	{
		statement(1, DAY.atTime(8, 0), IDocument.STATUS_Voided, true);
		statement(1, DAY.atTime(9, 0), IDocument.STATUS_Reversed, true);
		statement(3, DAY.atTime(10, 0), IDocument.STATUS_Drafted, false);
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY, ZONE, null)).isEmpty();

		final BankStatementId own = statement(1, DAY.atTime(11, 0), IDocument.STATUS_Drafted, false);
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY, ZONE, null)).isPresent();
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY, ZONE, own)).isEmpty();
	}

	@Test
	void ofSeveralPrefersDraftThenLatestStatementDate()
	{
		statement(1, DAY.atTime(20, 0), IDocument.STATUS_Completed, true);
		final BankStatementId earlyDraft = statement(1, DAY.atTime(7, 0), IDocument.STATUS_Drafted, false);
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY, ZONE, null)).get().extracting(I_C_BankStatement::getC_BankStatement_ID).isEqualTo(earlyDraft.getRepoId());

		final BankStatementId lateDraft = statement(1, DAY.atTime(12, 0), IDocument.STATUS_Drafted, false);
		assertThat(dao.getActiveStatementOfDay(BANK_ACCOUNT_ID, DAY, ZONE, null)).get().extracting(I_C_BankStatement::getC_BankStatement_ID).isEqualTo(lateDraft.getRepoId());
	}
}
