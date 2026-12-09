package de.metas.acct.gljournal_sap.acct;

import com.google.common.collect.ImmutableList;
import de.metas.acct.Account;
import de.metas.acct.api.AcctSchema;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.doc.AcctDocContext;
import de.metas.acct.gljournal_sap.PostingSign;
import de.metas.acct.gljournal_sap.SAPGLJournal;
import de.metas.acct.gljournal_sap.SAPGLJournalCurrencyConversionCtx;
import de.metas.acct.gljournal_sap.SAPGLJournalLine;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.acct.gljournal_sap.service.SAPGLJournalCurrencyConverter;
import de.metas.acct.gljournal_sap.service.SAPGLJournalLoaderAndSaver;
import de.metas.acct.gljournal_sap.service.SAPGLJournalTaxProvider;
import de.metas.acct.model.I_SAP_GLJournal;
import de.metas.acct.vatcode.VATCodeAmountType;
import de.metas.i18n.TranslatableStrings;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.tax.api.TaxId;
import de.metas.util.Check;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.With;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.SpringContextHolder;
import org.compiere.acct.Doc;
import org.compiere.acct.DocLine;
import org.compiere.acct.Fact;
import org.compiere.acct.FactLine;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;

public class Doc_SAPGLJournal extends Doc<DocLine<?>>
{
	@NonNull private final SAPGLJournalTaxProvider glJournalTaxProvider = SpringContextHolder.instance.getBean(SAPGLJournalTaxProvider.class);
	@NonNull private final SAPGLJournalCurrencyConverter glJournalCurrencyConverter = SpringContextHolder.instance.getBean(SAPGLJournalCurrencyConverter.class);

	private SAPGLJournal glJournal;

	public Doc_SAPGLJournal(final AcctDocContext ctx)
	{
		super(ctx);
	}

	@Override
	protected void loadDocumentDetails()
	{
		final SAPGLJournalLoaderAndSaver loader = new SAPGLJournalLoaderAndSaver();

		final I_SAP_GLJournal model = getModel(I_SAP_GLJournal.class);
		loader.addToCacheAndAvoidSaving(model);

		glJournal = loader.getById(SAPGLJournalLoaderAndSaver.extractId(model));
	}

	@Override
	protected BigDecimal getBalance()
	{
		// TODO
		return BigDecimal.ZERO;
	}

	@Override
	protected List<Fact> createFacts(final AcctSchema as)
	{
		if (!AcctSchemaId.equals(as.getId(), glJournal.getAcctSchemaId()))
		{
			return ImmutableList.of();
		}

		final SAPGLJournalCurrencyConversionCtx glJournalCurrencyConversionCtx = glJournal.getConversionCtx();
		if (!CurrencyId.equals(as.getCurrencyId(), glJournalCurrencyConversionCtx.getAcctCurrencyId()))
		{
			throw new AdempiereException("The Accounting Currency is no longer the one from document")
					.appendParametersToMessage()
					.setParameter("acctSchema", as)
					.setParameter("glJournalCurrencyConversionCtx", glJournalCurrencyConversionCtx);
		}

		final Fact fact = new Fact(this, as, glJournal.getPostingType());

		// IMPORTANT: we shall not enforce trx lines strategy
		// => Fact_Acct.Counterpart_Fact_Acct_ID won't be set!
		fact.setFactTrxLinesStrategy(null);

		for (final SAPGLJournalLine line : glJournal.getLines())
		{
			if (isGrossLineToExplodeToNetAndTaxLines(line))
			{
				createFactsForLine_ExplodeGrossLineToNetAndTaxAmt(fact, line);
			}
			else
			{
				createFactsForLine_Standard(fact, line);
			}
		}

		createCurrencyExchangeGainLoss(fact);

		return ImmutableList.of(fact);
	}

