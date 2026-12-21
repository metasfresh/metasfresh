package de.metas.acct.accounts;

import de.metas.acct.Account;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import java.util.Optional;

@Value
@Builder
@SuppressWarnings("OptionalUsedAsFieldOrParameterType")
public class TaxAccounts
{
	@NonNull AcctSchemaId acctSchemaId;

	@NonNull Account T_Due_Acct;
	@NonNull Account T_Liability_Acct;
	@NonNull Account T_Credit_Acct;
	@NonNull Account T_Receivables_Acct;
	/**
	 * i.e. C_Tax_Acct.T_Expense_Acct — per-tax override of the product's Aufwandskonto (P_Expense_Acct).
	 */
	@NonNull Optional<Account> T_Expense_Acct;
	/**
	 * i.e. C_Tax_Acct.T_Revenue_Acct — per-tax override of the product's Erlöskonto (P_Revenue_Acct).
	 */
	@NonNull Optional<Account> T_Revenue_Acct;
	@NonNull Optional<Account> T_PayDiscount_Exp_Acct;
	@NonNull Optional<Account> T_PayDiscount_Rev_Acct;

	@NonNull
	public AccountId getT_Due_AccountId() {return T_Due_Acct.getAccountId();}

	@NonNull
	public AccountId getT_Credit_AccountId() {return T_Credit_Acct.getAccountId();}

	@NonNull
	public Optional<Account> getAccount(final TaxAcctType acctType)
	{
		if (TaxAcctType.TaxDue == acctType)
		{
			return Optional.of(T_Due_Acct);
		}
		else if (TaxAcctType.TaxLiability == acctType)
		{
			return Optional.of(T_Liability_Acct);
		}
		else if (TaxAcctType.TaxCredit == acctType)
		{
			return Optional.of(T_Credit_Acct);
		}
		else if (TaxAcctType.TaxReceivables == acctType)
		{
			return Optional.of(T_Receivables_Acct);
		}
		else if (TaxAcctType.TaxExpense == acctType)
		{
			return T_Expense_Acct;
		}
		else if (TaxAcctType.T_Revenue_Acct == acctType)
		{
			return T_Revenue_Acct;
		}
		else if (TaxAcctType.T_PayDiscount_Exp_Acct == acctType)
		{
			return T_PayDiscount_Exp_Acct;
		}
		else if (TaxAcctType.T_PayDiscount_Rev_Acct == acctType)
		{
			return T_PayDiscount_Rev_Acct;
		}
		else
		{
			throw new AdempiereException("Unknown tax account type: " + acctType);
		}
	}

	public Optional<Account> getPayDiscountAccount(final boolean isExpense)
	{
		final TaxAcctType acctType = isExpense ? TaxAcctType.T_PayDiscount_Exp_Acct : TaxAcctType.T_PayDiscount_Rev_Acct;
		return getAccount(acctType);
	}

}
