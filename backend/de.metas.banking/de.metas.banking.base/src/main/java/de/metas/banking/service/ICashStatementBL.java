package de.metas.banking.service;

import de.metas.banking.BankAccountId;
import de.metas.banking.BankStatementId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.compiere.model.I_C_Payment;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Handles cash journals (as bank statements).
 * 
 * @author tsa
 *
 */
public interface ICashStatementBL extends ISingletonService
{
	void createCashStatementLine(I_C_Payment payment);

	/**
	 * @return the display name of the cash box: the bank account's name; if blank its account number; if that is blank too its ID
	 */
	String getCashBoxName(BankAccountId bankAccountId);

	/**
	 * Computes the opening balance of a new cash journal of the given cash box and day: the {@code EndingBalance} of the latest active (neither voided nor reversed)
	 * cash journal of the cash box that lies before the day; {@code 0} if there is none.
	 * Latest means the highest {@code StatementDate}, then the highest ID; a draft counts like any other journal (see {@link IBankStatementDAO#getLatestActiveStatementBefore}).
	 *
	 * @param zone      the time zone in which the day starts (the organization's)
	 * @param excludeId a journal to leave out, typically the one being saved; {@code null} to leave none out
	 */
	BigDecimal computeOpeningBalance(@NonNull BankAccountId bankAccountId, @NonNull LocalDate day, @NonNull ZoneId zone, @Nullable BankStatementId excludeId);
}
