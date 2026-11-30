/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.cucumber.stepdefs.invoice;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.banking.payment.paymentallocation.InvoiceToAllocate;
import de.metas.banking.payment.paymentallocation.InvoiceToAllocateQuery;
import de.metas.banking.payment.paymentallocation.PaymentAllocationRepository;
import de.metas.bpartner.BPartnerId;
import de.metas.cucumber.stepdefs.AD_User_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.ItemProvider.ProviderResult;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefDocAction;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.activity.C_Activity_StepDefData;
import de.metas.cucumber.stepdefs.context.SharedTestContext;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.datasource.AD_InputDataSource_StepDefData;
import de.metas.cucumber.stepdefs.doctype.C_DocType_StepDefData;
import de.metas.cucumber.stepdefs.invoicecandidate.C_Invoice_Candidate_StepDefData;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.org.AD_Org_StepDefData;
import de.metas.cucumber.stepdefs.org.C_Fiscal_Representation_StepDefData;
import de.metas.cucumber.stepdefs.paymentterm.C_PaymentTerm_StepDef;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.promotioncode.C_PromotionCode_StepDefData;
import de.metas.cucumber.stepdefs.pricing.M_PriceList_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.currency.CurrencyCode;
import de.metas.currency.CurrencyRepository;
import de.metas.document.DocBaseType;
import de.metas.document.DocTypeId;
import de.metas.document.DocTypeQuery;
import de.metas.document.IDocTypeBL;
import de.metas.document.engine.DocStatus;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.externalsystem.ExternalSystemId;
import de.metas.externalsystem.ExternalSystemRepository;
import de.metas.externalsystem.ExternalSystemType;
import de.metas.externalsystem.model.I_ExternalSystem;
import de.metas.i18n.IMsgBL;
import de.metas.impex.api.IInputDataSourceDAO;
import de.metas.impex.model.I_AD_InputDataSource;
import de.metas.inout.model.I_M_InOutLine;
import de.metas.invoice.InvoiceCreditContext;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.IsPartialInvoice;
import de.metas.invoice.process.C_Invoice_OverrideDueDate;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.security.IRoleDAO;
import de.metas.security.Role;
import de.metas.security.RoleId;
import de.metas.invoice.service.IInvoiceDAO;
import de.metas.invoice.service.IInvoiceLineBL;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.api.IInvoiceCandDAO;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.invoicecandidate.model.I_C_Invoice_Line_Alloc;
import de.metas.money.CurrencyId;
import de.metas.order.OrderId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.payment.PaymentRule;
import de.metas.payment.paymentterm.PaymentTermId;
import de.metas.payment.paymentterm.repository.IPaymentTermRepository;
import de.metas.user.UserId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Singular;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_ConversionType;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Fiscal_Representation;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_InvoiceLine;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.compiere.util.Trx;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Invoice_Candidate_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Order_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice_Override;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.compiere.model.I_C_BPartner_Location.COLUMNNAME_C_BPartner_Location_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_AD_InputDataSource_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_AD_User_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_BuyerVATaxID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_BPartner_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_ConversionType_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_Currency_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_DocTypeTarget_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_DocType_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_Fiscal_Representation_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_C_Invoice_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_DateAcct;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_DateInvoiced;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_DateOrdered;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_DocStatus;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_DocumentNo;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_DueDate;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_ExternalId;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_GrandTotal;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_IsPaid;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_IsPartiallyPaid;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_IsSOTrx;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_M_Warehouse_ID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_POReference;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_SellerVATaxID;
import static org.compiere.model.I_C_Invoice.COLUMNNAME_TotalLines;
import static org.compiere.model.I_C_InvoiceLine.COLUMNNAME_C_InvoiceLine_ID;

@RequiredArgsConstructor
public class C_Invoice_StepDef
{
	/**
	 * An {@code @name@} placeholder: two '@' with at least one other character between them.
	 */
	private static final Pattern DOCUMENT_NO_PLACEHOLDER = Pattern.compile("@[^@]+@");

	/**
	 * A {@code {n}} parameter placeholder of an AD_Message text.
	 */
	private static final Pattern MESSAGE_PLACEHOLDER = Pattern.compile("\\{\\d+}");

