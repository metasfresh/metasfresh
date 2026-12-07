package de.metas.acct.gljournal_sap.service;

import de.metas.acct.Account;
import de.metas.acct.accounts.TaxAccounts;
import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.ChartOfAccountsId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.elementvalue.AccountType;
import de.metas.elementvalue.ElementValue;
import de.metas.elementvalue.ElementValueService;
import de.metas.organization.OrgId;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxCategoryId;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.MAccount;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pins that only a missing {@code C_Tax_Acct} row lets {@link SAPGLJournalTaxSOPOTypeService#suggest} fall back (the tax accounts then
 * do not take part in the decision); any other failure is not swallowed.
 */
class SAPGLJournalTaxSOPOTypeServiceTest
{
	private static final TaxId TAX_ID = TaxId.ofRepoId(1);
	private static final AcctSchemaId ACCT_SCHEMA_ID = AcctSchemaId.ofRepoId(1);
	private static final AccountId LINE_ACCOUNT_ID = AccountId.ofRepoId(10);
	private static final AccountId DUE_ACCOUNT_ID = AccountId.ofRepoId(11);
	private static final AccountId CREDIT_ACCOUNT_ID = AccountId.ofRepoId(12);
	private static final ElementValueId DUE_ELEMENT_VALUE_ID = ElementValueId.ofRepoId(21);
	private static final ElementValueId CREDIT_ELEMENT_VALUE_ID = ElementValueId.ofRepoId(22);

	private IAccountDAO accountDAO;
	private TaxAccountsRepository taxAccountsRepository;
	private SAPGLJournalTaxSOPOTypeService service;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		final Tax tax = Tax.builder()
				.taxId(TAX_ID)
				.name("tax")
				.orgId(OrgId.ANY)
				.validFrom(TimeUtil.getDay(2026, 1, 1))
				.taxCategoryId(TaxCategoryId.ofRepoId(1))
				.requiresTaxCertificate(false)
				.sopoType(SOPOType.BOTH)
				.rate(BigDecimal.TEN)
				.seqNo(0)
				.build();
		final ITaxBL taxBL = mock(ITaxBL.class);
		when(taxBL.getTaxById(TAX_ID)).thenReturn(tax);
		Services.registerService(ITaxBL.class, taxBL);

		accountDAO = mock(IAccountDAO.class);
		Services.registerService(IAccountDAO.class, accountDAO);
		// the line account is the very same account as the tax credit account
		givenAccount(LINE_ACCOUNT_ID, CREDIT_ELEMENT_VALUE_ID);

		// the line account is typed Revenue
		final ElementValue lineElementValue = ElementValue.builder()
				.id(CREDIT_ELEMENT_VALUE_ID)
				.orgId(OrgId.ANY)
				.chartOfAccountsId(ChartOfAccountsId.ofRepoId(1))
				.value("8400")
				.name("revenue")
				.accountSign("N")
				.accountType(AccountType.Revenue)
				.build();
		final ElementValueService elementValueService = mock(ElementValueService.class);
		when(elementValueService.getById(CREDIT_ELEMENT_VALUE_ID)).thenReturn(lineElementValue);

		taxAccountsRepository = mock(TaxAccountsRepository.class);
		service = new SAPGLJournalTaxSOPOTypeService(mock(SAPGLJournalRepository.class), taxAccountsRepository, elementValueService);
	}

	@Nested
	class Suggest
	{
		@Test
		void noTaxAcctRow_fallsBackToAccountType()
		{
			when(taxAccountsRepository.getAccountsIfExists(TAX_ID, ACCT_SCHEMA_ID)).thenReturn(Optional.empty());

			// step 3 (line account is the tax credit account => Purchase) is skipped, so the account type Revenue decides
			assertThat(service.suggest(TAX_ID, ACCT_SCHEMA_ID, LINE_ACCOUNT_ID, PostingSign.DEBIT)).isEqualTo(TaxSOPOType.SALES);
		}

		@Test
		void withTaxAcctRow_lineAccountIsTaxCreditAccount_isPurchase()
		{
			when(taxAccountsRepository.getAccountsIfExists(TAX_ID, ACCT_SCHEMA_ID)).thenReturn(Optional.of(taxAccounts()));
			givenAccount(DUE_ACCOUNT_ID, DUE_ELEMENT_VALUE_ID);
			givenAccount(CREDIT_ACCOUNT_ID, CREDIT_ELEMENT_VALUE_ID);

			assertThat(service.suggest(TAX_ID, ACCT_SCHEMA_ID, LINE_ACCOUNT_ID, PostingSign.DEBIT)).isEqualTo(TaxSOPOType.PURCHASE);
		}

		@Test
		void otherError_isNotSwallowed()
		{
			when(taxAccountsRepository.getAccountsIfExists(TAX_ID, ACCT_SCHEMA_ID)).thenReturn(Optional.of(taxAccounts()));
			when(accountDAO.getById(DUE_ACCOUNT_ID)).thenThrow(new AdempiereException("broken C_ValidCombination"));

			assertThatThrownBy(() -> service.suggest(TAX_ID, ACCT_SCHEMA_ID, LINE_ACCOUNT_ID, PostingSign.DEBIT))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("broken C_ValidCombination");
		}
	}

	private void givenAccount(final AccountId accountId, final ElementValueId elementValueId)
	{
		final MAccount account = mock(MAccount.class);
		when(account.getElementValueId()).thenReturn(elementValueId);
		when(accountDAO.getById(accountId)).thenReturn(account);
	}

	private static TaxAccounts taxAccounts()
	{
		return TaxAccounts.builder()
				.acctSchemaId(ACCT_SCHEMA_ID)
				.T_Due_Acct(Account.of(DUE_ACCOUNT_ID, (String)null))
				.T_Liability_Acct(Account.of(DUE_ACCOUNT_ID, (String)null))
				.T_Credit_Acct(Account.of(CREDIT_ACCOUNT_ID, (String)null))
				.T_Receivables_Acct(Account.of(CREDIT_ACCOUNT_ID, (String)null))
				.T_Expense_Acct(Optional.empty())
				.T_Revenue_Acct(Optional.empty())
				.T_PayDiscount_Exp_Acct(Optional.empty())
				.T_PayDiscount_Rev_Acct(Optional.empty())
				.build();
	}
}