	private void updateFactLineFrom(final FactLine factLine, final SAPGLJournalLine from)
	{
		factLine.setLine_ID(from.getIdNotNull().getRepoId());
		factLine.setAD_Org_ID(from.getOrgId());
		factLine.setBPartnerId(from.getBpartnerId());
		factLine.setFromDimension(from.getDimension().fallbackTo(glJournal.getDimension()));
		factLine.setDescription(from.getDescription()); // use from description
	}

	private boolean isGrossLineToExplodeToNetAndTaxLines(@NonNull final SAPGLJournalLine taxBaseLine)
	{
		return taxBaseLine.isExplodeToNetAndTaxLines()
				&& taxBaseLine.isBaseTaxLine()
				// Check if user already generated a GL Journal tax line.
				// In that case we won't automatically generate accounting transactions for tax
				// because those accounting transactions will be created when booking the GL Journal tax line:
				&& !glJournal.isTaxLineGeneratedForBaseLine(taxBaseLine);
	}

	private void createFactsForLine_Standard(@NonNull final Fact fact, @NonNull final SAPGLJournalLine line)
	{
		final SAPGLJournalCurrencyConversionCtx glJournalCurrencyConversionCtx = glJournal.getConversionCtx();

		final PostingSign postingSign = line.getPostingSign();

		final FactLine factLine = fact.createLine()
				.setAccount(line.getAccount())
				.setAmtSource(postingSign, line.getAmount().assertCurrencyId(glJournalCurrencyConversionCtx.getCurrencyId()))
				.setAmtAcct(postingSign, line.getAmountAcct())
				.openItemKey(line.getOpenItemTrxInfo())
				.alsoAddZeroLine()
				.buildAndAdd();

		if (factLine == null)
		{
			return;
		}

		updateFactLineFrom(factLine, line);

		if (line.isTaxLine())
		{
			final TaxSOPOType taxSOPOType = line.getTaxSOPOType();
			if (taxSOPOType == null)
			{
				throw newPostingException().setDetailMessage(TranslatableStrings.adMessage(SAPGLJournal.MSG_TaxSOPOTypeMissing, glJournalTaxProvider.describeLine(line)));
			}
			factLine.setTaxIdAndUpdateVatCode(line.getTaxId(), taxSOPOType.isSales(), VATCodeAmountType.Tax);
		}
	}

	private void createFactsForLine_ExplodeGrossLineToNetAndTaxAmt(@NonNull final Fact fact, @NonNull final SAPGLJournalLine grossLine)
	{
		final TaxId taxId = Check.assumeNotNull(grossLine.getTaxId(), "gross line shall have the tax set: {}", grossLine);
		final boolean isReverseCharge = glJournalTaxProvider.isReverseCharge(taxId);

		final Money netAmt;
		final Money taxAmt;
		if (!isReverseCharge)
		{
			final Money grossAmt = grossLine.getAmount();
			taxAmt = glJournalTaxProvider.calculateTaxAmt(grossAmt, taxId, true);
			netAmt = grossAmt.subtract(taxAmt);
		}
		else
		{
			netAmt = grossLine.getAmount();
			taxAmt = glJournalTaxProvider.calculateTaxAmt(netAmt, taxId, false);
		}

		final NetAndTaxAmounts netAndTax = NetAndTaxAmounts.builder()
				.grossLine(grossLine)
				.taxId(taxId)
				.isReverseCharge(isReverseCharge)
				.netAmt(netAmt)
				.netAmtAcct(glJournalCurrencyConverter.convertToAcctCurrency(netAmt, glJournal.getConversionCtx()))
				.taxAmt(taxAmt)
				.taxAmtAcct(glJournalCurrencyConverter.convertToAcctCurrency(taxAmt, glJournal.getConversionCtx()))
				.build();

		final TaxSOPOType taxSOPOType = grossLine.getTaxSOPOType();
		if (taxSOPOType == null)
		{
			// a line without a stored VAT direction (an old line) posts by debit / credit, with the purchase VAT code
			createLegs_withoutTaxSOPOType(fact, netAndTax);
		}
		else if (!isReverseCharge)
		{
			createLegs_byTaxSOPOType(fact, netAndTax, taxSOPOType);
		}
		else
		{
			createLegs_reverseCharge_byTaxSOPOType(fact, netAndTax, taxSOPOType);
		}
	}

