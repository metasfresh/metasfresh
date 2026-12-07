package de.metas.acct.gljournal_sap.service;

import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.elementvalue.AccountType;
import de.metas.tax.api.SOPOType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import javax.annotation.Nullable;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Decision order of the VAT direction: reverse charge, tax direction, tax account, account type, debit / credit.
 */
class SAPGLJournalTaxSOPOTypeRuleTest
{
	private static final ElementValueId LINE = ElementValueId.ofRepoId(1);
	private static final ElementValueId DUE = ElementValueId.ofRepoId(2);
	private static final ElementValueId CREDIT = ElementValueId.ofRepoId(3);

	private static Arguments row(
			final String description,
			final boolean reverseCharge,
			final SOPOType taxSOPOType,
			@Nullable final ElementValueId line,
			@Nullable final ElementValueId due,
			@Nullable final ElementValueId credit,
			@Nullable final AccountType accountType,
			@Nullable final PostingSign sign,
			@Nullable final TaxSOPOType expected)
	{
		return Arguments.of(description, SAPGLJournalTaxSOPOTypeRule.Input.builder()
				.reverseCharge(reverseCharge)
				.taxSOPOType(taxSOPOType)
				.lineElementValueId(line)
				.taxDueElementValueId(due)
				.taxCreditElementValueId(credit)
				.lineAccountType(accountType)
				.postingSign(sign)
				.build(), expected);
	}

	static Stream<Arguments> cases()
	{
		final TaxSOPOType S = TaxSOPOType.SALES;
		final TaxSOPOType P = TaxSOPOType.PURCHASE;
		final PostingSign D = PostingSign.DEBIT;
		final PostingSign C = PostingSign.CREDIT;
		final SOPOType BOTH = SOPOType.BOTH;

		return Stream.of(
				row("reverse charge beats a sales tax", true, SOPOType.SALES_TAX, LINE, DUE, CREDIT, AccountType.Revenue, C, P),
				row("reverse charge, sales tax, nothing else known", true, SOPOType.SALES_TAX, null, null, null, null, null, P),
				row("reverse charge, tax for both, nothing else known", true, BOTH, null, null, null, null, null, P),
				row("sales tax", false, SOPOType.SALES_TAX, LINE, DUE, CREDIT, AccountType.Expense, D, S),
				row("sales tax, line account null", false, SOPOType.SALES_TAX, null, null, null, null, null, S),
				row("purchase tax", false, SOPOType.PURCHASE_TAX, LINE, DUE, CREDIT, AccountType.Revenue, C, P),
				row("purchase tax on the due account, credit", false, SOPOType.PURCHASE_TAX, DUE, DUE, CREDIT, AccountType.Liability, C, P),
				row("tax for both, line on the credit account, credit", false, BOTH, CREDIT, DUE, CREDIT, AccountType.Liability, C, P),
				row("tax for both, line on the due account, debit", false, BOTH, DUE, DUE, CREDIT, AccountType.Asset, D, S),
				row("tax for both, due = credit = line, liability, credit", false, BOTH, LINE, LINE, LINE, AccountType.Liability, C, S),
				row("tax for both, due = credit = line, liability, debit", false, BOTH, LINE, LINE, LINE, AccountType.Liability, D, P),
				row("tax for both, revenue account, debit", false, BOTH, LINE, DUE, CREDIT, AccountType.Revenue, D, S),
				row("tax for both, expense account, credit", false, BOTH, LINE, DUE, CREDIT, AccountType.Expense, C, P),
				row("tax for both, asset, credit", false, BOTH, LINE, DUE, CREDIT, AccountType.Asset, C, S),
				row("tax for both, asset, debit", false, BOTH, LINE, DUE, CREDIT, AccountType.Asset, D, P),
				row("tax for both, liability, credit", false, BOTH, LINE, DUE, CREDIT, AccountType.Liability, C, S),
				row("tax for both, liability, debit", false, BOTH, LINE, DUE, CREDIT, AccountType.Liability, D, P),
				row("tax for both, owner's equity, credit", false, BOTH, LINE, DUE, CREDIT, AccountType.OwnerSEquity, C, S),
				row("tax for both, owner's equity, debit", false, BOTH, LINE, DUE, CREDIT, AccountType.OwnerSEquity, D, P),
				row("tax for both, memo, credit", false, BOTH, LINE, DUE, CREDIT, AccountType.Memo, C, S),
				row("tax for both, memo, debit", false, BOTH, LINE, DUE, CREDIT, AccountType.Memo, D, P),
				row("tax for both, no tax accounts (no C_Tax_Acct row), revenue, debit", false, BOTH, LINE, null, null, AccountType.Revenue, D, S),
				row("tax for both, no tax accounts, no account type, credit", false, BOTH, LINE, null, null, null, C, S),
				row("tax for both, line account null", false, BOTH, null, DUE, CREDIT, AccountType.Revenue, C, null),
				row("tax for both, posting sign null", false, BOTH, LINE, DUE, CREDIT, AccountType.Revenue, null, null),
				row("purchase tax, line account null", false, SOPOType.PURCHASE_TAX, null, null, null, null, null, P)
		);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("cases")
	void decide(final String description, final SAPGLJournalTaxSOPOTypeRule.Input input, @Nullable final TaxSOPOType expected)
	{
		assertThat(SAPGLJournalTaxSOPOTypeRule.decide(input)).as(description).isEqualTo(expected);
	}
}
