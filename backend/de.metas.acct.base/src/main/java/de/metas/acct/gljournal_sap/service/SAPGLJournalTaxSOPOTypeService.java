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
import de.metas.elementvalue.AccountType;
import de.metas.elementvalue.ElementValueService;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;

/**
 * Pre-fills the VAT direction ({@code SAP_GLJournalLine.TaxSOPOType}) of a journal line that has a tax.
 * The decision itself is {@link SAPGLJournalTaxSOPOTypeRule}; this service only collects its input.
 */
@Service
public class SAPGLJournalTaxSOPOTypeService
{
	private final ITaxBL taxBL = Services.get(ITaxBL.class);
	private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	private final SAPGLJournalRepository glJournalRepository;
	private final TaxAccountsRepository taxAccountsRepository;
	private final ElementValueService elementValueService;

	public SAPGLJournalTaxSOPOTypeService(
			@NonNull final SAPGLJournalRepository glJournalRepository,
			@NonNull final TaxAccountsRepository taxAccountsRepository,
			@NonNull final ElementValueService elementValueService)
	{
		this.glJournalRepository = glJournalRepository;
		this.taxAccountsRepository = taxAccountsRepository;
		this.elementValueService = elementValueService;
	}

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

		ElementValueId taxDueElementValueId = null;
		ElementValueId taxCreditElementValueId = null;
		try
		{
			final TaxAccounts taxAccounts = taxAccountsRepository.getAccounts(taxId, acctSchemaId);
			taxDueElementValueId = getElementValueId(taxAccounts.getT_Due_Acct().getAccountId());
			taxCreditElementValueId = getElementValueId(taxAccounts.getT_Credit_Acct().getAccountId());
		}
		catch (final AdempiereException ex)
		{
			// no C_Tax_Acct row for this tax and accounting schema: the tax accounts cannot take part in the decision
		}

		final SOPOType taxSOPOType = tax.getSopoType();
		return SAPGLJournalTaxSOPOTypeRule.decide(SAPGLJournalTaxSOPOTypeRule.Input.builder()
				.reverseCharge(tax.isReverseCharge())
				.taxSOPOType(taxSOPOType != null ? taxSOPOType : SOPOType.BOTH)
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
