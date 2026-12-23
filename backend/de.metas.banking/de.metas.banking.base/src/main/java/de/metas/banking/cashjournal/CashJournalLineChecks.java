package de.metas.banking.cashjournal;

import com.google.common.collect.ImmutableSet;
import de.metas.acct.gljournal_sap.TaxSOPOType;
import de.metas.banking.service.IBankStatementBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.tax.api.ITaxBL;
import de.metas.tax.api.SOPOType;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BankStatementLine;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * Save checks on the account (Konto) and tax (Steuer) of a cash journal line.
 * Spring-free: the services are passed in, see {@link #newInstance()}.
 */
public class CashJournalLineChecks
{
	private static final ImmutableSet<String> COLUMNS_DECIDING_TAX_DIRECTION = ImmutableSet.of(
			I_C_BankStatementLine.COLUMNNAME_C_ValidCombination_ID,
			I_C_BankStatementLine.COLUMNNAME_C_Tax_ID,
			I_C_BankStatementLine.COLUMNNAME_TrxAmt,
			I_C_BankStatementLine.COLUMNNAME_StmtAmt);

	private final IBankStatementBL bankStatementBL;
	private final ITaxBL taxBL;

	public CashJournalLineChecks(@NonNull final IBankStatementBL bankStatementBL, @NonNull final ITaxBL taxBL)
	{
		this.bankStatementBL = bankStatementBL;
		this.taxBL = taxBL;
	}

	public static CashJournalLineChecks newInstance()
	{
		return new CashJournalLineChecks(Services.get(IBankStatementBL.class), Services.get(ITaxBL.class));
	}

	/**
	 * @return {@link TaxSOPOType#PURCHASE} for an outgoing (negative) amount, {@link TaxSOPOType#SALES} for an incoming one, empty for zero
	 */
	public static Optional<TaxSOPOType> directionOf(@Nullable final BigDecimal trxAmt)
	{
		if (trxAmt == null || trxAmt.signum() == 0)
		{
			return Optional.empty();
		}
		return Optional.of(trxAmt.signum() < 0 ? TaxSOPOType.PURCHASE : TaxSOPOType.SALES);
	}

	/**
	 * @return {@code true} if a tax of the given type may be used for a line of the given direction; a tax for both directions fits always
	 */
	public static boolean isTaxFitting(@NonNull final SOPOType taxSopoType, @NonNull final TaxSOPOType direction)
	{
		switch (taxSopoType)
		{
			case BOTH:
				return true;
			case PURCHASE_TAX:
				return direction.isPurchase();
			case SALES_TAX:
				return direction.isSales();
			default:
				throw new AdempiereException("Unsupported " + SOPOType.class.getSimpleName() + ": " + taxSopoType);
		}
	}

	public void assertValidOnSave(@NonNull final I_C_BankStatementLine line, final boolean isNew)
	{
		final boolean hasAccount = line.getC_ValidCombination_ID() > 0;
		final boolean hasTax = line.getC_Tax_ID() > 0;

		if (!hasAccount && !hasTax
				&& !InterfaceWrapperHelper.isValueChanged(line, I_C_BankStatementLine.COLUMNNAME_C_ValidCombination_ID)
				&& !InterfaceWrapperHelper.isValueChanged(line, I_C_BankStatementLine.COLUMNNAME_C_Tax_ID))
		{
			return; // ordinary line: nothing to check, and no cash journal lookup
		}

		if (!bankStatementBL.isCashJournal(line))
		{
			throw new AdempiereException(CashJournalMessages.ACCOUNT_TAX_NOT_CASH).markAsUserValidationError();
		}

		if (hasTax && !hasAccount)
		{
			throw new AdempiereException(CashJournalMessages.TAX_WITHOUT_ACCOUNT).markAsUserValidationError();
		}

		if (hasAccount && hasOtherReference(line))
		{
			throw new AdempiereException(CashJournalMessages.ACCOUNT_WITH_OTHER_REFERENCE).markAsUserValidationError();
		}

		if (hasTax && (isNew || InterfaceWrapperHelper.isValueChanged(line, COLUMNS_DECIDING_TAX_DIRECTION)))
		{
			assertTaxFitsDirection(line);
		}
	}

	private void assertTaxFitsDirection(final I_C_BankStatementLine line)
	{
		final TaxSOPOType direction = directionOf(line.getTrxAmt()).orElse(null);
		if (direction == null)
		{
			return; // zero amount: no direction yet
		}

		final Tax tax = taxBL.getTaxById(TaxId.ofRepoId(line.getC_Tax_ID()));
		final SOPOType taxSopoType = tax.getSopoType() != null ? tax.getSopoType() : SOPOType.BOTH; // X_C_Tax default
		if (!isTaxFitting(taxSopoType, direction))
		{
			throw new AdempiereException(
					CashJournalMessages.TAX_DIRECTION_MISMATCH,
					tax.getName(),
					TranslatableStrings.adMessage(direction.isSales() ? CashJournalMessages.DIRECTION_SALES : CashJournalMessages.DIRECTION_PURCHASE))
					.markAsUserValidationError();
		}
	}

	/**
	 * {@code IsMultiplePayment} is not checked: its column default is {@code Y}, so every hand-entered line carries it.
	 * A line that really has several payments also has {@code IsMultiplePaymentOrInvoice} (both are set together).
	 */
	private static boolean hasOtherReference(final I_C_BankStatementLine line)
	{
		return line.getC_Invoice_ID() > 0
				|| line.getC_Payment_ID() > 0
				|| line.getC_BPartner_ID() > 0
				|| line.isMultiplePaymentOrInvoice()
				|| line.getLink_BankStatementLine_ID() > 0
				|| line.getC_BP_BankAccountTo_ID() > 0
				|| line.getReconciledBy_SAP_GLJournal_ID() > 0
				|| line.getReconciledBy_SAP_GLJournalLine_ID() > 0;
	}
}
