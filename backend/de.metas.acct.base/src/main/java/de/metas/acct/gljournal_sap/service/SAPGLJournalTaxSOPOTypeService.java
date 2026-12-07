package de.metas.acct.gljournal_sap.service;

import com.google.common.annotations.VisibleForTesting;
import de.metas.acct.accounts.TaxAccounts;
import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.common.util.CoalesceUtil;
import de.metas.elementvalue.AccountType;
import de.metas.elementvalue.ElementValueService;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.model.InterfaceWrapperHelper;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Pre-fills the VAT direction ({@code SAP_GLJournalLine.TaxSOPOType}) of a journal line that has a tax.
 * The decision order is documented on {@link #decide(DecisionInput)}.
 */
@Service
@RequiredArgsConstructor
public class SAPGLJournalTaxSOPOTypeService
{
	private final ITaxBL taxBL = Services.get(ITaxBL.class);
	private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	@NonNull private final TaxAccountsRepository taxAccountsRepository;
	@NonNull private final ElementValueService elementValueService;

	/**
	 * @return the suggested VAT direction, or {@code null} when it cannot be decided yet (no account or no posting sign)
	 */
	@Nullable
	public TaxSOPOType suggest(
			@NonNull final TaxId taxId,
			@NonNull final AcctSchemaId acctSchemaId,
			@Nullable final AccountId lineAccountId,
			@Nullable final PostingSign postingSign)
	{
		final Tax tax = taxBL.getTaxById(taxId);

		final ElementValueId lineElementValueId = lineAccountId != null ? getElementValueId(lineAccountId) : null;
		final AccountType lineAccountType = lineElementValueId != null ? elementValueService.getById(lineElementValueId).getAccountType() : null;

		// no C_Tax_Acct row for this tax and accounting schema: the tax accounts do not take part in the decision
		final TaxAccounts taxAccounts = taxAccountsRepository.getAccountsIfExists(taxId, acctSchemaId).orElse(null);
		final ElementValueId taxDueElementValueId = taxAccounts != null ? getElementValueId(taxAccounts.getT_Due_Acct().getAccountId()) : null;
		final ElementValueId taxCreditElementValueId = taxAccounts != null ? getElementValueId(taxAccounts.getT_Credit_Acct().getAccountId()) : null;

		return decide(DecisionInput.builder()
				.reverseCharge(tax.isReverseCharge())
				.taxSOPOType(CoalesceUtil.coalesceNotNull(tax.getSopoType(), SOPOType.BOTH))
				.lineElementValueId(lineElementValueId)
				.taxDueElementValueId(taxDueElementValueId)
				.taxCreditElementValueId(taxCreditElementValueId)
				.lineAccountType(lineAccountType)
				.postingSign(postingSign)
				.build());
	}

	/**
	 * Sets {@code TaxSOPOType} on the record: empty without tax, else the suggestion (which may be empty).
	 * Does nothing for a generated tax line ({@code Parent_ID} set): it keeps the value copied from its base line.
	 */
	public void updateTaxSOPOType(@NonNull final I_SAP_GLJournalLine record)
	{
		if (record.getParent_ID() > 0)
		{
			return;
		}

		final TaxId taxId = TaxId.ofRepoIdOrNull(record.getC_Tax_ID());
		if (taxId == null)
		{
			record.setTaxSOPOType(null);
			return;
		}

		// NOTE: calling model getter because we expect to be fetched from webui Document
		final I_SAP_GLJournal glJournal = InterfaceWrapperHelper.create(record, de.metas.acct.gljournal_sap.model.I_SAP_GLJournalLine.class).getSAP_GLJournal();
		final AcctSchemaId acctSchemaId = AcctSchemaId.ofRepoId(glJournal.getC_AcctSchema_ID());
		final AccountId lineAccountId = AccountId.ofRepoIdOrNull(record.getC_ValidCombination_ID());
		final String postingSignCode = record.getPostingSign();
		final PostingSign postingSign = postingSignCode != null ? PostingSign.ofCode(postingSignCode) : null;

		record.setTaxSOPOType(TaxSOPOType.toCodeOrNull(suggest(taxId, acctSchemaId, lineAccountId, postingSign)));
	}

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
	@VisibleForTesting
	@Nullable
	static TaxSOPOType decide(@NonNull final DecisionInput input)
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

	private ElementValueId getElementValueId(@NonNull final AccountId accountId)
	{
		return accountDAO.getById(accountId).getElementValueId();
	}

	@Value
	@Builder
	@VisibleForTesting
	static class DecisionInput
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
