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

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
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
	 * Single entry point so that the order of the checks is explicit (not left to the method-name order of the interceptor framework):
	 * box and day fixed first, then one Kassenbuch per day.
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE })
	public void checkOnSave(@NonNull final I_C_BankStatement record, @NonNull final ModelChangeType changeType)
	{
		if (!changeType.isNew()
				&& InterfaceWrapperHelper.isValueChanged(record, I_C_BankStatement.COLUMNNAME_StatementDate, I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID))
		{
			assertBoxAndDayFixedOnceLinesExist(record);
		}
		assertOnePerDay(record, changeType);
	}

	/**
	 * Once a Kassenbuch has lines, its cash box and its calendar day (of the {@code StatementDate} in the organization's time zone) stay fixed; the time of day may change.
	 * Applies if the old or the new cash box is a cash bank account. Checked before {@link #assertOnePerDay}.
	 *
	 * @throws AdempiereException {@link CashJournalMessages#BOX_DAY_FIXED}
	 */
	private void assertBoxAndDayFixedOnceLinesExist(@NonNull final I_C_BankStatement record)
	{
		final I_C_BankStatement old = InterfaceWrapperHelper.createOld(record, I_C_BankStatement.class);

		final BankAccountId newBankAccountId = BankAccountId.ofRepoIdOrNull(record.getC_BP_BankAccount_ID());
		final BankAccountId oldBankAccountId = BankAccountId.ofRepoIdOrNull(old.getC_BP_BankAccount_ID());
		if (!isCashBank(newBankAccountId) && !isCashBank(oldBankAccountId))
		{
			return;
		}

		final ZoneId orgZone = orgDAO.getTimeZone(OrgId.ofRepoId(record.getAD_Org_ID()));
		final boolean boxChanged = !Objects.equals(newBankAccountId, oldBankAccountId);
		final boolean dayChanged = !Objects.equals(toDay(record.getStatementDate(), orgZone), toDay(old.getStatementDate(), orgZone));
		if (!boxChanged && !dayChanged)
		{
			return; // e.g. only the time of day changed
		}

		if (bankStatementDAO.hasLines(BankStatementId.ofRepoId(record.getC_BankStatement_ID())))
		{
			throw new AdempiereException(CashJournalMessages.BOX_DAY_FIXED).markAsUserValidationError();
		}
	}

	private boolean isCashBank(@Nullable final BankAccountId bankAccountId)
	{
		return bankAccountId != null && bankAccountService.isCashBank(bankAccountId);
	}

	@Nullable
	private static LocalDate toDay(@Nullable final Timestamp statementDate, @NonNull final ZoneId zone)
	{
		return statementDate != null ? statementDate.toInstant().atZone(zone).toLocalDate() : null;
	}

	/**
	 * A cash box has at most one active (neither voided nor reversed) Kassenbuch per calendar day of its {@code StatementDate} in the organization's time zone.
	 * Checked when the Kassenbuch is created and when its {@code StatementDate} or cash box changes.
	 *
	 * @throws AdempiereException {@link CashJournalMessages#DUPLICATE_DAY}, naming the existing Kassenbuch
	 */
	private void assertOnePerDay(@NonNull final I_C_BankStatement record, @NonNull final ModelChangeType changeType)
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
