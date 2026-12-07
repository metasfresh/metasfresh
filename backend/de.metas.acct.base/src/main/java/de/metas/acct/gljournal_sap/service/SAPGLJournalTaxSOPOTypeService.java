package de.metas.acct.gljournal_sap.service;

import de.metas.acct.accounts.TaxAccounts;
import de.metas.acct.accounts.TaxAccountsRepository;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.acct.model.I_SAP_GLJournalLine;
import de.metas.common.util.CoalesceUtil;
import de.metas.elementvalue.AccountType;
import de.metas.elementvalue.ElementValueService;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;

/**
 * Pre-fills the VAT direction ({@code SAP_GLJournalLine.TaxSOPOType}) of a journal line that has a tax.
 * The decision itself is {@link SAPGLJournalTaxSOPOTypeRule}; this service only collects its input.
 */
@Service
@RequiredArgsConstructor
public class SAPGLJournalTaxSOPOTypeService
{
	private final ITaxBL taxBL = Services.get(ITaxBL.class);
	private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	@NonNull private final SAPGLJournalRepository glJournalRepository;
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

		return SAPGLJournalTaxSOPOTypeRule.decide(SAPGLJournalTaxSOPOTypeRule.Input.builder()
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

		// reads the saved header from the DB (not an unsaved in-memory parent)
		final AcctSchemaId acctSchemaId = glJournalRepository.getAcctSchemaId(SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID()));
		final AccountId lineAccountId = AccountId.ofRepoIdOrNull(record.getC_ValidCombination_ID());
		final String postingSignCode = record.getPostingSign();
		final PostingSign postingSign = postingSignCode != null ? PostingSign.ofCode(postingSignCode) : null;

		record.setTaxSOPOType(TaxSOPOType.toCodeOrNull(suggest(taxId, acctSchemaId, lineAccountId, postingSign)));
	}

	private ElementValueId getElementValueId(@NonNull final AccountId accountId)
	{
		return accountDAO.getById(accountId).getElementValueId();
	}
}