	private void createLegs_withoutTaxSOPOType(@NonNull final Fact fact, @NonNull final NetAndTaxAmounts netAndTax)
	{
		final SAPGLJournalLine grossLine = netAndTax.getGrossLine();
		final TaxId taxId = netAndTax.getTaxId();
		final PostingSign postingSign = grossLine.getPostingSign();

		createLeg(fact, grossLine, netAndTax.netLeg(grossLine.getAccount()).withTaxId(taxId));
		createTaxLeg_withoutTaxSOPOType(fact, netAndTax, postingSign);

		if (netAndTax.isReverseCharge())
		{
			createTaxLeg_withoutTaxSOPOType(fact, netAndTax, postingSign.reverse());
		}
	}

	private void createTaxLeg_withoutTaxSOPOType(@NonNull final Fact fact, @NonNull final NetAndTaxAmounts netAndTax, @NonNull final PostingSign postingSign)
	{
		final TaxId taxId = netAndTax.getTaxId();
		final Account taxAccount = glJournalTaxProvider.getTaxAccount(taxId, fact.getAcctSchemaId(), postingSign);
		createLeg(fact, netAndTax.getGrossLine(), netAndTax.taxLeg(taxAccount, postingSign).withTaxId(taxId));
	}

	private void createLegs_byTaxSOPOType(@NonNull final Fact fact, @NonNull final NetAndTaxAmounts netAndTax, @NonNull final TaxSOPOType taxSOPOType)
	{
		final Account taxAccount = glJournalTaxProvider.getTaxAccount(netAndTax.getTaxId(), fact.getAcctSchemaId(), taxSOPOType);

		createNetLeg(fact, netAndTax, taxSOPOType);
		createTaxLeg(fact, netAndTax, netAndTax.taxLeg(taxAccount, netAndTax.getGrossLine().getPostingSign()), taxSOPOType);
	}

	/**
	 * The input VAT leg keeps the line's posting sign on the input VAT account; the output VAT leg is on the output VAT account with the reversed sign.
	 */
	private void createLegs_reverseCharge_byTaxSOPOType(@NonNull final Fact fact, @NonNull final NetAndTaxAmounts netAndTax, @NonNull final TaxSOPOType taxSOPOType)
	{
		final TaxId taxId = netAndTax.getTaxId();
		final AcctSchemaId acctSchemaId = fact.getAcctSchemaId();
		final PostingSign postingSign = netAndTax.getGrossLine().getPostingSign();

		createNetLeg(fact, netAndTax, taxSOPOType);

		final Account inputVatAccount = glJournalTaxProvider.getTaxAccount(taxId, acctSchemaId, TaxSOPOType.PURCHASE);
		createTaxLeg(fact, netAndTax, netAndTax.taxLeg(inputVatAccount, postingSign), taxSOPOType);

		final Account outputVatAccount = glJournalTaxProvider.getTaxAccount(taxId, acctSchemaId, TaxSOPOType.SALES);
		createTaxLeg(fact, netAndTax, netAndTax.taxLeg(outputVatAccount, postingSign.reverse()), TaxSOPOType.SALES);
	}

	private void createNetLeg(@NonNull final Fact fact, @NonNull final NetAndTaxAmounts netAndTax, @NonNull final TaxSOPOType taxSOPOType)
	{
		final SAPGLJournalLine grossLine = netAndTax.getGrossLine();
		createLeg(fact, grossLine, netAndTax.netLeg(grossLine.getAccount()))
				.setTaxIdAndUpdateVatCode(netAndTax.getTaxId(), taxSOPOType.isSales(), VATCodeAmountType.Net);
	}

