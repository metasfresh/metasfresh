/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.cucumber.stepdefs.bankStatement;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.acct.api.AccountId;
import de.metas.acct.api.AcctSchemaId;
import de.metas.acct.api.IAccountDAO;
import de.metas.acct.api.IAcctSchemaBL;
import de.metas.acct.api.impl.ElementValueId;
import de.metas.acct.gljournal_sap.SAPGLJournalLineId;
import de.metas.banking.BankAccountId;
import de.metas.banking.BankStatementId;
import de.metas.banking.BankStatementLineId;
import de.metas.banking.model.I_C_BankStatementLine_Ref;
import de.metas.banking.payment.BankStatementLineMultiPaymentLinkRequest;
import de.metas.banking.payment.BankStatementLineMultiPaymentLinkRequest.PaymentToLink;
import de.metas.banking.payment.IBankStatementPaymentBL;
import de.metas.banking.service.IBankStatementBL;
import de.metas.banking.service.ICashStatementBL;
import de.metas.banking.service.ReconcileAsBankTransferRequest;
import de.metas.cucumber.stepdefs.C_BP_BankAccount_StepDef;
import de.metas.cucumber.stepdefs.C_BP_BankAccount_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDef;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.gljournal_sap.SAP_GLJournalLine_StepDefData;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.cucumber.stepdefs.payment.C_Payment_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.currency.Amount;
import de.metas.currency.CurrencyCode;
import de.metas.currency.ICurrencyDAO;
import de.metas.document.DocBaseType;
import de.metas.document.DocTypeQuery;
import de.metas.document.IDocTypeDAO;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.money.CurrencyId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.payment.PaymentId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.ad.expression.api.IExpressionEvaluator;
import org.adempiere.ad.expression.api.IExpressionFactory;
import org.adempiere.ad.expression.api.IStringExpression;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.assertj.core.api.SoftAssertions;
import org.compiere.model.I_AD_Column;
import org.compiere.model.I_AD_Val_Rule;
import org.compiere.model.I_C_BP_BankAccount;
import org.compiere.model.I_C_BP_BankAccount_Acct;
import org.compiere.model.I_C_Bank;
import org.compiere.model.I_C_BankStatement;
import org.compiere.model.I_C_BankStatementLine;
import org.compiere.model.I_C_ElementValue;
import org.compiere.model.I_C_Payment;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.compiere.util.Evaluatees;
import org.compiere.util.TimeUtil;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Step definitions for hand-entered cash journals ("Kassenbuch": a {@code C_BankStatement} of a cash bank account and its lines).
 *
 * <p>Statements and lines are saved through {@link InterfaceWrapperHelper#save}: the model interceptors fire, the window callouts do not.
 * Completing and voiding go through the document engine. Use {@code Wait until documents <identifier> is posted} afterwards.
 *
 * <p>Column names are written bare; an {@code OPT.} prefix is accepted too.
 *
 * <p><b>Gherkin usage example</b>:
 * <pre>{@code
 * And metasfresh contains C_BankStatement:
 *   | Identifier | C_BP_BankAccount_ID | StatementDate       | BeginningBalance |
 *   | kb         | cashAcct            | 2026-12-04T23:59:00 | 512.00           |
 * And metasfresh contains C_BankStatementLines:
 *   | Identifier | C_BankStatement_ID | StmtAmt |
 *   | kbl        | kb                 | -23.00  |
 * And the C_BankStatement kb is completed
 * }</pre>
 */
@RequiredArgsConstructor
public class CashJournal_StepDef
{
	@NonNull private final C_BankStatement_StepDefData bankStatementTable;
	@NonNull private final C_BankStatementLine_StepDefData bankStatementLineTable;
	@NonNull private final C_BP_BankAccount_StepDefData bankAccountTable;
	@NonNull private final C_BP_BankAccount_StepDef bankAccountStepDef;
	private final List<I_C_BP_BankAccount> createdBankAccounts = new ArrayList<>();
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_Invoice_StepDefData invoiceTable;
	@NonNull private final C_Payment_StepDefData paymentTable;
	@NonNull private final C_Tax_StepDefData taxTable;
	@NonNull private final C_ElementValue_StepDefData elementValueTable;
	@NonNull private final C_ElementValue_StepDef elementValueStepDef;
	@NonNull private final SAP_GLJournalLine_StepDefData glJournalLineTable;

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IAccountDAO accountDAO = Services.get(IAccountDAO.class);
	@NonNull private final IAcctSchemaBL acctSchemaBL = Services.get(IAcctSchemaBL.class);
	@NonNull private final IBankStatementBL bankStatementBL = Services.get(IBankStatementBL.class);
	@NonNull private final ICashStatementBL cashStatementBL = Services.get(ICashStatementBL.class);
	@NonNull private final IBankStatementPaymentBL bankStatementPaymentBL = Services.get(IBankStatementPaymentBL.class);
	@NonNull private final ICurrencyDAO currencyDAO = Services.get(ICurrencyDAO.class);

	//
	// Cash bank account
	//

	/**
	 * Creates a NEW cash box: a {@code C_Bank} with {@code IsCashBank=Y} and a {@code C_BP_BankAccount} of the organisation's business partner with a unique {@code AccountNo}.
	 * Unlike {@code metasfresh contains organization bank accounts} it never re-uses an existing account, so the scenario starts without any journal
	 * (a cash box has one active journal per day, and the database outlives the scenarios).
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_BP_BankAccount_StepDefData
	 */
	@Given("a new cash bank account {word} in {word} exists")
	public void createCashBankAccount(@NonNull final String identifier, @NonNull final String currencyCode)
	{
		createBankAccount(identifier, currencyCode, true);
	}

	/**
	 * As {@code a new cash bank account {word} in {word} exists}, but of a normal bank ({@code IsCashBank=N}).
	 *
	 * @cucumber.stepdef
	 */
	@Given("a new normal bank account {word} in {word} exists")
	public void createNormalBankAccount(@NonNull final String identifier, @NonNull final String currencyCode)
	{
		createBankAccount(identifier, currencyCode, false);
	}

	private void createBankAccount(@NonNull final String identifier, @NonNull final String currencyCode, final boolean isCashBank)
	{
		final I_C_Bank bank = bankAccountStepDef.createBank(isCashBank);

		final I_C_BP_BankAccount account = InterfaceWrapperHelper.newInstance(I_C_BP_BankAccount.class);
		account.setC_BPartner_ID(bankAccountStepDef.getOrgBPartnerId().getRepoId());
		account.setC_Currency_ID(currencyDAO.getByCurrencyCode(CurrencyCode.ofThreeLetterCode(currencyCode)).getId().getRepoId());
		account.setC_Bank_ID(bank.getC_Bank_ID());
		account.setAccountNo((isCashBank ? "cash-" : "bank-") + UUID.randomUUID());
		InterfaceWrapperHelper.saveRecord(account);

		createdBankAccounts.add(account);
		bankAccountTable.putOrReplace(identifier, account);
	}

	/**
	 * Deactivates the bank accounts created by {@code a new cash/normal bank account ...}: the shared step {@code metasfresh contains organization bank accounts}
	 * looks up the single active account of the organization's partner and currency, and fails when there are several.
	 */
	@After
	public void deactivateCreatedBankAccounts()
	{
		for (final I_C_BP_BankAccount account : createdBankAccounts)
		{
			account.setIsActive(false);
			InterfaceWrapperHelper.saveRecord(account);
		}
		createdBankAccounts.clear();
	}

	//
	// C_BankStatement
	//

	/**
	 * Creates drafted cash journals (document type: the default {@code DocBaseType=CMB} of {@link StepDefConstants#ORG_ID}).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias of the journal<br>
	 *   <b>C_BP_BankAccount_ID</b> — (required, identifier-ref) the cash bank account<br>
	 *   <b>StatementDate</b> — (required) ISO local date-time, interpreted in the organisation's time zone<br>
	 *   <b>BeginningBalance</b> — (optional) default 0<br>
	 *   <b>Name</b> — (optional) auto-generated when absent<br>
	 * @cucumber.depends StepDefData: C_BP_BankAccount_StepDefData, C_BankStatement_StepDefData
	 */
	@Given("metasfresh contains C_BankStatement:")
	public void createStatements(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_BankStatement record = newStatement(row);
			InterfaceWrapperHelper.save(record);
			bankStatementTable.putOrReplace(row.getAsIdentifier(), record);
		});
	}

	/**
	 * Same columns as {@code metasfresh contains C_BankStatement:}; additionally asserts that no journal of that name exists afterwards.
	 *
	 * @cucumber.stepdef
	 */
	@Given("metasfresh contains C_BankStatement expecting error code {word}:")
	public void createStatementExpectingError(@NonNull final String errorCode, @NonNull final DataTable dataTable)
	{
		createStatementExpectingError(errorCode, null, dataTable);
	}

	/**
	 * As {@code metasfresh contains C_BankStatement expecting error code {word}:}; additionally the refusal message contains the DocumentNo of the already known journal.
	 *
	 * @cucumber.stepdef
	 */
	@Given("metasfresh contains C_BankStatement expecting error code {word} naming C_BankStatement {word}:")
	public void createStatementExpectingErrorNaming(@NonNull final String errorCode, @NonNull final String namedIdentifier, @NonNull final DataTable dataTable)
	{
		createStatementExpectingError(errorCode, namedIdentifier, dataTable);
	}

	private void createStatementExpectingError(@NonNull final String errorCode, @Nullable final String namedIdentifier, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_BankStatement record = newStatement(row);
			assertRefused(errorCode, namedIdentifier, () -> InterfaceWrapperHelper.save(record));

			final int count = queryBL.createQueryBuilder(I_C_BankStatement.class)
					.addEqualsFilter(I_C_BankStatement.COLUMNNAME_Name, record.getName())
					.addEqualsFilter(I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID, record.getC_BP_BankAccount_ID())
					.create()
					.count();
			assertThat(count).as("C_BankStatement with Name=%s of C_BP_BankAccount_ID=%s after the refused save", record.getName(), record.getC_BP_BankAccount_ID()).isZero();
		});
	}

	private I_C_BankStatement newStatement(@NonNull final DataTableRow row)
	{
		final I_C_BankStatement record = newUnsavedStatement(
				row.getAsIdentifier(I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID),
				row.getAsOptionalLocalDateTime(I_C_BankStatement.COLUMNNAME_StatementDate).orElseThrow(() -> new IllegalArgumentException("Missing column StatementDate")),
				row.getAsOptionalString(I_C_BankStatement.COLUMNNAME_Name).orElseGet(() -> row.suggestValueAndName().getName()));
		record.setBeginningBalance(row.getAsOptionalBigDecimal(I_C_BankStatement.COLUMNNAME_BeginningBalance).orElse(BigDecimal.ZERO));
		return record;
	}

	/** A new, not yet saved draft journal (default CMB document type) of the known cash bank account; {@code statementDate} in the organisation's time zone. */
	I_C_BankStatement newUnsavedStatement(@NonNull final StepDefDataIdentifier bankAccountIdentifier, @NonNull final LocalDateTime statementDate, @NonNull final String name)
	{
		final OrgId orgId = StepDefConstants.ORG_ID;
		final I_C_BankStatement record = InterfaceWrapperHelper.newInstance(I_C_BankStatement.class);
		record.setAD_Org_ID(orgId.getRepoId());
		record.setC_DocType_ID(docTypeDAO.getDocTypeId(DocTypeQuery.builder()
				.docBaseType(DocBaseType.BankStatement)
				.defaultDocType(true)
				.clientAndOrgId(StepDefConstants.CLIENT_ID, orgId)
				.build()).getRepoId());
		record.setName(name);
		record.setC_BP_BankAccount_ID(bankAccountIdentifier.lookupNotNullIn(bankAccountTable).getC_BP_BankAccount_ID());
		record.setStatementDate(toTimestamp(statementDate, orgId));
		record.setBeginningBalance(BigDecimal.ZERO);
		return record;
	}

	/**
	 * Saves the already known journal again; the save is refused with the given error code.
	 *
	 * @cucumber.stepdef
	 */
	@And("^the C_BankStatement (\\S+) is saved expecting error code (\\S+)$")
	public void saveStatementExpectingError(@NonNull final String identifier, @NonNull final String errorCode)
	{
		final I_C_BankStatement record = bankStatementTable.get(identifier);
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> InterfaceWrapperHelper.save(record));
	}

	/**
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_BP_BankAccount_ID</b> — (optional, identifier-ref)<br>
	 *   <b>StatementDate</b> — (optional) ISO local date-time, organisation time zone<br>
	 *   <b>BeginningBalance</b> — (optional)<br>
	 */
	@And("the C_BankStatement {word} is updated:")
	public void updateStatement(@NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final I_C_BankStatement record = reload(bankStatementTable.get(identifier));
		applyStatementUpdate(record, DataTableRows.of(dataTable).singleRow());
		InterfaceWrapperHelper.save(record);
		bankStatementTable.putOrReplace(StepDefDataIdentifier.ofString(identifier), record);
	}

	/**
	 * Updates the known journal as {@code the C_BankStatement {word} is updated:} does and expects the save to be refused with the error code.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_BP_BankAccount_ID</b>, <b>StatementDate</b>, <b>BeginningBalance</b> — all optional, as in {@code the C_BankStatement {word} is updated:}<br>
	 * @cucumber.example
	 * <pre>{@code
	 * And the C_BankStatement kb5 is updated expecting error code CASH_JOURNAL_DUPLICATE_DAY:
	 *   | StatementDate       |
	 *   | 2026-12-04T10:00:00 |
	 * }</pre>
	 */
	@And("the C_BankStatement {word} is updated expecting error code {word}:")
	public void updateStatementExpectingError(@NonNull final String identifier, @NonNull final String errorCode, @NonNull final DataTable dataTable)
	{
		updateStatementExpectingError(identifier, errorCode, null, dataTable);
	}

	/**
	 * As {@code the C_BankStatement {word} is updated expecting error code {word}:}; additionally the refusal message contains the DocumentNo of the other, already known journal.
	 *
	 * @cucumber.stepdef
	 */
	@And("the C_BankStatement {word} is updated expecting error code {word} naming C_BankStatement {word}:")
	public void updateStatementExpectingErrorNaming(@NonNull final String identifier, @NonNull final String errorCode, @NonNull final String namedIdentifier, @NonNull final DataTable dataTable)
	{
		updateStatementExpectingError(identifier, errorCode, namedIdentifier, dataTable);
	}

	private void updateStatementExpectingError(@NonNull final String identifier, @NonNull final String errorCode, @Nullable final String namedIdentifier, @NonNull final DataTable dataTable)
	{
		final I_C_BankStatement record = reload(bankStatementTable.get(identifier));
		final DataTableRow row = DataTableRows.of(dataTable).singleRow();
		assertRefused(errorCode, namedIdentifier, () -> {
			applyStatementUpdate(record, row);
			InterfaceWrapperHelper.save(record);
		});
	}

	/** Asserts the refusal's error code and, if {@code namedIdentifier} is given, that its message contains that journal's DocumentNo. */
	private void assertRefused(@NonNull final String errorCode, @Nullable final String namedIdentifier, @NonNull final Runnable action)
	{
		if (namedIdentifier == null)
		{
			StepDefUtil.assertRefusedWithErrorCode(errorCode, action);
			return;
		}

		final String documentNo = reload(bankStatementTable.get(namedIdentifier)).getDocumentNo();
		assertThat(documentNo).as("DocumentNo of C_BankStatement %s", namedIdentifier).isNotBlank();
		assertThatThrownBy(action::run)
				.isInstanceOfSatisfying(AdempiereException.class, exception -> {
					assertThat(exception.getErrorCode()).as("ErrorCode of %s", exception).isEqualTo(errorCode);
					assertThat(exception.getMessage()).as("Message of %s", exception).contains(documentNo);
				});
	}

	private void applyStatementUpdate(@NonNull final I_C_BankStatement record, @NonNull final DataTableRow row)
	{
		row.getAsOptionalIdentifier(I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID)
				.ifPresent(id -> record.setC_BP_BankAccount_ID(id.lookupNotNullIn(bankAccountTable).getC_BP_BankAccount_ID()));
		row.getAsOptionalLocalDateTime(I_C_BankStatement.COLUMNNAME_StatementDate)
				.ifPresent(ldt -> record.setStatementDate(toTimestamp(ldt, OrgId.ofRepoId(record.getAD_Org_ID()))));
		row.getAsOptionalBigDecimal(I_C_BankStatement.COLUMNNAME_BeginningBalance).ifPresent(record::setBeginningBalance);
	}

	/**
	 * Completes or voids the known journal through the document engine.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And the C_BankStatement kb is completed
	 * }</pre>
	 */
	@And("^the C_BankStatement (\\S+) is (completed|voided)$")
	public void processStatement(@NonNull final String identifier, @NonNull final String action)
	{
		final I_C_BankStatement record = reload(bankStatementTable.get(identifier));
		final boolean isComplete = "completed".equals(action);
		documentBL.processEx(record,
				isComplete ? IDocument.ACTION_Complete : IDocument.ACTION_Void,
				isComplete ? IDocument.STATUS_Completed : IDocument.STATUS_Voided);
		bankStatementTable.putOrReplace(StepDefDataIdentifier.ofString(identifier), reload(record));
	}

	/**
	 * Completes the known journal and expects the completion to be refused with the error code.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * And the C_BankStatement kb is completed expecting error code CASH_JOURNAL_TAX_DIRECTION_ON_COMPLETE
	 * }</pre>
	 */
	@And("^the C_BankStatement (\\S+) is completed expecting error code (\\S+)$")
	public void completeStatementExpectingError(@NonNull final String identifier, @NonNull final String errorCode)
	{
		final I_C_BankStatement record = reload(bankStatementTable.get(identifier));
		StepDefUtil.assertRefusedWithErrorCode(errorCode,
				() -> documentBL.processEx(record, IDocument.ACTION_Complete, IDocument.STATUS_Completed));
	}

	//
	// C_BankStatementLine
	//

	/**
	 * Creates lines of drafted cash journals ({@code TrxAmt} := {@code StmtAmt}, currency of the journal's bank account).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required)<br>
	 *   <b>C_BankStatement_ID</b> — (required, identifier-ref)<br>
	 *   <b>StmtAmt</b> — (required)<br>
	 *   <b>C_ValidCombination_ID</b> — (optional, identifier of a {@code C_ElementValue}) resolved to the account in the primary accounting schema<br>
	 *   <b>C_Tax_ID</b>, <b>C_BPartner_ID</b>, <b>C_Invoice_ID</b> — (optional, identifier-ref)<br>
	 *   <b>Description</b> — (optional)<br>
	 *   <b>StatementLineDate</b> — (optional, local date) default: the journal's day<br>
	 * @cucumber.depends StepDefData: C_BankStatement_StepDefData, C_ElementValue_StepDefData, C_Tax_StepDefData, C_BPartner_StepDefData, C_Invoice_StepDefData
	 */
	@Given("metasfresh contains C_BankStatementLines:")
	public void createLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_BankStatement statement = reload(row.getAsIdentifier(I_C_BankStatementLine.COLUMNNAME_C_BankStatement_ID).lookupNotNullIn(bankStatementTable));
			final OrgId orgId = OrgId.ofRepoId(statement.getAD_Org_ID());
			final ZoneId zoneId = orgDAO.getTimeZone(orgId);
			final LocalDate statementDay = TimeUtil.asLocalDate(statement.getStatementDate(), zoneId);
			final I_C_BP_BankAccount bankAccount = InterfaceWrapperHelper.load(statement.getC_BP_BankAccount_ID(), I_C_BP_BankAccount.class);

			final I_C_BankStatementLine line = InterfaceWrapperHelper.newInstance(I_C_BankStatementLine.class);
			line.setAD_Org_ID(statement.getAD_Org_ID());
			line.setC_BankStatement_ID(statement.getC_BankStatement_ID());
			line.setC_Currency_ID(bankAccount.getC_Currency_ID());
			final BigDecimal stmtAmt = row.getAsBigDecimal(I_C_BankStatementLine.COLUMNNAME_StmtAmt);
			line.setStmtAmt(stmtAmt);
			line.setTrxAmt(stmtAmt);
			final Timestamp lineDate = dayStart(
					row.getAsOptionalLocalDate(I_C_BankStatementLine.COLUMNNAME_StatementLineDate).orElse(statementDay), zoneId);
			line.setStatementLineDate(lineDate);
			line.setDateAcct(lineDate);
			line.setValutaDate(lineDate);
			applyLineColumns(line, row, false);
			InterfaceWrapperHelper.save(line);
			bankStatementLineTable.putOrReplace(row.getAsIdentifier(), line);
		});
	}

	/**
	 * Changes a drafted line; a column given with an empty cell is cleared, an absent column is left as is.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>StmtAmt</b>, <b>C_ValidCombination_ID</b>, <b>C_Tax_ID</b>, <b>C_BPartner_ID</b>, <b>C_Invoice_ID</b>, <b>Description</b>, <b>StatementLineDate</b> — all optional, as in {@code metasfresh contains C_BankStatementLines:}
	 */
	@And("the C_BankStatementLine {word} is updated:")
	public void updateLine(@NonNull final String identifier, @NonNull final DataTable dataTable)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		applyLineUpdate(line, DataTableRows.of(dataTable).singleRow());
		InterfaceWrapperHelper.save(line);
		bankStatementLineTable.putOrReplace(StepDefDataIdentifier.ofString(identifier), line);
	}

	/**
	 * Updates the known line as {@code the C_BankStatementLine {word} is updated:} does and expects the save to be refused with the error code.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>StmtAmt</b>, <b>C_ValidCombination_ID</b>, <b>C_Tax_ID</b>, <b>C_BPartner_ID</b>, <b>C_Invoice_ID</b>, <b>Description</b>, <b>StatementLineDate</b> — all optional, as in {@code the C_BankStatementLine {word} is updated:}<br>
	 * @cucumber.example
	 * <pre>{@code
	 * And the C_BankStatementLine kbl is updated expecting error code CASH_JOURNAL_LINE_ACCOUNT_NOT_ALLOWED:
	 *   | C_ValidCombination_ID |
	 *   | cashAssetAccount      |
	 * }</pre>
	 */
	@And("the C_BankStatementLine {word} is updated expecting error code {word}:")
	public void updateLineExpectingError(@NonNull final String identifier, @NonNull final String errorCode, @NonNull final DataTable dataTable)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		final DataTableRow row = DataTableRows.of(dataTable).singleRow();
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> {
			applyLineUpdate(line, row);
			InterfaceWrapperHelper.save(line);
		});
	}

	//
	// Reconcile actions of the bank statement reconciliation windows
	//

	/**
	 * Reconciles the line as a bank transfer with a line of another journal, as the "reconcile as bank transfer" action does; expects it to be refused.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And C_BankStatementLine kbl is reconciled as bank transfer with C_BankStatementLine counterpartLine expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
	 * </pre>
	 */
	@When("^C_BankStatementLine (.*) is reconciled as bank transfer with C_BankStatementLine (.*) expecting error code (.*)$")
	public void reconcileAsBankTransferExpectingError(@NonNull final String identifier, @NonNull final String counterpartIdentifier, @NonNull final String errorCode)
	{
		final ReconcileAsBankTransferRequest request = bankTransferRequest(identifier, counterpartIdentifier);
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> bankStatementBL.reconcileAsBankTransfer(request));
	}

	/**
	 * Reconciles the line as a bank transfer with a line of another journal, as the "reconcile as bank transfer" action does.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And C_BankStatementLine kbl is reconciled as bank transfer with C_BankStatementLine counterpartLine
	 * </pre>
	 */
	@When("^C_BankStatementLine (\\S+) is reconciled as bank transfer with C_BankStatementLine (\\S+)$")
	public void reconcileAsBankTransfer(@NonNull final String identifier, @NonNull final String counterpartIdentifier)
	{
		bankStatementBL.reconcileAsBankTransfer(bankTransferRequest(identifier, counterpartIdentifier));
	}

	@NonNull
	private ReconcileAsBankTransferRequest bankTransferRequest(@NonNull final String identifier, @NonNull final String counterpartIdentifier)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		final I_C_BankStatementLine counterpartLine = reload(bankStatementLineTable.get(counterpartIdentifier));
		return ReconcileAsBankTransferRequest.builder()
				.bankStatementId(BankStatementId.ofRepoId(line.getC_BankStatement_ID()))
				.bankStatementLineId(BankStatementLineId.ofRepoId(line.getC_BankStatementLine_ID()))
				.counterpartBankStatementId(BankStatementId.ofRepoId(counterpartLine.getC_BankStatement_ID()))
				.counterpartBankStatementLineId(BankStatementLineId.ofRepoId(counterpartLine.getC_BankStatementLine_ID()))
				.build();
	}

	/**
	 * Reconciles the line with several completed payments (comma-separated identifiers), each for its full amount, as the "reconcile with several payments"
	 * action does; expects it to be refused.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And C_BankStatementLine kbl is reconciled with several payments payment1, payment2 expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
	 * </pre>
	 */
	@When("^C_BankStatementLine (.*) is reconciled with several payments (.*) expecting error code (.*)$")
	public void reconcileWithSeveralPaymentsExpectingError(@NonNull final String identifier, @NonNull final String paymentIdentifiers, @NonNull final String errorCode)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		final BankStatementLineMultiPaymentLinkRequest.BankStatementLineMultiPaymentLinkRequestBuilder request = BankStatementLineMultiPaymentLinkRequest.builder()
				.bankStatementLineId(BankStatementLineId.ofRepoId(line.getC_BankStatementLine_ID()));
		for (final String paymentIdentifier : paymentIdentifiers.split(","))
		{
			final I_C_Payment payment = reload(paymentTable.get(paymentIdentifier.trim()));
			final BigDecimal statementAmt = payment.isReceipt() ? payment.getPayAmt() : payment.getPayAmt().negate();
			request.paymentToLink(PaymentToLink.builder()
					.paymentId(PaymentId.ofRepoId(payment.getC_Payment_ID()))
					.statementLineAmt(Amount.of(statementAmt, currencyDAO.getCurrencyCodeById(CurrencyId.ofRepoId(payment.getC_Currency_ID()))))
					.build());
		}
		final BankStatementLineMultiPaymentLinkRequest builtRequest = request.build();
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> bankStatementPaymentBL.linkMultiPayments(builtRequest));
	}

	/**
	 * Marks the line as cleared by a line of a SAP GL journal, as the open-item handler of the GL journal does; expects it to be refused.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And C_BankStatementLine kbl is marked as cleared by SAP_GLJournalLine glLine expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
	 * </pre>
	 */
	@When("^C_BankStatementLine (.*) is marked as cleared by SAP_GLJournalLine (.*) expecting error code (.*)$")
	public void markAsClearedByGLJournalLineExpectingError(@NonNull final String identifier, @NonNull final String glJournalLineIdentifier, @NonNull final String errorCode)
	{
		final BankStatementLineId lineId = lineId(identifier);
		final SAPGLJournalLineId glJournalLineId = glJournalLineTable.getId(StepDefDataIdentifier.ofString(glJournalLineIdentifier));
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> bankStatementBL.markAsReconciledWithGLJournalLine(lineId, glJournalLineId));
	}

	/**
	 * Marks the line as cleared by a line of a SAP GL journal, as the open-item handler of the GL journal does.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And C_BankStatementLine kbl is marked as cleared by SAP_GLJournalLine glLine
	 * </pre>
	 */
	@When("^C_BankStatementLine (\\S+) is marked as cleared by SAP_GLJournalLine (\\S+)$")
	public void markAsClearedByGLJournalLine(@NonNull final String identifier, @NonNull final String glJournalLineIdentifier)
	{
		final BankStatementLineId lineId = lineId(identifier);
		final SAPGLJournalLineId glJournalLineId = glJournalLineTable.getId(StepDefDataIdentifier.ofString(glJournalLineIdentifier));
		bankStatementBL.markAsReconciledWithGLJournalLine(lineId, glJournalLineId);
	}

	@NonNull
	private BankStatementLineId lineId(@NonNull final String identifier)
	{
		return BankStatementLineId.ofRepoId(reload(bankStatementLineTable.get(identifier)).getC_BankStatementLine_ID());
	}

	/**
	 * Links the line to a payment, as the "reconcile with payment" action does; expects it to be refused.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And C_BankStatementLine kbl is linked to payment payment1 expecting error code CASH_JOURNAL_ACCOUNT_OTHER_REFERENCE
	 * </pre>
	 */
	@When("^C_BankStatementLine (.*) is linked to payment (.*) expecting error code (.*)$")
	public void linkToPaymentExpectingError(@NonNull final String identifier, @NonNull final String paymentIdentifier, @NonNull final String errorCode)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		final I_C_BankStatement statement = reload(InterfaceWrapperHelper.load(line.getC_BankStatement_ID(), I_C_BankStatement.class));
		final PaymentId paymentId = PaymentId.ofRepoId(paymentTable.get(paymentIdentifier).getC_Payment_ID());
		StepDefUtil.assertRefusedWithErrorCode(errorCode, () -> bankStatementPaymentBL.linkSinglePayment(statement, line, paymentId));
	}

	private void applyLineUpdate(@NonNull final I_C_BankStatementLine line, @NonNull final DataTableRow row)
	{
		row.getAsOptionalBigDecimal(I_C_BankStatementLine.COLUMNNAME_StmtAmt).ifPresent(amt -> {
			line.setStmtAmt(amt);
			line.setTrxAmt(amt);
		});
		final ZoneId zoneId = orgDAO.getTimeZone(OrgId.ofRepoId(line.getAD_Org_ID()));
		row.getAsOptionalLocalDate(I_C_BankStatementLine.COLUMNNAME_StatementLineDate).ifPresent(date -> {
			final Timestamp ts = dayStart(date, zoneId);
			line.setStatementLineDate(ts);
			line.setDateAcct(ts);
			line.setValutaDate(ts);
		});
		applyLineColumns(line, row, true);
	}

	/**
	 * @param clearOnEmptyCell if {@code true}, a present column with an empty cell (or the null placeholder) clears the field
	 */
	private void applyLineColumns(@NonNull final I_C_BankStatementLine line, @NonNull final DataTableRow row, final boolean clearOnEmptyCell)
	{
		final OrgId orgId = OrgId.ofRepoId(line.getAD_Org_ID());

		final Optional<StepDefDataIdentifier> account = cellIdentifier(row, I_C_BankStatementLine.COLUMNNAME_C_ValidCombination_ID, clearOnEmptyCell);
		if (account != null)
		{
			if (account.isPresent())
			{
				final AcctSchemaId acctSchemaId = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID).getId();
				final ElementValueId elementValueId = account.get().lookupNotNullIdIn(elementValueTable);
				line.setC_ValidCombination_ID(elementValueStepDef.getOrCreateAccountId(elementValueId, acctSchemaId, ClientId.ofRepoId(line.getAD_Client_ID()), orgId).getRepoId());
			}
			else
			{
				line.setC_ValidCombination_ID(0);
			}
		}

		final Optional<StepDefDataIdentifier> tax = cellIdentifier(row, I_C_BankStatementLine.COLUMNNAME_C_Tax_ID, clearOnEmptyCell);
		if (tax != null)
		{
			line.setC_Tax_ID(tax.map(id -> id.lookupNotNullIdIn(taxTable).getRepoId()).orElse(0));
		}

		final Optional<StepDefDataIdentifier> bpartner = cellIdentifier(row, I_C_BankStatementLine.COLUMNNAME_C_BPartner_ID, clearOnEmptyCell);
		if (bpartner != null)
		{
			line.setC_BPartner_ID(bpartner.map(id -> id.lookupNotNullIn(bpartnerTable).getC_BPartner_ID()).orElse(0));
		}

		final Optional<StepDefDataIdentifier> invoice = cellIdentifier(row, I_C_BankStatementLine.COLUMNNAME_C_Invoice_ID, clearOnEmptyCell);
		if (invoice != null)
		{
			line.setC_Invoice_ID(invoice.map(id -> id.lookupNotNullIn(invoiceTable).getC_Invoice_ID()).orElse(0));
		}

		final String description = cellString(row, I_C_BankStatementLine.COLUMNNAME_Description);
		if (row.asMap().containsKey(I_C_BankStatementLine.COLUMNNAME_Description) || row.asMap().containsKey("OPT." + I_C_BankStatementLine.COLUMNNAME_Description))
		{
			line.setDescription(description);
		}
	}

	/**
	 * @return {@code null} if the column is absent (or empty and {@code !clearOnEmptyCell}); an empty Optional if the cell is empty / the null placeholder ("clear"); else the identifier
	 */
	@Nullable
	private static Optional<StepDefDataIdentifier> cellIdentifier(@NonNull final DataTableRow row, @NonNull final String columnName, final boolean clearOnEmptyCell)
	{
		final String column = effectiveColumn(row, columnName);
		if (column == null)
		{
			return null;
		}
		final String value = cellString(row, columnName);
		if (value == null)
		{
			return clearOnEmptyCell ? Optional.empty() : null;
		}
		return Optional.of(StepDefDataIdentifier.ofString(value));
	}

	@Nullable
	private static String effectiveColumn(@NonNull final DataTableRow row, @NonNull final String columnName)
	{
		if (row.asMap().containsKey(columnName))
		{
			return columnName;
		}
		final String optColumn = "OPT." + columnName;
		return row.asMap().containsKey(optColumn) ? optColumn : null;
	}

	/**
	 * @return the trimmed cell value; {@code null} if the column is absent, the cell is blank or holds the null placeholder
	 */
	@Nullable
	private static String cellString(@NonNull final DataTableRow row, @NonNull final String columnName)
	{
		final String column = effectiveColumn(row, columnName);
		if (column == null)
		{
			return null;
		}
		final String value = row.asMap().get(column);
		if (value == null || value.trim().isEmpty() || DataTableUtil.isNullPlaceholder(value.trim()))
		{
			return null;
		}
		return value.trim();
	}

	//
	// Validations
	//

	/**
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required)<br>
	 *   <b>BeginningBalance</b>, <b>EndingBalance</b>, <b>StatementDifference</b>, <b>DocStatus</b> — (optional)<br>
	 *   <b>C_BP_BankAccount_ID</b> — (optional, identifier-ref)<br>
	 *   <b>StatementDate</b> — (optional) ISO local date-time or plain date, organisation time zone<br>
	 */
	@Then("validate cash journal C_BankStatement:")
	public void validateStatements(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier identifier = row.getAsIdentifier();
			final I_C_BankStatement record = reload(bankStatementTable.get(identifier));
			final SoftAssertions softly = new SoftAssertions();
			row.getAsOptionalBigDecimal(I_C_BankStatement.COLUMNNAME_BeginningBalance)
					.ifPresent(v -> softly.assertThat(record.getBeginningBalance()).as("%s BeginningBalance", identifier).isEqualByComparingTo(v));
			row.getAsOptionalBigDecimal(I_C_BankStatement.COLUMNNAME_EndingBalance)
					.ifPresent(v -> softly.assertThat(record.getEndingBalance()).as("%s EndingBalance", identifier).isEqualByComparingTo(v));
			row.getAsOptionalBigDecimal(I_C_BankStatement.COLUMNNAME_StatementDifference)
					.ifPresent(v -> softly.assertThat(record.getStatementDifference()).as("%s StatementDifference", identifier).isEqualByComparingTo(v));
			row.getAsOptionalString(I_C_BankStatement.COLUMNNAME_DocStatus)
					.ifPresent(v -> softly.assertThat(record.getDocStatus()).as("%s DocStatus", identifier).isEqualTo(v));
			row.getAsOptionalIdentifier(I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID)
					.ifPresent(id -> softly.assertThat(record.getC_BP_BankAccount_ID()).as("%s C_BP_BankAccount_ID", identifier)
							.isEqualTo(id.lookupNotNullIn(bankAccountTable).getC_BP_BankAccount_ID()));
			row.getAsOptionalString(I_C_BankStatement.COLUMNNAME_StatementDate)
					.ifPresent(v -> assertStatementDate(softly, identifier, record, v));
			softly.assertAll();
		});
	}

	/**
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required)<br>
	 *   <b>IsReconciled</b>, <b>StmtAmt</b>, <b>Description</b> — (optional)<br>
	 *   <b>C_Payment_ID</b> — (optional) identifier of the linked payment, or {@code -} for none<br>
	 *   <b>IsMultiplePaymentOrInvoice</b> — (optional)<br>
	 *   <b>Link_BankStatementLine_ID</b>, <b>ReconciledBy_SAP_GLJournalLine_ID</b> — (optional) only {@code -}: asserts that the bank transfer counterpart / the GL journal line is not set<br>
	 */
	@Then("validate cash journal C_BankStatementLines:")
	public void validateLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier identifier = row.getAsIdentifier();
			final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
			final SoftAssertions softly = new SoftAssertions();
			row.getAsOptionalBoolean(I_C_BankStatementLine.COLUMNNAME_IsReconciled)
					.ifPresent(v -> softly.assertThat(line.isReconciled()).as("%s IsReconciled", identifier).isEqualTo(v));
			row.getAsOptionalBigDecimal(I_C_BankStatementLine.COLUMNNAME_StmtAmt)
					.ifPresent(v -> softly.assertThat(line.getStmtAmt()).as("%s StmtAmt", identifier).isEqualByComparingTo(v));
			row.getAsOptionalString(I_C_BankStatementLine.COLUMNNAME_Description)
					.ifPresent(v -> softly.assertThat(line.getDescription()).as("%s Description", identifier).isEqualTo(v));
			row.getAsOptionalIdentifier(I_C_BankStatementLine.COLUMNNAME_C_Payment_ID).ifPresent(id -> {
				final int expectedPaymentId = id.isNullPlaceholder() || "-".equals(id.getAsString()) ? 0 : id.lookupNotNullIn(paymentTable).getC_Payment_ID();
				softly.assertThat(line.getC_Payment_ID()).as("%s C_Payment_ID", identifier).isEqualTo(expectedPaymentId);
			});
			row.getAsOptionalBoolean(I_C_BankStatementLine.COLUMNNAME_IsMultiplePaymentOrInvoice)
					.ifPresent(v -> softly.assertThat(line.isMultiplePaymentOrInvoice()).as("%s IsMultiplePaymentOrInvoice", identifier).isEqualTo(v));
			row.getAsOptionalString(I_C_BankStatementLine.COLUMNNAME_Link_BankStatementLine_ID).ifPresent(v -> {
				assertThat(v).as("only '-' is supported in column Link_BankStatementLine_ID").isEqualTo("-");
				softly.assertThat(line.getLink_BankStatementLine_ID()).as("%s Link_BankStatementLine_ID", identifier).isLessThanOrEqualTo(0);
			});
			row.getAsOptionalString(I_C_BankStatementLine.COLUMNNAME_ReconciledBy_SAP_GLJournalLine_ID).ifPresent(v -> {
				assertThat(v).as("only '-' is supported in column ReconciledBy_SAP_GLJournalLine_ID").isEqualTo("-");
				softly.assertThat(line.getReconciledBy_SAP_GLJournalLine_ID()).as("%s ReconciledBy_SAP_GLJournalLine_ID", identifier).isLessThanOrEqualTo(0);
				softly.assertThat(line.getReconciledBy_SAP_GLJournal_ID()).as("%s ReconciledBy_SAP_GLJournal_ID", identifier).isLessThanOrEqualTo(0);
			});
			softly.assertAll();
		});
	}

	/**
	 * Asserts that the line is reconciled and that the reconcile actions do not take it: reconciling it as bank transfer is refused with
	 * {@link IBankStatementBL#MSG_LineIsAlreadyReconciled}, which the actions use to refuse lines that are not open.
	 * The refusal comes before the counterpart is loaded, so the counterpart ids are placeholders that only differ from the line's.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then C_BankStatementLine kbl is not offered as open for reconciliation
	 * </pre>
	 */
	@Then("^C_BankStatementLine (.*) is not offered as open for reconciliation$")
	public void assertNotOpenForReconciliation(@NonNull final String identifier)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		assertThat(line.isReconciled()).as("%s IsReconciled", identifier).isTrue();

		final BankStatementId bankStatementId = BankStatementId.ofRepoId(line.getC_BankStatement_ID());
		final BankStatementLineId lineId = BankStatementLineId.ofRepoId(line.getC_BankStatementLine_ID());
		final ReconcileAsBankTransferRequest request = ReconcileAsBankTransferRequest.builder()
				.bankStatementId(bankStatementId)
				.bankStatementLineId(lineId)
				.counterpartBankStatementId(BankStatementId.ofRepoId(bankStatementId.getRepoId() + 1))
				.counterpartBankStatementLineId(BankStatementLineId.ofRepoId(lineId.getRepoId() + 1))
				.build();
		StepDefUtil.assertThrowsWithAdMessage(() -> bankStatementBL.reconcileAsBankTransfer(request), IBankStatementBL.MSG_LineIsAlreadyReconciled);
	}

	/**
	 * Asserts that the known line has no payment and that no {@code C_Payment} points at it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then no C_Payment exists for C_BankStatementLine kbl
	 * }</pre>
	 */
	@Then("^no C_Payment exists for C_BankStatementLine (\\S+)$")
	public void assertNoPayment(@NonNull final String identifier)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		assertThat(line.getC_Payment_ID()).as("C_BankStatementLine %s C_Payment_ID", identifier).isLessThanOrEqualTo(0);
		final int count = queryBL.createQueryBuilder(I_C_Payment.class)
				.addEqualsFilter(I_C_Payment.COLUMNNAME_C_BankStatementLine_ID, line.getC_BankStatementLine_ID())
				.create()
				.count();
		assertThat(count).as("C_Payment records created for C_BankStatementLine %s", identifier).isZero();
	}

	/**
	 * Asserts that the known line has no {@code C_BankStatementLine_Ref}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Then no C_BankStatementLine_Ref exists for C_BankStatementLine kbl
	 * }</pre>
	 */
	@Then("^no C_BankStatementLine_Ref exists for C_BankStatementLine (\\S+)$")
	public void assertNoLineRefs(@NonNull final String identifier)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		final int count = queryBL.createQueryBuilder(I_C_BankStatementLine_Ref.class)
				.addEqualsFilter(I_C_BankStatementLine_Ref.COLUMNNAME_C_BankStatementLine_ID, line.getC_BankStatementLine_ID())
				.create()
				.count();
		assertThat(count).as("C_BankStatementLine_Ref records of C_BankStatementLine %s", identifier).isZero();
	}

	/**
	 * Loads the one and only line of the known journal into the step data, e.g. the line that a completed cash payment created.
	 * Fails if the journal has no line or more than one.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_BankStatement_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the only line of C_BankStatement kb is loaded as kbl
	 * </pre>
	 */
	@And("^the only line of C_BankStatement (\\S+) is loaded as (\\S+)$")
	public void loadOnlyLine(@NonNull final String statementIdentifier, @NonNull final String lineIdentifier)
	{
		final I_C_BankStatement statement = reload(bankStatementTable.get(statementIdentifier));
		final List<I_C_BankStatementLine> lines = queryBL.createQueryBuilder(I_C_BankStatementLine.class)
				.addEqualsFilter(I_C_BankStatementLine.COLUMNNAME_C_BankStatement_ID, statement.getC_BankStatement_ID())
				.create()
				.list(I_C_BankStatementLine.class);
		assertThat(lines).as("lines of C_BankStatement %s", statementIdentifier).hasSize(1);
		bankStatementLineTable.putOrReplace(StepDefDataIdentifier.ofString(lineIdentifier), lines.get(0));
	}

	/**
	 * Asserts the exact set of the bank account's journals of that day (organisation time zone), voided and reversed ones left out,
	 * and loads them into the step data. The DocStatus multiset must equal the table's; identifiers are assigned per DocStatus in ascending {@code C_BankStatement_ID} order.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias to store the journal under<br>
	 *   <b>DocStatus</b> — (required) expected document status<br>
	 */
	@Then("^the cash journals of bank account (\\S+) on (\\d{4}-\\d{2}-\\d{2}) are:$")
	public void assertCashJournalsOfDay(@NonNull final String bankAccountIdentifier, @NonNull final String day, @NonNull final DataTable dataTable)
	{
		final int bankAccountId = bankAccountTable.get(bankAccountIdentifier).getC_BP_BankAccount_ID();
		final ZoneId zoneId = orgDAO.getTimeZone(StepDefConstants.ORG_ID);
		final LocalDate date = LocalDate.parse(day);
		final Timestamp from = dayStart(date, zoneId);
		final Timestamp to = dayStart(date.plusDays(1), zoneId);

		final List<I_C_BankStatement> statements = queryBL.createQueryBuilder(I_C_BankStatement.class)
				.addEqualsFilter(I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID, bankAccountId)
				.addCompareFilter(I_C_BankStatement.COLUMNNAME_StatementDate, CompareQueryFilter.Operator.GREATER_OR_EQUAL, from)
				.addCompareFilter(I_C_BankStatement.COLUMNNAME_StatementDate, CompareQueryFilter.Operator.LESS, to)
				.addNotEqualsFilter(I_C_BankStatement.COLUMNNAME_DocStatus, IDocument.STATUS_Voided)
				.addNotEqualsFilter(I_C_BankStatement.COLUMNNAME_DocStatus, IDocument.STATUS_Reversed)
				.orderBy(I_C_BankStatement.COLUMNNAME_C_BankStatement_ID)
				.create()
				.list(I_C_BankStatement.class);

		final ImmutableList<DataTableRow> rows = DataTableRows.of(dataTable).stream().collect(ImmutableList.toImmutableList());
		assertThat(statements).as("non-voided/non-reversed cash journals of bank account %s on %s", bankAccountIdentifier, day).hasSize(rows.size());
		assertThat(statements.stream().map(I_C_BankStatement::getDocStatus).collect(ImmutableList.toImmutableList()))
				.as("DocStatus of the cash journals of bank account %s on %s", bankAccountIdentifier, day)
				.containsExactlyInAnyOrderElementsOf(rows.stream().map(row -> row.getAsString(I_C_BankStatement.COLUMNNAME_DocStatus)).collect(ImmutableList.toImmutableList()));

		final Set<Integer> assigned = new HashSet<>();
		// identifiers are assigned per DocStatus: the n-th table row of a status gets the n-th journal (ascending C_BankStatement_ID) of that status
		for (final DataTableRow row : rows)
		{
			final String docStatus = row.getAsString(I_C_BankStatement.COLUMNNAME_DocStatus);
			final I_C_BankStatement statement = statements.stream()
					.filter(s -> docStatus.equals(s.getDocStatus()) && !assigned.contains(s.getC_BankStatement_ID()))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException("no journal left for " + row));
			assigned.add(statement.getC_BankStatement_ID());
			bankStatementTable.putOrReplace(row.getAsIdentifier(), statement);
		}
	}

	/**
	 * Completes the payment and expects the completion to be refused for a later Kassenbuch (gap day): the given error code, and a message that names
	 * the cash box, the day of the later Kassenbuch and the day of the payment. The days are rendered as the message renders them (current language).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_BP_BankAccount_ID</b> — (required, identifier-ref) the cash bank account whose name the message contains<br>
	 *   <b>LaterDay</b> — (required) ISO date of the later Kassenbuch named in the message<br>
	 *   <b>PaymentDay</b> — (required) ISO date of the payment named in the message<br>
	 * @cucumber.depends C_Payment_StepDefData, C_BP_BankAccount_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When the completion of the payment identified by P is refused with error code CASH_JOURNAL_LATER_EXISTS naming:
	 *   | C_BP_BankAccount_ID | LaterDay   | PaymentDay |
	 *   | cashAcct            | 2026-12-05 | 2026-12-04 |
	 * </pre>
	 */
	@When("the completion of the payment identified by {word} is refused with error code {word} naming:")
	public void completePaymentExpectingLaterExists(@NonNull final String paymentIdentifier, @NonNull final String errorCode, @NonNull final DataTable dataTable)
	{
		final DataTableRow row = DataTableRows.of(dataTable).singleRow();
		final BankAccountId bankAccountId = BankAccountId.ofRepoId(row.getAsIdentifier(I_C_BankStatement.COLUMNNAME_C_BP_BankAccount_ID).lookupNotNullIn(bankAccountTable).getC_BP_BankAccount_ID());
		final String language = Env.getADLanguageOrBaseLanguage();
		final String cashBoxName = cashStatementBL.getCashBoxName(bankAccountId);
		final String laterDay = TranslatableStrings.date(row.getAsLocalDate("LaterDay")).translate(language);
		final String paymentDay = TranslatableStrings.date(row.getAsLocalDate("PaymentDay")).translate(language);

		final I_C_Payment payment = paymentTable.get(paymentIdentifier);
		payment.setDocAction(IDocument.ACTION_Complete);
		assertThatThrownBy(() -> documentBL.processEx(payment, IDocument.ACTION_Complete, IDocument.STATUS_Completed))
				.isInstanceOfSatisfying(AdempiereException.class, exception -> {
					assertThat(exception.getErrorCode()).as("ErrorCode of %s", exception).isEqualTo(errorCode);
					assertThat(exception.getMessage()).as("Message of %s", exception).contains(cashBoxName, laterDay, paymentDay);
				});
		paymentTable.putOrReplace(paymentIdentifier, InterfaceWrapperHelper.load(payment.getC_Payment_ID(), I_C_Payment.class));
	}

	//
	// Lists of the cash journal line (validation rules of C_ValidCombination_ID and C_Tax_ID)
	//

	/**
	 * Loads the {@code C_ElementValue}s that the cash bank account's accounting-schema record uses as {@code B_Asset_Acct} / {@code B_InTransit_Acct}
	 * (primary accounting schema), so that scenarios can assert that they are not offered as the account of a line.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias to store the element value under<br>
	 *   <b>AccountConceptualName</b> — (required) {@code B_Asset_Acct} or {@code B_InTransit_Acct}<br>
	 * @cucumber.depends StepDefData: C_BP_BankAccount_StepDefData, C_ElementValue_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And load C_ElementValues of the cash accounts of C_BP_BankAccount cashAcct:
	 *   | Identifier | AccountConceptualName |
	 *   | cashAsset  | B_Asset_Acct          |
	 * </pre>
	 */
	@And("^load C_ElementValues of the cash accounts of C_BP_BankAccount (\\S+):$")
	public void loadCashAccountElementValues(@NonNull final String bankAccountIdentifier, @NonNull final DataTable dataTable)
	{
		final AcctSchemaId acctSchemaId = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID).getId();
		final I_C_BP_BankAccount_Acct bankAccountAcct = queryBL.createQueryBuilder(I_C_BP_BankAccount_Acct.class)
				.addEqualsFilter(I_C_BP_BankAccount_Acct.COLUMNNAME_C_BP_BankAccount_ID, bankAccountTable.get(bankAccountIdentifier).getC_BP_BankAccount_ID())
				.addEqualsFilter(I_C_BP_BankAccount_Acct.COLUMNNAME_C_AcctSchema_ID, acctSchemaId)
				.create()
				.firstOnlyNotNull(I_C_BP_BankAccount_Acct.class);

		DataTableRows.of(dataTable).forEach(row -> {
			final String conceptualName = row.getAsString("AccountConceptualName");
			final int combinationId;
			switch (conceptualName)
			{
				case I_C_BP_BankAccount_Acct.COLUMNNAME_B_Asset_Acct:
					combinationId = bankAccountAcct.getB_Asset_Acct();
					break;
				case I_C_BP_BankAccount_Acct.COLUMNNAME_B_InTransit_Acct:
					combinationId = bankAccountAcct.getB_InTransit_Acct();
					break;
				default:
					throw new IllegalArgumentException("AccountConceptualName must be B_Asset_Acct or B_InTransit_Acct but was " + conceptualName);
			}
			final ElementValueId elementValueId = accountDAO.getElementValueIdByAccountId(AccountId.ofRepoId(combinationId));
			elementValueTable.putOrReplace(row.getAsIdentifier(), InterfaceWrapperHelper.load(elementValueId.getRepoId(), I_C_ElementValue.class));
		});
	}

	/**
	 * Evaluates the validation rule of the line's column as the window's dropdown does and checks which of the listed records it offers.
	 * The rule's context is {@code AD_Client_ID}, {@code AD_Org_ID}, {@code C_BankStatement_ID} and {@code TrxAmt} of the line.
	 *
	 * <p>For {@code C_ValidCombination_ID} an account is offered if any of its combinations is; the combination of the account (primary accounting schema,
	 * the line's organisation) is created first if missing.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) {@code C_ElementValue} identifier for {@code C_ValidCombination_ID}, {@code C_Tax} identifier for {@code C_Tax_ID}<br>
	 *   <b>Offered</b> — (required) {@code Y} / {@code N}<br>
	 * @cucumber.depends StepDefData: C_BankStatementLine_StepDefData, C_ElementValue_StepDefData, C_Tax_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then for C_BankStatementLine kbl the validation rule of column C_Tax_ID offers:
	 *   | Identifier | Offered |
	 *   | taxP19     | Y       |
	 *   | taxS19     | N       |
	 * </pre>
	 */
	@Then("^for C_BankStatementLine (.*) the validation rule of column (C_ValidCombination_ID|C_Tax_ID) offers:$")
	public void assertValidationRuleOffers(@NonNull final String identifier, @NonNull final String columnName, @NonNull final DataTable dataTable)
	{
		final I_C_BankStatementLine line = reload(bankStatementLineTable.get(identifier));
		final boolean isAccountColumn = I_C_BankStatementLine.COLUMNNAME_C_ValidCombination_ID.equals(columnName);
		final DataTableRows rows = DataTableRows.of(dataTable);

		if (isAccountColumn)
		{
			// make sure the combination of every listed account exists, else "not offered" would be trivially true
			final AcctSchemaId acctSchemaId = acctSchemaBL.getPrimaryAcctSchema(StepDefConstants.CLIENT_ID).getId();
			rows.forEach(row -> elementValueStepDef.getOrCreateAccountId(
					row.getAsIdentifier().lookupNotNullIdIn(elementValueTable),
					acctSchemaId,
					ClientId.ofRepoId(line.getAD_Client_ID()),
					OrgId.ofRepoId(line.getAD_Org_ID())));
		}

		final I_AD_Column column = queryBL.createQueryBuilder(I_AD_Column.class)
				.addEqualsFilter(I_AD_Column.COLUMNNAME_AD_Table_ID, InterfaceWrapperHelper.getTableId(I_C_BankStatementLine.class))
				.addEqualsFilter(I_AD_Column.COLUMNNAME_ColumnName, columnName)
				.create()
				.firstOnlyNotNull(I_AD_Column.class);
		assertThat(column.getAD_Val_Rule_ID()).as("AD_Column %s of C_BankStatementLine: AD_Val_Rule_ID", columnName).isGreaterThan(0);
		final I_AD_Val_Rule valRule = InterfaceWrapperHelper.load(column.getAD_Val_Rule_ID(), I_AD_Val_Rule.class);

		final String validationSql = Services.get(IExpressionFactory.class)
				.compile(valRule.getCode(), IStringExpression.class)
				.evaluate(Evaluatees.ofMap(ImmutableMap.of(
								"AD_Client_ID", line.getAD_Client_ID(),
								"AD_Org_ID", line.getAD_Org_ID(),
								"C_BankStatement_ID", line.getC_BankStatement_ID(),
								"TrxAmt", line.getTrxAmt())),
						IExpressionEvaluator.OnVariableNotFound.Fail);

		final String selectSql = isAccountColumn
				? "SELECT DISTINCT Account_ID FROM C_ValidCombination WHERE " + validationSql
				: "SELECT C_Tax_ID FROM C_Tax WHERE " + validationSql;
		final Set<Integer> offeredIds = new HashSet<>(DB.retrieveRowsOutOfTrx(selectSql, null, rs -> rs.getInt(1)));

		final SoftAssertions softly = new SoftAssertions();
		rows.forEach(row -> {
			final StepDefDataIdentifier recordIdentifier = row.getAsIdentifier();
			final int recordId = isAccountColumn
					? recordIdentifier.lookupNotNullIdIn(elementValueTable).getRepoId()
					: recordIdentifier.lookupNotNullIdIn(taxTable).getRepoId();
			softly.assertThat(offeredIds.contains(recordId))
					.as("%s offered by the validation rule of %s of C_BankStatementLine %s (TrxAmt=%s)", recordIdentifier, columnName, identifier, line.getTrxAmt())
					.isEqualTo(row.getAsBoolean("Offered"));
		});
		softly.assertAll();
	}

	//
	// helpers
	//

	/**
	 * @param expected ISO local date-time (compared to the statement's date-time in the organisation's time zone) or plain date (compared to its date part)
	 */
	private void assertStatementDate(@NonNull final SoftAssertions softly, @NonNull final StepDefDataIdentifier identifier, @NonNull final I_C_BankStatement record, @NonNull final String expected)
	{
		final ZoneId zoneId = orgDAO.getTimeZone(OrgId.ofRepoId(record.getAD_Org_ID()));
		final String expectedTrimmed = expected.trim();
		if (expectedTrimmed.contains("T"))
		{
			softly.assertThat(record.getStatementDate().toInstant().atZone(zoneId).toLocalDateTime())
					.as("%s StatementDate", identifier).isEqualTo(LocalDateTime.parse(expectedTrimmed));
		}
		else
		{
			softly.assertThat(TimeUtil.asLocalDate(record.getStatementDate(), zoneId))
					.as("%s StatementDate", identifier).isEqualTo(LocalDate.parse(expectedTrimmed));
		}
	}

	private Timestamp toTimestamp(@NonNull final LocalDateTime localDateTime, @NonNull final OrgId orgId)
	{
		return Timestamp.from(localDateTime.atZone(orgDAO.getTimeZone(orgId)).toInstant());
	}

	private static Timestamp dayStart(@NonNull final LocalDate date, @NonNull final ZoneId zoneId)
	{
		return Timestamp.from(date.atStartOfDay(zoneId).toInstant());
	}

	private static <T> T reload(@NonNull final T record)
	{
		InterfaceWrapperHelper.refresh(record);
		return record;
	}
}