	private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);
	private final IPaymentTermRepository paymentTermRepo = Services.get(IPaymentTermRepository.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IInvoiceCandDAO invoiceCandDAO = Services.get(IInvoiceCandDAO.class);
	private final IInvoiceDAO invoiceDAO = Services.get(IInvoiceDAO.class);
	private final IInvoiceBL invoiceBL = Services.get(IInvoiceBL.class);
	private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	private final IInputDataSourceDAO inputDataSourceDAO = Services.get(IInputDataSourceDAO.class);
	private final IInvoiceLineBL invoiceLineBL = Services.get(IInvoiceLineBL.class);
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	private final IMsgBL msgBL = Services.get(IMsgBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IDocTypeBL docTypeBL = Services.get(IDocTypeBL.class);
	private final CurrencyRepository currencyRepository = SpringContextHolder.instance.getBean(CurrencyRepository.class);
	private final PaymentAllocationRepository paymentAllocationRepository = SpringContextHolder.instance.getBean(PaymentAllocationRepository.class);
	private final ExternalSystemRepository externalSystemRepository = SpringContextHolder.instance.getBean(ExternalSystemRepository.class);

	private final C_Invoice_StepDefData invoiceTable;
	private final C_InvoiceLine_StepDefData invoiceLineTable;
	private final C_Invoice_Candidate_StepDefData invoiceCandTable;
	private final C_Order_StepDefData orderTable;
	private final C_OrderLine_StepDefData orderLineTable;
	private final C_BPartner_StepDefData bpartnerTable;
	private final AD_InputDataSource_StepDefData dataSourceTable;
	private final C_BPartner_Location_StepDefData bPartnerLocationTable;
	private final AD_Org_StepDefData orgTable;
	private final AD_User_StepDefData userTable;
	private final C_Project_StepDefData projectTable;
	private final C_Activity_StepDefData activityTable;
	private final C_DocType_StepDefData docTypeTable;
	private final M_Warehouse_StepDefData warehouseTable;
	private final M_PriceList_StepDefData priceListTable;
	private final C_PaymentTerm_StepDef paymentTermStepDef;
	private final TestContext restTestContext;
	private final C_PromotionCode_StepDefData promotionCodeTable;
	private final C_Fiscal_Representation_StepDefData fiscalRepresentationTable;

	/**
	 * Validates {@code C_Invoice} records against expected values.
	 * <p>
	 * gh#28565: Added validation for promotion code columns:
	 * <ul>
	 *   <li>{@code C_PromotionCode_ID} (optional) — identifier referencing the expected {@code C_PromotionCode}</li>
	 *   <li>{@code C_PromotionCode2_ID} (optional) — identifier referencing the expected second {@code C_PromotionCode}</li>
	 * </ul>
	 * <p>
	 * me03#29366: Added validation for {@code DueDate} — the persisted due date populated
	 * on completion. Pin tests directly on this column so a regression surfaces at the
	 * invoice step, not three steps later in dunning.
	 * <p>
	 * Stored VAT IDs (all optional; an empty cell asserts {@code NULL}):
	 * <ul>
	 *   <li>{@code BuyerVATaxID} — expected {@code C_Invoice.BuyerVATaxID}</li>
	 *   <li>{@code SellerVATaxID} — expected {@code C_Invoice.SellerVATaxID}</li>
	 *   <li>{@code C_Fiscal_Representation_ID} — (identifier-ref) expected fiscal representation</li>
	 * </ul>
	 */
	@And("validate created invoices")
	public void validate_created_invoices(@NonNull final DataTable table)
	{
		DataTableRows.of(table)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_C_Invoice_ID)
				.forEach(this::validateInvoice);
	}

	@And("^the invoice identified by (.*) is (completed|reversed|voided)$")
	public void invoice_action(@NonNull final String invoiceIdentifier, @NonNull final String action)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);

		switch (StepDefDocAction.valueOf(action))
		{
			case reversed:
				invoice.setDocAction(IDocument.ACTION_Complete); // we need this because otherwise MInvoice.completeIt() won't complete it
				documentBL.processEx(invoice, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);
				break;
			case completed:
				invoice.setDocAction(IDocument.ACTION_Complete);
				documentBL.processEx(invoice, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
				break;
			case voided:
				documentBL.processEx(invoice, IDocument.ACTION_Void, IDocument.STATUS_Voided);
				break;
			default:
				throw new AdempiereException("Unhandled C_Invoice action")
						.appendParametersToMessage()
						.setParameter("action:", action);
		}
	}

	@And("^the reversal of invoice (.*) is identified by (.*)$")
	public void identify_reversal_invoice(
			@NonNull final String invoiceIdentifier,
			@NonNull final String reversalIdentifier)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);
		InterfaceWrapperHelper.refresh(invoice);
		final int reversalId = invoice.getReversal_ID();
		Check.assume(reversalId > 0, "Invoice {} must have a reversal", invoiceIdentifier);
		final I_C_Invoice reversal = InterfaceWrapperHelper.load(reversalId, I_C_Invoice.class);
		invoiceTable.putOrReplace(StepDefDataIdentifier.ofString(reversalIdentifier), reversal);
	}

	@And("load C_Invoice:")
	public void loadC_Invoice(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final BigDecimal qtyInvoiced = DataTableUtil.extractBigDecimalForColumnName(row, I_C_InvoiceLine.COLUMNNAME_QtyInvoiced);

			final IQueryBuilder<I_C_InvoiceLine> invoiceLineBuilder = queryBL.createQueryBuilder(I_C_InvoiceLine.class)
					.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_QtyInvoiced, qtyInvoiced);

			final String orderLineIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_InvoiceLine.COLUMNNAME_C_OrderLine_ID + "." + TABLECOLUMN_IDENTIFIER);
			if (Check.isNotBlank(orderLineIdentifier))
			{
				final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
				invoiceLineBuilder.addEqualsFilter(I_M_InOutLine.COLUMNNAME_C_OrderLine_ID, orderLine.getC_OrderLine_ID());
			}

			final I_C_InvoiceLine invoiceLine = invoiceLineBuilder.create()
					.firstOnlyNotNull(I_C_InvoiceLine.class);

			final String invoiceLineIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_InvoiceLine_ID + "." + TABLECOLUMN_IDENTIFIER);
			invoiceLineTable.putOrReplace(invoiceLineIdentifier, invoiceLine);

			final I_C_Invoice invoice = InterfaceWrapperHelper.load(invoiceLine.getC_Invoice_ID(), I_C_Invoice.class);
			assertThat(invoice).isNotNull();

			final String docStatus = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_DocStatus);
			assertThat(invoice.getDocStatus()).isEqualTo(docStatus);

			final String orderIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_Invoice.COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
			if (Check.isNotBlank(orderIdentifier))
			{
				final I_C_Order order = orderTable.get(orderIdentifier);
				assertThat(invoice.getC_Order_ID()).isEqualTo(order.getC_Order_ID());
			}

			final String invoiceIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_Invoice_ID + "." + TABLECOLUMN_IDENTIFIER);
			invoiceTable.putOrReplace(invoiceIdentifier, invoice);
		}
	}

	@And("^after not more than (.*)s, C_Invoice are found:$")
	public void wait_until_there_are_invoices(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> waitAndLoadInvoices(row, timeoutSec));
	}

	/**
	 * Note that the new invoice's IC is also added to {@link TestContext} for further use in API-requests.
	 * <p>
	 * Optional columns:
	 * <ul>
	 *   <li>{@code AD_Org_ID} — org identifier; defaults to the login context org</li>
	 *   <li>{@code C_BPartner_Location_ID} — bill-to location identifier</li>
	 *   <li>{@code M_PriceList_ID} — price list identifier</li>
	 *   <li>{@code AD_User_ID} — contact identifier</li>
	 *   <li>{@code C_Project_ID} — project identifier ({@code metasfresh contains C_Projects:})</li>
	 *   <li>{@code Ref_Invoice_ID} — identifier of the referenced invoice, e.g. the one a credit memo credits</li>
	 *   <li>{@code DateAcct} — accounting date; defaults to today</li>
	 *   <li>{@code DocumentNo} — the document number; a {@code @name@} placeholder is replaced with the {@link TestContext} variable of that name,
	 *   e.g. {@code INV-@runId@}, any other value is taken literally. The validation steps (e.g. {@code validate created invoices}) resolve it the same way.</li>
	 * </ul>
	 */
	@And("metasfresh contains C_Invoice:")
	public void addC_Invoices(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::create_C_Invoice);
	}

	/**
	 * Credits the given invoices, i.e. creates a drafted credit memo that references the invoice and copies its lines.
	 * <p>
	 * Columns:
	 * <ul>
	 *   <li>{@code CreditMemo} — identifier of the new credit memo</li>
	 *   <li>{@code C_Invoice_ID} — identifier of the credited invoice</li>
	 *   <li>{@code CreditMemo.PriceEntered} — optional; sets this price on every credit memo line. If absent, the lines keep the credited invoice's prices</li>
	 *   <li>{@code CreditMemo.IsCreditedInvoiceReinvoicable} — optional, default {@code false}; {@code true} gives the credited quantities back to their invoice candidates</li>
	 *   <li>{@code CreditMemo.IsReferenceOriginalOrder} — optional, default {@code false}; {@code true} keeps the credited lines' order lines on the credit memo lines
	 *   (as the "create credit memo" process does when asked to), so a re-tax of the credit memo uses the order lines' delivery addresses</li>
	 * </ul>
	 * <pre>
	 * And create credit memo for C_Invoice
	 *   | CreditMemo | C_Invoice_ID | CreditMemo.IsReferenceOriginalOrder |
	 *   | creditMemo | invoice      | true                                |
	 * </pre>
	 */
	@And("create credit memo for C_Invoice")
	public void create_credit_memo_for_invoice(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName("CreditMemo")
				.forEach(row -> {
					final I_C_Invoice invoice = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID).lookupNotNullIn(invoiceTable);
					final Optional<BigDecimal> creditMemoLineAmt = row.getAsOptionalBigDecimal("CreditMemo.PriceEntered");
					final boolean creditedInvoiceReinvoicable = row.getAsOptionalBoolean("CreditMemo.IsCreditedInvoiceReinvoicable").orElseFalse();
					final boolean referenceOriginalOrder = row.getAsOptionalBoolean("CreditMemo.IsReferenceOriginalOrder").orElseFalse();
					final DocTypeId creditMemoDocTypeId = docTypeBL.getDocTypeId(
							DocTypeQuery.builder()
									.docBaseType(invoice.isSOTrx() ? DocBaseType.SalesCreditMemo : DocBaseType.PurchaseCreditMemo)
									.docSubType(DocTypeQuery.DOCSUBTYPE_NONE)
									.adClientId(invoice.getAD_Client_ID())
									.adOrgId(invoice.getAD_Org_ID())
									.build()
					);

					final InvoiceCreditContext creditCtx = InvoiceCreditContext.builder()
							.docTypeId(creditMemoDocTypeId)
							.completeAndAllocate(false)
							.referenceOriginalOrder(referenceOriginalOrder)
							.referenceInvoice(true)
							.creditedInvoiceReinvoicable(creditedInvoiceReinvoicable).build();

					final I_C_Invoice creditMemo = invoiceBL.creditInvoice(InterfaceWrapperHelper.create(invoice, de.metas.adempiere.model.I_C_Invoice.class), creditCtx);

					if (creditMemoLineAmt.isPresent())
					{
						for (final de.metas.adempiere.model.I_C_InvoiceLine creditMemoLine : invoiceDAO.retrieveLines(InvoiceId.ofRepoId(creditMemo.getC_Invoice_ID())))
						{
							creditMemoLine.setPriceActual(creditMemoLineAmt.get());

							// dev note : manually triggering as callouts don't run in cucumber
							invoiceLineBL.updatePrices(creditMemoLine);
							invoiceBL.setLineNetAmt(creditMemoLine);

							InterfaceWrapperHelper.save(creditMemoLine);
						}
					}

					row.getAsIdentifier().putOrReplace(invoiceTable, creditMemo);
				});
	}

	@And("^locate invoice by external id after not more than (.*)s and validate$")
	public void locate_invoice_by_external_id(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final SoftAssertions softly = new SoftAssertions();

		for (final Map<String, String> row : dataTable.asMaps())
		{
			final I_C_Invoice invoice = StepDefUtil.tryAndWaitForItem(timeoutSec,
					10000,
					() -> findInvoiceByExternalIdAndCandidateCount(row));

			final LocalDate dateInvoiced = DataTableUtil.extractLocalDateOrNullForColumnName(row, "OPT." + COLUMNNAME_DateInvoiced);

			if (dateInvoiced != null)
			{
				softly.assertThat(TimeUtil.asLocalDate(invoice.getDateInvoiced(), ZonedDateTime.now().getZone())).as("DateInvoiced")
						.isEqualTo(dateInvoiced);
			}

			final Integer numberOfCandidates = DataTableUtil.extractIntegerOrNullForColumnName(row, "OPT.NumberOfCandidates");

			if (numberOfCandidates != null)
			{
				final List<I_C_Invoice_Candidate> invoiceCandidates = invoiceCandDAO.retrieveInvoiceCandidates(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()));

				softly.assertThat(invoiceCandidates.size()).as("NumberOfInvoiceCandidates").isEqualTo(numberOfCandidates);
			}
		}

		softly.assertAll();
	}

	private void validateInvoice(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier identifier = row.getAsIdentifier();
		final String identifierStr = identifier.getAsString();
		final I_C_Invoice invoice = identifier.lookupNotNullIn(invoiceTable);
		InterfaceWrapperHelper.refresh(invoice);
		SharedTestContext.put("invoice", invoice);

		final SoftAssertions softly = new SoftAssertions();

		if (hasColumn(row, COLUMNNAME_BuyerVATaxID))
		{
			softly.assertThat(invoice.getBuyerVATaxID()).as("BuyerVATaxID for Identifier=%s", identifierStr).isEqualTo(getNullableString(row, COLUMNNAME_BuyerVATaxID));
		}
		if (hasColumn(row, COLUMNNAME_SellerVATaxID))
		{
			softly.assertThat(invoice.getSellerVATaxID()).as("SellerVATaxID for Identifier=%s", identifierStr).isEqualTo(getNullableString(row, COLUMNNAME_SellerVATaxID));
		}
		if (hasColumn(row, COLUMNNAME_C_Fiscal_Representation_ID))
		{
			softly.assertThat(invoice.getC_Fiscal_Representation_ID()).as("C_Fiscal_Representation_ID for Identifier=%s", identifierStr).isEqualTo(getFiscalRepresentationId(row));
		}

		row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_ID)
				.ifPresent(bpartnerIdentifier -> {
					final BPartnerId expectedBPartnerId = bpartnerTable.getIdOptional(bpartnerIdentifier)
							.orElseGet(() -> bpartnerIdentifier.getAsId(BPartnerId.class));
					softly.assertThat(invoice.getC_BPartner_ID()).as("C_BPartner_ID for Identifier=%s", identifierStr).isEqualTo(expectedBPartnerId.getRepoId());
				});

		row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_Location_ID)
				.ifPresent(bpartnerLocationIdentifier -> {
					final Integer expectedBPartnerLocationId = bPartnerLocationTable.getOptional(bpartnerLocationIdentifier)
							.map(I_C_BPartner_Location::getC_BPartner_Location_ID)
							.orElseGet(bpartnerLocationIdentifier::getAsInt);
					softly.assertThat(invoice.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID for Identifier=%s", identifierStr).isEqualTo(expectedBPartnerLocationId);
				});

		row.getAsOptionalString(COLUMNNAME_POReference)
				.ifPresent(poReference -> softly.assertThat(invoice.getPOReference()).as("POReference for Identifier=%s", identifierStr).isEqualTo(poReference));

		row.getAsOptionalBoolean("processed")
				.ifPresent(processed -> softly.assertThat(invoice.isProcessed()).as("Processed for Identifier=%s", identifierStr).isEqualTo(processed));
		row.getAsOptionalString(COLUMNNAME_DocStatus)
				.ifPresent(docStatus -> softly.assertThat(invoice.getDocStatus()).as("DocStatus for Identifier=%s", identifierStr).isEqualTo(docStatus));

		paymentTermStepDef.extractPaymentTermId(row)
				.ifPresent(paymentTermId -> softly.assertThat(PaymentTermId.ofRepoIdOrNull(invoice.getC_PaymentTerm_ID())).as("C_PaymentTerm_ID for Identifier=%s", identifierStr).isEqualTo(paymentTermId));

		row.getAsOptionalString(I_C_DocType.COLUMNNAME_DocBaseType)
				.ifPresent(docBaseType -> {
					final I_C_DocType docType = docTypeBL.getById(DocTypeId.ofRepoId(invoice.getC_DocType_ID()));
					softly.assertThat(docType.getDocBaseType()).as("DocBaseType for Identifier=%s", identifierStr).isEqualTo(docBaseType);
				});
		row.getAsOptionalString(I_C_DocType.COLUMNNAME_DocSubType)
				.ifPresent(docSubType -> {
					final I_C_DocType docType = docTypeBL.getById(DocTypeId.ofRepoId(invoice.getC_DocType_ID()));
					softly.assertThat(docType.getDocSubType()).as("DocSubType for Identifier=%s", identifierStr).isEqualTo(docSubType);
				});

		row.getAsOptionalString(I_C_Invoice.COLUMNNAME_BPartnerAddress)
				.ifPresent(bpartnerAddress -> softly.assertThat(invoice.getBPartnerAddress()).as("BPartnerAddress").isEqualTo(bpartnerAddress));

		row.getAsOptionalString(COLUMNNAME_C_DocType_ID + "." + I_C_DocType.COLUMNNAME_Name)
				.ifPresent(expectedDocTypeName -> {
					final I_C_DocType actualInvoiceDocType = docTypeBL.getById(DocTypeId.ofRepoId(invoice.getC_DocType_ID()));
					softly.assertThat(actualInvoiceDocType.getName()).as("C_DocType_ID for Identifier=%s", identifierStr).isEqualTo(expectedDocTypeName);
				});

		row.getAsOptionalEnum(I_C_Invoice.COLUMNNAME_PaymentRule, PaymentRule.class)
				.ifPresent(paymentRule -> softly.assertThat(invoice.getPaymentRule()).as("PaymentRule").isEqualTo(paymentRule.getCode()));

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_C_PromotionCode_ID)
				.map(promotionCodeTable::get)
				.ifPresent(promoCode -> softly.assertThat(invoice.getC_PromotionCode_ID())
						.as("C_PromotionCode_ID for Identifier=%s", identifierStr)
						.isEqualTo(promoCode.getC_PromotionCode_ID()));
		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_C_PromotionCode2_ID)
				.map(promotionCodeTable::get)
				.ifPresent(promoCode -> softly.assertThat(invoice.getC_PromotionCode2_ID())
						.as("C_PromotionCode2_ID for Identifier=%s", identifierStr)
						.isEqualTo(promoCode.getC_PromotionCode_ID()));

		row.getAsOptionalString(I_C_Invoice.COLUMNNAME_AD_InputDataSource_ID + "." + I_AD_InputDataSource.COLUMNNAME_InternalName)
				.ifPresent(internalName -> {
					final I_AD_InputDataSource dataSource = inputDataSourceDAO.retrieveInputDataSource(Env.getCtx(), internalName, true, Trx.TRXNAME_None);
					softly.assertThat(invoice.getAD_InputDataSource_ID()).as("AD_InputDataSource_ID for Identifier=%s", identifierStr).isEqualTo(dataSource.getAD_InputDataSource_ID());
				});

		row.getAsOptionalIdentifier(COLUMNNAME_AD_User_ID)
				.map(userTable::get)
				.ifPresent(contact -> assertThat(invoice.getAD_User_ID()).as("AD_User_ID").isEqualTo(contact.getAD_User_ID()));

		row.getAsOptionalMoney(COLUMNNAME_GrandTotal, currencyRepository::getCurrencyIdByCurrencyCode)
				.ifPresent(grandTotal -> {
					softly.assertThat(invoice.getGrandTotal()).as("GrandTotal for Identifier=%s", identifierStr).isEqualByComparingTo(grandTotal.toBigDecimal());
					softly.assertThat(invoice.getC_Currency_ID()).as("C_Currency_ID for Identifier=%s", identifierStr).isEqualByComparingTo(grandTotal.getCurrencyId().getRepoId());
				});

		row.getAsOptionalBigDecimal(COLUMNNAME_TotalLines)
				.ifPresent(totalLines -> softly.assertThat(invoice.getTotalLines()).as("TotalLines").isEqualByComparingTo(totalLines));

		row.getAsOptionalString(COLUMNNAME_C_Currency_ID)
				.map(CurrencyCode::ofThreeLetterCode)
				.ifPresent(currencyCode -> {
					final CurrencyId currencyId = currencyRepository.getCurrencyIdByCurrencyCode(currencyCode);
					softly.assertThat(invoice.getC_Currency_ID()).as("CurrencyID").isEqualTo(currencyId.getRepoId());
				});

		row.getAsOptionalLocalDate(COLUMNNAME_DateInvoiced)
				.ifPresent(dateInvoiced -> {
					final OrgId orgId = OrgId.ofRepoId(invoice.getAD_Org_ID());
					final ZoneId zoneId = orgDAO.getTimeZone(orgId);

					softly.assertThat(TimeUtil.asLocalDate(invoice.getDateInvoiced(), zoneId)).isEqualTo(dateInvoiced);
				});
		row.getAsOptionalLocalDate(COLUMNNAME_DateAcct)
				.ifPresent(dateAcct -> {
					final OrgId orgId = OrgId.ofRepoId(invoice.getAD_Org_ID());
					final ZoneId zoneId = orgDAO.getTimeZone(orgId);

					softly.assertThat(TimeUtil.asLocalDate(invoice.getDateAcct(), zoneId)).isEqualTo(dateAcct);
				});
		row.getAsOptionalLocalDate(COLUMNNAME_DateOrdered)
				.ifPresent(dateOrdered -> {
					final OrgId orgId = OrgId.ofRepoId(invoice.getAD_Org_ID());
					final ZoneId zoneId = orgDAO.getTimeZone(orgId);

					softly.assertThat(TimeUtil.asLocalDate(invoice.getDateOrdered(), zoneId)).isEqualTo(dateOrdered);
				});
		row.getAsOptionalLocalDate(COLUMNNAME_DueDate)
				.ifPresent(dueDate -> {
					final OrgId orgId = OrgId.ofRepoId(invoice.getAD_Org_ID());
					final ZoneId zoneId = orgDAO.getTimeZone(orgId);

					softly.assertThat(TimeUtil.asLocalDate(invoice.getDueDate(), zoneId))
							.as("DueDate for Identifier=%s", identifierStr)
							.isEqualTo(dueDate);
				});

		row.getAsOptionalString(COLUMNNAME_ExternalId)
				.ifPresent(externalId -> softly.assertThat(invoice.getExternalId()).as("ExternalId").isEqualTo(externalId));

		row.getAsOptionalIdentifier(COLUMNNAME_C_DocType_ID)
				.map(docTypeTable::getId)
				.ifPresent(docTypeId -> softly.assertThat(invoice.getC_DocType_ID()).as(COLUMNNAME_C_DocType_ID).isEqualTo(docTypeId.getRepoId()));

		row.getAsOptionalIdentifier(COLUMNNAME_C_DocTypeTarget_ID)
				.map(docTypeTable::getId)
				.ifPresent(docTypeId -> softly.assertThat(invoice.getC_DocTypeTarget_ID()).as(COLUMNNAME_C_DocTypeTarget_ID).isEqualTo(docTypeId.getRepoId()));

		row.getAsOptionalBoolean(COLUMNNAME_IsSOTrx)
				.ifPresent(isSOTrx -> softly.assertThat(invoice.isSOTrx()).as(COLUMNNAME_IsSOTrx).isEqualTo(isSOTrx));

		// IsPartialInvoice is a tri-state column (Y / N / null = NA). Read via the
		// IsPartialInvoice.fromValue(...) helper because the PO layer stores YesNo
		// column values as Boolean (Y -> TRUE, N -> FALSE, NULL -> null) — a raw
		// <String>getValue cast throws ClassCastException at runtime. Cucumber's
		// "-" / "null" tokens map to actual SQL null via DataTableUtil.nullToken2Null.
		row.getAsOptionalString(I_C_Invoice.COLUMNNAME_IsPartialInvoice)
				.ifPresent(expectedRaw -> {
					final IsPartialInvoice expected = IsPartialInvoice.fromCode(DataTableUtil.nullToken2Null(expectedRaw));
					final IsPartialInvoice actual = IsPartialInvoice.fromValue(invoice.getIsPartialInvoice());
					softly.assertThat(actual).as(I_C_Invoice.COLUMNNAME_IsPartialInvoice + " for Identifier=%s", identifierStr).isEqualTo(expected);
				});

		// payment related
		{
			row.getAsOptionalBoolean(COLUMNNAME_IsPaid)
					.ifPresent(invoiceIsPaid -> softly.assertThat(invoice.isPaid()).as("IsPaid").isEqualTo(invoiceIsPaid));
			row.getAsOptionalBoolean(COLUMNNAME_IsPartiallyPaid)
					.ifPresent(invoiceIsPartiallyPaid -> softly.assertThat(invoice.isPartiallyPaid()).as("IsPartiallyPaid").isEqualTo(invoiceIsPartiallyPaid));
			row.getAsOptionalBigDecimal("OpenAmt")
					.ifPresent(expectedOpenAmt -> {
						softly.assertThat(invoice.getOpenAmt()).as("OpenAmt not matching C_Invoice.OpenAmt for Identifier=%s", identifierStr).isEqualByComparingTo(expectedOpenAmt);

						final BigDecimal computedOpenAmt = computeOpenAmount(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()));
						softly.assertThat(computedOpenAmt).as("OpenAmt not matching computed value for Identifier=%s", identifierStr).isEqualByComparingTo(expectedOpenAmt);
					});
		}

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_C_Project_ID)
				.map(projectTable::getId)
				.ifPresent(projectId -> softly.assertThat(invoice.getC_Project_ID()).as("C_Project_ID").isEqualTo(projectId.getRepoId()));

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_C_Activity_ID)
				.map(activityTable::get)
				.ifPresent(activity -> softly.assertThat(invoice.getC_Activity_ID()).as("C_Activity_ID").isEqualTo(activity.getC_Activity_ID()));

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_SalesRep_ID)
				.ifPresent(expectedSalesRepIdentifier -> {
					final UserId expectedSalesRepId = expectedSalesRepIdentifier.isNullPlaceholder()
							? null
							: expectedSalesRepIdentifier.getAsId(UserId.class);

					final UserId actualSalesRepId = InterfaceWrapperHelper.isNull(invoice, I_C_Invoice.COLUMNNAME_SalesRep_ID)
							? null
							: UserId.ofRepoIdOrNull(invoice.getSalesRep_ID());

					softly.assertThat(actualSalesRepId).as("SalesRep_ID").isEqualTo(expectedSalesRepId);
				});

		row.getAsOptionalString(COLUMNNAME_DocumentNo)
				.map(this::resolveDocumentNo)
				.ifPresent(documentNo -> softly.assertThat(invoice.getDocumentNo()).as(COLUMNNAME_DocumentNo).isEqualTo(documentNo));

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_M_Warehouse_ID)
				.map(warehouseTable::getId)
				.ifPresent(warehouseId -> softly.assertThat(invoice.getM_Warehouse_ID()).as("M_Warehouse_ID").isEqualTo(warehouseId.getRepoId()));

		row.getAsOptionalString(I_ExternalSystem.Table_Name + "." + I_ExternalSystem.COLUMNNAME_Value)
				.ifPresent(externalSystemValue -> {
					final ExternalSystemId externalSystemId = externalSystemRepository.getIdByType(ExternalSystemType.ofValue(externalSystemValue));
					softly.assertThat(invoice.getExternalSystem_ID()).as("ExternalSystem_ID for value=%s", externalSystemValue).isEqualTo(externalSystemId.getRepoId());
				});

		softly.assertAll();
	}

	/**
	 * Resolves the {@code @name@} placeholders of a DocumentNo; any other value is taken literally
	 * (the expression compiler would throw on a single '@' and turn '@@' into '@').
	 */
	private String resolveDocumentNo(@NonNull final String documentNo)
	{
		return DOCUMENT_NO_PLACEHOLDER.matcher(documentNo).find() ? restTestContext.resolveVariables(documentNo) : documentNo;
	}

	private BigDecimal computeOpenAmount(@NonNull final InvoiceId invoiceId)
	{
		final List<InvoiceToAllocate> invoiceToAllocates = paymentAllocationRepository
				.retrieveInvoicesToAllocate(InvoiceToAllocateQuery.builder()
						.evaluationDate(ZonedDateTime.now())
						.onlyInvoiceId(invoiceId)
						.build());

		if (invoiceToAllocates.isEmpty())
		{
			return BigDecimal.ZERO;
		}

		final InvoiceToAllocate invoiceToAllocate = invoiceToAllocates.get(0);
		return invoiceToAllocate.getOpenAmountConverted()
				// because the retrieved amount is already CM adjusted, we are "canceling" this adjustment here,
				// because that's how the amount is expected to be returned
				.negateIf(invoiceToAllocate.getDocBaseType().isCreditMemo())
				.toBigDecimal();
	}

	public I_C_Invoice waitAndLoadSingleInvoice(final InvoiceCandidateId invoiceCandidateId) throws InterruptedException
	{
		final List<I_C_Invoice> invoices = StepDefUtil.<List<I_C_Invoice>>tryAndWaitForItem()
				.worker(() -> loadSingleInvoiceByDocStatus(
								InvoiceMatcher.builder()
										.invoiceCandidateId(invoiceCandidateId)
										.docStatus(DocStatus.Completed)
										.build()
						)
				)
				.execute();

		return CollectionUtils.singleElement(invoices);
	}

	private void waitAndLoadInvoices(final DataTableRow row, final int timeoutSec) throws InterruptedException
	{
		StepDefUtil.tryAndWaitForItem(timeoutSec, 500, () -> loadInvoice(row));
	}

	public ProviderResult<List<I_C_Invoice>> loadInvoice(@NonNull final DataTableRow row)
	{
		final List<StepDefDataIdentifier> invoiceIdentifiers = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID).toCommaSeparatedList();
		if (invoiceIdentifiers.isEmpty())
		{
			throw new AdempiereException("No invoice identifier present for column: " + COLUMNNAME_C_Invoice_ID);
		}

		final boolean lookingForMultipleInvoices = invoiceIdentifiers.size() > 1;
		if (lookingForMultipleInvoices)
		{
			return loadMultipleInvoices(row);
		}
		else
		{
			return loadSingleInvoiceByDocStatus(toSingleInvoiceMather(row));
		}
	}

	private ProviderResult<List<I_C_Invoice>> loadMultipleInvoices(@NonNull final DataTableRow row)
	{
		final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
		final InvoiceCandidateId invoiceCandidateId = InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID());

		final Set<InvoiceId> invoiceIds = invoiceCandDAO.retrieveIlForIc(invoiceCandidateId)
				.stream()
				.map(I_C_InvoiceLine::getC_Invoice_ID)
				.map(InvoiceId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());

		final List<StepDefDataIdentifier> invoiceIdentifiers = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID).toCommaSeparatedList();
		if (invoiceIds.size() != invoiceIdentifiers.size())
		{
			return ProviderResult.resultWasNotFound("We expected one C_Invoice for each identified, but got {0} invoices instead; C_Invoice_ID.Identifier={1} ", invoiceIds.size(), invoiceIdentifiers);
		}

		final List<I_C_Invoice> invoices = invoiceDAO.getByIdsOutOfTrx(invoiceIds)
				.stream()
				.sorted(Comparator.comparingInt(I_C_Invoice::getC_Invoice_ID))
				.collect(ImmutableList.toImmutableList());

		assertThat(invoices).hasSameSizeAs(invoiceIdentifiers);

		for (int invoiceIndex = 0; invoiceIndex < invoices.size(); invoiceIndex++)
		{
			invoiceTable.putOrReplace(invoiceIdentifiers.get(invoiceIndex), invoices.get(invoiceIndex));
		}

		return ProviderResult.resultWasFound(invoices);
	}

	@Value
	@Builder
	public static class InvoiceMatcher
	{
		@NonNull @Singular Set<InvoiceCandidateId> invoiceCandidateIds;
		@NonNull DocStatus docStatus;
		@Nullable BigDecimal totalLines;
		@Nullable DataTableRow row;
	}

	private InvoiceMatcher toSingleInvoiceMather(@NonNull final DataTableRow row)
	{
		return InvoiceMatcher.builder()
				.invoiceCandidateIds(invoiceCandTable.getIds(row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).toCommaSeparatedList()))
				.docStatus(row.getAsOptionalEnum(COLUMNNAME_DocStatus, DocStatus.class).orElse(DocStatus.Completed))
				.totalLines(row.getAsOptionalBigDecimal(COLUMNNAME_TotalLines).orElse(null))
				.row(row)
				.build();
	}

	private ProviderResult<List<I_C_Invoice>> loadSingleInvoiceByDocStatus(@NonNull final InvoiceMatcher matcher)
	{
		I_C_Invoice lastInvoice = null;// needed if we have multiple IC-IDs
		// if there are more than 1 identifier, we expect all of them to have ended up in the same invoice

		for (final InvoiceCandidateId invoiceCandidateId : matcher.getInvoiceCandidateIds())
		{
			final Set<InvoiceId> invoiceIds = invoiceCandDAO.retrieveIlForIc(invoiceCandidateId)
					.stream()
					.map(I_C_InvoiceLine::getC_Invoice_ID)
					.map(InvoiceId::ofRepoId)
					.collect(ImmutableSet.toImmutableSet());
			if (invoiceIds.isEmpty())
			{
				return ProviderResult.resultWasNotFound("Found no C_Invoice for " + matcher + " and " + invoiceCandidateId);
			}

			final List<I_C_Invoice> invoices = invoiceDAO.getByIdsOutOfTrx(invoiceIds);

			final I_C_Invoice currentInvoice = invoices.stream()
					.filter(i -> i.getDocStatus().equals(matcher.getDocStatus().getCode()))
					.findFirst()
					.orElse(null);

			if (currentInvoice == null)
			{
				return ProviderResult.resultWasNotFound("Found no *completed* C_Invoice for " + matcher + " and " + invoiceCandidateId + ". Checked invoices: " + invoices);
			}

			if (matcher.getTotalLines() != null && currentInvoice.getTotalLines().compareTo(matcher.getTotalLines()) != 0)
			{
				return ProviderResult.resultWasNotFound("Found no *completed* C_Invoice with TotalLines={0} for " + matcher + " and " + invoiceCandidateId + ". Checked invoices: " + invoices);
			}

			// final ImmutablePair<StepDefDataIdentifier, I_C_Invoice> currentInvoicePair = ImmutablePair.of(invoiceCandIdentifier, currentInvoice);

			if (lastInvoice != null && lastInvoice.getC_Invoice_ID() != currentInvoice.getC_Invoice_ID())
			{
				return ProviderResult.resultWasNotFound("At least two different ICs ended up in different invoices: lastInvoice={0}; currentInvoice={1}", lastInvoice, currentInvoice);
			}

			if (matcher.getRow() != null)
			{
				matcher.getRow().getAsOptionalIdentifier(COLUMNNAME_C_Invoice_ID)
						.ifPresent(invoiceIdentifier -> invoiceTable.putOrReplace(invoiceIdentifier, currentInvoice));

				restTestContext.setIntVariableFromRow(matcher.getRow(), currentInvoice::getC_Invoice_ID);
				matcher.getRow().getAsOptionalIdentifier("REST.Context.DocumentNo")
						.ifPresent(id -> restTestContext.setVariable(id.getAsString(), currentInvoice.getDocumentNo()));
			}

			lastInvoice = currentInvoice;
		}

		return ProviderResult.resultWasFound(ImmutableList.of(lastInvoice));
	}

	private List<I_C_Invoice> retrieveInvoicesByInvoiceCandidateId(@NonNull final InvoiceCandidateId invoiceCandidateId)
	{
		final ImmutableSet<InvoiceId> invoiceIds = invoiceCandDAO.retrieveIlForIc(invoiceCandidateId)
				.stream()
				.map(I_C_InvoiceLine::getC_Invoice_ID)
				.map(InvoiceId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());

		return invoiceDAO.getByIdsOutOfTrx(invoiceIds);
	}

	@Nullable
	private I_C_Invoice_Candidate getFirstInvoiceCandidateByOrderId(@NonNull final OrderId targetOrderId)
	{
		return queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(COLUMNNAME_C_Order_ID, targetOrderId)
				.orderBy(COLUMNNAME_C_Invoice_Candidate_ID)
				.create()
				.first(I_C_Invoice_Candidate.class);
	}

	private boolean isInvoiceCandidateReadyToBeProcessed(@NonNull final OrderId targetOrderId)
	{
		final I_C_Invoice_Candidate invoiceableInvoiceCand = getFirstInvoiceCandidateByOrderId(targetOrderId);

		if (invoiceableInvoiceCand == null)
		{
			return false;
		}

		return invoiceableInvoiceCand.getQtyToInvoice().signum() > 0 || invoiceableInvoiceCand.getQtyToInvoice_Override().signum() > 0;
	}

	@NonNull
	private String logCurrentContext(@NonNull final OrderId targetOrderId)
	{
		final StringBuilder message = new StringBuilder();

		message.append("Looking for invoice candidate with:").append("\n")
				.append(COLUMNNAME_C_Order_ID).append(" : ").append(targetOrderId).append("\n")
				.append(COLUMNNAME_QtyToInvoice).append(" > 0").append("\n")
				.append("OR ").append(COLUMNNAME_QtyToInvoice_Override).append(" > 0").append("\n");

		message.append("C_Invoice_Candidate record:").append("\n");

		Optional.ofNullable(getFirstInvoiceCandidateByOrderId(targetOrderId))
				.map(invoiceCandidateRecord ->
						message.append(COLUMNNAME_C_Invoice_Candidate_ID).append(" : ").append(invoiceCandidateRecord.getC_Invoice_Candidate_ID()).append(" ; ")
								.append(COLUMNNAME_QtyToInvoice).append(" : ").append(invoiceCandidateRecord.getQtyToInvoice()).append(" ; ")
								.append(COLUMNNAME_QtyToInvoice_Override).append(" : ").append(invoiceCandidateRecord.getQtyToInvoice_Override()).append(" ; ")
								.append("\n"))
				.orElseGet(() -> message.append("No invoice-able invoice candidate record found for ")
						.append(COLUMNNAME_C_Order_ID).append(" : ").append(targetOrderId).append(" ; "));

		return "*** Error while looking for first invoice-able invoice candidate record, see current context: \n" + message;
	}

	private void create_C_Invoice(@NonNull final DataTableRow row)
	{
		final I_C_Invoice invoice = InterfaceWrapperHelper.newInstance(I_C_Invoice.class);

		row
				.getAsOptionalString(COLUMNNAME_C_ConversionType_ID + "." + I_C_ConversionType.COLUMNNAME_Name)
				.map(conversionType ->
						queryBL.createQueryBuilder(I_C_ConversionType.class)
								.addOnlyActiveRecordsFilter()
								.addEqualsFilter(I_C_ConversionType.COLUMNNAME_Name, conversionType)
								.orderBy(I_C_ConversionType.COLUMNNAME_Name)
								.create()
								.firstIdOnly()
				)
				.ifPresent(invoice::setC_ConversionType_ID);

		row
				.getAsOptionalString(COLUMNNAME_C_DocTypeTarget_ID + "." + I_C_DocType.COLUMNNAME_Name)
				.map(docTargetName ->
						queryBL.createQueryBuilder(I_C_DocType.class)
								.addOnlyActiveRecordsFilter()
								.addEqualsFilter(I_C_DocType.COLUMNNAME_Name, docTargetName)
								.orderBy(I_C_DocType.COLUMNNAME_Name)
								.create()
								.firstIdOnly()
				)
				.ifPresent(docTypeId -> {
					invoice.setC_DocType_ID(docTypeId);
					invoice.setC_DocTypeTarget_ID(docTypeId);
				});

		// AD_Org must be set before C_BPartner_ID so seller-org resolution (e-invoicing) and the
		// invoice lines pick up the right organisation.
		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_AD_Org_ID)
				.map(orgTable::getIdAsInt)
				.ifPresent(invoice::setAD_Org_ID);

		final StepDefDataIdentifier bpartnerIdentifier = row.getAsIdentifier(COLUMNNAME_C_BPartner_ID);
		final BPartnerId bpartnerId = bpartnerTable.getIdOptional(bpartnerIdentifier)
				.orElseGet(() -> bpartnerIdentifier.getAsId(BPartnerId.class));
		invoice.setC_BPartner_ID(bpartnerId.getRepoId());

		row.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_Location_ID)
				.map(bPartnerLocationTable::get)
				.ifPresent(bpLocation -> invoice.setC_BPartner_Location_ID(bpLocation.getC_BPartner_Location_ID()));

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_M_PriceList_ID)
				.map(priceListTable::get)
				.ifPresent(priceList -> invoice.setM_PriceList_ID(priceList.getM_PriceList_ID()));

		// bill contact — its email becomes C_Doc_Outbound_Log.CurrentEMailAddress for the mailer
		row.getAsOptionalIdentifier(COLUMNNAME_AD_User_ID)
				.map(userTable::get)
				.ifPresent(contact -> invoice.setAD_User_ID(contact.getAD_User_ID()));

		// TotalLines/GrandTotal are intentionally NOT set on the header — they are recomputed from
		// the invoice lines on save/completion, so setting them here would be redundant.

		row.getAsOptionalIdentifier(COLUMNNAME_M_Warehouse_ID)
				.map(warehouseTable::getId)
				.ifPresent(warehouseId -> invoice.setM_Warehouse_ID(warehouseId.getRepoId()));

		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_C_Project_ID)
				.map(projectTable::getId)
				.ifPresent(projectId -> invoice.setC_Project_ID(projectId.getRepoId()));

		invoice.setDateInvoiced(row.getAsLocalDateTimestamp(COLUMNNAME_DateInvoiced));
		row.getAsOptionalLocalDate(COLUMNNAME_DateAcct)
				.map(TimeUtil::asTimestamp)
				.ifPresent(invoice::setDateAcct);
		invoice.setIsSOTrx(row.getAsBoolean(COLUMNNAME_IsSOTrx));

		final CurrencyCode isoCode = row.getAsCurrencyCode();
		final CurrencyId currencyId = currencyRepository.getCurrencyIdByCurrencyCode(isoCode);
		invoice.setC_Currency_ID(currencyId.getRepoId());

		row.getAsOptionalString(COLUMNNAME_DocumentNo)
				.map(this::resolveDocumentNo)
				.ifPresent(invoice::setDocumentNo);
		row.getAsOptionalString(COLUMNNAME_ExternalId).ifPresent(invoice::setExternalId);

		row.getAsOptionalIdentifier(COLUMNNAME_AD_InputDataSource_ID)
				.map(dataSourceTable::getId)
				.ifPresent(dataSourceId -> invoice.setAD_InputDataSource_ID(dataSourceId.getRepoId()));

		paymentTermStepDef.extractPaymentTermId(row).ifPresent(paymentTermId -> invoice.setC_PaymentTerm_ID(paymentTermId.getRepoId()));

		row.getAsOptionalEnum(I_C_Invoice.COLUMNNAME_PaymentRule, PaymentRule.class)
				.ifPresent(paymentRule -> invoice.setPaymentRule(paymentRule.getCode()));

		row.getAsOptionalString(I_ExternalSystem.Table_Name + "." + I_ExternalSystem.COLUMNNAME_Value)
				.ifPresent(externalSystemValue -> {
					final ExternalSystemId externalSystemId = externalSystemRepository.getIdByType(ExternalSystemType.ofValue(externalSystemValue));
					invoice.setExternalSystem_ID(externalSystemId.getRepoId());
				});

		// e.g. a credit memo made by hand that references the credited invoice in its header only
		row.getAsOptionalIdentifier(I_C_Invoice.COLUMNNAME_Ref_Invoice_ID)
				.map(invoiceTable::get)
				.ifPresent(referencedInvoice -> invoice.setRef_Invoice_ID(referencedInvoice.getC_Invoice_ID()));

		invoiceDAO.save(invoice);

		row.getAsIdentifier().putOrReplace(invoiceTable, invoice);
		restTestContext.setIntVariableFromRow(row, invoice::getC_Invoice_ID);
	}

	/**
	 * Updates drafted invoices; a date or warehouse change re-taxes their lines (see {@code de.metas.invoice.interceptor.C_Invoice}).
	 * <p>
	 * Columns:
	 * <ul>
	 *   <li>{@code C_Invoice_ID.Identifier} (or {@code Identifier}) — the invoice</li>
	 *   <li>{@code OPT.DateInvoiced} — optional, the new invoice date</li>
	 *   <li>{@code M_Warehouse_ID} — optional, identifier of the new warehouse</li>
	 *   <li>{@code C_BPartner_Location_ID} — optional, identifier of the new bill location (also sets its partner)</li>
	 *   <li>{@code C_PaymentTerm_ID} — optional, the new payment term</li>
	 *   <li>{@code BuyerVATaxID}, {@code SellerVATaxID}, {@code C_Fiscal_Representation_ID} — optional; a present column with an empty cell sets NULL</li>
	 * </ul>
	 * <pre>
	 * When update C_Invoice:
	 *   | Identifier | M_Warehouse_ID |
	 *   | invoice    | wh_dropship    |
	 * </pre>
	 */
	@And("update C_Invoice:")
	public void update_C_Invoice(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> row : dataTable.asMaps())
		{
			updateInvoice(row);
		}
	}

	private void updateInvoice(@NonNull final Map<String, String> row)
	{
		final String invoiceIdentifier = DataTableUtil.extractRecordIdentifier(row, "C_Invoice");

		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);

		final Timestamp dateInvoiced = DataTableUtil.extractDateTimestampForColumnNameOrNull(row, "OPT." + COLUMNNAME_DateInvoiced);
		if (dateInvoiced != null)
		{
			invoice.setDateInvoiced(dateInvoiced);
		}

		// Look up the payment term via paymentTermStepDef so identifier-based lookups (e.g. "pt_net90")
		// resolve correctly even when the DB record has a unique timestamped Value.
		paymentTermStepDef.extractPaymentTermId(DataTableRow.builder().lineNo(0).values(row).build())
				.ifPresent(paymentTermId -> invoice.setC_PaymentTerm_ID(paymentTermId.getRepoId()));

		// a present column with an empty cell sets NULL; an absent column leaves the value alone
		final DataTableRow tableRow = DataTableRow.builder().lineNo(0).values(row).build();
		// a warehouse change re-taxes the lines (see de.metas.invoice.interceptor.C_Invoice)
		tableRow.getAsOptionalIdentifier(COLUMNNAME_M_Warehouse_ID)
				.map(warehouseTable::getId)
				.ifPresent(warehouseId -> invoice.setM_Warehouse_ID(warehouseId.getRepoId()));
		tableRow.getAsOptionalIdentifier(COLUMNNAME_C_BPartner_Location_ID)
				.map(bPartnerLocationTable::get)
				.ifPresent(billLocation -> {
					invoice.setC_BPartner_ID(billLocation.getC_BPartner_ID());
					invoice.setC_BPartner_Location_ID(billLocation.getC_BPartner_Location_ID());
					invoice.setC_BPartner_Location_Value_ID(billLocation.getC_Location_ID());
				});
		if (hasColumn(tableRow, COLUMNNAME_BuyerVATaxID))
		{
			invoice.setBuyerVATaxID(getNullableString(tableRow, COLUMNNAME_BuyerVATaxID));
		}
		if (hasColumn(tableRow, COLUMNNAME_SellerVATaxID))
		{
			invoice.setSellerVATaxID(getNullableString(tableRow, COLUMNNAME_SellerVATaxID));
		}
		if (hasColumn(tableRow, COLUMNNAME_C_Fiscal_Representation_ID))
		{
			invoice.setC_Fiscal_Representation_ID(getFiscalRepresentationId(tableRow));
		}

		InterfaceWrapperHelper.save(invoice);

		invoiceTable.putOrReplace(invoiceIdentifier, invoice);
	}

	private static boolean hasColumn(@NonNull final DataTableRow row, @NonNull final String columnName)
	{
		final Map<String, String> map = row.asMap();
		return map.containsKey(columnName)
				|| map.containsKey("OPT." + columnName)
				|| map.containsKey(columnName + "." + TABLECOLUMN_IDENTIFIER)
				|| map.containsKey("OPT." + columnName + "." + TABLECOLUMN_IDENTIFIER);
	}

	/**
	 * @return the cell's value; {@code null} when the cell is empty
	 */
	@Nullable
	private static String getNullableString(@NonNull final DataTableRow row, @NonNull final String columnName)
	{
		final Map<String, String> map = row.asMap();
		final String value = map.containsKey(columnName) ? map.get(columnName) : map.get("OPT." + columnName);
		return value == null || value.trim().isEmpty() ? null : value;
	}

	/**
	 * @return the repo id of the identified fiscal representation; 0 (i.e. NULL) when the cell is empty or {@code null}
	 */
	private int getFiscalRepresentationId(@NonNull final DataTableRow row)
	{
		return row.getAsOptionalIdentifier(COLUMNNAME_C_Fiscal_Representation_ID)
				.filter(StepDefDataIdentifier::isNotNullPlaceholder)
				.map(identifier -> identifier.lookupNotNullIn(fiscalRepresentationTable))
				.map(I_C_Fiscal_Representation::getC_Fiscal_Representation_ID)
				.orElse(0);
	}

	/**
	 * Completes the invoice in one transaction, as a document action does, and asserts that this fails with an error that contains
	 * the translation of the given element or message ({@code @name@} in the error); the invoice is reloaded afterwards,
	 * so the next steps see what the rolled-back transaction left.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then completing the invoice identified by "invoice" in one transaction fails with "BPartnerCreditStop"
	 * </pre>
	 */
	@And("completing the invoice identified by {string} in one transaction fails with {string}")
	public void invoice_completion_in_one_trx_fails(@NonNull final String invoiceIdentifier, @NonNull final String errorElementOrMessage)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);
		final InvoiceId invoiceId = InvoiceId.ofRepoId(invoice.getC_Invoice_ID());

		final Throwable thrown = catchThrowable(() -> trxManager.runInNewTrx(() -> {
			final I_C_Invoice invoiceInTrx = InterfaceWrapperHelper.load(invoiceId, I_C_Invoice.class);
			invoiceInTrx.setDocAction(IDocument.ACTION_Complete);
			documentBL.processEx(invoiceInTrx, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
		}));
		assertThat(thrown).as("completing invoice %s shall fail", invoiceIdentifier).isNotNull();
		assertThat(collectMessages(thrown))
				.as("error of completing invoice %s", invoiceIdentifier)
				.contains(msgBL.translate(Env.getCtx(), errorElementOrMessage));

		InterfaceWrapperHelper.refresh(invoice);
	}

	/**
	 * Tries to reactivate the completed invoice in its own transaction and asserts that this fails and the invoice stays completed.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then the invoice identified by "invoice" cannot be reactivated
	 * </pre>
	 */
	@And("the invoice identified by {string} cannot be reactivated")
	public void invoice_cannot_be_reactivated(@NonNull final String invoiceIdentifier)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);
		final InvoiceId invoiceId = InvoiceId.ofRepoId(invoice.getC_Invoice_ID());

		final Throwable thrown = catchThrowable(() -> trxManager.runInNewTrx(() -> {
			final I_C_Invoice invoiceInTrx = InterfaceWrapperHelper.load(invoiceId, I_C_Invoice.class);
			documentBL.processEx(invoiceInTrx, IDocument.ACTION_ReActivate, IDocument.STATUS_InProgress);
		}));
		assertThat(thrown).as("reactivating invoice %s shall fail", invoiceIdentifier).isNotNull();

		InterfaceWrapperHelper.refresh(invoice);
		assertThat(invoice.getDocStatus()).as("DocStatus of invoice %s", invoiceIdentifier).isEqualTo(IDocument.STATUS_Completed);
	}

	/**
	 * Tries to complete the invoice and asserts that this fails with the translated text of the given {@code AD_Message};
	 * every literal part of the text around its {@code {n}} placeholders must be part of the error message.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the invoice identified by "invoice" cannot be completed with AD_Message "MissingVATaxID"
	 * </pre>
	 */
	@And("the invoice identified by {string} cannot be completed with AD_Message {string}")
	public void invoice_cannot_be_completed_with_AD_Message(@NonNull final String invoiceIdentifier, @NonNull final String adMessage)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);
		invoice.setDocAction(IDocument.ACTION_Complete);

		final Throwable thrown = catchThrowable(() -> documentBL.processEx(invoice, IDocument.ACTION_Complete, IDocument.STATUS_Completed));
		assertThat(thrown).as("completing invoice %s shall fail with AD_Message %s", invoiceIdentifier, adMessage).isNotNull();

		final String errorMessages = collectMessages(thrown);
		final String messageText = msgBL.getMsg(Env.getCtx(), adMessage);
		// IMsgBL returns the key itself when the message does not exist
		assertThat(messageText).as("AD_Message %s must exist", adMessage).isNotEqualTo(adMessage);
		for (final String literalPart : MESSAGE_PLACEHOLDER.split(messageText))
		{
			final String literalPartTrimmed = literalPart.trim();
			if (!literalPartTrimmed.isEmpty())
			{
				assertThat(errorMessages).as("error of AD_Message %s (%s)", adMessage, messageText).contains(literalPartTrimmed);
			}
		}

		InterfaceWrapperHelper.refresh(invoice);
		assertThat(invoice.getDocStatus()).as("DocStatus of invoice %s", invoiceIdentifier).isNotEqualTo(IDocument.STATUS_Completed);
	}

	@NonNull
	private static String collectMessages(@NonNull final Throwable throwable)
	{
		final StringBuilder messages = new StringBuilder();
		for (Throwable current = throwable; current != null; current = current.getCause() == current ? null : current.getCause())
		{
			messages.append(current.getMessage()).append('\n');
		}
		return messages.toString();
	}

	/**
	 * Copies the invoice like the "copy from" function does: same date, same target doc type, sales transaction, lines included.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the invoice identified by "invoice" is copied as "invoiceCopy"
	 * </pre>
	 */
	@And("the invoice identified by {string} is copied as {string}")
	public void invoice_is_copied_as(@NonNull final String invoiceIdentifier, @NonNull final String copyIdentifier)
	{
		final I_C_Invoice from = invoiceTable.get(invoiceIdentifier);

		final I_C_Invoice copy = invoiceBL.copyFrom(
				from,
				from.getDateInvoiced(),
				from.getC_DocTypeTarget_ID(),
				true,  // isSOTrx
				false, // isCounterpart
				false, // setOrderRef
				false, // isSetLineInvoiceRef
				true); // isCopyLines

		invoiceTable.putOrReplace(copyIdentifier, copy);
	}

	/**
	 * Runs the {@code C_Invoice_OverrideDueDate} AD_Process on each invoice row in the DataTable.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Invoice_ID</b> — (required, identifier-ref) invoice to apply the override to<br>
	 *   <b>OverrideDueDate</b> — (required) the new due date to apply (format: {@code yyyy-MM-dd})<br>
	 * @cucumber.depends StepDefData: C_Invoice_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When C_Invoice_OverrideDueDate process is invoked:
	 *   | C_Invoice_ID | OverrideDueDate |
	 *   | inv_allow    | 2026-12-31      |
	 * </pre>
	 */
	@And("C_Invoice_OverrideDueDate process is invoked:")
	public void invoke_C_Invoice_OverrideDueDate_process(@NonNull final DataTable dataTable)
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByClass(C_Invoice_OverrideDueDate.class);

		DataTableRows.of(dataTable).forEach(row -> {
			final StepDefDataIdentifier invoiceIdentifier = row.getAsIdentifier(COLUMNNAME_C_Invoice_ID);
			final I_C_Invoice invoice = invoiceIdentifier.lookupNotNullIn(invoiceTable);
			final int invoiceId = invoice.getC_Invoice_ID();
			final Timestamp overrideDueDate = row.getAsLocalDateTimestamp("OverrideDueDate");

			// run with the invoice's client ctx + WebUI role; the default cucumber ctx (System client/role) would match no records
			final ClientId invoiceClientId = ClientId.ofRepoId(invoice.getAD_Client_ID());
			final UserId loggedUserId = Env.getLoggedUserId();
			final RoleId roleId = roleDAO.getUserRoles(loggedUserId)
					.stream()
					.filter(r -> "WebUI".equals(r.getName()))
					.map(Role::getId)
					.findFirst()
					.orElseThrow(() -> new AdempiereException("WebUI role not found for user " + loggedUserId));

			ProcessInfo.builder()
					.setAD_Process_ID(processId.getRepoId())
					.setClientId(invoiceClientId)
					.setRoleId(roleId)
					.setCreateTemporaryCtx()
					.setTableName(I_C_Invoice.Table_Name)
					.setWhereClause(COLUMNNAME_C_Invoice_ID + "=" + invoiceId)
					.addParameter("OverrideDueDate", overrideDueDate)
					.buildAndPrepareExecution()
					.switchContextWhenRunning()
					.executeSync()
					.getResult()
					.propagateErrorIfAny();

			// Re-load out-of-transaction so subsequent validate steps see the committed DB state.
			final I_C_Invoice freshInvoice = invoiceDAO.getByIdOutOfTrx(InvoiceId.ofRepoId(invoiceId), I_C_Invoice.class);
			invoiceTable.putOrReplace(invoiceIdentifier, freshInvoice);
		});
	}

	@NonNull
	private ProviderResult<I_C_Invoice> findInvoiceByExternalIdAndCandidateCount(@NonNull final Map<String, String> row)
	{
		final String externalId = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_ExternalId);
		final int numberOfCandidates = DataTableUtil.extractIntOrMinusOneForColumnName(row, "OPT.NumberOfCandidates");

		final I_C_Invoice invoice = queryBL.createQueryBuilder(I_C_Invoice.class)
				.addEqualsFilter(COLUMNNAME_ExternalId, externalId)
				.addEqualsFilter(COLUMNNAME_DocStatus, DocStatus.Completed.getCode())
				.create()
				.firstOnlyOrNull(I_C_Invoice.class);

		if (invoice != null)
		{
			if (numberOfCandidates >= 0)
			{
				final int actualNumberOfCandidates = queryBL.createQueryBuilder(I_C_InvoiceLine.class)
						.addEqualsFilter(I_C_InvoiceLine.COLUMNNAME_C_Invoice_ID, invoice.getC_Invoice_ID())
						.andCollectChildren(I_C_Invoice_Line_Alloc.COLUMN_C_InvoiceLine_ID)
						.addOnlyActiveRecordsFilter()
						.andCollect(I_C_Invoice_Line_Alloc.COLUMN_C_Invoice_Candidate_ID)
						.addOnlyActiveRecordsFilter()
						.create()
						.count();

				if (numberOfCandidates == actualNumberOfCandidates)
				{
					return ProviderResult.resultWasFound(invoice);
				}
				else
				{
					return ProviderResult.resultWasNotFound("Not all invoice candidates were linked yet for row={0}; currentFoundCount: {1}", row, actualNumberOfCandidates);
				}
			}

			return ProviderResult.resultWasFound(invoice);
		}

		return ProviderResult.resultWasNotFound("C_Invoice not found for row={0}", row);
	}
}
