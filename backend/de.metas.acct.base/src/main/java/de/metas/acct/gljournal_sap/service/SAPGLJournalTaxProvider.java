package de.metas.acct.gljournal_sap.service;

import de.metas.acct.Account;
import de.metas.acct.accounts.TaxAccounts;
import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.accounts.TaxAcctType;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.SAPGLJournalLine;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.currency.CurrencyPrecision;
import de.metas.elementvalue.ElementValue;
import de.metas.elementvalue.ElementValueService;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.money.MoneyService;
import de.metas.tax.api.CalculateTaxResult;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SAPGLJournalTaxProvider
{
	@NonNull private final ITaxBL taxBL = Services.get(ITaxBL.class);
	@NonNull private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	@NonNull private final TaxAccountsRepository taxAccountsRepository;
	@NonNull private final MoneyService moneyService;
	@NonNull private final ElementValueService elementValueService;

	/**
	 * @return the line number and the account of the line, as {@code <line> (<C_ElementValue.Value> <C_ElementValue.Name>)}
	 */
	@NonNull
	public String describeLine(@NonNull final SAPGLJournalLine line)
	{
		final ElementValue elementValue = elementValueService.getById(getElementValueId(line.getAccount().getAccountId()));
		return line.getLine().toInt() + " (" + elementValue.getValue() + " " + elementValue.getName() + ")";
	}

	@NonNull
	public Tax getTax(@NonNull final TaxId taxId) {return taxBL.getTaxById(taxId);}

	public boolean isReverseCharge(final TaxId taxId)
	{
		return getTax(taxId).isReverseCharge();
	}

	/**
	 * @return the tax accounts, or empty when there is no {@code C_Tax_Acct} row for the tax and the accounting schema
	 */
	@NonNull
	public Optional<TaxAccounts> getTaxAccountsIfExists(@NonNull final TaxId taxId, @NonNull final AcctSchemaId acctSchemaId)
	{
		return taxAccountsRepository.getAccountsIfExists(taxId, acctSchemaId);
	}

	@NonNull
	public ElementValueId getElementValueId(@NonNull final AccountId accountId)
	{
		return accountDAO.getElementValueIdByAccountId(accountId);
	}

	@NonNull
	public Account getTaxAccount(
			@NonNull final TaxId taxId,
			@NonNull final AcctSchemaId acctSchemaId,
			@NonNull final PostingSign postingSign)
	{
		final TaxAcctType taxAcctType = postingSign.isDebit()
				? TaxAcctType.TaxCredit
				: TaxAcctType.TaxDue;

		return getTaxAccount(taxId, acctSchemaId, taxAcctType);
	}

	/**
	 * @return the output VAT account ({@code T_Due_Acct}) for {@link TaxSOPOType#SALES}, the input VAT account ({@code T_Credit_Acct}) for {@link TaxSOPOType#PURCHASE}
	 */
	@NonNull
	public Account getTaxAccount(
			@NonNull final TaxId taxId,
			@NonNull final AcctSchemaId acctSchemaId,
			@NonNull final TaxSOPOType taxSOPOType)
	{
		final TaxAcctType taxAcctType = taxSOPOType.isSales()
				? TaxAcctType.TaxDue
				: TaxAcctType.TaxCredit;

		return getTaxAccount(taxId, acctSchemaId, taxAcctType);
	}

	@NonNull
	private Account getTaxAccount(
			@NonNull final TaxId taxId,
			@NonNull final AcctSchemaId acctSchemaId,
			@NonNull final TaxAcctType taxAcctType)
	{
		return taxAccountsRepository.getAccounts(taxId, acctSchemaId)
				.getAccount(taxAcctType)
				.orElseThrow(() -> new AdempiereException("No account found for " + taxId + ", " + acctSchemaId + ", " + taxAcctType));
	}

	public Money calculateTaxAmt(
			@NonNull final Money lineAmt,
			@NonNull final TaxId taxId,
			final boolean isTaxIncluded)
	{
		//
		final CurrencyId currencyId = lineAmt.getCurrencyId();
		final CurrencyPrecision precision = moneyService.getStdPrecision(currencyId);
		final Tax tax = taxBL.getTaxById(taxId);
		final CalculateTaxResult taxResult = tax.calculateTax(lineAmt.toBigDecimal(), isTaxIncluded, precision.toInt());

		return tax.isReverseCharge()
				? Money.of(taxResult.getReverseChargeAmt(), currencyId)
				: Money.of(taxResult.getTaxAmount(), currencyId);
	}

}