	private void createTaxLeg(
			@NonNull final Fact fact,
			@NonNull final NetAndTaxAmounts netAndTax,
			@NonNull final Leg taxLeg,
			@NonNull final TaxSOPOType vatCodeTaxSOPOType)
	{
		createLeg(fact, netAndTax.getGrossLine(), taxLeg)
				.setTaxIdAndUpdateVatCode(netAndTax.getTaxId(), vatCodeTaxSOPOType.isSales(), VATCodeAmountType.Tax);
	}

	@NonNull
	private FactLine createLeg(@NonNull final Fact fact, @NonNull final SAPGLJournalLine grossLine, @NonNull final Leg leg)
	{
		final FactLine factLine = fact.createLine()
				.setAccount(leg.getAccount())
				.setAmtSource(leg.getPostingSign(), leg.getAmt())
				.setAmtAcct(leg.getPostingSign(), leg.getAmtAcct())
				.setC_Tax_ID(leg.getTaxId())
				.alsoAddZeroLine()
				.buildAndAddNotNull();
		updateFactLineFrom(factLine, grossLine);
		return factLine;
	}

	/**
	 * A gross line split into its net and tax amounts (in the journal currency and in the accounting currency), computed once.
	 */
	@Value
	@Builder
	private static class NetAndTaxAmounts
	{
		@NonNull SAPGLJournalLine grossLine;
		@NonNull TaxId taxId;
		boolean isReverseCharge;
		@NonNull Money netAmt;
		@NonNull Money netAmtAcct;
		@NonNull Money taxAmt;
		@NonNull Money taxAmtAcct;

		Leg netLeg(@NonNull final Account account)
		{
			return Leg.builder().account(account).postingSign(grossLine.getPostingSign()).amt(netAmt).amtAcct(netAmtAcct).build();
		}

		Leg taxLeg(@NonNull final Account account, @NonNull final PostingSign postingSign)
		{
			return Leg.builder().account(account).postingSign(postingSign).amt(taxAmt).amtAcct(taxAmtAcct).build();
		}
	}

	/**
	 * One fact line to book: account, side and amounts; {@code taxId} only for lines that carry no VAT direction.
	 */
	@Value
	@Builder
	@With
	private static class Leg
	{
		@NonNull Account account;
		@NonNull PostingSign postingSign;
		@NonNull Money amt;
		@NonNull Money amtAcct;
		@Nullable TaxId taxId;
	}

	private void createCurrencyExchangeGainLoss(@NonNull final Fact fact)
	{
		//
		// Make sure source amounts are balanced
		fact.balanceSource();
		if (!fact.isSourceBalanced())
		{
			throw newPostingException()
					.setDetailMessage("Source amounts shall be balanced in order to calculate currency conversion gain/loss")
					.setFact(fact);
		}

		final Money acctBalance = fact.getAcctBalance().toMoney();
		if (acctBalance.isZero())
		{
			return;
		}

		final PostingSign postingSign;
		final Account account;
		final Money amt;
		if (acctBalance.signum() > 0)
		{
			postingSign = PostingSign.CREDIT;
			account = fact.getAcctSchema().getDefaultAccounts().getRealizedGainAcct();
			amt = acctBalance;
		}
		else // acctBalance < 0
		{
			postingSign = PostingSign.DEBIT;
			account = fact.getAcctSchema().getDefaultAccounts().getRealizedLossAcct();
			amt = acctBalance.negate();
		}

		final FactLine factLine = fact.createLine()
				.setAccount(account)
				.setAmtSource(postingSign, amt)
				.setAmtAcct(postingSign, amt)
				.alsoAddZeroLine()
				.buildAndAddNotNull();

		factLine.setFromDimension(glJournal.getDimension());
	}
}
