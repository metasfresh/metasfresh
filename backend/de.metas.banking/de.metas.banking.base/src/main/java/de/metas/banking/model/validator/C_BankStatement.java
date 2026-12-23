package de.metas.banking.model.validator;

import de.metas.banking.BankAccountId;
import de.metas.banking.BankStatementId;
import de.metas.banking.api.BankAccountService;
import de.metas.banking.cashjournal.CashJournalMessages;
import de.metas.banking.service.IBankStatementDAO;
import de.metas.banking.service.ICashStatementBL;
import de.metas.document.engine.DocStatus;
import de.metas.i18n.TranslatableStrings;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import lombok.NonNull;
import org.adempiere.ad.modelvalidator.ModelChangeType;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_BankStatement;
import org.compiere.model.ModelValidator;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Checks of a bank statement header that apply to cash journals (Kassenbuch: a bank statement of a cash bank account) only.
 */
@Interceptor(I_C_BankStatement.class)
public class C_BankStatement
{
	private final IBankStatementDAO bankStatementDAO;
	private final ICashStatementBL cashStatementBL;
	private final IOrgDAO orgDAO;
	private final BankAccountService bankAccountService;

	public C_BankStatement(
			@NonNull final IBankStatementDAO bankStatementDAO,
			@NonNull final ICashStatementBL cashStatementBL,
			@NonNull final IOrgDAO orgDAO,
			@NonNull final BankAccountService bankAccountService)
	{
		this.bankStatementDAO = bankStatementDAO;
		this.cashStatementBL = cashStatementBL;
		this.orgDAO = orgDAO;
		this.bankAccountService = bankAccountService;
	}

	/**
	 * A cash box has at most one active (neither voided nor reversed) Kassenbuch per calendar day of its {@code StatementDate} in the organization's time zone.
	 * Checked when the Kassenbuch is created and when its {@code StatementDate} or cash box changes.
	 *
	 * @throws AdempiereException {@link CashJournalMessages#DUPLICATE_DAY}, naming the existing Kassenbuch
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE })
	public void assertOnePerDay(@NonNull final I_C_BankStatement record, @NonNull final ModelChangeType changeType)
	{
		if (!changeType.isNew()
				&& !InterfaceWrapperHelper.isValueChanged(record, I_C_BankStatement.COLUMNNAME_StatementDate, I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID))
		{
			return;
		}

		final DocStatus docStatus = DocStatus.ofNullableCodeOrUnknown(record.getDocStatus());
		if (docStatus.isReversedOrVoided())
		{
			return; // an inactive journal does not occupy its day
		}

		final BankAccountId bankAccountId = BankAccountId.ofRepoIdOrNull(record.getC_BP_BankAccount_ID());
		if (bankAccountId == null || record.getStatementDate() == null || !bankAccountService.isCashBank(bankAccountId))
		{
			return;
		}

		// Serializes concurrent saves for the same cash box: the later one waits until the earlier commits, so its day check below sees that journal.
		bankAccountService.lockBankAccount(bankAccountId);

		final ZoneId orgZone = orgDAO.getTimeZone(OrgId.ofRepoId(record.getAD_Org_ID()));
		final LocalDate day = record.getStatementDate().toInstant().atZone(orgZone).toLocalDate();
		final BankStatementId ownId = BankStatementId.ofRepoIdOrNull(record.getC_BankStatement_ID());

		final Optional<org.adempiere.banking.model.I_C_BankStatement> existing = bankStatementDAO.getActiveStatementOfDay(bankAccountId, day, orgZone, ownId);
		if (existing.isPresent())
		{
			throw new AdempiereException(CashJournalMessages.DUPLICATE_DAY,
					cashStatementBL.getCashBoxName(bankAccountId),
					TranslatableStrings.date(day),
					existing.get().getDocumentNo())
					.markAsUserValidationError();
		}
	}
}
