package de.metas.banking.service.impl;

import com.google.common.annotations.VisibleForTesting;
import de.metas.banking.BankAccountId;
import de.metas.banking.BankStatementId;
import de.metas.banking.BankStatementLineId;
import de.metas.banking.cashjournal.CashJournalMessages;
import de.metas.banking.payment.IBankStatementPaymentBL;
import de.metas.banking.service.BankStatementCreateRequest;
import de.metas.banking.service.BankStatementLineCreateRequest;
import de.metas.banking.service.IBankStatementDAO;
import de.metas.banking.service.ICashStatementBL;
import de.metas.bpartner.BPartnerId;
import de.metas.common.util.time.SystemTime;
import de.metas.i18n.TranslatableStrings;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.payment.PaymentDirection;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BP_BankAccount;
import org.compiere.model.I_C_BankStatement;
import org.compiere.model.I_C_BankStatementLine;
import org.compiere.model.I_C_Payment;
import org.compiere.util.TimeUtil;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Properties;

public class CashStatementBL implements ICashStatementBL
{
	private final IBankStatementDAO bankStatementDAO = Services.get(IBankStatementDAO.class);
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);

	// metas: us025b
	@Override
	public void createCashStatementLine(final I_C_Payment payment)
	{
		final IBankStatementPaymentBL bankStatmentPaymentBL = Services.get(IBankStatementPaymentBL.class);

		final I_C_BankStatement bs = getCreateCashStatement(payment);
		final BankStatementId bankStatementId = BankStatementId.ofRepoId(bs.getC_BankStatement_ID());
		final LocalDate statementDate = TimeUtil.asLocalDate(bs.getStatementDate());

		final Money paymentAmt = extractPayAmt(payment);
		final PaymentDirection paymentDirection = PaymentDirection.ofReceiptFlag(payment.isReceipt());
		final Money statementAmt = paymentDirection.convertPayAmtToStatementAmt(paymentAmt);

		final BankStatementLineId bankStatementLineId = bankStatementDAO.createBankStatementLine(BankStatementLineCreateRequest.builder()
				.bankStatementId(bankStatementId)
				.orgId(OrgId.ofRepoId(bs.getAD_Org_ID()))
				//
				.bpartnerId(BPartnerId.ofRepoId(payment.getC_BPartner_ID()))
				//
				.statementLineDate(statementDate)
				//
				.statementAmt(statementAmt)
				.trxAmt(statementAmt)
				//
				.build());

		final I_C_BankStatement bankStatement = bankStatementDAO.getById(bankStatementId);
		final I_C_BankStatementLine bankStatementLine = bankStatementDAO.getLineById(bankStatementLineId);
		bankStatmentPaymentBL.linkSinglePayment(bankStatement, bankStatementLine, payment);
	}

	@Override
	public BigDecimal computeOpeningBalance(
			@NonNull final BankAccountId bankAccountId,
			@NonNull final LocalDate day,
			@NonNull final ZoneId zone,
			@Nullable final BankStatementId excludeId)
	{
		return bankStatementDAO.getLatestActiveStatementBefore(bankAccountId, day, zone, excludeId)
				.map(I_C_BankStatement::getEndingBalance)
				.orElse(BigDecimal.ZERO);
	}

	@Override
	public String getCashBoxName(@NonNull final BankAccountId bankAccountId)
	{
		final I_C_BP_BankAccount bankAccount = InterfaceWrapperHelper.load(bankAccountId, I_C_BP_BankAccount.class);
		return toCashBoxName(bankAccount.getName(), bankAccount.getAccountNo(), bankAccountId);
	}

	@VisibleForTesting
	static String toCashBoxName(@Nullable final String name, @Nullable final String accountNo, @NonNull final BankAccountId bankAccountId)
	{
		if (Check.isNotBlank(name))
		{
			return name;
		}
		if (Check.isNotBlank(accountNo))
		{
			return accountNo;
		}
		return String.valueOf(bankAccountId.getRepoId());
	}

	private static Money extractPayAmt(final I_C_Payment payment)
	{
		final CurrencyId currencyId = CurrencyId.ofRepoId(payment.getC_Currency_ID());
		return Money.of(payment.getPayAmt(), currencyId);
	}

	/**
	 * Returns the draft Kassenbuch of the payment's day (day of {@code DateTrx} in the payment organization's time zone) or creates one.
	 *
	 * @throws AdempiereException if the day's Kassenbuch is already completed
	 */
	// metas: us025b
	private I_C_BankStatement getCreateCashStatement(final I_C_Payment payment)
	{
		final Properties ctx = InterfaceWrapperHelper.getCtx(payment);
		final String trxName = InterfaceWrapperHelper.getTrxName(payment);
		final int C_BP_BankAccount_ID = payment.getC_BP_BankAccount_ID();
		final OrgId paymentOrgId = OrgId.ofRepoId(payment.getAD_Org_ID());
		final ZoneId orgZone = orgDAO.getTimeZone(paymentOrgId);
		final LocalDate day = TimeUtil.asLocalDate(payment.getDateTrx(), orgZone);

		// Get BankAccount/CashBook
		I_C_BP_BankAccount ba = InterfaceWrapperHelper.create(ctx, C_BP_BankAccount_ID, I_C_BP_BankAccount.class, trxName);
		if (ba == null || ba.getC_BP_BankAccount_ID() <= 0)
		{
			throw new AdempiereException("@NotFound@ @C_BP_BankAccount_ID@ (ID=" + C_BP_BankAccount_ID + ")");
		}
		final BankAccountId bankAccountId = BankAccountId.ofRepoId(ba.getC_BP_BankAccount_ID());

		final I_C_BankStatement existing = bankStatementDAO.getActiveStatementOfDay(bankAccountId, day, orgZone, null).orElse(null);
		if (existing != null)
		{
			if (existing.isProcessed())
			{
				throw new AdempiereException(CashJournalMessages.DAY_COMPLETED,
						existing.getDocumentNo(),
						getCashBoxName(bankAccountId),
						TranslatableStrings.date(day))
						.markAsUserValidationError();
			}
			return existing;
		}

		final LocalDate today = SystemTime.asLocalDate(orgZone);
		final I_C_BankStatement later = bankStatementDAO.getLatestActiveStatementAfterDayUpTo(bankAccountId, day, today, orgZone).orElse(null);
		if (later != null)
		{
			throw new AdempiereException(CashJournalMessages.LATER_EXISTS,
					getCashBoxName(bankAccountId),
					TranslatableStrings.date(TimeUtil.asLocalDate(later.getStatementDate(), orgZone)),
					TranslatableStrings.date(day))
					.markAsUserValidationError();
		}

		// Create Statement
		return createBankStatement(ba, day, orgZone);
	}

	private I_C_BankStatement createBankStatement(final I_C_BP_BankAccount account, final LocalDate statementDate, final ZoneId orgZone)
	{
		final OrgId orgId = OrgId.ofRepoId(account.getAD_Org_ID());
		final BankAccountId bankAccountId = BankAccountId.ofRepoId(account.getC_BP_BankAccount_ID());
		final BankStatementId bankStatementId = bankStatementDAO.createBankStatement(BankStatementCreateRequest.builder()
				.orgId(orgId)
				.orgBankAccountId(bankAccountId)
				.statementDate(statementDate)
				.name(statementDate.toString())
				.beginningBalance(computeOpeningBalance(bankAccountId, statementDate, orgZone, null))
				.build());

		return bankStatementDAO.getById(bankStatementId);
	}
}
