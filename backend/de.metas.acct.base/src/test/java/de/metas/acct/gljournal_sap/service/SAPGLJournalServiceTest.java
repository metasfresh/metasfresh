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
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.acct.gljournal_sap.model.I_SAP_GLJournalLine;
import de.metas.acct.open_items.FAOpenItemsService;
import de.metas.elementvalue.AccountType;
import de.metas.elementvalue.ElementValue;
import de.metas.elementvalue.ElementValueService;
import de.metas.money.MoneyService;
import de.metas.organization.OrgId;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxCategoryId;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.stream.Stream;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SAPGLJournalService#suggest}: only a missing {@code C_Tax_Acct} row lets it fall back (the tax accounts then
 * do not take part in the decision); any other failure is not swallowed.
 * {@link SAPGLJournalService#updateTaxSOPOType}: uses the accounting schema it is given; it loads no header, and neither does a line that needs no accounting schema (no tax, generated tax line).
 * {@link SAPGLJournalService#decide}: the decision order of the VAT direction.
 */
class SAPGLJournalServiceTest
{
	private static final TaxId TAX_ID = TaxId.ofRepoId(1);
	private static final AcctSchemaId ACCT_SCHEMA_ID = AcctSchemaId.ofRepoId(1);
	private static final AccountId LINE_ACCOUNT_ID = AccountId.ofRepoId(10);
	private static final AccountId DUE_ACCOUNT_ID = AccountId.ofRepoId(11);
	private static final AccountId CREDIT_ACCOUNT_ID = AccountId.ofRepoId(12);
	private static final ElementValueId DUE_ELEMENT_VALUE_ID = ElementValueId.ofRepoId(21);
	private static final ElementValueId CREDIT_ELEMENT_VALUE_ID = ElementValueId.ofRepoId(22);
	// decide(): line account, tax due account and tax credit account
	private static final ElementValueId DECIDE_LINE = ElementValueId.ofRepoId(1);
	private static final ElementValueId DECIDE_DUE = ElementValueId.ofRepoId(2);
	private static final ElementValueId DECIDE_CREDIT = ElementValueId.ofRepoId(3);

	private IAccountDAO accountDAO;
	private TaxAccountsRepository taxAccountsRepository;
	private SAPGLJournalRepository glJournalRepository;
	private SAPGLJournalService service;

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
		glJournalRepository = mock(SAPGLJournalRepository.class);
		service = new SAPGLJournalService(
				glJournalRepository,
				mock(SAPGLJournalCurrencyConverter.class),
				new SAPGLJournalTaxProvider(taxAccountsRepository, mock(MoneyService.class), elementValueService),
				elementValueService,
				mock(FAOpenItemsService.class));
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
			when(accountDAO.getElementValueIdByAccountId(DUE_ACCOUNT_ID)).thenThrow(new AdempiereException("broken C_ValidCombination"));

			assertThatThrownBy(() -> service.suggest(TAX_ID, ACCT_SCHEMA_ID, LINE_ACCOUNT_ID, PostingSign.DEBIT))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("broken C_ValidCombination");
		}
	}

	@Nested
	class UpdateTaxSOPOType
	{
		@Test
		void usesGivenAcctSchema()
		{
			when(taxAccountsRepository.getAccountsIfExists(TAX_ID, ACCT_SCHEMA_ID)).thenReturn(Optional.of(taxAccounts()));
			givenAccount(DUE_ACCOUNT_ID, DUE_ELEMENT_VALUE_ID);
			givenAccount(CREDIT_ACCOUNT_ID, CREDIT_ELEMENT_VALUE_ID);

			// no header record exists: the service must not load it
			final I_SAP_GLJournalLine line = newInstance(I_SAP_GLJournalLine.class);
			line.setSAP_GLJournal_ID(999);
			line.setC_Tax_ID(TAX_ID.getRepoId());
			line.setC_ValidCombination_ID(LINE_ACCOUNT_ID.getRepoId());
			line.setPostingSign(PostingSign.DEBIT.getCode());

			service.updateTaxSOPOType(line, ACCT_SCHEMA_ID);

			// the tax accounts of the given accounting schema decide: the line account is the tax credit account => Purchase
			assertThat(line.getTaxSOPOType()).isEqualTo(TaxSOPOType.PURCHASE.getCode());
		}

		@Test
		void ifEmpty_fillsEmptyValue_andKeepsExistingValue()
		{
			when(glJournalRepository.getAcctSchemaId(SAPGLJournalId.ofRepoId(999))).thenReturn(ACCT_SCHEMA_ID);
			when(taxAccountsRepository.getAccountsIfExists(TAX_ID, ACCT_SCHEMA_ID)).thenReturn(Optional.of(taxAccounts()));
			givenAccount(DUE_ACCOUNT_ID, DUE_ELEMENT_VALUE_ID);
			givenAccount(CREDIT_ACCOUNT_ID, CREDIT_ELEMENT_VALUE_ID);

			final I_SAP_GLJournalLine emptyLine = newLine();
			service.updateTaxSOPOTypeIfEmpty(emptyLine);
			assertThat(emptyLine.getTaxSOPOType()).as("empty value is filled").isEqualTo(TaxSOPOType.PURCHASE.getCode());

			final I_SAP_GLJournalLine lineWithValue = newLine();
			lineWithValue.setTaxSOPOType(TaxSOPOType.SALES.getCode());
			service.updateTaxSOPOTypeIfEmpty(lineWithValue);
			assertThat(lineWithValue.getTaxSOPOType()).as("existing value stays").isEqualTo(TaxSOPOType.SALES.getCode());
		}

		@Test
		void lineWithoutTax_loadsNoJournalHeader()
		{
			final I_SAP_GLJournalLine line = newLine();
			line.setC_Tax_ID(-1);
			line.setTaxSOPOType(TaxSOPOType.SALES.getCode());

			service.updateTaxSOPOType(line);

			assertThat(line.getTaxSOPOType()).as("no tax: no TaxSOPOType").isNull();
			verify(glJournalRepository, never()).getAcctSchemaId(any());
		}

		@Test
		void generatedTaxLine_loadsNoJournalHeader_andKeepsValue()
		{
			final I_SAP_GLJournalLine line = newLine();
			line.setParent_ID(5);
			line.setTaxSOPOType(TaxSOPOType.SALES.getCode());

			service.updateTaxSOPOType(line);

			assertThat(line.getTaxSOPOType()).as("generated tax line keeps the copied value").isEqualTo(TaxSOPOType.SALES.getCode());
			verify(glJournalRepository, never()).getAcctSchemaId(any());
		}

		private I_SAP_GLJournalLine newLine()
		{
			final I_SAP_GLJournalLine line = newInstance(I_SAP_GLJournalLine.class);
			line.setSAP_GLJournal_ID(999);
			line.setC_Tax_ID(TAX_ID.getRepoId());
			line.setC_ValidCombination_ID(LINE_ACCOUNT_ID.getRepoId());
			line.setPostingSign(PostingSign.DEBIT.getCode());
			return line;
		}
	}

	/**
	 * Decision order of the VAT direction: reverse charge, tax direction, tax account, account type, debit / credit.
	 */
	@Nested
	class Decide
	{
		@ParameterizedTest(name = "{0}")
		@MethodSource("de.metas.acct.gljournal_sap.service.SAPGLJournalServiceTest#decideCases")
		void decide(final String description, final SAPGLJournalService.DecisionContext context, @Nullable final TaxSOPOType expected)
		{
			assertThat(SAPGLJournalService.decide(context)).as(description).isEqualTo(expected);
		}
	}

	static Stream<Arguments> decideCases()
	{
		final TaxSOPOType S = TaxSOPOType.SALES;
		final TaxSOPOType P = TaxSOPOType.PURCHASE;
		final PostingSign D = PostingSign.DEBIT;
		final PostingSign C = PostingSign.CREDIT;
		final SOPOType BOTH = SOPOType.BOTH;

		return Stream.of(
				decideRow("reverse charge beats a sales tax", true, SOPOType.SALES_TAX, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Revenue, C, P),
				decideRow("reverse charge, sales tax, nothing else known", true, SOPOType.SALES_TAX, null, null, null, null, null, P),
				decideRow("reverse charge, tax for both, nothing else known", true, BOTH, null, null, null, null, null, P),
				decideRow("sales tax", false, SOPOType.SALES_TAX, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Expense, D, S),
				decideRow("sales tax, line account null", false, SOPOType.SALES_TAX, null, null, null, null, null, S),
				decideRow("purchase tax", false, SOPOType.PURCHASE_TAX, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Revenue, C, P),
				decideRow("purchase tax on the due account, credit", false, SOPOType.PURCHASE_TAX, DECIDE_DUE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Liability, C, P),
				decideRow("tax for both, line on the credit account, credit", false, BOTH, DECIDE_CREDIT, DECIDE_DUE, DECIDE_CREDIT, AccountType.Liability, C, P),
				decideRow("tax for both, line on the due account, debit", false, BOTH, DECIDE_DUE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Asset, D, S),
				decideRow("tax for both, due = credit = line, liability, credit", false, BOTH, DECIDE_LINE, DECIDE_LINE, DECIDE_LINE, AccountType.Liability, C, S),
				decideRow("tax for both, due = credit = line, liability, debit", false, BOTH, DECIDE_LINE, DECIDE_LINE, DECIDE_LINE, AccountType.Liability, D, P),
				decideRow("tax for both, revenue account, debit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Revenue, D, S),
				decideRow("tax for both, expense account, credit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Expense, C, P),
				decideRow("tax for both, asset, credit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Asset, C, S),
				decideRow("tax for both, asset, debit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Asset, D, P),
				decideRow("tax for both, liability, credit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Liability, C, S),
				decideRow("tax for both, liability, debit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Liability, D, P),
				decideRow("tax for both, owner's equity, credit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.OwnerSEquity, C, S),
				decideRow("tax for both, owner's equity, debit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.OwnerSEquity, D, P),
				decideRow("tax for both, memo, credit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Memo, C, S),
				decideRow("tax for both, memo, debit", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Memo, D, P),
				decideRow("tax for both, no tax accounts (no C_Tax_Acct row), revenue, debit", false, BOTH, DECIDE_LINE, null, null, AccountType.Revenue, D, S),
				decideRow("tax for both, no tax accounts, no account type, credit", false, BOTH, DECIDE_LINE, null, null, null, C, S),
				decideRow("tax for both, line account null", false, BOTH, null, DECIDE_DUE, DECIDE_CREDIT, AccountType.Revenue, C, null),
				decideRow("tax for both, posting sign null", false, BOTH, DECIDE_LINE, DECIDE_DUE, DECIDE_CREDIT, AccountType.Revenue, null, null),
				decideRow("purchase tax, line account null", false, SOPOType.PURCHASE_TAX, null, null, null, null, null, P)
		);
	}

	private static Arguments decideRow(
			final String description,
			final boolean isReverseCharge,
			final SOPOType taxSOPOType,
			@Nullable final ElementValueId line,
			@Nullable final ElementValueId due,
			@Nullable final ElementValueId credit,
			@Nullable final AccountType accountType,
			@Nullable final PostingSign sign,
			@Nullable final TaxSOPOType expected)
	{
		return Arguments.of(description, SAPGLJournalService.DecisionContext.builder()
				.isReverseCharge(isReverseCharge)
				.taxSOPOType(taxSOPOType)
				.lineElementValueId(line)
				.taxDueElementValueId(due)
				.taxCreditElementValueId(credit)
				.lineAccountType(accountType)
				.postingSign(sign)
				.build(), expected);
	}

	private void givenAccount(final AccountId accountId, final ElementValueId elementValueId)
	{
		when(accountDAO.getElementValueIdByAccountId(accountId)).thenReturn(elementValueId);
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
