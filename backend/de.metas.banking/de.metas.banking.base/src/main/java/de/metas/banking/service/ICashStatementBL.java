package de.metas.banking.service;

import de.metas.banking.BankAccountId;
import de.metas.util.ISingletonService;
import org.compiere.model.I_C_Payment;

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
}
