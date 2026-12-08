package de.metas.acct.gljournal_sap.service;

import com.google.common.annotations.VisibleForTesting;
import de.metas.acct.accounts.TaxAccounts;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.SAPGLJournal;
import de.metas.acct.gljournal_sap.SAPGLJournalId;
import de.metas.acct.gljournal_sap.SAPGLJournalLine;
import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.acct.gljournal_sap.model.I_SAP_GLJournalLine;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.open_items.FAOpenItemTrxInfo;
import de.metas.acct.open_items.FAOpenItemsService;
import de.metas.common.util.CoalesceUtil;
import de.metas.document.engine.DocStatus;
import de.metas.elementvalue.AccountType;
import de.metas.elementvalue.ElementValueService;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.util.Check;
import de.metas.util.lang.SeqNo;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class SAPGLJournalService
{
	@NonNull private final SAPGLJournalRepository glJournalRepository;
	@Getter @NonNull private final SAPGLJournalCurrencyConverter currencyConverter;
	@Getter @NonNull private final SAPGLJournalTaxProvider taxProvider;
	@NonNull private final ElementValueService elementValueService;
	@NonNull private final FAOpenItemsService faOpenItemsService;

	/**
	 * @return the line number and the account of the line
	 */
	@NonNull
	public String describeLine(@NonNull final SAPGLJournalLine line) {return taxProvider.describeLine(line);}

	@NonNull
	public SAPGLJournal getById(@NonNull final SAPGLJournalId id) {return glJournalRepository.getById(id);}

	public SeqNo getNextSeqNo(@NonNull final SAPGLJournalId glJournalId)
	{
		return glJournalRepository.getNextSeqNo(glJournalId);
	}

	public void updateTotalsFromLines(@NonNull final SAPGLJournalId glJournalId)
	{
		updateById(glJournalId, SAPGLJournal::updateTotals);
	}

	public void updateWhileSaving(@NonNull final I_SAP_GLJournal record, @NonNull final Consumer<SAPGLJournal> consumer)
	{
		glJournalRepository.updateWhileSaving(record, consumer);
	}

	public void updateById(@NonNull final SAPGLJournalId glJournalId, @NonNull final Consumer<SAPGLJournal> consumer)
	{
		glJournalRepository.updateById(glJournalId, consumer);
	}

	@NonNull
	public SAPGLJournalLineId createLine(@NonNull final SAPGLJournalLineCreateRequest request, @NonNull final SAPGLJournalId id)
	{
		final SAPGLJournalLineCreateRequest requestEffective = prepareBeforeCreate(request, id);
		final Supplier<SAPGLJournalLineId> lineIdSupplier = glJournalRepository.updateById(
				id,
				glJournal -> {return glJournal.addLine(requestEffective, currencyConverter);}
		);

		final SAPGLJournalLineId lineId = lineIdSupplier.get();
		if (lineId == null)
		{
			// shall not happen
			throw new AdempiereException("Failed creating line for " + request);
		}

		return lineId;
	}

	private SAPGLJournalLineCreateRequest prepareBeforeCreate(
			final @NonNull SAPGLJournalLineCreateRequest requestParam,
			final @NonNull SAPGLJournalId id)
	{
		SAPGLJournalLineCreateRequest requestEff = requestParam;
		if (requestEff.getOpenItemTrxInfo() == null)
		{
			final SAPGLJournalLineId lineId;
			if (requestEff.getAlreadyReservedId() == null)
			{
				lineId = glJournalRepository.acquireLineId(id);
				requestEff = requestEff.withAlreadyReservedId(lineId);
			}
			else
			{
				lineId = requestEff.getAlreadyReservedId();
				Check.assumeEquals(lineId.getGlJournalId(), id, "Reserved line ID and SAP_GLJournalLine_ID shall match: {}, {}", id, lineId);
			}

			final AccountId accountId = requestEff.getAccount().getAccountId();
			final FAOpenItemTrxInfo openItemTrxInfo = computeTrxInfo(accountId, lineId).orElse(null);
			requestEff = requestEff.withOpenItemTrxInfo(openItemTrxInfo);
		}

		return requestEff;
	}

	public void createLines(@NonNull final List<SAPGLJournalLineCreateRequest> requests, @NonNull final SAPGLJournalId id)
	{
		if (requests.isEmpty())
		{
			return;
		}

		glJournalRepository.updateById(id, glJournal -> {
			glJournal.addLines(requests, currencyConverter);
		});
	}

	public void regenerateTaxLines(final SAPGLJournalId glJournalId)
	{
		updateById(glJournalId, glJournal -> glJournal.regenerateTaxLines(taxProvider, currencyConverter));
	}

	public AcctSchemaId getAcctSchemaId(@NonNull final SAPGLJournalId glJournalId)
	{
		return glJournalRepository.getAcctSchemaId(glJournalId);
	}

	public DocStatus getDocStatus(final SAPGLJournalId glJournalId)
	{
		return glJournalRepository.getDocStatus(glJournalId);
	}

	@NonNull
	public SAPGLJournal reverse(@NonNull final SAPGLJournalReverseRequest reverseJournalRequest)
	{
		final SAPGLJournal journalToBeReversed = glJournalRepository.getById(reverseJournalRequest.getSourceJournalId());

		final SAPGLJournal reversal = glJournalRepository.create(journalToBeReversed.getReversal(reverseJournalRequest.getDateDoc()),
				currencyConverter);

		glJournalRepository.save(journalToBeReversed.withDocStatus(DocStatus.Reversed));

		return reversal;
	}

	@NonNull
	public SAPGLJournal copy(@NonNull final SAPGLJournalCopyRequest copyRequest)
	{
		final SAPGLJournal journalToBeCopied = glJournalRepository.getById(copyRequest.getSourceJournalId());
		final SAPGLJournalCreateRequest createRequest = SAPGLJournalCreateRequest.of(journalToBeCopied,
																					 copyRequest.getDateDoc(),
																					 copyRequest.getNegateAmounts());

		return glJournalRepository.create(createRequest, currencyConverter);
	}

	public void updateTrxInfo(final I_SAP_GLJournalLine glJournalLine)
	{
		final FAOpenItemTrxInfo openItemTrxInfo;
		final AccountId accountId = AccountId.ofRepoIdOrNull(glJournalLine.getC_ValidCombination_ID());
		if (accountId != null)
		{
			final SAPGLJournalId glJournalId = SAPGLJournalId.ofRepoId(glJournalLine.getSAP_GLJournal_ID());
			final SAPGLJournalLineId lineId;
			if (glJournalLine.getSAP_GLJournalLine_ID() <= 0)
			{
				lineId = glJournalRepository.acquireLineId(glJournalId);
				glJournalLine.setSAP_GLJournalLine_ID(lineId.getRepoId());
			}
			else
			{
				lineId = SAPGLJournalLineId.ofRepoId(glJournalId, glJournalLine.getSAP_GLJournalLine_ID());
			}

			openItemTrxInfo = computeTrxInfo(accountId, lineId).orElse(null);
		}
		else
		{
			openItemTrxInfo = null;
		}

		SAPGLJournalLoaderAndSaver.updateRecordFromOpenItemTrxInfo(glJournalLine, openItemTrxInfo);
	}

	private Optional<FAOpenItemTrxInfo> computeTrxInfo(
			@NonNull final AccountId accountId,
			@NonNull final SAPGLJournalLineId sapGLJournalLineId)
	{
		return Optional.empty();
	}

	public void fireAfterComplete(final I_SAP_GLJournal record)
	{
		final SAPGLJournal glJournal = glJournalRepository.getByRecord(record);
		faOpenItemsService.fireGLJournalCompleted(glJournal);
	}

	public void fireAfterReactivate(final I_SAP_GLJournal record)
	{
		final SAPGLJournal glJournal = glJournalRepository.getByRecord(record);
		faOpenItemsService.fireGLJournalReactivated(glJournal);
	}

	/**
	 * @return the suggested VAT direction, or {@code null} when it cannot be decided yet (no account or no posting sign)
	 */
	@VisibleForTesting
	@Nullable
	TaxSOPOType suggest(
			@NonNull final TaxId taxId,
			@NonNull final AcctSchemaId acctSchemaId,
			@Nullable final AccountId lineAccountId,
			@Nullable final PostingSign postingSign)
	{
		final Tax tax = taxProvider.getTax(taxId);

		final ElementValueId lineElementValueId = lineAccountId != null ? taxProvider.getElementValueId(lineAccountId) : null;
		final AccountType lineAccountType = lineElementValueId != null ? elementValueService.getById(lineElementValueId).getAccountType() : null;

		// no C_Tax_Acct row for this tax and accounting schema: the tax accounts do not take part in the decision
		final TaxAccounts taxAccounts = taxProvider.getTaxAccountsIfExists(taxId, acctSchemaId).orElse(null);
		final ElementValueId taxDueElementValueId = taxAccounts != null ? taxProvider.getElementValueId(taxAccounts.getT_Due_Acct().getAccountId()) : null;
		final ElementValueId taxCreditElementValueId = taxAccounts != null ? taxProvider.getElementValueId(taxAccounts.getT_Credit_Acct().getAccountId()) : null;

		return decide(DecisionContext.builder()
				.isReverseCharge(tax.isReverseCharge())
				.taxSOPOType(CoalesceUtil.coalesceNotNull(tax.getSopoType(), SOPOType.BOTH))
				.lineElementValueId(lineElementValueId)
				.taxDueElementValueId(taxDueElementValueId)
				.taxCreditElementValueId(taxCreditElementValueId)
				.lineAccountType(lineAccountType)
				.postingSign(postingSign)
				.build());
	}

	/**
	 * Same as {@link #updateTaxSOPOType(I_SAP_GLJournalLine, AcctSchemaId)} with the accounting schema of the line's journal,
	 * which is loaded only when the line needs it.
	 */
	public void updateTaxSOPOType(@NonNull final I_SAP_GLJournalLine record)
	{
		updateTaxSOPOType(record, () -> getAcctSchemaId(SAPGLJournalId.ofRepoId(record.getSAP_GLJournal_ID())));
	}

	/**
	 * Calls {@link #updateTaxSOPOType(I_SAP_GLJournalLine)} only when the record has no {@code TaxSOPOType} yet:
	 * a value that is already set (copied, entered by the user or set by the callout) stays.
	 */
	public void updateTaxSOPOTypeIfEmpty(@NonNull final I_SAP_GLJournalLine record)
	{
		if (record.getTaxSOPOType() == null)
		{
			updateTaxSOPOType(record);
		}
	}

	/**
	 * Sets {@code TaxSOPOType} on the record: empty without tax, else the suggestion (which may be empty).
	 * Does nothing for a generated tax line ({@code Parent_ID} set): it keeps the value copied from its base line.
	 */
	public void updateTaxSOPOType(@NonNull final I_SAP_GLJournalLine record, @NonNull final AcctSchemaId acctSchemaId)
	{
		updateTaxSOPOType(record, () -> acctSchemaId);
	}

	private void updateTaxSOPOType(@NonNull final I_SAP_GLJournalLine record, @NonNull final Supplier<AcctSchemaId> acctSchemaIdSupplier)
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

		final AccountId lineAccountId = AccountId.ofRepoIdOrNull(record.getC_ValidCombination_ID());
		final String postingSignCode = record.getPostingSign();
		final PostingSign postingSign = postingSignCode != null ? PostingSign.ofCode(postingSignCode) : null;

		record.setTaxSOPOType(TaxSOPOType.toCodeOrNull(suggest(taxId, acctSchemaIdSupplier.get(), lineAccountId, postingSign)));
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
	static TaxSOPOType decide(@NonNull final DecisionContext context)
	{
		// 1. reverse charge
		if (context.isReverseCharge())
		{
			return TaxSOPOType.PURCHASE;
		}

		// 2. the tax itself
		switch (context.getTaxSOPOType())
		{
			case SALES_TAX:
				return TaxSOPOType.SALES;
			case PURCHASE_TAX:
				return TaxSOPOType.PURCHASE;
			default:
				break;
		}

		if (context.getLineElementValueId() == null || context.getPostingSign() == null)
		{
			return null;
		}

		// 3. the line account is one of the tax accounts
		final ElementValueId due = context.getTaxDueElementValueId();
		final ElementValueId credit = context.getTaxCreditElementValueId();
		if (due != null && credit != null && !Objects.equals(due, credit))
		{
			if (Objects.equals(context.getLineElementValueId(), due))
			{
				return TaxSOPOType.SALES;
			}
			if (Objects.equals(context.getLineElementValueId(), credit))
			{
				return TaxSOPOType.PURCHASE;
			}
		}

		// 4. the account type
		final AccountType accountType = context.getLineAccountType();
		if (accountType != null && accountType.isRevenue())
		{
			return TaxSOPOType.SALES;
		}
		if (accountType != null && accountType.isExpense())
		{
			return TaxSOPOType.PURCHASE;
		}

		// 5. debit / credit
		return context.getPostingSign().isCredit() ? TaxSOPOType.SALES : TaxSOPOType.PURCHASE;
	}

	@Value
	@Builder
	@VisibleForTesting
	static class DecisionContext
	{
		boolean isReverseCharge;
		@NonNull SOPOType taxSOPOType;
		@Nullable ElementValueId lineElementValueId;
		@Nullable ElementValueId taxDueElementValueId;
		@Nullable ElementValueId taxCreditElementValueId;
		@Nullable AccountType lineAccountType;
		@Nullable PostingSign postingSign;
	}
}
