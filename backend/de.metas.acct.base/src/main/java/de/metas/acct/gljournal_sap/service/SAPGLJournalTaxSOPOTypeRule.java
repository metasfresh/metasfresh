package de.metas.acct.gljournal_sap.service;

import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.elementvalue.AccountType;
import de.metas.tax.api.SOPOType;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Decides the VAT direction ({@code SAP_GLJournalLine.TaxSOPOType}) of a journal line that has a tax.
 * <p>
 * Decision order, the first step that decides wins:
 * <ol>
 *     <li>reverse charge: {@link TaxSOPOType#PURCHASE}</li>
 *     <li>the tax is only for sales / only for purchase: {@link TaxSOPOType#SALES} / {@link TaxSOPOType#PURCHASE}</li>
 *     <li>the line account is the tax's output VAT account (sales) or input VAT account (purchase); only when both differ</li>
 *     <li>the line account type: revenue = sales, expense = purchase</li>
 *     <li>debit / credit of the line: credit = sales, debit = purchase</li>
 * </ol>
 * Without line account or without posting sign there is no decision after step 2: the result is {@code null}
 * (the tax was picked before the account or debit / credit).
 */
public final class SAPGLJournalTaxSOPOTypeRule
{
	private SAPGLJournalTaxSOPOTypeRule() {}

	@Nullable
	public static TaxSOPOType decide(@NonNull final Input input)
	{
		// 1. reverse charge
		if (input.isReverseCharge())
		{
			return TaxSOPOType.PURCHASE;
		}

		// 2. the tax itself
		switch (input.getTaxSOPOType())
		{
			case SALES_TAX:
				return TaxSOPOType.SALES;
			case PURCHASE_TAX:
				return TaxSOPOType.PURCHASE;
			default:
				break;
		}

		if (input.getLineElementValueId() == null || input.getPostingSign() == null)
		{
			return null;
		}

		// 3. the line account is one of the tax accounts
		final ElementValueId due = input.getTaxDueElementValueId();
		final ElementValueId credit = input.getTaxCreditElementValueId();
		if (due != null && credit != null && !Objects.equals(due, credit))
		{
			if (Objects.equals(input.getLineElementValueId(), due))
			{
				return TaxSOPOType.SALES;
			}
			if (Objects.equals(input.getLineElementValueId(), credit))
			{
				return TaxSOPOType.PURCHASE;
			}
		}

		// 4. the account type
		final AccountType accountType = input.getLineAccountType();
		if (accountType == AccountType.Revenue)
		{
			return TaxSOPOType.SALES;
		}
		if (accountType == AccountType.Expense)
		{
			return TaxSOPOType.PURCHASE;
		}

		// 5. debit / credit
		return input.getPostingSign().isCredit() ? TaxSOPOType.SALES : TaxSOPOType.PURCHASE;
	}

	@Value
	@Builder
	public static class Input
	{
		boolean reverseCharge;
		@NonNull SOPOType taxSOPOType;
		@Nullable ElementValueId lineElementValueId;
		@Nullable ElementValueId taxDueElementValueId;
		@Nullable ElementValueId taxCreditElementValueId;
		@Nullable AccountType lineAccountType;
		@Nullable PostingSign postingSign;
	}
}
