/*
 * #%L
 * de.metas.banking.base
 * %%
 * Copyright (C) 2020 metas GmbH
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

package de.metas.banking.impexp;

import com.google.common.base.MoreObjects;
import com.google.common.collect.ImmutableList;
import de.metas.adempiere.model.I_C_Invoice;
import de.metas.banking.BankAccountId;
import de.metas.banking.BankStatementId;
import de.metas.banking.service.BankStatementCreateRequest;
import de.metas.banking.service.BankStatementPrepayOrderResolver;
import de.metas.banking.service.IBankStatementDAO;
import de.metas.bpartner.BPartnerId;
import de.metas.business.BusinessTestHelper;
import de.metas.currency.CurrencyCode;
import de.metas.currency.CurrencyPrecision;
import de.metas.currency.impl.PlainCurrencyDAO;
import de.metas.document.engine.DocStatus;
import de.metas.impexp.ActualImportRecordsResult;
import de.metas.impexp.ImportRecordsAsyncExecutor;
import de.metas.impexp.MockedImportRecordsAsyncExecutor;
import de.metas.impexp.format.ImportTableDescriptor;
import de.metas.impexp.format.ImportTableDescriptorRepository;
import de.metas.impexp.processing.DBFunctions;
import de.metas.impexp.processing.DBFunctionsRepository;
import de.metas.impexp.processing.ImportBatchCursor;
import de.metas.impexp.processing.ImportDataDeleteRequest;
import de.metas.impexp.processing.ImportRecordsSelection;
import de.metas.impexp.processing.ImportSource;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.paymentbonus.PaymentBonusCreditMemoService;
import de.metas.invoice.paymentbonus.PaymentBonusDeduction;
import de.metas.invoice.paymentbonus.PaymentBonusDeductionLine;
import de.metas.invoice.paymentbonus.PaymentBonusOnPaymentService;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.organization.OrgId;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.tax.api.Tax;
import de.metas.tax.api.TaxCategoryId;
import de.metas.tax.api.TaxId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BP_BankAccount;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BankStatementLine;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_I_BankStatement;
import org.compiere.model.X_C_DocType;
import org.compiere.model.X_I_BankStatement;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.compiere.util.Trace;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@ExtendWith(AdempiereTestWatcher.class)
public class BankStatementImportProcessTest
{
	private final IBankStatementDAO bankStatementDAO = Services.get(IBankStatementDAO.class);

	private CurrencyId euroCurrencyId;
	private BankAccountId euroOrgBankAccountId;

	@BeforeEach
	public void beforeEach()
	{
		AdempiereTestHelper.get().init();

		setupDBFunctionsRepository();
		setupImportTableDescriptorRepository();
		SpringContextHolder.registerJUnitBean(ImportRecordsAsyncExecutor.class, new MockedImportRecordsAsyncExecutor());
		BankStatementPrepayOrderResolver.newInstanceForUnitTesting();

		euroCurrencyId = PlainCurrencyDAO.createCurrencyId(CurrencyCode.EUR);
		euroOrgBankAccountId = createOrgBankAccount(euroCurrencyId);
	}

	private void setupDBFunctionsRepository()
	{
		SpringContextHolder.registerJUnitBean(DBFunctionsRepository.class, new DBFunctionsRepository()
		{
			@Override
			public DBFunctions retrieveByTableName(@NonNull final String tableName)
			{
				return DBFunctions.builder().tableName(tableName).build();
			}
		});
	}

	private void setupImportTableDescriptorRepository()
	{
		final ImportTableDescriptor importTableDescriptor = ImportTableDescriptor.builder()
				.tableName(I_I_BankStatement.Table_Name)
				.keyColumnName(I_I_BankStatement.COLUMNNAME_I_BankStatement_ID)
				.build();

		SpringContextHolder.registerJUnitBean(ImportTableDescriptorRepository.class, new ImportTableDescriptorRepository()
		{
			public ImportTableDescriptor getByTableId(final @NonNull AdTableId adTableId)
			{
				return importTableDescriptor;
			}

			@Override
			public ImportTableDescriptor getByTableName(final @NonNull String tableName)
			{
				return importTableDescriptor;
			}
		});
	}

	private BankAccountId createOrgBankAccount(final CurrencyId currencyId)
	{
		final I_C_BPartner metasfreshBPartner = BusinessTestHelper.createBPartner("metasfresh");
		final I_C_BP_BankAccount metasfreshBankAccount = BusinessTestHelper.createBpBankAccount(
				BPartnerId.ofRepoId(metasfreshBPartner.getC_BPartner_ID()),
				currencyId,
				"IBAN");
		return BankAccountId.ofRepoId(metasfreshBankAccount.getC_BP_BankAccount_ID());
	}

	@Builder(builderMethodName = "record", builderClassName = "RecordBuilder")
	private I_I_BankStatement createRecordToImport(
			@Nullable final BankStatementId bankStatementId,
			@Nullable final CurrencyId currencyId,
			@Nullable final String trxAmt,
			@Nullable final String statementLineDate,
			@Nullable final String valutaDate,
			@Nullable final String lineDescription,
			@Nullable final String amtFormat,
			@Nullable final String debitOrCreditIndicator,
			@Nullable final String debitOrCreditAmt,
			@Nullable final String debitStmtAmt,
			@Nullable final String creditStmtAmt,
			@Nullable final String invoiceDocumentNo,
			@Nullable final BPartnerId bpartnerId)
	{
		final I_I_BankStatement record = newInstance(I_I_BankStatement.class);
		record.setC_BankStatement_ID(bankStatementId != null ? bankStatementId.getRepoId() : -1);
		record.setInvoiceDocumentNo(invoiceDocumentNo);
		record.setC_BPartner_ID(BPartnerId.toRepoId(bpartnerId));

		record.setC_Currency_ID(CurrencyId.toRepoId(currencyId));
		record.setStmtAmt(amtOrNull(trxAmt));
		record.setTrxAmt(amtOrNull(trxAmt));
		record.setLineDescription(lineDescription);
		record.setAmtFormat(amtFormat);
		record.setDebitOrCreditIndicator(debitOrCreditIndicator);
		record.setDebitOrCreditAmt(amtOrNull(debitOrCreditAmt));
		record.setDebitStmtAmt(amtOrNull(debitStmtAmt));
		record.setCreditStmtAmt(amtOrNull(creditStmtAmt));

		if (statementLineDate != null)
		{
			record.setStatementLineDate(TimeUtil.asTimestamp(LocalDate.parse(statementLineDate)));
		}

		if (valutaDate != null)
		{
			record.setValutaDate(TimeUtil.asTimestamp(LocalDate.parse(valutaDate)));
		}

		saveRecord(record);
		return record;
	}

	@SuppressWarnings("ConstantConditions")
	@Nullable
	BigDecimal amtOrNull(@Nullable final String amt)
	{
		if (Check.isNotBlank(amt))
		{
			return new BigDecimal(amt);
		}
		return null;
	}

	private void importRecords(final I_I_BankStatement... importRecords)
	{
		final BankStatementImportProcess importProcess = new BankStatementImportProcess()
		{
			@Override
			protected void updateAndValidateImportRecordsImpl()
			{
				System.out.println("updateAndValidateImportRecordsImpl() does nothing when running in unit test mode"
						+ "\n\t call trace: " + Trace.toOneLineStackTraceString());
			}

			@Override
			protected ImportSource<I_I_BankStatement> createInputSource()
			{
				return newImportSource(importRecords);
			}
		};

		importProcess.setCtx(Env.getCtx());
		importProcess.run();
	}

	private ImportSource<I_I_BankStatement> newImportSource(final I_I_BankStatement... importRecords)
	{
		final ImmutableList<I_I_BankStatement> importRecordsList = ImmutableList.copyOf(importRecords);
		return new ImportSource<I_I_BankStatement>()
		{
			@Override
			public String toString()
			{
				return MoreObjects.toStringHelper("ImportSource")
						.addValue(importRecordsList)
						.toString();
			}

			@Override
			public String getTableName() {return I_I_BankStatement.Table_Name;}

			@Override
			public String getKeyColumnName() {return I_I_BankStatement.COLUMNNAME_I_BankStatement_ID;}

			@Override
			public boolean isEmpty() {return importRecordsList.isEmpty();}

			@Override
			public PInstanceId getMainSelectionId() {return null;}

			@Override
			public ImportRecordsSelection getSelection() {throw new UnsupportedOperationException("not yet implemented");}

			@Override
			public int deleteImportedRecordsOfMainSelection()
			{
				return 0;
			}

			@Override
			public int deleteImportRecords(@NonNull final ImportDataDeleteRequest request) {return 0;}

			@Override
			public void clearErrorsForMainSelection()
			{
				System.out.println("clearErrorsForMainSelection() does nothing when running in unit test mode"
						+ "\n\t call trace: " + Trace.toOneLineStackTraceString());
			}

			@Override
			public void resetStandardColumns()
			{
				System.out.println("resetStandardColumns() does nothing when running in unit test mode"
						+ "\n\t call trace: " + Trace.toOneLineStackTraceString());
			}

			@Override
			public Iterator<I_I_BankStatement> retrieveRecordsToImport()
			{
				return importRecordsList.iterator();
			}

			@Override
			public void runSQLAfterRowImport(final I_I_BankStatement importRecord) {}

			@Override
			public void runSQLAfterAllImport() {}

			@Override
			public ActualImportRecordsResult.Error markAsError(@NonNull final Set<Integer> importRecordIds, @NonNull final Throwable exception)
			{
				throw AdempiereException.wrapIfNeeded(exception)
						.setParameter("importRecordIds", importRecordIds)
						.appendParametersToMessage();
			}

			// a single-pass import uses none of the batch methods

			@Override
			public Optional<ImportBatchCursor> getBatchEndCursor() {throw new UnsupportedOperationException();}

			@Override
			public Set<Integer> getBatchRecordIds() {throw new UnsupportedOperationException();}

			@Override
			public int countOpenRecordsInBatchSelection() {throw new UnsupportedOperationException();}

			@Override
			public Set<Integer> retrieveOpenRecordIdsInBatchSelection() {throw new UnsupportedOperationException();}

			@Override
			public int countImportedRecordsInBatchSelection() {throw new UnsupportedOperationException();}

			@Override
			public int countErrorRecordsInMainSelection() {throw new UnsupportedOperationException();}

			@Override
			public int countOpenRecordsInMainSelection() {throw new UnsupportedOperationException();}

			@Override
			public void markNotImportedRecordsOfBatchAsError(@NonNull final Throwable exception) {throw new UnsupportedOperationException();}

			@Override
			public PInstanceId createSelectionOfNotImportedRecordsInMainSelection() {throw new UnsupportedOperationException();}

			@Override
			public void runSQLAfterAllImportForMainSelection() {throw new UnsupportedOperationException();}
		};
	}

	@Test
	void importToExistingBankStatement()
	{
		final BankStatementId bankStatementId = bankStatementDAO.createBankStatement(BankStatementCreateRequest.builder()
				.orgId(OrgId.ANY)
				.orgBankAccountId(euroOrgBankAccountId)
				.name("Bank Statement 1")
				.statementDate(LocalDate.parse("2020-03-22"))
				.build());

		final RecordBuilder recordBuilder = record()
				.bankStatementId(bankStatementId)
				.statementLineDate("2020-03-22")
				.currencyId(euroCurrencyId);

		importRecords(
				recordBuilder.trxAmt("100").lineDescription("description for line 1").build(),
				recordBuilder.trxAmt("33.33").lineDescription("description for line 2").build());

		final List<I_C_BankStatementLine> lines = bankStatementDAO.getLinesByBankStatementId(bankStatementId);
		assertThat(lines).hasSize(2);

		//
		// Line 1
		{
			assertThat(lines.get(0).getC_Currency_ID()).isEqualByComparingTo(euroCurrencyId.getRepoId());
			assertThat(TimeUtil.asLocalDate(lines.get(0).getStatementLineDate())).isEqualTo("2020-03-22");
			assertThat(TimeUtil.asLocalDate(lines.get(0).getValutaDate())).isEqualTo("2020-03-22");
			assertThat(TimeUtil.asLocalDate(lines.get(0).getDateAcct())).isEqualTo("2020-03-22");
			//
			assertThat(lines.get(0).getStmtAmt()).isEqualByComparingTo("100");
			assertThat(lines.get(0).getTrxAmt()).isEqualByComparingTo("100");
			assertThat(lines.get(0).getDescription()).isEqualTo("description for line 1");
		}

		//
		// Line 2
		{
			assertThat(lines.get(1).getC_Currency_ID()).isEqualByComparingTo(euroCurrencyId.getRepoId());
			assertThat(TimeUtil.asLocalDate(lines.get(1).getStatementLineDate())).isEqualTo("2020-03-22");
			assertThat(TimeUtil.asLocalDate(lines.get(1).getValutaDate())).isEqualTo("2020-03-22");
			assertThat(TimeUtil.asLocalDate(lines.get(1).getDateAcct())).isEqualTo("2020-03-22");
			//
			assertThat(lines.get(1).getStmtAmt()).isEqualByComparingTo("33.33");
			assertThat(lines.get(1).getTrxAmt()).isEqualByComparingTo("33.33");
			assertThat(lines.get(1).getDescription()).isEqualTo("description for line 2");
		}
	}

	@Nested
	class LineReferencingAnInvoiceWithAPaymentBonus
	{
		private static final String NET_BONUS = "2.60";

		private PaymentBonusDeduction deduction(@NonNull final InvoiceId invoiceId)
		{
			return PaymentBonusDeduction.builder()
					.orgId(OrgId.ANY)
					.invoiceId(invoiceId)
					.customerId(BPartnerId.ofRepoId(1))
					.currencyId(euroCurrencyId)
					.precision(CurrencyPrecision.TWO)
					.line(PaymentBonusDeductionLine.builder()
							.bonusProductId(ProductId.ofRepoId(1))
							.tax(Tax.builder()
									.taxId(TaxId.ofRepoId(1))
									.name("7 %")
									.orgId(OrgId.ANY)
									.validFrom(TimeUtil.asTimestamp(LocalDate.parse("2020-01-01")))
									.taxCategoryId(TaxCategoryId.ofRepoId(1))
									.rate(new BigDecimal("7"))
									.isTaxExempt(false)
									.requiresTaxCertificate(false)
									.seqNo(10)
									.build())
							.netAmt(Money.of(new BigDecimal(NET_BONUS), euroCurrencyId))
							.build())
					.build();
		}

		private I_C_Invoice createSalesInvoice(@NonNull final String documentNo, @NonNull final BPartnerId customerId)
		{
			final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
			invoice.setAD_Org_ID(OrgId.ANY.getRepoId());
			invoice.setDocumentNo(documentNo);
			invoice.setC_BPartner_ID(customerId.getRepoId());
			invoice.setDocStatus(DocStatus.Completed.getCode());
			invoice.setIsSOTrx(true);
			invoice.setIsPaid(false);
			invoice.setIsFinancial(true);
			saveRecord(invoice);
			return invoice;
		}

		@Test
		void theLineIsLinkedToTheInvoice_butItsAmountsAreNotUpdatedFromTheInvoice()
		{
			final BPartnerId customerId = BPartnerId.ofRepoId(BusinessTestHelper.createBPartner("customer").getC_BPartner_ID());
			final I_C_Invoice invoice = createSalesInvoice("100", customerId);
			final InvoiceId invoiceId = InvoiceId.ofRepoId(invoice.getC_Invoice_ID());
			SpringContextHolder.registerJUnitBean(new PaymentBonusOnPaymentService(Optional.of(id -> Optional.of(deduction(id))), new PaymentBonusCreditMemoService()));

			final BankStatementId bankStatementId = bankStatementDAO.createBankStatement(BankStatementCreateRequest.builder()
					.orgId(OrgId.ANY)
					.orgBankAccountId(euroOrgBankAccountId)
					.name("Bank Statement 1")
					.statementDate(LocalDate.parse("2020-03-22"))
					.build());

			importRecords(record()
					.bankStatementId(bankStatementId)
					.statementLineDate("2020-03-22")
					.currencyId(euroCurrencyId)
					.trxAmt("163.72")
					.invoiceDocumentNo("100")
					.build());

			final List<I_C_BankStatementLine> lines = bankStatementDAO.getLinesByBankStatementId(bankStatementId);
			assertThat(lines).hasSize(1);
			final I_C_BankStatementLine line = lines.get(0);
			assertThat(line.getC_Invoice_ID()).as("C_Invoice_ID").isEqualTo(invoiceId.getRepoId());
			assertThat(line.getC_BPartner_ID()).as("C_BPartner_ID").isEqualTo(customerId.getRepoId());
			assertThat(line.isUpdateAmountsFromInvoice()).as("IsUpdateAmountsFromInvoice: the amounts are coming from the bank").isFalse();
			assertThat(line.getTrxAmt()).as("TrxAmt").isEqualByComparingTo("163.72");
		}

		@Test
		void aLineWithoutAReferencedInvoice_keepsUpdatingItsAmountsFromTheInvoiceTheUserPicksLater()
		{
			createSalesInvoice("100", BPartnerId.ofRepoId(BusinessTestHelper.createBPartner("customer").getC_BPartner_ID()));
			SpringContextHolder.registerJUnitBean(new PaymentBonusOnPaymentService(Optional.of(id -> Optional.of(deduction(id))), new PaymentBonusCreditMemoService()));

			final BankStatementId bankStatementId = bankStatementDAO.createBankStatement(BankStatementCreateRequest.builder()
					.orgId(OrgId.ANY)
					.orgBankAccountId(euroOrgBankAccountId)
					.name("Bank Statement 1")
					.statementDate(LocalDate.parse("2020-03-22"))
					.build());

			importRecords(record()
					.bankStatementId(bankStatementId)
					.statementLineDate("2020-03-22")
					.currencyId(euroCurrencyId)
					.trxAmt("163.72")
					.invoiceDocumentNo("999") // no such invoice
					.build());

			final List<I_C_BankStatementLine> lines = bankStatementDAO.getLinesByBankStatementId(bankStatementId);
			assertThat(lines).hasSize(1);
			assertThat(lines.get(0).getC_Invoice_ID()).as("C_Invoice_ID").isLessThanOrEqualTo(0);
			assertThat(lines.get(0).isUpdateAmountsFromInvoice()).as("IsUpdateAmountsFromInvoice").isTrue();
		}
	}

	@Nested
	class LineReferencingAWaitingPrepayOrder
	{
		private BankStatementId bankStatementId;
		private BPartnerId customerId;

		@BeforeEach
		void beforeEach()
		{
			bankStatementId = bankStatementDAO.createBankStatement(BankStatementCreateRequest.builder()
					.orgId(OrgId.ANY)
					.orgBankAccountId(euroOrgBankAccountId)
					.name("Bank Statement 1")
					.statementDate(LocalDate.parse("2020-03-22"))
					.build());
			customerId = BPartnerId.ofRepoId(BusinessTestHelper.createBPartner("customer").getC_BPartner_ID());
		}

		private I_C_Order createPrepayOrder(@NonNull final String documentNo, @NonNull final String grandTotal)
		{
			final I_C_DocType docType = newInstance(I_C_DocType.class);
			docType.setDocBaseType(X_C_DocType.DOCBASETYPE_SalesOrder);
			docType.setDocSubType(X_C_DocType.DOCSUBTYPE_PrepayOrder);
			saveRecord(docType);

			final I_C_Order order = newInstance(I_C_Order.class);
			order.setAD_Org_ID(OrgId.ANY.getRepoId());
			order.setDocumentNo(documentNo);
			order.setC_DocType_ID(docType.getC_DocType_ID());
			order.setC_DocTypeTarget_ID(docType.getC_DocType_ID());
			order.setIsSOTrx(true);
			order.setDocStatus(DocStatus.WaitingPayment.getCode());
			order.setC_BPartner_ID(customerId.getRepoId());
			order.setBill_BPartner_ID(customerId.getRepoId());
			order.setC_Currency_ID(euroCurrencyId.getRepoId());
			order.setGrandTotal(new BigDecimal(grandTotal));
			saveRecord(order);
			return order;
		}

		private I_C_BankStatementLine importSingleLine(@NonNull final String trxAmt, @NonNull final String text)
		{
			return importSingleLine(trxAmt, text, null);
		}

		private I_C_BankStatementLine importSingleLine(@NonNull final String trxAmt, @NonNull final String text, @Nullable final BPartnerId importedBPartnerId)
		{
			importRecords(record()
					.bankStatementId(bankStatementId)
					.statementLineDate("2020-03-22")
					.currencyId(euroCurrencyId)
					.trxAmt(trxAmt)
					.lineDescription(text)
					.bpartnerId(importedBPartnerId)
					.build());
			final List<I_C_BankStatementLine> lines = bankStatementDAO.getLinesByBankStatementId(bankStatementId);
			assertThat(lines).hasSize(1);
			return lines.get(0);
		}

		@Test
		void theLineGetsTheOrderAndItsPartner_ifTheTextNamesTheOrderAndTheAmountIsTheOrdersTotal()
		{
			final I_C_Order order = createPrepayOrder("1000123", "250.00");

			final I_C_BankStatementLine line = importSingleLine("250.00", "1000123");

			assertThat(line.getC_Order_ID()).as("C_Order_ID").isEqualTo(order.getC_Order_ID());
			assertThat(line.getC_BPartner_ID()).as("C_BPartner_ID").isEqualTo(customerId.getRepoId());
		}

		@Test
		void noOrder_ifTheAmountIsNotTheOrdersTotal()
		{
			createPrepayOrder("1000123", "250.00");

			assertThat(importSingleLine("100.00", "1000123").getC_Order_ID()).as("C_Order_ID").isLessThanOrEqualTo(0);
		}

		@Test
		void theLineGetsTheOrder_ifTheOrderNumberIsASeparateWordOfTheText()
		{
			final I_C_Order order = createPrepayOrder("1000123", "250.00");

			assertThat(importSingleLine("250.00", "Vorauskasse 1000123 Muster").getC_Order_ID()).as("C_Order_ID").isEqualTo(order.getC_Order_ID());
		}

		@Test
		void noOrder_ifTheOrderNumberIsOnlyPartOfAWord()
		{
			createPrepayOrder("1000123", "250.00");

			assertThat(importSingleLine("250.00", "Vorauskasse X1000123 Muster").getC_Order_ID()).as("C_Order_ID").isLessThanOrEqualTo(0);
		}

		@Test
		void noOrder_ifTheImportedPartnerIsNotThePartnerOfTheOrder()
		{
			createPrepayOrder("1000123", "250.00");
			final BPartnerId otherPartnerId = BPartnerId.ofRepoId(BusinessTestHelper.createBPartner("other").getC_BPartner_ID());

			final I_C_BankStatementLine line = importSingleLine("250.00", "1000123", otherPartnerId);

			assertThat(line.getC_Order_ID()).as("C_Order_ID").isLessThanOrEqualTo(0);
			assertThat(line.getC_BPartner_ID()).as("C_BPartner_ID: the imported partner").isEqualTo(otherPartnerId.getRepoId());
		}

		@Test
		void theLineGetsTheOrder_ifTheImportedPartnerIsTheOrderingPartnerOfTheOrder()
		{
			final I_C_Order order = createPrepayOrder("1000123", "250.00");
			final BPartnerId billPartnerId = BPartnerId.ofRepoId(BusinessTestHelper.createBPartner("bill").getC_BPartner_ID());
			order.setBill_BPartner_ID(billPartnerId.getRepoId());
			saveRecord(order);

			final I_C_BankStatementLine line = importSingleLine("250.00", "1000123", customerId);

			assertThat(line.getC_Order_ID()).as("C_Order_ID").isEqualTo(order.getC_Order_ID());
			assertThat(line.getC_BPartner_ID()).as("C_BPartner_ID: the imported partner").isEqualTo(customerId.getRepoId());
		}

		@Test
		void noOrder_ifTheLineIsADebit()
		{
			createPrepayOrder("1000123", "250.00");

			assertThat(importSingleLine("-250.00", "1000123").getC_Order_ID()).as("C_Order_ID").isLessThanOrEqualTo(0);
		}

		@Test
		void noOrder_ifAnInvoiceWithThatNumberIsReferenced()
		{
			createPrepayOrder("1000123", "250.00");
			final I_C_Invoice invoice = newInstance(I_C_Invoice.class);
			invoice.setAD_Org_ID(OrgId.ANY.getRepoId());
			invoice.setDocumentNo("1000123");
			invoice.setC_BPartner_ID(customerId.getRepoId());
			invoice.setDocStatus(DocStatus.Completed.getCode());
			invoice.setIsSOTrx(true);
			invoice.setIsPaid(false);
			invoice.setIsFinancial(true);
			saveRecord(invoice);
			// the partner has no payment bonus: the invoice is not linked, but it still wins over the order
			SpringContextHolder.registerJUnitBean(new PaymentBonusOnPaymentService(Optional.of(id -> Optional.empty()), new PaymentBonusCreditMemoService()));

			assertThat(importSingleLine("250.00", "1000123").getC_Order_ID()).as("C_Order_ID: the invoice wins, like in the CAMT import").isLessThanOrEqualTo(0);
		}
	}

	@Nested
	class GetAmtFormat
	{
		private BankStatementId bankStatementId;

		@BeforeEach
		void beforeEach()
		{
			bankStatementId = bankStatementDAO.createBankStatement(
					BankStatementCreateRequest.builder()
							.orgId(OrgId.ANY)
							.orgBankAccountId(euroOrgBankAccountId)
							.name("Bank Statement 1")
							.statementDate(LocalDate.parse("2020-03-22"))
							.build()
			);
		}

		@Test
		void formatExists()
		{
			final I_I_BankStatement statement = mkRecord().amtFormat("dummy").build();

			assertThat(BankStatementImportProcess.getAmtFormat(statement)).isEqualTo("dummy");
		}

		@Test
		void invalidFormat()
		{
			final I_I_BankStatement statement = mkRecord().build();

			assertThat(BankStatementImportProcess.getAmtFormat(statement)).isEqualTo(X_I_BankStatement.AMTFORMAT_Straight);
		}

		@Test
		void formatNotExists_AmountPlusIndicator()
		{
			final I_I_BankStatement statement = mkRecord().debitOrCreditIndicator("H").debitOrCreditAmt("123.456").build();

			assertThat(BankStatementImportProcess.getAmtFormat(statement)).isEqualTo(X_I_BankStatement.AMTFORMAT_AmountPlusIndicator);
		}

		@Test
		void formatNotExists_DebitPlusCredit_Debit()
		{
			final I_I_BankStatement statement = mkRecord().debitStmtAmt("123.456").build();

			assertThat(BankStatementImportProcess.getAmtFormat(statement)).isEqualTo(X_I_BankStatement.AMTFORMAT_DebitPlusCredit);
		}

		@Test
		void formatNotExists_DebitPlusCredit_Credit()
		{
			final I_I_BankStatement statement = mkRecord().creditStmtAmt("123.456").build();

			assertThat(BankStatementImportProcess.getAmtFormat(statement)).isEqualTo(X_I_BankStatement.AMTFORMAT_DebitPlusCredit);
		}

		@Test
		void formatNotExists_Straight()
		{
			final I_I_BankStatement statement = mkRecord().trxAmt("123.456").build();

			assertThat(BankStatementImportProcess.getAmtFormat(statement)).isEqualTo(X_I_BankStatement.AMTFORMAT_Straight);
		}

		@Test
		void integrationAllAmtFormats()
		{
			importRecords(
					mkRecord().debitOrCreditIndicator("H").debitOrCreditAmt("123.456").lineDescription("1. A+I").build(),
					mkRecord().debitStmtAmt("223.456").lineDescription("2. D+C").build(),
					mkRecord().creditStmtAmt("323.456").lineDescription("3. D+C").build(),
					mkRecord().trxAmt("423.456").lineDescription("4. S").build()
			);

			final List<I_C_BankStatementLine> lines = bankStatementDAO.getLinesByBankStatementId(bankStatementId);
			assertThat(lines)
					.extracting(l -> tuple(l.getStmtAmt().toString(), l.getTrxAmt().toString(), l.getDescription()))
					.containsExactlyInAnyOrder(
							tuple("-123.456", "-123.456", "1. A+I"),
							tuple("-223.456", "-223.456", "2. D+C"),
							tuple("323.456", "323.456", "3. D+C"),
							tuple("423.456", "423.456", "4. S")
					);
		}

		private RecordBuilder mkRecord()
		{
			return record().bankStatementId(bankStatementId).statementLineDate("2020-03-22").trxAmt(BigDecimal.ZERO.toString()).currencyId(euroCurrencyId);
		}
	}
}
