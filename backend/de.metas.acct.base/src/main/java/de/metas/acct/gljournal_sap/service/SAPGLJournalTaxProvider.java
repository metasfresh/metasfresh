package de.metas.acct.gljournal_sap.service;

import de.metas.acct.Account;
import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.accounts.TaxAcctType;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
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
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Service;

@Service
public class SAPGLJournalTaxProvider
{
	private final ITaxBL taxBL = Services.get(ITaxBL.class);
	private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	private final TaxAccountsRepository taxAccountsRepository;
	private final MoneyService moneyService;
	private final ElementValueService elementValueService;

	public SAPGLJournalTaxProvider(
			@NonNull final TaxAccountsRepository taxAccountsRepository,
			@NonNull final MoneyService moneyService,
			@NonNull final ElementValueService elementValueService)
	{
		this.taxAccountsRepository = taxAccountsRepository;
		this.moneyService = moneyService;
		this.elementValueService = elementValueService;
	}

	/**
	 * @return the line number and the account of the line, as {@code <line> (<C_ElementValue.Value> <C_ElementValue.Name>)}, to name the line in an error message
	 */
	@NonNull
	public String describeLine(@NonNull final SAPGLJournalLine line)
	{
		final ElementValue elementValue = elementValueService.getById(accountDAO.getElementValueIdByAccountId(line.getAccount().getAccountId()));
		return line.getLine().toInt() + " (" + elementValue.getValue() + " " + elementValue.getName() + ")";
	}

	public boolean isReverseCharge(final TaxId taxId)
	{
		final Tax tax = taxBL.getTaxById(taxId);
		return tax.isReverseCharge();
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
