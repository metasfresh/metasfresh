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

package de.metas.cucumber.stepdefs.invoicecandidate;

import ch.qos.logback.classic.Level;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.EmptyUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.accounting.C_ElementValue_StepDefData;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.ItemProvider;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.invoice.C_Invoice_StepDefData;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.project.C_Project_StepDefData;
import de.metas.cucumber.stepdefs.promotioncode.C_PromotionCode_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOutLine_StepDefData;
import de.metas.cucumber.stepdefs.shipment.M_InOut_StepDefData;
import de.metas.cucumber.stepdefs.tax.C_Tax_StepDefData;
import de.metas.document.DocTypeId;
import de.metas.document.references.related_documents.POZoomSource;
import de.metas.document.references.related_documents.RelatedDocuments;
import de.metas.document.references.related_documents.RelatedDocumentsEvaluationContext;
import de.metas.document.references.related_documents.RelatedDocumentsFactory;
import de.metas.document.references.related_documents.RelatedDocumentsPermissions;
import de.metas.document.references.related_documents.RelatedDocumentsPermissionsFactory;
import de.metas.document.references.related_documents.RelatedDocumentsTargetWindow;
import de.metas.impex.api.IInputDataSourceDAO;
import de.metas.impex.model.I_AD_InputDataSource;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.InvoiceService;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.api.IInvoiceCandBL;
import de.metas.invoicecandidate.api.IInvoiceCandDAO;
import de.metas.invoicecandidate.api.IInvoiceCandidateHandlerBL;
import de.metas.invoicecandidate.api.IInvoicingParams;
import de.metas.invoicecandidate.api.InvoiceCandidateIdsSelection;
import de.metas.invoicecandidate.api.impl.PlainInvoicingParams;
import de.metas.invoicecandidate.model.I_C_InvoiceCandidate_InOutLine;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.invoicecandidate.model.I_C_Invoice_Line_Alloc;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate_Recompute;
import de.metas.logging.LogManager;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessExecutionResult;
import de.metas.process.ProcessInfo;
import de.metas.process.PInstanceId;
import de.metas.project.ProjectId;
import de.metas.security.IUserRolePermissions;
import de.metas.security.IUserRolePermissionsDAO;
import de.metas.security.RoleId;
import de.metas.user.UserId;
import de.metas.uom.IUOMDAO;
import de.metas.util.Check;
import de.metas.util.Loggables;
import de.metas.util.Services;
import de.metas.util.lang.RepoIdAwares;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.dao.impl.TypedSqlQueryFilter;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.IAutoCloseable;
import org.adempiere.util.lang.Mutable;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.util.logging.LogbackLoggable;
import org.apache.commons.lang3.StringUtils;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.IQuery;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.I_M_Product;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.compiere.util.Trx;
import org.slf4j.Logger;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static de.metas.cucumber.stepdefs.ItemProvider.ProviderResult.resultWasFound;
import static de.metas.cucumber.stepdefs.ItemProvider.ProviderResult.resultWasNotFound;
import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_DateInvoiced;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_IgnoreInvoiceSchedule;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_IsInvoiceManualRule;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_IsUpdateLocationAndContactForInvoice;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_IsCompleteInvoices;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_IsDeliveryDateAsInvoiceDate;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_IsPartialInvoice;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_OnlyApprovedForInvoicing;
import static de.metas.invoicecandidate.api.IInvoicingParams.PARA_OverrideDueDate;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_ApprovalForInvoicing;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_Bill_BPartner_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_Bill_Location_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Async_Batch_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_DocTypeInvoice_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Invoice_Candidate_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_OrderLine_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Order_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Tax_Effective_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_C_Tax_Override_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_DateToInvoice_Override;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_Discount_Override;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_InvoiceRule;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_InvoiceRule_Override;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_IsInDispute;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_IsSOTrx;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_IsToClear;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_LineNetAmt;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_M_Product_ID;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_NetAmtInvoiced;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_NetAmtToInvoice;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_PriceEntered_Override;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_Processed;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyDelivered;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyEntered;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyInvoiced;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyOrdered;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice_Override;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QtyWithIssues_Effective;
import static de.metas.invoicecandidate.model.I_C_Invoice_Candidate.COLUMNNAME_QualityDiscountPercent_Override;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class C_Invoice_Candidate_StepDef
{
	private final static Logger logger = LogManager.getLogger(C_Invoice_Candidate_StepDef.class);

	private final InvoiceService invoiceService = SpringContextHolder.instance.getBean(InvoiceService.class);
	private final IInvoiceCandDAO invoiceCandDAO = Services.get(IInvoiceCandDAO.class);
	private final IInvoiceCandBL invoiceCandBL = Services.get(IInvoiceCandBL.class);
	private final IInvoiceCandidateHandlerBL invoiceCandidateHandlerBL = Services.get(IInvoiceCandidateHandlerBL.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IInputDataSourceDAO inputDataSourceDAO = Services.get(IInputDataSourceDAO.class);
	private final RelatedDocumentsFactory relatedDocumentsFactory = SpringContextHolder.instance.getBean(RelatedDocumentsFactory.class);
	private final IUserRolePermissionsDAO userRolePermissionsDAO = Services.get(IUserRolePermissionsDAO.class);

	private final C_Invoice_Candidate_StepDefData invoiceCandTable;
	private final C_Invoice_StepDefData invoiceTable;
	private final C_BPartner_StepDefData bPartnerTable;
	private final C_BPartner_Location_StepDefData bPartnerLocationTable;
	private final M_Product_StepDefData productTable;
	private final C_Order_StepDefData orderTable;
	private final C_OrderLine_StepDefData orderLineTable;
	private final C_Tax_StepDefData taxTable;
	private final M_InOutLine_StepDefData inoutLineTable;
	private final M_InOut_StepDefData shipmentTable;
	private final C_Project_StepDefData projectTable;
	private final C_PromotionCode_StepDefData promotionCodeTable;
	private final C_ElementValue_StepDefData elementValueTable;
	private final TestContext restTestContext;

	public C_Invoice_Candidate_StepDef(
			@NonNull final C_Invoice_Candidate_StepDefData invoiceCandTable,
			@NonNull final C_Invoice_StepDefData invoiceTable,
			@NonNull final C_BPartner_StepDefData bPartnerTable,
			@NonNull final C_BPartner_Location_StepDefData bPartnerLocationTable,
			@NonNull final M_Product_StepDefData productTable,
			@NonNull final C_Order_StepDefData orderTable,
			@NonNull final C_OrderLine_StepDefData orderLineTable,
			@NonNull final C_Tax_StepDefData taxTable,
			@NonNull final M_InOutLine_StepDefData inoutLineTable,
			@NonNull final M_InOut_StepDefData shipmentTable,
			@NonNull final C_Project_StepDefData projectTable,
			@NonNull final C_PromotionCode_StepDefData promotionCodeTable,
			@NonNull final C_ElementValue_StepDefData elementValueTable,
			@NonNull final TestContext restTestContext)
	{
		this.invoiceCandTable = invoiceCandTable;
		this.invoiceTable = invoiceTable;
		this.bPartnerTable = bPartnerTable;
		this.bPartnerLocationTable = bPartnerLocationTable;
		this.productTable = productTable;
		this.orderTable = orderTable;
		this.orderLineTable = orderLineTable;
		this.taxTable = taxTable;
		this.inoutLineTable = inoutLineTable;
		this.shipmentTable = shipmentTable;
		this.projectTable = projectTable;
		this.promotionCodeTable = promotionCodeTable;
		this.elementValueTable = elementValueTable;
		this.restTestContext = restTestContext;
	}

	@And("^locate invoice candidates for invoice: (.*)$")
	public void locate_invoice_candidates_for_invoice(@NonNull final String invoiceIdentifier, @NonNull final DataTable dataTable)
	{
		final I_C_Invoice invoice = invoiceTable.get(invoiceIdentifier);

		final List<I_C_Invoice_Candidate> invoiceCandidates = invoiceCandDAO.retrieveInvoiceCandidates(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()));

		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);
		for (final Map<String, String> row : tableRows)
		{
			final String productIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_M_Product product = productTable.get(productIdentifier);
			assertThat(product).isNotNull();

			final I_C_Invoice_Candidate matchingCandidate = invoiceCandidates.stream()
					.filter(candidate -> candidate.getM_Product_ID() == product.getM_Product_ID())
					.findFirst()
					.orElseThrow(() -> new AdempiereException("No invoice candidate found for C_Invoice_ID " + invoice.getC_Invoice_ID() + " and m_product_id: " + product.getM_Product_ID()));

			final String invoiceCandIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_Invoice_Candidate_ID + "." + TABLECOLUMN_IDENTIFIER);
			invoiceCandTable.put(invoiceCandIdentifier, matchingCandidate);
		}
	}

	/**
	 * Finds and validates {@code C_Invoice_Candidate} records.
	 * <p>
	 * gh#28565: Added support for promotion code validation columns:
	 * <ul>
	 *   <li>{@code C_PromotionCode_ID} (optional) — identifier referencing the expected {@code C_PromotionCode}</li>
	 *   <li>{@code C_PromotionCode2_ID} (optional) — identifier referencing the expected second {@code C_PromotionCode}</li>
	 * </ul>
	 */
	@And("^after not more than (.*)s, C_Invoice_Candidate are found:$")
	public void find_C_Invoice_Candidate(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_C_Invoice_Candidate_ID)
				.forEach((row) -> waitAndLoad_C_Invoice_Candidate(row, timeoutSec));
	}

	@NonNull
	public I_C_Invoice_Candidate waitAndLoad_C_Invoice_Candidate(final DataTableRow row, final int timeoutSec) throws Throwable
	{
		final Mutable<I_C_Invoice_Candidate> invoiceCandidateHolder = new Mutable<>();
		try
		{
			StepDefUtil.tryAndWait(timeoutSec, 1000, () -> load_C_Invoice_Candidate(row, invoiceCandidateHolder));
		}
		catch (final Throwable exception)
		{
			manuallyRecomputeInvoiceCandidate(exception, row, timeoutSec);

			StepDefUtil.tryAndWait(5, 1000, () -> load_C_Invoice_Candidate(row, invoiceCandidateHolder));
		}

		return invoiceCandidateHolder.getValueNotNull();
	}

	/**
	 * Polls (up to {@code timeoutSec}) for the invoice candidate(s) of a vendor/customer return inout and
	 * stores each under its identifier. Each DataTable row is delegated to {@link #loadCreditMemoCandidate(DataTableRow)}.
	 *
	 * <p>Required columns per row:
	 * <ul>
	 *   <li>{@code M_InOut_ID.Identifier} – the return inout</li>
	 *   <li>{@code C_Invoice_Candidate_ID.Identifier} – identifier under which to store the found IC</li>
	 * </ul>
	 * <p>Optional columns per row:
	 * <ul>
	 *   <li>{@code OPT.M_Product_ID.Identifier} – filters the lookup to this product; required when the return
	 *       generates several ICs (e.g. HU packing-material lines alongside the product line)</li>
	 * </ul>
	 */
	@And("^after not more than (.*)s, credit memo candidates are found:$")
	public void find_credit_memo_candidates(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		for (final DataTableRow row : DataTableRows.of(dataTable).toList())
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> loadCreditMemoCandidate(row));
		}
	}

	@And("validate C_Invoice_Candidates does not exist")
	public void validate_no_created_C_Invoice_Candidate(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String orderIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_C_Order order = orderTable.get(orderIdentifier);

			final String productIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_M_Product product = productTable.get(productIdentifier);

			final I_C_Invoice_Candidate invoiceCandidate = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
					.addEqualsFilter(COLUMNNAME_C_Order_ID, order.getC_Order_ID())
					.addEqualsFilter(COLUMNNAME_M_Product_ID, product.getM_Product_ID())
					.create()
					.firstOnlyOrNull(I_C_Invoice_Candidate.class);

			assertThat(invoiceCandidate).isNull();
		}
	}

	/**
	 * Updates existing purchase/sales invoice candidates identified by alias.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Invoice_Candidate_ID</b> — (required, identifier-ref) the candidate to update<br>
	 *   <b>QtyToInvoice_Override</b> — (optional) sets the manual qty-to-invoice override<br>
	 *   <b>C_ElementValue_Override_ID</b> — (optional, identifier-ref) per-line GL account override; propagated to the generated invoice line on processing<br>
	 * @cucumber.depends StepDefData: C_Invoice_Candidate_StepDefData, C_ElementValue_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update C_Invoice_Candidate:
	 *   | C_Invoice_Candidate_ID | C_ElementValue_Override_ID |
	 *   | invoiceCand            | overrideAccount            |
	 * </pre>
	 */
	@And("update C_Invoice_Candidate:")
	public void update_C_Invoice_Candidate(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_C_Invoice_Candidate_ID)
				.forEach(row -> {
					final StepDefDataIdentifier invoiceCandIdentifier = row.getAsIdentifier();
					final I_C_Invoice_Candidate invoiceCandidate = invoiceCandTable.get(invoiceCandIdentifier);

					row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice_Override)
							.ifPresent(invoiceCandidate::setQtyToInvoice_Override);

					// Per-line GL account override (purchase): propagated to the invoice line on processing.
					row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_ElementValue_Override_ID)
							.map(elementValueTable::getId)
							.ifPresent(elementValueId -> invoiceCandidate.setC_ElementValue_Override_ID(elementValueId.getRepoId()));

					InterfaceWrapperHelper.saveRecord(invoiceCandidate);
					invoiceCandTable.putOrReplace(invoiceCandIdentifier, invoiceCandidate);
				});
	}

	/**
	 * Asserts that NO {@code C_Invoice_Candidate} at all carries the given {@code ExternalHeaderId} — the
	 * counterpart of {@code after not more than (.*)s, locate C_Invoice_Candidates by externalHeaderId}.
	 * Used to prove that a rejected REST call left nothing behind; inactive records count as "left behind"
	 * too, so no active-records filter is applied.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * Then there is no C_Invoice_Candidate with ExternalHeaderId TC12_Header
	 * </pre>
	 */
	@And("^there is no C_Invoice_Candidate with ExternalHeaderId (.*)$")
	public void validate_no_C_Invoice_Candidate_for_externalHeaderId(@NonNull final String externalHeaderId)
	{
		final List<I_C_Invoice_Candidate> invoiceCandidates = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_ExternalHeaderId, externalHeaderId)
				.create()
				.list(I_C_Invoice_Candidate.class);

		assertThat(invoiceCandidates)
				.as("C_Invoice_Candidate records with ExternalHeaderId=" + externalHeaderId)
				.isEmpty();
	}

	@And("^there is no C_Invoice_Candidate for C_Order (.*)$")
	public void validate_no_C_Invoice_Candidate_created(@NonNull final String orderIdentifier)
	{
		final I_C_Order order = orderTable.get(orderIdentifier);

		final I_C_Invoice_Candidate candidate = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_Order_ID, order.getC_Order_ID())
				.create()
				.firstOnlyOrNull(I_C_Invoice_Candidate.class);
		Assertions.assertThat(candidate).isNull();

		final List<I_C_Invoice_Candidate> invoiceCandidates = invoiceCandidateHandlerBL.createMissingCandidatesFor(order);
		Assertions.assertThat(invoiceCandidates).isEmpty();
	}

	/**
	 * Deletes an open invoice candidate, like a user does it in the invoice candidates window.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the invoice candidate identified by salesIC is deleted
	 * </pre>
	 */
	@And("^the invoice candidate identified by (.*) is deleted$")
	public void invoice_candidate_is_deleted(@NonNull final String identifier)
	{
		final I_C_Invoice_Candidate invoiceCandidate = invoiceCandTable.get(identifier);
		assertThat(invoiceCandidate.isProcessed()).as("only an open invoice candidate can be deleted").isFalse();
		InterfaceWrapperHelper.delete(invoiceCandidate);
	}

	@And("recompute invoice candidates if required")
	public void recompute_invoice_candidates_if_required(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final AtomicBoolean recompute = new AtomicBoolean(false);

					final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);

					InterfaceWrapperHelper.refresh(invoiceCandidate);

					row.getAsOptionalIdentifier(COLUMNNAME_Bill_BPartner_ID)
							.map(bPartnerTable::getId).ifPresent(billBPartnerId -> assertThat(invoiceCandidate.getBill_BPartner_ID()).isEqualTo(billBPartnerId.getRepoId()));

					row.getAsOptionalIdentifier(COLUMNNAME_M_Product_ID)
							.map(productTable::getId).ifPresent(productId -> assertThat(invoiceCandidate.getM_Product_ID()).isEqualTo(productId.getRepoId()));

					final BigDecimal netAmountInvoiced = row.getAsOptionalBigDecimal(COLUMNNAME_NetAmtInvoiced)
							.orElse(invoiceCandidate.getNetAmtInvoiced());
					if (netAmountInvoiced != null)
					{
						recompute.set(invoiceCandidate.getNetAmtInvoiced().compareTo(netAmountInvoiced) != 0);
					}

					final BigDecimal netAmtToInvoice = row.getAsOptionalBigDecimal(COLUMNNAME_NetAmtToInvoice)
							.orElse(invoiceCandidate.getNetAmtInvoiced());
					if (netAmtToInvoice != null)
					{
						recompute.set(invoiceCandidate.getNetAmtToInvoice().compareTo(netAmtToInvoice) != 0);
					}

					row.getAsOptionalString(COLUMNNAME_InvoiceRule_Override)
							.ifPresent(invoiceRule -> recompute.set(StringUtils.compare(invoiceRule, invoiceCandidate.getInvoiceRule_Override()) != 0));

					if (recompute.get())
					{
						final InvoiceCandidateIdsSelection onlyInvoiceCandidateIds = InvoiceCandidateIdsSelection.ofIdsSet(
								ImmutableSet.of(InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID())));

						Services.get(IInvoiceCandBL.class)
								.updateInvalid()
								.setContext(Env.getCtx(), ITrx.TRXNAME_None)
								.setTaggedWithAnyTag()
								.setOnlyInvoiceCandidateIds(onlyInvoiceCandidateIds)
								.update();
					}
				});
	}

	@Then("validate invoice candidate")
	public void validate_invoice_candidate(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final StepDefDataIdentifier invoiceCandidateIdentifier = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID);
					final I_C_Invoice_Candidate invoiceCandidateRecord = invoiceCandTable.get(invoiceCandidateIdentifier);

					final int maxSecondsToWait = 120;
					I_C_Invoice_Candidate updatedInvoiceCandidate;
					try
					{
						updatedInvoiceCandidate = StepDefUtil.tryAndWaitForItem(maxSecondsToWait, 1000, () -> isInvoiceCandidateUpdated(row));
					}
					catch (final Throwable e)
					{
						manuallyRecomputeInvoiceCandidate(e, row, maxSecondsToWait);
						updatedInvoiceCandidate = null;
					}

					try
					{
						if (updatedInvoiceCandidate == null)
						{
							updatedInvoiceCandidate = StepDefUtil.tryAndWaitForItem(5, 1000, () -> isInvoiceCandidateUpdated(row));
						}

						InterfaceWrapperHelper.refresh(updatedInvoiceCandidate);

						final String billBPIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_Bill_BPartner_ID + "." + TABLECOLUMN_IDENTIFIER);
						if (Check.isNotBlank(billBPIdentifier))
						{
							final I_C_BPartner billBPartner = bPartnerTable.get(billBPIdentifier);
							assertThat(updatedInvoiceCandidate.getBill_BPartner_ID()).isEqualTo(billBPartner.getC_BPartner_ID());
						}

						final String productIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_M_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
						if (Check.isNotBlank(productIdentifier))
						{
							final I_M_Product product = productTable.get(productIdentifier);
							assertThat(updatedInvoiceCandidate.getM_Product_ID()).isEqualTo(product.getM_Product_ID());
						}

						final String orderIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_C_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
						if (Check.isNotBlank(orderIdentifier))
						{
							final I_C_Order order = orderTable.get(orderIdentifier);
							assertThat(updatedInvoiceCandidate.getC_Order_ID()).isEqualTo(order.getC_Order_ID());
						}

						final String orderLineIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_C_OrderLine_ID + "." + TABLECOLUMN_IDENTIFIER);
						if (Check.isNotBlank(orderLineIdentifier))
						{
							final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
							assertThat(updatedInvoiceCandidate.getC_OrderLine_ID()).isEqualTo(orderLine.getC_OrderLine_ID());
						}

						final BigDecimal qtyOrdered = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_QtyOrdered);
						if (qtyOrdered != null)
						{
							assertThat(updatedInvoiceCandidate.getQtyOrdered()).isEqualTo(qtyOrdered);
						}

						final BigDecimal qtyDelivered = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_QtyDelivered);
						if (qtyDelivered != null)
						{
							assertThat(updatedInvoiceCandidate.getQtyDelivered()).isEqualTo(qtyDelivered);
						}

						final BigDecimal qtyToInvoice = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_QtyToInvoice);
						if (qtyToInvoice != null)
						{
							assertThat(updatedInvoiceCandidate.getQtyToInvoice()).isEqualTo(qtyToInvoice);
						}

						final BigDecimal qtyToInvoiceOverride = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_QtyToInvoice_Override);
						if (qtyToInvoiceOverride != null)
						{
							assertThat(updatedInvoiceCandidate.getQtyToInvoice_Override()).isEqualTo(qtyToInvoiceOverride);
						}

						final BigDecimal netAmtToInvoice = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_NetAmtToInvoice);
						if (netAmtToInvoice != null)
						{
							assertThat(updatedInvoiceCandidate.getNetAmtToInvoice()).isEqualTo(netAmtToInvoice);
						}
						final BigDecimal netAmountInvoiced = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_NetAmtInvoiced);
						if (netAmountInvoiced != null)
						{
							assertThat(updatedInvoiceCandidate.getNetAmtInvoiced()).isEqualTo(netAmountInvoiced);
						}

						final Boolean isSoTrx = DataTableUtil.extractBooleanForColumnNameOr(row, "OPT." + COLUMNNAME_IsSOTrx, null);
						if (isSoTrx != null)
						{
							assertThat(updatedInvoiceCandidate.isSOTrx()).isEqualTo(isSoTrx);
						}

						final String internalName = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_Invoice_Candidate.COLUMNNAME_AD_InputDataSource_ID + "." + I_AD_InputDataSource.COLUMNNAME_InternalName);
						if (Check.isNotBlank(internalName))
						{
							final I_AD_InputDataSource dataSource = inputDataSourceDAO.retrieveInputDataSource(Env.getCtx(), internalName, true, Trx.TRXNAME_None);
							assertThat(updatedInvoiceCandidate.getAD_InputDataSource_ID()).isEqualTo(dataSource.getAD_InputDataSource_ID());
						}

						final BigDecimal qtyWithIssuesEffective = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + COLUMNNAME_QtyWithIssues_Effective);
						if (qtyWithIssuesEffective != null)
						{
							assertThat(updatedInvoiceCandidate.getQtyWithIssues_Effective()).isEqualTo(qtyWithIssuesEffective);
						}

						final I_C_Invoice_Candidate icForPromoCodeCheck = updatedInvoiceCandidate;
						row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_PromotionCode_ID)
								.map(promotionCodeTable::get)
								.ifPresent(promoCode -> assertThat(icForPromoCodeCheck.getC_PromotionCode_ID()).as("C_PromotionCode_ID").isEqualTo(promoCode.getC_PromotionCode_ID()));
						row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_PromotionCode2_ID)
								.map(promotionCodeTable::get)
								.ifPresent(promoCode -> assertThat(icForPromoCodeCheck.getC_PromotionCode2_ID()).as("C_PromotionCode2_ID").isEqualTo(promoCode.getC_PromotionCode_ID()));

						final LocalDate deliveryDate = TimeUtil.asLocalDate(updatedInvoiceCandidate.getDeliveryDate());
						row.getAsOptionalLocalDate(I_C_Invoice_Candidate.COLUMNNAME_DeliveryDate)
								.ifPresent(rowDeliveryDate -> assertThat(deliveryDate).isEqualTo(rowDeliveryDate));
					}
					catch (final Throwable e)
					{
						wrapInvoiceCandidateRelatedException(e, invoiceCandidateRecord, invoiceCandidateIdentifier);
					}
				});
	}

	/**
	 * Validates fields on existing {@link I_C_Invoice_Candidate} records.
	 *
	 * <p>DataTable columns:
	 * <ul>
	 *   <li>{@code C_Invoice_Candidate_ID.Identifier} (required) — identifier registered via "after not more than Xs, C_Invoice_Candidate are found:" or similar</li>
	 *   <li>{@code QtyToInvoice} (optional)</li>
	 *   <li>{@code QtyOrdered} (optional)</li>
	 *   <li>{@code QtyDelivered} (optional)</li>
	 *   <li>{@code QtyEntered} (optional)</li>
	 *   <li>{@code QtyInvoiced} (optional)</li>
	 *   <li>{@code NetAmtToInvoice} (optional)</li>
	 *   <li>{@code NetAmtInvoiced} (optional) — compared by value, ignoring the scale</li>
	 *   <li>{@code IsError} (optional)</li>
	 *   <li>{@code C_Order_ID} (optional)</li>
	 *   <li>{@code C_OrderLine_ID} (optional)</li>
	 *   <li>{@code PaymentRule} (optional)</li>
	 *   <li>{@code M_Product_ID} (optional)</li>
	 *   <li>{@code Processed} (optional)</li>
	 *   <li>{@code C_Tax_ID} (optional, identifier-ref) — expected tax as derived by the pricing engine</li>
	 *   <li>{@code C_Tax_Override_ID} (optional, identifier-ref, null-allowed) — expected tax override;
	 *       pass {@code null} to assert that no override is set</li>
	 *   <li>{@code C_Tax_Effective_ID} (optional, identifier-ref)</li>
	 *   <li>{@code IsWithoutCharge} (optional)</li>
	 *   <li>{@code Reason} (optional)</li>
	 *   <li>{@code IsAutoInvoice} (optional) — expected auto-invoice flag</li>
	 *   <li>{@code InvoiceRule} (optional) — expected invoice-rule code (e.g. {@code D} = AfterDelivery, {@code I} = Immediate)</li>
	 *   <li>{@code InvoiceRule_Override} (optional, null-allowed) — expected invoice-rule override; pass {@code null} to assert that no override is set</li>
	 *   <li>{@code IsFreightCost} (optional) — expected freight-cost flag, derived from the product's ProductType</li>
	 *   <li>{@code DeliveryDate} (optional) — expected delivery date</li>
	 *   <li>{@code C_Project_ID} (optional, identifier-ref, null-allowed) — expected project;
	 *       pass {@code null} to assert that no project is set</li>
	 *   <li>{@code PriceEntered_Override} (optional) — expected override price</li>
	 * </ul>
	 *
	 * <p>Example:
	 * <pre>{@code
	 * And validate C_Invoice_Candidate:
	 *   | C_Invoice_Candidate_ID.Identifier | InvoiceRule | IsAutoInvoice |
	 *   | invoiceCandidate                  | D           | true          |
	 * }</pre>
	 */
	@And("validate C_Invoice_Candidate:")
	public void validate_C_Invoice_Candidate(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final StepDefDataIdentifier invoiceCandidateIdentifier = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID);
					final I_C_Invoice_Candidate invoiceCandidateRecord = invoiceCandTable.get(invoiceCandidateIdentifier);

					final int maxSecondsToWait = 120;
					I_C_Invoice_Candidate updatedInvoiceCandidate;
					try
					{
						updatedInvoiceCandidate = StepDefUtil.tryAndWaitForItem(maxSecondsToWait, 1000, () -> isInvoiceCandidateUpdated(row));
					}
					catch (final Throwable e)
					{
						manuallyRecomputeInvoiceCandidate(e, row, maxSecondsToWait);
						updatedInvoiceCandidate = null;
					}

					try
					{
						if (updatedInvoiceCandidate == null)
						{
							updatedInvoiceCandidate = StepDefUtil.tryAndWaitForItem(5, 1000, () -> isInvoiceCandidateUpdated(row));
						}

						final I_C_Invoice_Candidate finalInvoiceCandidate = updatedInvoiceCandidate;

						final SoftAssertions softly = new SoftAssertions();

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyToInvoice()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoiceInUOM_Calc)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyToInvoiceInUOM_Calc()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyOrdered)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyOrdered()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyDelivered)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyDelivered()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyEntered)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyEntered()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoiceBeforeDiscount)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyToInvoiceBeforeDiscount()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyPicked)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyPicked()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyPickedInUOM)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyPickedInUOM()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyDeliveredInUOM)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyDeliveredInUOM()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice_Override)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyToInvoice_Override()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyInvoiced)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyInvoiced()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyInvoicedInUOM)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getQtyInvoicedInUOM()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_NetAmtToInvoice)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getNetAmtToInvoice()).isEqualTo(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_NetAmtInvoiced)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getNetAmtInvoiced()).as(I_C_Invoice_Candidate.COLUMNNAME_NetAmtInvoiced).isEqualByComparingTo(expected));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsError)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isError()).as(I_C_Invoice_Candidate.COLUMNNAME_IsError).isEqualTo(expected));

						row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_Order_ID)
								.map(orderTable::getId)
								.ifPresent(orderId -> softly.assertThat(finalInvoiceCandidate.getC_Order_ID()).isEqualTo(orderId.getRepoId()));

						final String orderLineIdentifier = DataTableUtil.extractNullableStringForColumnName(row, "OPT." + I_C_Invoice_Candidate.COLUMNNAME_C_OrderLine_ID + "." + TABLECOLUMN_IDENTIFIER);
						if (Check.isNotBlank(orderLineIdentifier))
						{
							final String orderLineIdentifierValue = DataTableUtil.nullToken2Null(orderLineIdentifier);
							if (orderLineIdentifierValue != null)
							{
								final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
								softly.assertThat(updatedInvoiceCandidate.getC_OrderLine_ID()).as("C_OrderLine_ID").isEqualTo(orderLine.getC_OrderLine_ID());
							}
							else
							{
								softly.assertThat(updatedInvoiceCandidate.getC_OrderLine_ID()).as("C_OrderLine_ID").isZero();
							}
						}

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_PaymentRule)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getPaymentRule()).isEqualTo(expected));

						row.getAsOptionalIdentifier(COLUMNNAME_M_Product_ID)
								.map(productTable::getId)
								.ifPresent(productId -> softly.assertThat(finalInvoiceCandidate.getM_Product_ID()).isEqualTo(productId.getRepoId()));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsDeliveryClosed)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isDeliveryClosed()).isEqualTo(expected));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_Processed)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isProcessed()).isEqualTo(expected));

						row.getAsOptionalBoolean(COLUMNNAME_ApprovalForInvoicing)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isApprovalForInvoicing())
										.as("ApprovalForInvoicing")
										.isEqualTo(expected));

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_Processed_Override)
								// pass the `null` placeholder to assert that NO override is set
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getProcessed_Override())
										.as("Processed_Override")
										.isEqualTo(DataTableUtil.nullToken2Null(expected)));

						row.getAsOptionalIdentifier(COLUMNNAME_C_Tax_Effective_ID)
								.map(taxTable::getId)
								.ifPresent(taxEffectiveId -> softly.assertThat(finalInvoiceCandidate.getC_Tax_Effective_ID()).isEqualTo(taxEffectiveId.getRepoId()));

						row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_Tax_ID)
								.map(taxTable::getId)
								.ifPresent(taxId -> softly.assertThat(finalInvoiceCandidate.getC_Tax_ID()).as("C_Tax_ID").isEqualTo(taxId.getRepoId()));

						// pass the `null` placeholder to assert that NO override is set
						row.getAsOptionalIdentifier(COLUMNNAME_C_Tax_Override_ID)
								.ifPresent(taxOverrideIdentifier -> {
									if (taxOverrideIdentifier.isNotNullPlaceholder())
									{
										softly.assertThat(finalInvoiceCandidate.getC_Tax_Override_ID())
												.as("C_Tax_Override_ID")
												.isEqualTo(taxTable.getId(taxOverrideIdentifier).getRepoId());
									}
									else
									{
										softly.assertThat(finalInvoiceCandidate.getC_Tax_Override_ID())
												.as("C_Tax_Override_ID")
												.isZero();
									}
								});

						row.getAsOptionalBoolean(COLUMNNAME_IsToClear)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isToClear()).isEqualTo(expected));

						row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_Project_ID)
								.ifPresent(projectIdentifier -> softly.assertThat(ProjectId.ofRepoIdOrNull(finalInvoiceCandidate.getC_Project_ID()))
										.as("C_Project_ID")
										.isEqualTo(projectIdentifier.lookupIdIn(projectTable)));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsWithoutCharge)
								.ifPresent(isWithoutCharge -> softly.assertThat(finalInvoiceCandidate.isWithoutCharge()).as("IsWithoutCharge").isEqualTo(isWithoutCharge));

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_Reason)
								.ifPresent(reason -> softly.assertThat(finalInvoiceCandidate.getReason()).as("Reason").isEqualTo(DataTableUtil.nullToken2Null(reason)));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsAutoInvoice)
								.ifPresent(isAutoInvoice -> softly.assertThat(finalInvoiceCandidate.isAutoInvoice()).as("IsAutoInvoice").isEqualTo(isAutoInvoice));

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_InvoiceRule)
								.ifPresent(invoiceRule -> softly.assertThat(finalInvoiceCandidate.getInvoiceRule()).as("InvoiceRule").isEqualTo(invoiceRule));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsError)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isError()).as("IsError").isEqualTo(expected));

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_ErrorMsg)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getErrorMsg()).as("ErrorMsg").contains(expected));

						// IsError/ErrorMsg are cleared again by the next "update invalid invoice candidates" run;
						// IsInvoicingError/InvoicingErrorMsg survive it and record that a "Create Invoices" run failed.
						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsInvoicingError)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.isInvoicingError()).as("IsInvoicingError").isEqualTo(expected));

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_InvoicingErrorMsg)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getInvoicingErrorMsg()).as("InvoicingErrorMsg").contains(expected));

						row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_PriceActual)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getPriceActual()).as("PriceActual").isEqualByComparingTo(expected));

						row.getAsOptionalString(I_C_Invoice_Candidate.COLUMNNAME_InvoiceRule_Override)
								.ifPresent(invoiceRuleOverride -> softly.assertThat(finalInvoiceCandidate.getInvoiceRule_Override())
										.as("InvoiceRule_Override")
										.isEqualTo(DataTableUtil.nullToken2Null(invoiceRuleOverride)));

						row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_IsFreightCost)
								.ifPresent(isFreightCost -> softly.assertThat(finalInvoiceCandidate.isFreightCost()).as("IsFreightCost").isEqualTo(isFreightCost));

						row.getAsOptionalLocalDate(I_C_Invoice_Candidate.COLUMNNAME_DeliveryDate)
								.ifPresent(deliveryDate -> softly.assertThat(TimeUtil.asLocalDate(finalInvoiceCandidate.getDeliveryDate())).as("DeliveryDate").isEqualTo(deliveryDate));

						row.getAsOptionalBigDecimal(COLUMNNAME_PriceEntered_Override)
								.ifPresent(expected -> softly.assertThat(finalInvoiceCandidate.getPriceEntered_Override()).as("PriceEntered_Override").isEqualByComparingTo(expected));

						softly.assertAll();
					}
					catch (final Throwable e)
					{
						wrapInvoiceCandidateRelatedException(e, invoiceCandidateRecord, invoiceCandidateIdentifier);
					}
				});
	}

	/** Summary returned by the last invoicing-process run. */
	private String lastInvoicingRunSummary;
	/** Whether the last invoicing-process run ended in error. */
	private boolean lastInvoicingRunWasError;

	/**
	 * Runs the {@code C_Invoice_Candidate_EnqueueSelectionForInvoicing} AD_Process and keeps its summary.
	 * <p>
	 * NOT the {@code process invoice candidates} step: that goes through {@code InvoiceService}, which discards
	 * the enqueue result, so the summary is not observable there.
	 */
	@When("run the invoicing process for invoice candidates:")
	public void run_invoicing_process(@NonNull final DataTable dataTable)
	{
		final ProcessExecutionResult result = executeInvoicingProcess(dataTable);

		assertThat(result.isError())
				.as("the invoicing run must not fail; summary=" + result.getSummary())
				.isFalse();

		recordInvoicingRun(result, "invoice candidates");
	}

	private void recordInvoicingRun(@NonNull final ProcessExecutionResult result, @NonNull final String label)
	{
		lastInvoicingRunWasError = result.isError();
		lastInvoicingRunSummary = result.getSummary();
		logger.info("INVOICING RUN FOR {}: isError={}, summary={}", label, lastInvoicingRunWasError, lastInvoicingRunSummary);
	}

	private ProcessExecutionResult executeInvoicingProcess(@NonNull final DataTable dataTable)
	{
		return executeInvoicingProcess(extractInvoiceCandidateIds(dataTable));
	}

	/** The invoice candidates of the {@code C_Invoice_Candidate_ID} column (comma-separated identifiers allowed) of all rows. */
	private Set<InvoiceCandidateId> extractInvoiceCandidateIds(@NonNull final DataTable dataTable)
	{
		final List<StepDefDataIdentifier> identifiers = new ArrayList<>();
		DataTableRows.of(dataTable).forEach(row -> identifiers.addAll(row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).toCommaSeparatedList()));
		return invoiceCandTable.getIds(identifiers);
	}

	/**
	 * The "related documents" entries of the shipment that open {@code C_Invoice_Candidate}s, as the WebUI shows them:
	 * the backend publishes every reference (no "seen window" tracking), the frontend merges references with the same
	 * key (target window + category) and keeps the one with the higher priority
	 * (see {@code DocumentReferencesRestController#evaluateAndPublishNow} and {@code frontend/src/utils/documentReferencesHelper.js}).
	 * Evaluated with the permissions of the WebUI user's role, like the WebUI does: the role's access SQL is added to the
	 * related-documents query, so a target where clause the access-SQL parser cannot handle fails here as it fails in the WebUI.
	 */
	private Map<RelatedDocumentsTargetWindow, RelatedDocuments> retrieveInvoiceCandidateEntriesOpenedFromShipment(@NonNull final String shipmentIdentifier)
	{
		final I_M_InOut shipment = shipmentTable.get(shipmentIdentifier);
		final RelatedDocumentsPermissions permissions = RelatedDocumentsPermissionsFactory.ofRolePermissions(retrieveWebUIUserRolePermissions());
		final RelatedDocumentsEvaluationContext context = RelatedDocumentsEvaluationContext.builder()
				.permissions(permissions)
				.doNotTrackSeenWindows(true)
				.build();

		final Map<RelatedDocumentsTargetWindow, RelatedDocuments> entriesByKey = new LinkedHashMap<>();
		relatedDocumentsFactory
				.getRelatedDocumentsCandidates(POZoomSource.of(InterfaceWrapperHelper.getPO(shipment)), permissions)
				.stream()
				.flatMap(candidateGroup -> candidateGroup.evaluateAndStream(context))
				.filter(relatedDocuments -> I_C_Invoice_Candidate.Table_Name.equals(relatedDocuments.getQuery().getZoomTableName()))
				.forEach(relatedDocuments -> entriesByKey.merge(
						relatedDocuments.getTargetWindow(),
						relatedDocuments,
						(existing, toAdd) -> toAdd.getPriority().isHigherThan(existing.getPriority()) ? toAdd : existing));
		return entriesByKey;
	}

	/** Permissions of the user {@code metasfresh} with the role {@code WebUI} (the user and role the WebUI logs in with). */
	private IUserRolePermissions retrieveWebUIUserRolePermissions()
	{
		return userRolePermissionsDAO.getUserRolePermissions(RoleId.WEBUI, UserId.METASFRESH, StepDefConstants.CLIENT_ID, SystemTime.asLocalDate());
	}

	/** The invoice candidates the user sees in the "related documents" entries of the shipment. */
	private Set<InvoiceCandidateId> retrieveInvoiceCandidateIdsOpenedFromShipment(@NonNull final String shipmentIdentifier)
	{
		return retrieveInvoiceCandidateEntriesOpenedFromShipment(shipmentIdentifier)
				.values()
				.stream()
				.flatMap(relatedDocuments -> getInvoiceCandidateIds(relatedDocuments).stream())
				.collect(ImmutableSet.toImmutableSet());
	}

	/** The invoice candidates a "related documents" entry opens, i.e. those matching its target where clause. */
	private ImmutableList<InvoiceCandidateId> getInvoiceCandidateIds(@NonNull final RelatedDocuments relatedDocuments)
	{
		return queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.filter(TypedSqlQueryFilter.<I_C_Invoice_Candidate>of(relatedDocuments.getQuery().getWhereClause()))
				.create()
				.listIds(InvoiceCandidateId::ofRepoId);
	}

	/**
	 * @cucumber.stepdef Asserts that the invoice candidates the WebUI lists in the shipment's "related documents"
	 * (after the frontend merge of entries with the same target window and category) are exactly the given ones.
	 * @cucumber.columns
	 *   <b>C_Invoice_Candidate_ID</b> — (required, identifier-ref, comma-separated list allowed) the expected invoice candidates<br>
	 * @cucumber.depends StepDefData: M_InOut_StepDefData, C_Invoice_Candidate_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then the related invoice candidates of shipment "shipment1" are:
	 *   | C_Invoice_Candidate_ID |
	 *   | ic_G1, ic_G2           |
	 * </pre>
	 */
	@Then("the related invoice candidates of shipment {string} are:")
	public void related_invoice_candidates_of_shipment_are(@NonNull final String shipmentIdentifier, @NonNull final DataTable dataTable)
	{
		assertThat(retrieveInvoiceCandidateIdsOpenedFromShipment(shipmentIdentifier))
				.as("C_Invoice_Candidates listed in the related documents of shipment " + shipmentIdentifier)
				.containsExactlyInAnyOrderElementsOf(extractInvoiceCandidateIds(dataTable));
	}

	/**
	 * @cucumber.stepdef Asserts how many related-documents entries (distinct target window + category, after the
	 * frontend merge) open invoice candidates for the shipment.
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then shipment "shipment1" has 1 related documents entry to the invoice candidates
	 * </pre>
	 */
	@Then("shipment {string} has {int} related documents entry/entries to the invoice candidates")
	public void shipment_has_n_related_documents_entries_to_invoice_candidates(@NonNull final String shipmentIdentifier, final int expectedCount)
	{
		assertThat(retrieveInvoiceCandidateEntriesOpenedFromShipment(shipmentIdentifier))
				.as("related documents entries to C_Invoice_Candidate of shipment " + shipmentIdentifier)
				.hasSize(expectedCount);
	}

	/**
	 * @cucumber.stepdef Invoices all invoice candidates the user gets when opening the shipment's "related documents"
	 * entry to the invoice candidates, and records the outcome (asserts nothing).
	 * Follow with {@code the invoicing run failed} / {@code the invoicing run succeeded}.
	 * @cucumber.depends StepDefData: M_InOut_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When run the invoicing process for the invoice candidates opened from the shipment "shipment1"
	 * </pre>
	 */
	@When("run the invoicing process for the invoice candidates opened from the shipment {string}")
	public void run_invoicing_process_for_shipment_candidates(@NonNull final String shipmentIdentifier)
	{
		final ProcessExecutionResult result = executeInvoicingProcess(retrieveInvoiceCandidateIdsOpenedFromShipment(shipmentIdentifier));
		recordInvoicingRun(result, "shipment " + shipmentIdentifier);
	}

	/**
	 * @cucumber.stepdef Invoices only the invoice candidates the user ticks (partial selection) and records the outcome, asserts nothing.
	 * Follow with {@code the invoicing run failed} / {@code the invoicing run succeeded}.
	 * @cucumber.depends StepDefData: C_Invoice_Candidate_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When run the invoicing process for the invoice candidates "ic_G1, ic_bonus"
	 * </pre>
	 */
	@When("run the invoicing process for the invoice candidates {string}")
	public void run_invoicing_process_for_invoice_candidates(@NonNull final String invoiceCandidateIdentifiers)
	{
		final ProcessExecutionResult result = executeInvoicingProcess(invoiceCandTable.getIds(StepDefDataIdentifier.ofCommaSeparatedString(invoiceCandidateIdentifiers)));
		recordInvoicingRun(result, invoiceCandidateIdentifiers);
	}

	/**
	 * @cucumber.stepdef Asserts that the last invoicing-process run (started by one of the {@code run the invoicing process ...} steps) ended in error.
	 * @cucumber.depends Step: a preceding {@code run the invoicing process for ...} step
	 * @cucumber.example
	 * <pre>
	 * Then the invoicing run failed
	 * </pre>
	 */
	@Then("the invoicing run failed")
	public void invoicing_run_failed()
	{
		assertThat(lastInvoicingRunWasError).as("invoicing run isError; summary=" + lastInvoicingRunSummary).isTrue();
	}

	/**
	 * @cucumber.stepdef Asserts that the last invoicing-process run (started by one of the {@code run the invoicing process ...} steps) ended without error.
	 * @cucumber.depends Step: a preceding {@code run the invoicing process for ...} step
	 * @cucumber.example
	 * <pre>
	 * Then the invoicing run succeeded
	 * </pre>
	 */
	// NOTE: weak by design - async failures (e.g. EN16931 BR-27) surface only in AD_Issue, so this passes even in the RED case.
	// RED/GREEN discrimination rests on the downstream "C_Invoice are found" + PDF-email + BT-146/BT-129 assertions, not on this step.
	@Then("the invoicing run succeeded")
	public void invoicing_run_succeeded()
	{
		assertThat(lastInvoicingRunWasError).as("invoicing run isError; summary=" + lastInvoicingRunSummary).isFalse();
	}

	private ProcessExecutionResult executeInvoicingProcess(@NonNull final Collection<InvoiceCandidateId> invoiceCandidateIds)
	{
		Check.assumeNotEmpty(invoiceCandidateIds, "at least one C_Invoice_Candidate_ID is required");

		final AdProcessId processId = Services.get(IADProcessDAO.class)
				.retrieveProcessIdByValue("C_Invoice_Candidate_EnqueueSelectionForInvoicing");
		assertThat(processId).as("AD_Process C_Invoice_Candidate_EnqueueSelectionForInvoicing must exist").isNotNull();

		final String whereClause = COLUMNNAME_C_Invoice_Candidate_ID + " IN (" + RepoIdAwares.toCommaSeparatedString(invoiceCandidateIds) + ")";

		final ProcessExecutionResult result;
		try (final IAutoCloseable ignore = Loggables.temporarySetLoggable(new LogbackLoggable(logger, Level.INFO)))
		{
			result = ProcessInfo.builder()
					.setCtx(createInvoicingProcessCtx())
					.setAD_Process_ID(processId)
					.setWhereClause(whereClause)
					.buildAndPrepareExecution()
					.executeSync()
					.getResult();
		}

		return result;
	}

	/** Variant for a selection in which every candidate is skipped: the process errors, but must still say why. */
	@When("run the invoicing process and expect nothing invoiced for invoice candidates:")
	public void run_invoicing_process_expecting_nothing_invoiced(@NonNull final DataTable dataTable)
	{
		final ProcessExecutionResult result = executeInvoicingProcess(dataTable);

		assertThat(result.isError())
				.as("the run must report an error when NOTHING could be invoiced; summary=" + result.getSummary())
				.isTrue();

		lastInvoicingRunSummary = result.getSummary();
		logger.info("Invoicing run summary (nothing invoiced): {}", lastInvoicingRunSummary);
	}

	/**
	 * The process selects with {@code addOnlyContextClient()} + {@code Access.READ}, so without a client, org, user
	 * AND role the selection comes back empty. copyCtx (not deriveCtx): the ctx must carry the values itself.
	 * Same construction as {@code M_ShipmentSchedule_StepDef#createProcessCtx()}.
	 */
	private Properties createInvoicingProcessCtx()
	{
		final Properties processCtx = Env.copyCtx(Env.getCtx());
		Env.setClientId(processCtx, StepDefConstants.CLIENT_ID);
		Env.setOrgId(processCtx, StepDefConstants.ORG_ID);
		Env.setLoggedUserId(processCtx, UserId.METASFRESH);
		Env.setContext(processCtx, Env.CTXNAME_AD_Role_ID, RoleId.WEBUI.getRepoId());

		return processCtx;
	}

	/** Asserts the last invoicing run's summary mentions each given fragment. */
	@Then("the invoicing run summary contains:")
	public void invoicing_run_summary_contains(@NonNull final DataTable dataTable)
	{
		assertThat(lastInvoicingRunSummary)
				.as("no invoicing run summary captured -- run the invoicing process step first")
				.isNotNull();

		final SoftAssertions softly = new SoftAssertions();
		for (final String expectedFragment : dataTable.asList(String.class))
		{
			softly.assertThat(lastInvoicingRunSummary)
					.as("invoicing run summary must mention " + expectedFragment)
					.contains(expectedFragment);
		}
		softly.assertAll();
	}

	@And("process invoice candidates")
	public void process_invoice_cand(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					try (final IAutoCloseable ignore = Loggables.temporarySetLoggable(new LogbackLoggable(logger, Level.INFO)))
					{
						final @NonNull List<StepDefDataIdentifier> invoiceCandIdentifiers = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).toCommaSeparatedList();
						final ImmutableSet<InvoiceCandidateId> invoiceCandidateIds = invoiceCandIdentifiers.stream()
								.map(invoiceCandTable::getId)
								.collect(ImmutableSet.toImmutableSet());

						generateInvoices(invoiceCandidateIds);
					}
				});
	}

	public void generateInvoices(final ImmutableSet<InvoiceCandidateId> invoiceCandidateIds)
	{
		Check.assumeNotEmpty(invoiceCandidateIds, "invoiceCandidateIds is not empty");

		waitUntilValid(invoiceCandidateIds, 120);
		invoiceService.generateInvoicesFromInvoiceCandidateIds(invoiceCandidateIds);
	}

	/**
	 * Like {@link #generateInvoices(ImmutableSet)}, but the invoices are dated {@code dateInvoiced}, as when the user sets the invoice date on invoicing.
	 * The invoices are created asynchronously; the caller waits for them.
	 */
	public void generateInvoices(final ImmutableSet<InvoiceCandidateId> invoiceCandidateIds, @NonNull final LocalDate dateInvoiced)
	{
		Check.assumeNotEmpty(invoiceCandidateIds, "invoiceCandidateIds is not empty");

		waitUntilValid(invoiceCandidateIds, 120);

		final PlainInvoicingParams invoicingParams = new PlainInvoicingParams();
		invoicingParams.setIgnoreInvoiceSchedule(false);
		invoicingParams.setDateInvoiced(dateInvoiced);

		final PInstanceId invoiceCandidatesSelectionId = DB.createT_Selection(invoiceCandidateIds, Trx.TRXNAME_None);
		invoiceCandBL.enqueueForInvoicing()
				.setContext(Env.getCtx())
				.setFailIfNothingEnqueued(true)
				.setInvoicingParams(invoicingParams)
				.prepareAndEnqueueSelection(invoiceCandidatesSelectionId);
	}

	@And("invoice candidates are not billable")
	public void check_not_billable(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps(String.class, String.class);

		for (final Map<String, String> row : tableRows)
		{
			final String invoiceCandIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_Invoice_Candidate_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_C_Invoice_Candidate invoiceCandidate = invoiceCandTable.get(invoiceCandIdentifier);

			final InvoiceCandidateId invoiceCandidateId = InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID());

			ImmutableSet<InvoiceId> invoiceIds = ImmutableSet.of();
			try
			{
				invoiceIds = invoiceService.generateInvoicesFromInvoiceCandidateIds(ImmutableSet.of(invoiceCandidateId));
			}
			catch (final AdempiereException adempiereException)
			{
				assertThat(adempiereException.getMessage()).contains("Es wurden keine fakturierbaren Datensätze ausgewählt.");
			}

			assertThat(invoiceIds.size()).isZero();
		}
	}

	@And("^after not more than (.*)s locate up2date invoice candidates by order line:$")
	public void locate_invoice_candidate(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> findInvoiceCandidateByOrderLine(timeoutSec, row));
	}

	@And("^after not more than (.*)s locate invoice candidates by order id:$")
	public void locate_invoice_candidate_by_order_id(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		DataTableRows.of(dataTable)
				.forEach(row -> findInvoiceCandidateByOrderId(timeoutSec, row));
	}

	/**
	 * Waits until the active {@code C_Invoice_Candidate}s with the given {@code ExternalHeaderId} exist (polled every 500 ms, up to the given
	 * number of seconds) and registers them under the given identifier. Typically used after the invoice candidates were created through the REST API.
	 * <p>
	 * Columns (both required):
	 * <ul>
	 * <li>{@code C_Invoice_Candidate_ID.Identifier}: identifier (or comma-separated identifiers, one per found record) to register the candidate(s) under.</li>
	 * <li>{@code ExternalHeaderId}: the external header id to search for. It may contain {@code @name@} tokens of the REST test context
	 * (e.g. a value saved by an earlier REST step); they are resolved on each run, so the id can be unique per run and the scenario can be repeated.</li>
	 * </ul>
	 * The step waits until the number of found candidates equals the number of given identifiers; with more than one candidate the
	 * assignment of identifiers to records is not ordered.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And after not more than 60s, locate C_Invoice_Candidates by externalHeaderId
	 *   | C_Invoice_Candidate_ID.Identifier | ExternalHeaderId |
	 *   | ic1                               | @billPValue@_H   |
	 * </pre>
	 */
	@And("^after not more than (.*)s, locate C_Invoice_Candidates by externalHeaderId$")
	public void locate_invoice_candidate_by_externalHeaderId(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		for (final Map<String, String> tableRow : dataTable.asMaps())
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> loadInvoiceCandidatesByExternalHeaderId(tableRow));
		}
	}

	/**
	 * Marks the given invoice candidates as "to recompute" and waits until the async updater has recomputed them.
	 *
	 * <p>This is the regular recompute path, e.g. what happens after a shipment or an order line change. Use it when a
	 * scenario needs a recompute and no business step triggers one, e.g. for an already invoiced candidate.</p>
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <ul>
	 *     <li>{@code C_Invoice_Candidate_ID} — required, identifier of the invoice candidate</li>
	 *   </ul>
	 * @cucumber.example
	 * <pre>
	 * And after not more than 60s, C_Invoice_Candidates are invalidated and recomputed:
	 *   | C_Invoice_Candidate_ID |
	 *   | ic_1                   |
	 * </pre>
	 */
	@And("^after not more than (.*)s, C_Invoice_Candidates are invalidated and recomputed:$")
	public void invalidate_and_recompute(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
			final InvoiceCandidateId invoiceCandidateId = InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID());

			final int noOfInvalidatedCandidates = invoiceCandDAO.invalidateCand(invoiceCandidate);
			assertThat(noOfInvalidatedCandidates).as("invalidated candidates for %s", invoiceCandidateId).isEqualTo(1);

			waitUntilValid(invoiceCandidateId, timeoutSec);
			InterfaceWrapperHelper.refresh(invoiceCandidate);
		});
	}

	@And("^after not more than (.*)s, C_Invoice_Candidates are not marked as 'to recompute'$")
	public void check_not_marked_as_to_recompute(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					StepDefUtil.tryAndWaitForItem(timeoutSec, 500,
							() -> isInvoiceCandidateUpdated(row));
					// StepDefUtil.tryAndWait(timeoutSec, 500, () -> isInvoiceCandidateUpdated(row));
				});

	}

	/**
	 * Asserts the {@code LineAggregationKey} relationship across the listed invoice candidates.
	 * The line aggregation key is the value the invoicing engine groups invoice lines by: two ICs
	 * with the same key merge into one invoice line, two with different keys split into separate lines.
	 * This is the deterministic mechanism behind F01010.4's per-line GL account override — with the
	 * override added to the line-key aggregation (C_Aggregation 540003), ICs that differ only by
	 * {@code C_ElementValue_Override_ID} get different keys (→ split), while equal overrides keep an
	 * equal key (→ merge). Requires the partner to use aggregation 540003 as its line aggregation.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Invoice_Candidate_ID</b> — (required, identifier-ref) the invoice candidates to compare<br>
	 * @cucumber.example
	 * <pre>
	 * Then C_Invoice_Candidate LineAggregationKeys are different:
	 *   | C_Invoice_Candidate_ID |
	 *   | invoiceCand_a          |
	 *   | invoiceCand_b          |
	 * </pre>
	 */
	@And("^C_Invoice_Candidate LineAggregationKeys are (equal|different):$")
	public void assertLineAggregationKeys(@NonNull final String relation, @NonNull final DataTable dataTable)
	{
		// Collect the candidates and wait until the (async) recompute triggered by the override change
		// has cleared, so LineAggregationKey reflects the current C_ElementValue_Override_ID.
		final List<I_C_Invoice_Candidate> invoiceCandidates = new ArrayList<>();
		final ImmutableSet.Builder<InvoiceCandidateId> idsBuilder = ImmutableSet.builder();
		DataTableRows.of(dataTable).forEach(row -> {
			final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
			invoiceCandidates.add(invoiceCandidate);
			idsBuilder.add(InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID()));
		});
		waitUntilValid(idsBuilder.build(), 120);

		final List<String> keys = new ArrayList<>();
		for (final I_C_Invoice_Candidate invoiceCandidate : invoiceCandidates)
		{
			InterfaceWrapperHelper.refresh(invoiceCandidate);
			final String key = invoiceCandidate.getLineAggregationKey();
			assertThat(key)
					.as("LineAggregationKey must be computed for C_Invoice_Candidate_ID=%s", invoiceCandidate.getC_Invoice_Candidate_ID())
					.isNotBlank();
			keys.add(key);
		}

		final int distinct = new LinkedHashSet<>(keys).size();
		if ("equal".equals(relation))
		{
			assertThat(distinct).as("all LineAggregationKeys must be EQUAL, but were: %s", keys).isEqualTo(1);
		}
		else
		{
			assertThat(distinct).as("all LineAggregationKeys must be DIFFERENT, but were: %s", keys).isEqualTo(keys.size());
		}
	}

	/**
	 * Loads the invoice candidate for the given return inout, optionally filtered by product.
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code M_InOut_ID.Identifier} – identifier of the vendor/customer return inout</li>
	 *   <li>{@code C_Invoice_Candidate_ID.Identifier} – identifier under which to store the found IC</li>
	 * </ul>
	 *
	 * <p>Optional columns:
	 * <ul>
	 *   <li>{@code OPT.M_Product_ID.Identifier} – when present, filters ICs by this product; required when
	 *       the return generates multiple ICs (e.g. packing-material lines alongside the product line)</li>
	 *   <li>{@code OPT.M_InOutLine_ID} – when present, narrows the lookup to the ICs of this specific
	 *       return line (registered via {@code OPT.M_InOutLine_ID} on the "validate the created
	 *       material receipt lines" step); required (instead of {@code OPT.M_Product_ID.Identifier}) when the
	 *       return has several lines of the SAME product (e.g. two different batches returned in one visit) —
	 *       {@code QtyDelivered}/{@code QtyOrdered} cannot disambiguate them because they are only populated by
	 *       the candidate's own async recompute, not at creation time</li>
	 * </ul>
	 *
	 * @return {@code true} if exactly one matching IC was found and stored; {@code false} if none found yet
	 */
	private boolean loadCreditMemoCandidate(@NonNull final DataTableRow row)
	{
		final int returnInOutId = row.getAsIdentifier(I_M_InOut.COLUMNNAME_M_InOut_ID).lookupNotNullIn(shipmentTable).getM_InOut_ID();

		// narrows to exactly this return line's own ICs when given (reliable even before the async qty recompute
		// lands); otherwise falls back to a M_InOut(+product)-scoped query
		final List<I_C_Invoice_Candidate> matchingCandidates = row.getAsOptionalIdentifier(I_M_InOutLine.COLUMNNAME_M_InOutLine_ID)
				.map(inoutLineTable::get)
				.map(invoiceCandDAO::retrieveInvoiceCandidatesForInOutLine)
				.orElseGet(() -> {
					final IQueryBuilder<I_C_Invoice_Candidate> queryBuilder = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
							.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_M_InOut_ID, returnInOutId);

					// Optional product filter — required when the return generates multiple ICs (packing-material lines alongside the product IC)
					row.getAsOptionalIdentifier(COLUMNNAME_M_Product_ID)
							.map(productIdentifier -> productIdentifier.lookupNotNullIn(productTable))
							.ifPresent(product -> queryBuilder.addEqualsFilter(COLUMNNAME_M_Product_ID, product.getM_Product_ID()));

					return queryBuilder.create().list();
				});

		// pass OPT.M_InOutLine_ID / OPT.M_Product_ID.Identifier to narrow the lookup whenever the
		// return generates several ICs (e.g. HU packing-material lines alongside the product line)
		assertThat(matchingCandidates).as("invoice candidates for row %s", row).hasSizeLessThanOrEqualTo(1);

		if (matchingCandidates.isEmpty())
		{
			return false;
		}

		invoiceCandTable.putOrReplace(row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID), matchingCandidates.get(0));

		return true;
	}

	/**
	 * Closes the one invoice candidate by hand, like the user's "close" action does for it (the WebUI process calls the plural {@code closeInvoiceCandidates}).
	 * <p>
	 * Runs in one transaction, like that process does: the recompute marker written by the close becomes visible only together with {@code Processed_Override=Y}.
	 * Without a transaction the async recompute could load the candidate between the two commits and later save its stale {@code Processed=N} over the close.
	 */
	@And("^the C_Invoice_Candidate identified by (.*) is closed by hand$")
	public void closeInvoiceCandidateByHand(@NonNull final String invoiceCandIdentifier)
	{
		final I_C_Invoice_Candidate invoiceCandidate = invoiceCandTable.get(invoiceCandIdentifier);
		trxManager.runInNewTrx(() -> {
			InterfaceWrapperHelper.setThreadInheritedTrxName(invoiceCandidate);
			InterfaceWrapperHelper.refresh(invoiceCandidate);
			invoiceCandBL.closeInvoiceCandidate(invoiceCandidate);
		});
	}

	/**
	 * Writes the given columns of invoice candidates with plain SQL: no model interceptor, no invalidation, no recompute.
	 * For a stored state the application does not write on its own, such as an {@code Updated} timestamp in the past.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Invoice_Candidate_ID.Identifier</b> — (required) the candidate<br>
	 *   <b>OPT.Updated</b> — (optional) instant, e.g. {@code 2026-01-01T00:00:00Z}<br>
	 *   <b>OPT.C_Tax_Override_ID</b> — (optional) the tax override's numeric ID, e.g. {@code 100} (Tax_Not_Found)<br>
	 *   <b>OPT.Processed</b> — (optional) boolean, written to both {@code Processed} and {@code Processed_Calc}, e.g. to restore the state of a candidate stored before a rule existed<br>
	 *   <b>OPT.Price_UOM_ID</b> — (optional) UOM code (X12DE355), e.g. {@code PCE}; for candidates created without a price UOM (e.g. via REST)<br>
	 * @cucumber.example
	 * <pre>
	 * And update C_Invoice_Candidate by plain SQL, without interceptors or recompute:
	 *   | C_Invoice_Candidate_ID.Identifier | OPT.Updated          |
	 *   | ic1                               | 2026-01-01T00:00:00Z |
	 * </pre>
	 */
	@And("update C_Invoice_Candidate by plain SQL, without interceptors or recompute:")
	public void update_C_Invoice_Candidate_by_plain_SQL(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
					final int invoiceCandidateId = invoiceCandidate.getC_Invoice_Candidate_ID();

					row.getAsOptionalInstantTimestamp(I_C_Invoice_Candidate.COLUMNNAME_Updated)
							.ifPresent(updated -> DB.executeUpdateAndThrowExceptionOnFail(
									"UPDATE C_Invoice_Candidate SET Updated = ? WHERE C_Invoice_Candidate_ID = ?",
									new Object[] { updated, invoiceCandidateId },
									ITrx.TRXNAME_None));

					row.getAsOptionalInt(I_C_Invoice_Candidate.COLUMNNAME_C_Tax_Override_ID)
							.ifPresent(taxId -> DB.executeUpdateAndThrowExceptionOnFail(
									"UPDATE C_Invoice_Candidate SET C_Tax_Override_ID = ? WHERE C_Invoice_Candidate_ID = ?",
									new Object[] { taxId, invoiceCandidateId },
									ITrx.TRXNAME_None));

					row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_Processed)
							.ifPresent(processed -> DB.executeUpdateAndThrowExceptionOnFail(
									"UPDATE C_Invoice_Candidate SET Processed = ?, Processed_Calc = ? WHERE C_Invoice_Candidate_ID = ?",
									new Object[] { processed ? "Y" : "N", processed ? "Y" : "N", invoiceCandidateId },
									ITrx.TRXNAME_None));

					row.getAsOptionalUOMCode(I_C_Invoice_Candidate.COLUMNNAME_Price_UOM_ID)
							.ifPresent(uomCode -> DB.executeUpdateAndThrowExceptionOnFail(
									"UPDATE C_Invoice_Candidate SET Price_UOM_ID = ? WHERE C_Invoice_Candidate_ID = ?",
									new Object[] { uomDAO.getByX12DE355(uomCode).getC_UOM_ID(), invoiceCandidateId },
									ITrx.TRXNAME_None));

					InterfaceWrapperHelper.refresh(invoiceCandidate);
				});
	}

	/**
	 * Asserts the stored state of invoice candidates as it is right now, i.e. without waiting for a pending recompute
	 * (unlike {@code validate C_Invoice_Candidate:}, which waits for it and so cannot see a state that the recompute corrects).
	 * Use it together with {@code new "UpdateInvalidInvoiceCandidatesWorkpackageProcessor" workpackages are held}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>C_Invoice_Candidate_ID.Identifier</b> — (required) the candidate<br>
	 *   <b>OPT.Processed</b> — (optional) boolean<br>
	 *   <b>OPT.ApprovalForInvoicing</b> — (optional) boolean<br>
	 *   <b>OPT.IsToRecompute</b> — (optional) boolean: whether the candidate is queued for recompute ({@code C_Invoice_Candidate_Recompute}) right now<br>
	 * @cucumber.example
	 * <pre>
	 * And validate C_Invoice_Candidate as stored right now, without waiting for its recompute:
	 *   | C_Invoice_Candidate_ID.Identifier | OPT.Processed | OPT.ApprovalForInvoicing |
	 *   | ic1                               | false         | true                     |
	 * </pre>
	 */
	@And("validate C_Invoice_Candidate as stored right now, without waiting for its recompute:")
	public void validate_C_Invoice_Candidate_as_stored_now(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final I_C_Invoice_Candidate invoiceCandidateRecord = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
					InterfaceWrapperHelper.refresh(invoiceCandidateRecord);

					final SoftAssertions softly = new SoftAssertions();
					row.getAsOptionalBoolean(I_C_Invoice_Candidate.COLUMNNAME_Processed)
							.ifPresent(expected -> softly.assertThat(invoiceCandidateRecord.isProcessed()).as("Processed").isEqualTo(expected));
					row.getAsOptionalBoolean(COLUMNNAME_ApprovalForInvoicing)
							.ifPresent(expected -> softly.assertThat(invoiceCandidateRecord.isApprovalForInvoicing()).as("ApprovalForInvoicing").isEqualTo(expected));
					row.getAsOptionalBoolean("IsToRecompute")
							.ifPresent(expected -> softly.assertThat(invoiceCandDAO.isToRecompute(invoiceCandidateRecord)).as("IsToRecompute").isEqualTo(expected));
					softly.assertAll();
				});
	}

	@And("update invoice candidates")
	public void update_invoice_candidates(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(this::updateInvoiceCandidate);
	}

	/**
	 * Enqueues the given invoice candidates for invoicing and waits until each is processed.
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code C_Invoice_Candidate_ID.Identifier} – identifier of the invoice candidate to process</li>
	 * </ul>
	 *
	 * <p>Optional columns:
	 * <ul>
	 *   <li>{@code OPT.IgnoreInvoiceSchedule} – {@code Y}/{@code N}; when {@code Y} the enqueuer bypasses the
	 *       date-based schedule-skip filter (e.g. for {@code CustomerScheduleAfterDelivery} candidates that
	 *       are scheduled in the future). Does NOT affect {@code InvoiceRule=Manual} candidates — see
	 *       {@code OPT.IsInvoiceManualRule}. Default: {@code N}.</li>
	 *   <li>{@code OPT.IsInvoiceManualRule} – {@code Y}/{@code N}; when {@code Y} the enqueuer includes
	 *       invoice candidates whose effective rule is {@code Manual} (which carry {@code DateToInvoice=NULL}).
	 *       Default: {@code N}.</li>
	 *   <li>{@code OPT.IsUpdateLocationAndContactForInvoice} – {@code Y}/{@code N}. Default: {@code N}.</li>
	 *   <li>{@code OPT.IsDeliveryDateAsInvoiceDate} – {@code Y}/{@code N}. Default: not set.</li>
	 *   <li>{@code OPT.DateInvoiced} – override invoice date (ISO local date).</li>
	 *   <li>{@code OPT.OverrideDueDate} – override due date (ISO local date).</li>
	 *   <li>{@code OPT.IsCompleteInvoices} – {@code Y}/{@code N}. Default: {@code Y} (complete the invoice).</li>
	 *   <li>{@code OPT.QtyInvoiced} – if set, waits until the candidate's {@code QtyInvoiced} reaches this value
	 *       instead of waiting for {@code Processed=true}.</li>
	 *   <li>{@code IncludeSameRecordCandidates} – {@code Y}: also enqueues, in the same selection, the other unprocessed candidates
	 *       of the same record and currency (e.g. the refund candidates of one term, one per project), so they are invoiced together. Default: {@code N}.</li>
	 * </ul>
	 *
	 * <p>Example:
	 * <pre>{@code
	 * When process invoice candidates and wait 60s for C_Invoice_Candidate to be processed
	 *   | C_Invoice_Candidate_ID.Identifier | OPT.IsInvoiceManualRule |
	 *   | ic_1                              | Y                       |
	 * }</pre>
	 */
	@And("^process invoice candidates and wait (.*)s for C_Invoice_Candidate to be processed$")
	public void process_invoice_cand(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.forEach(row -> {
					final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
					InterfaceWrapperHelper.refresh(invoiceCandidate);

					final boolean isUpdateLocationAndContactForInvoice = row.getAsOptionalBoolean(PARA_IsUpdateLocationAndContactForInvoice).orElse(false);
					final boolean ignoreInvoiceSchedule = row.getAsOptionalBoolean(PARA_IgnoreInvoiceSchedule).orElse(false);
					final boolean isInvoiceManualRule = row.getAsOptionalBoolean(PARA_IsInvoiceManualRule).orElse(false);

					final InvoiceCandidateId invoiceCandidateId = InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID());

					final ImmutableList.Builder<Integer> selectedIds = ImmutableList.<Integer>builder().add(invoiceCandidateId.getRepoId());
					if (row.getAsOptionalBoolean("IncludeSameRecordCandidates").orElse(false))
					{
						queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
								.addOnlyActiveRecordsFilter()
								.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_AD_Table_ID, invoiceCandidate.getAD_Table_ID())
								.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_Record_ID, invoiceCandidate.getRecord_ID())
								.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_Currency_ID, invoiceCandidate.getC_Currency_ID())
								.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_Processed, false)
								.addNotEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_Invoice_Candidate_ID, invoiceCandidate.getC_Invoice_Candidate_ID())
								.create()
								.listIds()
								.forEach(selectedIds::add);
					}
					final PInstanceId invoiceCandidatesSelectionId = DB.createT_Selection(selectedIds.build(), Trx.TRXNAME_None);

					final PlainInvoicingParams invoicingParams = new PlainInvoicingParams();
					invoicingParams.setIgnoreInvoiceSchedule(ignoreInvoiceSchedule);
					invoicingParams.setInvoiceManualRule(isInvoiceManualRule);
					invoicingParams.setUpdateLocationAndContactForInvoice(isUpdateLocationAndContactForInvoice);
					row.getAsOptionalBoolean(PARA_IsDeliveryDateAsInvoiceDate).ifPresent(invoicingParams::setDeliveryDateAsInvoiceDate);
					row.getAsOptionalLocalDate(PARA_DateInvoiced).ifPresent(invoicingParams::setDateInvoiced);
					row.getAsOptionalLocalDate(PARA_OverrideDueDate).ifPresent(invoicingParams::setOverrideDueDate);
					row.getAsOptionalBoolean(PARA_IsPartialInvoice).ifPresent(invoicingParams::setIsPartialInvoice);

					final boolean completeInvoices = row.getAsOptionalBoolean(PARA_IsCompleteInvoices).orElse(true);
					invoicingParams.setCompleteInvoices(completeInvoices);

					StepDefUtil.tryAndWait(timeoutSec, 500, () -> checkNotMarkedAsToRecompute(invoiceCandidate));

					try
					{
						invoiceCandBL.enqueueForInvoicing()
								.setContext(Env.getCtx())
								.setFailIfNothingEnqueued(true)
								.setInvoicingParams(invoicingParams)
								.prepareAndEnqueueSelection(invoiceCandidatesSelectionId);
					}
					catch (final AdempiereException adempiereException)
					{
						logCurrentContext(invoiceCandidate, row);
						throw adempiereException;
					}

					//wait for the invoice to be created
					StepDefUtil.tryAndWait(timeoutSec, 500, () -> isInvoiceCandidateProcessed(invoiceCandidate, row), () -> logCurrentContext(invoiceCandidate, row));

					DB.deleteT_Selection(invoiceCandidatesSelectionId, Trx.TRXNAME_None);
				});
	}

	/**
	 * Enqueues the given invoice candidates for invoicing with both {@code IgnoreInvoiceSchedule=false}
	 * and {@code IsInvoiceManualRule=false} (the defaults), then asserts that each candidate remains
	 * <em>unprocessed</em> for the full timeout period and that no {@code C_Invoice} was created for it.
	 *
	 * <p>Use this step to verify that an {@code InvoiceRule=Manual} candidate is correctly skipped when the
	 * dedicated "invoice manual rule" flag is not set (TC1 of the Manual InvoiceRule feature).
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code C_Invoice_Candidate_ID.Identifier} – identifier of the invoice candidate to check</li>
	 * </ul>
	 *
	 * <p>Optional columns:
	 * <ul>
	 *   <li>{@code OPT.IsCompleteInvoices} – {@code Y}/{@code N}. Default: {@code Y}.</li>
	 * </ul>
	 *
	 * <p>Example:
	 * <pre>{@code
	 * And process invoice candidates and verify C_Invoice_Candidate is not processed after 5s
	 *   | C_Invoice_Candidate_ID.Identifier |
	 *   | ic_1                              |
	 * }</pre>
	 */
	@And("^process invoice candidates and verify C_Invoice_Candidate is not processed after (.*)s$")
	public void process_invoice_cand_verify_not_processed(final int waitSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		for (final DataTableRow row : DataTableRows.of(dataTable).toList())
		{
			final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
			InterfaceWrapperHelper.refresh(invoiceCandidate);

			final InvoiceCandidateId invoiceCandidateId = InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID());

			final PInstanceId invoiceCandidatesSelectionId = DB.createT_Selection(ImmutableList.of(invoiceCandidateId.getRepoId()), Trx.TRXNAME_None);

			final PlainInvoicingParams invoicingParams = new PlainInvoicingParams();
			invoicingParams.setIgnoreInvoiceSchedule(false);
			invoicingParams.setInvoiceManualRule(false); // Manual is invoiced ONLY when this flag is true
			invoicingParams.setCompleteInvoices(row.getAsOptionalBoolean(PARA_IsCompleteInvoices).orElse(true));

			StepDefUtil.tryAndWait(waitSec, 500, () -> checkNotMarkedAsToRecompute(invoiceCandidate));

			// Attempt to enqueue with both bypass flags off.
			// For InvoiceRule=Manual candidates the Manual-rule gate excludes this candidate
			// so nothing is enqueued (no exception is thrown because setFailIfNothingEnqueued=false).
			try
			{
				invoiceCandBL.enqueueForInvoicing()
						.setContext(Env.getCtx())
						.setFailIfNothingEnqueued(false)
						.setInvoicingParams(invoicingParams)
						.prepareAndEnqueueSelection(invoiceCandidatesSelectionId);
			}
			catch (final AdempiereException adempiereException)
			{
				logCurrentContext(invoiceCandidate, row);
				throw adempiereException;
			}
			finally
			{
				DB.deleteT_Selection(invoiceCandidatesSelectionId, Trx.TRXNAME_None);
			}

			// Wait for the full timeout, then assert that the candidate was NOT processed
			// AND that no C_Invoice was created for it (independent evidence beyond the IsProcessed flag).
			Thread.sleep(waitSec * 1000L);
			InterfaceWrapperHelper.refresh(invoiceCandidate);
			Assertions.assertThat(invoiceCandidate.isProcessed())
					.as("Invoice candidate %s must NOT be processed when InvoiceRule=Manual and IgnoreInvoiceSchedule=false",
							invoiceCandidateId)
					.isFalse();

			final int invoiceLineAllocCount = queryBL.createQueryBuilder(I_C_Invoice_Line_Alloc.class)
					.addEqualsFilter(I_C_Invoice_Line_Alloc.COLUMNNAME_C_Invoice_Candidate_ID, invoiceCandidateId.getRepoId())
					.create()
					.count();
			Assertions.assertThat(invoiceLineAllocCount)
					.as("No C_Invoice_Line_Alloc must exist for invoice candidate %s when InvoiceRule=Manual and IgnoreInvoiceSchedule=false (i.e. no C_Invoice was created)",
							invoiceCandidateId)
					.isZero();
		}
	}

	/**
	 * Enqueues multiple invoice candidates together in a single selection and waits until all are processed.
	 * Invoicing parameters are taken from the first row; all rows must share the same parameters.
	 *
	 * <p>Required columns (per row):
	 * <ul>
	 *   <li>{@code C_Invoice_Candidate_ID.Identifier} – identifier of the invoice candidate to process</li>
	 * </ul>
	 *
	 * <p>Optional columns (read from the first row):
	 * <ul>
	 *   <li>{@code OPT.IgnoreInvoiceSchedule} – {@code Y}/{@code N}; when {@code Y} the enqueuer bypasses the
	 *       date-based schedule-skip filter. Does NOT affect {@code InvoiceRule=Manual} — use
	 *       {@code OPT.IsInvoiceManualRule} for that. Default: {@code N}.</li>
	 *   <li>{@code OPT.IsInvoiceManualRule} – {@code Y}/{@code N}; when {@code Y} the enqueuer includes
	 *       invoice candidates whose effective rule is {@code Manual}. Default: {@code N}.</li>
	 *   <li>{@code OPT.IsUpdateLocationAndContactForInvoice} – {@code Y}/{@code N}. Default: {@code N}.</li>
	 *   <li>{@code OPT.IsDeliveryDateAsInvoiceDate} – {@code Y}/{@code N}. Default: not set.</li>
	 *   <li>{@code OPT.DateInvoiced} – override invoice date (ISO local date).</li>
	 *   <li>{@code OPT.OverrideDueDate} – override due date (ISO local date).</li>
	 *   <li>{@code OPT.IsCompleteInvoices} – {@code Y}/{@code N}. Default: {@code Y} (complete the invoice).</li>
	 *   <li>{@code OPT.QtyInvoiced} – if set, waits until each candidate's {@code QtyInvoiced} reaches this value.</li>
	 * </ul>
	 *
	 * <p>Example:
	 * <pre>{@code
	 * And process invoice candidates together and wait 60s for C_Invoice_Candidate to be processed
	 *   | C_Invoice_Candidate_ID.Identifier | OPT.IsInvoiceManualRule |
	 *   | ic_1                              | Y                       |
	 *   | ic_2                              | Y                       |
	 * }</pre>
	 */
	@And("^process invoice candidates together and wait (.*)s for C_Invoice_Candidate to be processed$")
	public void process_invoice_cand_together(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		final List<DataTableRow> rows = DataTableRows.of(dataTable).toList();

		if (rows.isEmpty())
		{
			return;
		}

		// Collect all invoice candidate IDs
		final ImmutableList.Builder<InvoiceCandidateId> invoiceCandidateIdsBuilder = ImmutableList.builder();
		final List<I_C_Invoice_Candidate> invoiceCandidates = new ArrayList<>();

		for (final DataTableRow row : rows)
		{
			final I_C_Invoice_Candidate invoiceCandidate = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
			InterfaceWrapperHelper.refresh(invoiceCandidate);
			invoiceCandidates.add(invoiceCandidate);
			invoiceCandidateIdsBuilder.add(InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID()));
		}

		final ImmutableList<InvoiceCandidateId> invoiceCandidateIds = invoiceCandidateIdsBuilder.build();

		// Use the first row to extract common invoicing parameters
		final DataTableRow firstRow = rows.get(0);
		final boolean isUpdateLocationAndContactForInvoice = firstRow.getAsOptionalBoolean(PARA_IsUpdateLocationAndContactForInvoice).orElse(false);
		final boolean ignoreInvoiceSchedule = firstRow.getAsOptionalBoolean(PARA_IgnoreInvoiceSchedule).orElse(false);
		final boolean isInvoiceManualRule = firstRow.getAsOptionalBoolean(PARA_IsInvoiceManualRule).orElse(false);

		final PlainInvoicingParams invoicingParams = new PlainInvoicingParams();
		invoicingParams.setIgnoreInvoiceSchedule(ignoreInvoiceSchedule);
		invoicingParams.setInvoiceManualRule(isInvoiceManualRule);
		invoicingParams.setUpdateLocationAndContactForInvoice(isUpdateLocationAndContactForInvoice);
		firstRow.getAsOptionalBoolean(PARA_IsDeliveryDateAsInvoiceDate).ifPresent(invoicingParams::setDeliveryDateAsInvoiceDate);
		firstRow.getAsOptionalLocalDate(PARA_DateInvoiced).ifPresent(invoicingParams::setDateInvoiced);
		firstRow.getAsOptionalLocalDate(PARA_OverrideDueDate).ifPresent(invoicingParams::setOverrideDueDate);
		firstRow.getAsOptionalBoolean(PARA_IsPartialInvoice).ifPresent(invoicingParams::setIsPartialInvoice);
		firstRow.getAsOptionalBoolean(PARA_OnlyApprovedForInvoicing).ifPresent(invoicingParams::setOnlyApprovedForInvoicing);

		final boolean completeInvoices = firstRow.getAsOptionalBoolean(PARA_IsCompleteInvoices).orElse(true);
		invoicingParams.setCompleteInvoices(completeInvoices);

		// Wait for all candidates to not be marked as to recompute
		for (final I_C_Invoice_Candidate invoiceCandidate : invoiceCandidates)
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> checkNotMarkedAsToRecompute(invoiceCandidate));
		}

		// Create selection with all invoice candidate IDs
		// like the WebUI process, only select the approved candidates when OnlyApprovedForInvoicing is set
		final ImmutableList<Integer> selectedIds = invoiceCandidates.stream()
				.filter(ic -> !isExcludedByApprovalFilter(ic, invoicingParams))
				.map(I_C_Invoice_Candidate::getC_Invoice_Candidate_ID)
				.collect(ImmutableList.toImmutableList());
		final PInstanceId invoiceCandidatesSelectionId = DB.createT_Selection(selectedIds, Trx.TRXNAME_None);

		try
		{
			invoiceCandBL.enqueueForInvoicing()
					.setContext(Env.getCtx())
					.setFailIfNothingEnqueued(true)
					.setInvoicingParams(invoicingParams)
					.prepareAndEnqueueSelection(invoiceCandidatesSelectionId);
		}
		catch (final AdempiereException adempiereException)
		{
			for (int i = 0; i < invoiceCandidates.size(); i++)
			{
				logCurrentContext(invoiceCandidates.get(i), rows.get(i));
			}
			throw adempiereException;
		}

		// Wait for all invoices to be created
		for (int i = 0; i < invoiceCandidates.size(); i++)
		{
			final I_C_Invoice_Candidate invoiceCandidate = invoiceCandidates.get(i);
			final DataTableRow row = rows.get(i);
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> isInvoiceCandidateProcessed(invoiceCandidate, row), () -> logCurrentContext(invoiceCandidate, row));
		}

		DB.deleteT_Selection(invoiceCandidatesSelectionId, Trx.TRXNAME_None);
	}

	@And("^there is no C_InvoiceCandidate_InOutLine for M_InOut_Line: (.*)$")
	public void validate_no_C_InvoiceCandidate_InOutLine_for_M_InOut(@NonNull final String shipmentLineIdentifier)
	{
		final I_M_InOutLine shipmentLine = inoutLineTable.get(shipmentLineIdentifier);

		final I_C_InvoiceCandidate_InOutLine invoiceCandidateInOutLine = queryBL.createQueryBuilder(I_C_InvoiceCandidate_InOutLine.class)
				.addEqualsFilter(I_C_InvoiceCandidate_InOutLine.COLUMNNAME_M_InOutLine_ID, shipmentLine.getM_InOutLine_ID())
				.create()
				.firstOnlyOrNull(I_C_InvoiceCandidate_InOutLine.class);

		assertThat(invoiceCandidateInOutLine).isNull();
	}

	/**
	 * Mirrors the WebUI invoicing process, which only selects approved candidates when {@code OnlyApprovedForInvoicing} is set:
	 * {@code prepareAndEnqueueSelection} flags the whole selection as approved before the enqueuer's own approval check runs,
	 * so that check alone would never exclude anything.
	 */
	private static boolean isExcludedByApprovalFilter(@NonNull final I_C_Invoice_Candidate invoiceCandidate, @NonNull final IInvoicingParams invoicingParams)
	{
		if (!invoicingParams.isOnlyApprovedForInvoicing())
		{
			return false;
		}
		InterfaceWrapperHelper.refresh(invoiceCandidate);
		return !invoiceCandidate.isApprovalForInvoicing();
	}

	public void updateInvoiceCandidate(@NonNull final DataTableRow row)
	{
		final I_C_Invoice_Candidate invoiceCandidateRecord = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);

		row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice_Override)
				.ifPresent(invoiceCandidateRecord::setQtyToInvoice_Override);

		row.getAsOptionalBigDecimal(COLUMNNAME_PriceEntered_Override)
				.ifPresent(invoiceCandidateRecord::setPriceEntered_Override);

		row.getAsOptionalBigDecimal(COLUMNNAME_Discount_Override)
				.ifPresent(invoiceCandidateRecord::setDiscount_Override);

		row.getAsOptionalInstantTimestamp(COLUMNNAME_DateToInvoice_Override)
				.ifPresent(invoiceCandidateRecord::setDateToInvoice_Override);

		row.getAsOptionalString(COLUMNNAME_InvoiceRule_Override)
				.ifPresent(invoiceCandidateRecord::setInvoiceRule_Override);

		row.getAsOptionalBoolean(COLUMNNAME_ApprovalForInvoicing)
				.ifPresent(invoiceCandidateRecord::setApprovalForInvoicing);

		row.getAsOptionalIdentifier(I_C_Invoice_Candidate.COLUMNNAME_C_Tax_ID)
				.map(taxTable::getId)
				.ifPresent(taxId -> invoiceCandidateRecord.setC_Tax_Override_ID(taxId.getRepoId()));

		row.getAsOptionalBigDecimal(COLUMNNAME_QualityDiscountPercent_Override)
				.ifPresent(invoiceCandidateRecord::setQualityDiscountPercent_Override);

		row.getAsOptionalString(COLUMNNAME_C_DocTypeInvoice_ID + "." + I_C_DocType.COLUMNNAME_Name)
				.ifPresent(name -> {
					final DocTypeId docTypeId = queryBL.createQueryBuilder(I_C_DocType.class)
							.addEqualsFilter(I_C_DocType.COLUMNNAME_Name, name)
							.create()
							.firstId(DocTypeId::ofRepoIdOrNull);

					assertThat(docTypeId).isNotNull();
					invoiceCandidateRecord.setC_DocTypeInvoice_ID(docTypeId.getRepoId());
				});

		saveRecord(invoiceCandidateRecord);
	}

	private void findInvoiceCandidateByOrderLine(final int timeoutSec, @NonNull final DataTableRow row) throws InterruptedException
	{
		final StepDefDataIdentifier orderLineIdentifier = row.getAsIdentifier(I_C_OrderLine.COLUMNNAME_C_OrderLine_ID);
		final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);

		final ItemProvider<List<I_C_Invoice_Candidate>> provider = () -> {

			final List<I_C_Invoice_Candidate> invoiceCandidates = invoiceCandDAO
					.retrieveInvoiceCandidatesForOrderLineId(OrderLineId.ofRepoId(orderLine.getC_OrderLine_ID()));
			if (invoiceCandidates.isEmpty())
			{
				return resultWasNotFound("No C_Invoice_Candidates (yet) for C_OrderLine_ID={0} (C_OrderLine_ID.Identifier={1}", orderLine.getC_OrderLine_ID(), orderLineIdentifier);
			}
			final ImmutableList<InvoiceCandidateId> invoiceCandidateIds = invoiceCandidates.stream().map(ic -> InvoiceCandidateId.ofRepoId(ic.getC_Invoice_Candidate_ID())).collect(ImmutableList.toImmutableList());
			if (invoiceCandDAO.hasInvalidInvoiceCandidates(invoiceCandidateIds))
			{
				return resultWasNotFound("C_Invoice_Candidate_ID={0} is not (yet) updated; C_OrderLine_ID={0} (C_OrderLine_ID.Identifier={1}", invoiceCandidateIds, orderLine.getC_OrderLine_ID(), orderLineIdentifier);
			}
			return resultWasFound(invoiceCandidates);
		};
		final List<I_C_Invoice_Candidate> invoiceCandidates = StepDefUtil.tryAndWaitForItem(timeoutSec, 500, provider);

		assertThat(invoiceCandidates.size()).isOne();

		final StepDefDataIdentifier invoiceCandidateIdentifier = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID);

		invoiceCandTable.put(invoiceCandidateIdentifier, invoiceCandidates.get(0));
	}

	private void findInvoiceCandidateByOrderId(final int timeoutSec, @NonNull final DataTableRow row) throws InterruptedException
	{
		final ImmutableList<StepDefDataIdentifier> invoiceCandidateIdentifiers = row.getAsIdentifierList(COLUMNNAME_C_Invoice_Candidate_ID);

		if (invoiceCandidateIdentifiers.isEmpty())
		{
			throw new RuntimeException("No invoice candidate identifier present for column: " + COLUMNNAME_C_Invoice_Candidate_ID + "." + TABLECOLUMN_IDENTIFIER);
		}

		final StepDefDataIdentifier orderIdentifier = row.getAsIdentifier(I_C_Order.COLUMNNAME_C_Order_ID);

		final OrderId orderId = orderTable.getOptional(orderIdentifier)
				.map(I_C_Order::getC_Order_ID)
				.map(OrderId::ofRepoId)
				.orElseGet(() -> orderIdentifier.getAsId(OrderId.class));

		final Supplier<ImmutableList<I_C_Invoice_Candidate>> candidatesSupplier = () -> queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_Order_ID, orderId)
				.orderBy(COLUMNNAME_C_Invoice_Candidate_ID)
				.create()
				.listImmutable(I_C_Invoice_Candidate.class);

		StepDefUtil.tryAndWait(timeoutSec, 500, () -> candidatesSupplier.get().size() == invoiceCandidateIdentifiers.size(), () -> logCurrentContext(candidatesSupplier, orderId));

		final ImmutableList<I_C_Invoice_Candidate> invoiceCandidates = candidatesSupplier.get();

		for (int invoiceCandidateIndex = 0; invoiceCandidateIndex < invoiceCandidates.size(); invoiceCandidateIndex++)
		{
			invoiceCandTable.putOrReplace(invoiceCandidateIdentifiers.get(invoiceCandidateIndex), invoiceCandidates.get(invoiceCandidateIndex));
		}
	}

	@NonNull
	private Boolean loadInvoiceCandidatesByExternalHeaderId(@NonNull final Map<String, String> row)
	{
		final String externalHeaderId = restTestContext.resolveVariables(DataTableUtil.extractStringForColumnName(row, I_C_Invoice_Candidate.COLUMNNAME_ExternalHeaderId));

		final String invoiceCandidateIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_C_Invoice_Candidate_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);

		final ImmutableList<StepDefDataIdentifier> invoiceCandidateIdentifiers = StepDefUtil.extractIdentifiers(invoiceCandidateIdentifier);

		final List<I_C_Invoice_Candidate> invoiceCandidates = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_ExternalHeaderId, externalHeaderId)
				.create()
				.list(I_C_Invoice_Candidate.class);

		if (EmptyUtil.isEmpty(invoiceCandidates))
		{
			return false;
		}

		if (invoiceCandidates.size() != invoiceCandidateIdentifiers.size())
		{
			return false;
		}

		for (int invoiceCandidateIndex = 0; invoiceCandidateIndex < invoiceCandidates.size(); invoiceCandidateIndex++)
		{
			invoiceCandTable.putOrReplace(invoiceCandidateIdentifiers.get(invoiceCandidateIndex), invoiceCandidates.get(invoiceCandidateIndex));
		}

		return true;
	}

	@And("^after not more than (.*)s, C_Invoice_Candidates are found:$")
	public void thereAreInvoiceCandidates(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		DataTableRows.of(dataTable)
				.forEach(row ->
						{
							final IQuery<I_C_Invoice_Candidate> candidatesQuery = createInvoiceCandidateQuery(row);

							final I_C_Invoice_Candidate invoiceCandidate = StepDefUtil.tryAndWaitForItem(timeoutSec, 500,
									() -> retrieveInvoiceCandidate(candidatesQuery));

							final StepDefDataIdentifier invoiceCandIdentifier = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID);
							invoiceCandTable.putOrReplace(invoiceCandIdentifier, invoiceCandidate);
						}
				);
	}

	public void manuallyRecomputeInvoiceCandidate(
			@NonNull final Throwable throwable,
			@NonNull final DataTableRow row,
			final int timeoutSec) throws Throwable
	{
		logger.warn("*** C_Invoice_Candidate was not found within {} seconds, manually invalidate and try again if possible. "
				+ "Error message: {}", timeoutSec, throwable.getMessage());

		final I_C_Invoice_Candidate invoiceCandidate = row.getAsOptionalIdentifier(COLUMNNAME_C_Invoice_Candidate_ID)
				.flatMap(invoiceCandTable::getOptional)
				.orElse(null);
		if (invoiceCandidate == null)
		{
			logger.warn("*** C_Invoice_Candidate was not previously loaded => cannot invalidate!");
			throw throwable;
		}

		final int noOfInvalidatedCandidates = invoiceCandDAO.invalidateCand(invoiceCandidate);

		final InvoiceCandidateId invoiceCandidateId = InvoiceCandidateId.ofRepoId(invoiceCandidate.getC_Invoice_Candidate_ID());
		if (noOfInvalidatedCandidates != 1)
		{
			throw new AdempiereException("Invoice candidate has not been invalidated !")
					.appendParametersToMessage()
					.setParameter("InvoiceCandidateId", invoiceCandidateId);
		}

		waitUntilValid(invoiceCandidateId, timeoutSec);
	}

	public void waitUntilValid(final Set<InvoiceCandidateId> invoiceCandidateIds, final int timeoutSec)
	{
		if (invoiceCandidateIds.isEmpty()) {return;}

		final Supplier<Boolean> isInvoiceCandidateValidated = () -> queryBL.createQueryBuilder(I_C_Invoice_Candidate_Recompute.class)
				.addInArrayFilter(I_C_Invoice_Candidate_Recompute.COLUMN_C_Invoice_Candidate_ID, invoiceCandidateIds)
				.create()
				.count() == 0;

		try
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, isInvoiceCandidateValidated);
		}
		catch (final InterruptedException e)
		{
			throw AdempiereException.wrapIfNeeded(e)
					.setParameter("invoiceCandidateIds", invoiceCandidateIds);
		}
	}

	public void waitUntilValid(final InvoiceCandidateId invoiceCandidateId, final int timeoutSec)
	{
		waitUntilValid(ImmutableSet.of(invoiceCandidateId), timeoutSec);
	}

	private ItemProvider.ProviderResult<I_C_Invoice_Candidate> retrieveInvoiceCandidate(final @NonNull IQuery<I_C_Invoice_Candidate> query)
	{
		final I_C_Invoice_Candidate invoiceCandidate = query.firstOnlyOrNull(I_C_Invoice_Candidate.class);
		if (invoiceCandidate == null)
		{
			return resultWasNotFound("No invoice candidate found for query " + query);
		}
		return resultWasFound(invoiceCandidate);
	}

	private IQuery<I_C_Invoice_Candidate> createInvoiceCandidateQuery(final @NonNull DataTableRow row)
	{
		final I_C_OrderLine orderLine = row.getAsIdentifier(COLUMNNAME_C_OrderLine_ID)
				.lookupIn(orderLineTable);
		Check.assumeNotNull(orderLine, "orderLine not null");

		final IQueryBuilder<I_C_Invoice_Candidate> candQueryBuilder = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_Order_ID, orderLine.getC_Order_ID())
				.addEqualsFilter(COLUMNNAME_C_OrderLine_ID, orderLine.getC_OrderLine_ID());

		final String bpartnerIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_C_Invoice_Candidate.COLUMNNAME_Bill_BPartner_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(bpartnerIdentifier))
		{
			final I_C_BPartner bPartner = bPartnerTable.get(bpartnerIdentifier);
			candQueryBuilder.addEqualsFilter(COLUMNNAME_Bill_BPartner_ID, bPartner.getC_BPartner_ID());
		}

		final String bpartnerLocationIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_Bill_Location_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (Check.isNotBlank(bpartnerLocationIdentifier))
		{
			final I_C_BPartner_Location bPartnerLocation = bPartnerLocationTable.get(bpartnerLocationIdentifier);
			candQueryBuilder.addEqualsFilter(COLUMNNAME_Bill_Location_ID, bPartnerLocation.getC_BPartner_Location_ID());
		}

		final BigDecimal qtyToInvoice = DataTableUtil.extractBigDecimalOrNullForColumnName(row, "OPT." + I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice);
		if (qtyToInvoice != null)
		{
			candQueryBuilder.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice, qtyToInvoice);
		}

		return candQueryBuilder.create();
	}

	private boolean load_C_Invoice_Candidate(@NonNull final DataTableRow row, @NonNull final Mutable<I_C_Invoice_Candidate> invoiceCandidateHolder)
	{
		final IQueryBuilder<I_C_Invoice_Candidate> queryBuilder = queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.setLimit(QueryLimit.ofInt(10))
				.addOnlyActiveRecordsFilter();

		row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice)
				.ifPresent(qtyToInvoice -> queryBuilder.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_QtyToInvoice, qtyToInvoice));

		final StepDefDataIdentifier shipmentLineIdentifier = row.getAsOptionalIdentifier(I_C_InvoiceCandidate_InOutLine.COLUMNNAME_M_InOutLine_ID).orElse(null);
		if (shipmentLineIdentifier != null)
		{
			final I_M_InOutLine shipmentLine = inoutLineTable.get(shipmentLineIdentifier);

			final I_C_InvoiceCandidate_InOutLine invoiceCandidateInOutLine = queryBL.createQueryBuilder(I_C_InvoiceCandidate_InOutLine.class)
					.addEqualsFilter(I_C_InvoiceCandidate_InOutLine.COLUMNNAME_M_InOutLine_ID, shipmentLine.getM_InOutLine_ID())
					.create()
					.firstOnlyOrNull(I_C_InvoiceCandidate_InOutLine.class);
			if (invoiceCandidateInOutLine == null)
			{
				return false;
			}

			queryBuilder.addEqualsFilter(COLUMNNAME_C_Invoice_Candidate_ID, invoiceCandidateInOutLine.getC_Invoice_Candidate_ID());
		}

		final StepDefDataIdentifier orderLineIdentifier = row.getAsOptionalIdentifier(COLUMNNAME_C_OrderLine_ID).orElse(null);
		if (orderLineIdentifier != null)
		{
			if (orderLineIdentifier.isNotNullPlaceholder())
			{
				final I_C_OrderLine orderLine = orderLineTable.get(orderLineIdentifier);
				queryBuilder.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_OrderLine_ID, orderLine.getC_OrderLine_ID());
			}
			else
			{
				queryBuilder.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_C_OrderLine_ID, null);
			}
		}

		row.getAsOptionalBigDecimal(COLUMNNAME_QtyDelivered)
				.ifPresent(qtyDelivered -> queryBuilder.addEqualsFilter(COLUMNNAME_QtyDelivered, qtyDelivered));

		final IQuery<I_C_Invoice_Candidate> query = queryBuilder.create();
		final List<I_C_Invoice_Candidate> invoiceCandidates = query.list(I_C_Invoice_Candidate.class);
		if (invoiceCandidates.isEmpty())
		{
			return false;
		}
		else if (invoiceCandidates.size() == 1)
		{
			final I_C_Invoice_Candidate invoiceCandidate = invoiceCandidates.get(0);
			invoiceCandidateHolder.setValue(invoiceCandidate);
			row.getAsOptionalIdentifier().ifPresent(identifier -> invoiceCandTable.putOrReplace(identifier, invoiceCandidate));

			return true;
		}
		else
		{
			throw new AdempiereException("Got more than one invoice candidate")
					.appendParametersToMessage()
					.setParameter("query", query)
					.setParameter("candidates found", invoiceCandidates)
					.setParameter("row", row);
		}
	}

	@NonNull
	private ItemProvider.ProviderResult<I_C_Invoice_Candidate> isInvoiceCandidateUpdated(@NonNull final DataTableRow row)
	{
		final I_C_Invoice_Candidate invoiceCandidateRecord = row.getAsIdentifier(COLUMNNAME_C_Invoice_Candidate_ID).lookupNotNullIn(invoiceCandTable);
		InterfaceWrapperHelper.refresh(invoiceCandidateRecord);

		final ImmutableList.Builder<String> errorCollectors = ImmutableList.builder();

		final BigDecimal qtyDelivered = row.getAsOptionalBigDecimal(COLUMNNAME_QtyDelivered).orElse(null);

		if (qtyDelivered != null)
		{
			if (invoiceCandidateRecord.getQtyDelivered().compareTo(qtyDelivered) != 0)
			{
				errorCollectors.add(MessageFormat.format("C_Invoice_Candidate_ID={0}; Expecting QtyDelivered={1} but actual is {2}",
						invoiceCandidateRecord.getC_Invoice_Candidate_ID(), qtyDelivered, invoiceCandidateRecord.getQtyDelivered()));
			}
		}

		final BigDecimal qtyToInvoice = row.getAsOptionalBigDecimal(COLUMNNAME_QtyToInvoice).orElse(null);

		if (qtyToInvoice != null)
		{
			if (invoiceCandidateRecord.getQtyToInvoice().compareTo(qtyToInvoice) != 0)
			{
				errorCollectors.add(MessageFormat.format("C_Invoice_Candidate_ID={0}; Expecting QtyToInvoice={1} but actual is {2}",
						invoiceCandidateRecord.getC_Invoice_Candidate_ID(), qtyToInvoice, invoiceCandidateRecord.getQtyToInvoice()));
			}
		}

		final BigDecimal qtyWithIssuesEffective = row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyWithIssues_Effective).orElse(null);
		if (qtyWithIssuesEffective != null)
		{
			if (invoiceCandidateRecord.getQtyWithIssues_Effective().compareTo(qtyWithIssuesEffective) != 0)
			{
				errorCollectors.add(MessageFormat.format("C_Invoice_Candidate_ID={0}; Expecting QtyWithIssues_Effective={1} but actual is {2}",
						invoiceCandidateRecord.getC_Invoice_Candidate_ID(), qtyWithIssuesEffective, invoiceCandidateRecord.getQtyWithIssues_Effective()));
			}
		}

		if (invoiceCandDAO.isToRecompute(invoiceCandidateRecord))
		{
			errorCollectors.add("C_Invoice_Candidate_ID=" + invoiceCandidateRecord.getC_Invoice_Candidate_ID() + " is not updated yet");
		}

		final List<String> errors = errorCollectors.build();

		if (!errors.isEmpty())
		{
			final String errorMessages = String.join(" && \n", errors);
			return resultWasNotFound(errorMessages);
		}

		return resultWasFound(invoiceCandidateRecord);
	}

	private boolean isInvoiceCandidateProcessed(
			@NonNull final I_C_Invoice_Candidate invoiceCandidate,
			@NonNull final DataTableRow row)
	{
		InterfaceWrapperHelper.refresh(invoiceCandidate);

		final BigDecimal qtyInvoiced = row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyInvoiced).orElse(null);
		if (qtyInvoiced != null)
		{
			return invoiceCandidate.getQtyInvoiced().equals(qtyInvoiced);
		}
		else
		{
			return invoiceCandidate.isProcessed();
		}
	}

	private void logCurrentContext(
			@NonNull final I_C_Invoice_Candidate invoiceCandidateRecord,
			@NonNull final DataTableRow row)
	{
		final BigDecimal qtyInvoiced = row.getAsOptionalBigDecimal(I_C_Invoice_Candidate.COLUMNNAME_QtyInvoiced).orElse(null);

		final StringBuilder message = new StringBuilder();

		message.append("Looking for instance with:").append("\n")
				.append(COLUMNNAME_C_Invoice_Candidate_ID).append(" : ").append(invoiceCandidateRecord.getC_Invoice_Candidate_ID()).append("\n");

		if (qtyInvoiced != null)
		{
			message.append(COLUMNNAME_QtyInvoiced).append(" : ").append(qtyInvoiced).append("\n")
					.append("C_Invoice_Candidate record:").append("\n");
		}
		else
		{
			message.append(COLUMNNAME_Processed).append(" : ").append("TRUE");

		}

		InterfaceWrapperHelper.refresh(invoiceCandidateRecord);

		message.append(COLUMNNAME_Processed).append(" : ").append(invoiceCandidateRecord.isProcessed()).append(" ; ")
				.append(COLUMNNAME_QtyInvoiced).append(" : ").append(invoiceCandidateRecord.getQtyInvoiced()).append(" ; ")
				.append(COLUMNNAME_M_Product_ID).append(" : ").append(invoiceCandidateRecord.getM_Product_ID()).append(" ; ")
				.append(COLUMNNAME_QtyOrdered).append(" : ").append(invoiceCandidateRecord.getQtyOrdered()).append(" ; ")
				.append(COLUMNNAME_QtyEntered).append(" : ").append(invoiceCandidateRecord.getQtyEntered()).append(" ; ")
				.append(COLUMNNAME_QtyToInvoice).append(" : ").append(invoiceCandidateRecord.getQtyToInvoice()).append(" ; ")
				.append(COLUMNNAME_QtyDelivered).append(" : ").append(invoiceCandidateRecord.getQtyDelivered()).append(" ; ")
				.append(COLUMNNAME_QtyToInvoice_Override).append(" : ").append(invoiceCandidateRecord.getQtyToInvoice_Override()).append(" ; ")
				.append(COLUMNNAME_InvoiceRule_Override).append(" : ").append(invoiceCandidateRecord.getInvoiceRule_Override()).append(" ; ")
				.append(COLUMNNAME_LineNetAmt).append(" : ").append(invoiceCandidateRecord.getLineNetAmt()).append(" ; ")
				.append(COLUMNNAME_NetAmtToInvoice).append(" : ").append(invoiceCandidateRecord.getNetAmtToInvoice()).append(" ; ")
				.append(COLUMNNAME_NetAmtInvoiced).append(" : ").append(invoiceCandidateRecord.getNetAmtInvoiced()).append(" ; ")
				.append(COLUMNNAME_IsSOTrx).append(" : ").append(invoiceCandidateRecord.isSOTrx()).append(" ; ")
				.append(COLUMNNAME_IsInDispute).append(" : ").append(invoiceCandidateRecord.isInDispute()).append(" ; ")
				.append(COLUMNNAME_ApprovalForInvoicing).append(" : ").append(invoiceCandidateRecord.isApprovalForInvoicing()).append(" ; ")
				.append(COLUMNNAME_C_Async_Batch_ID).append(" : ").append(invoiceCandidateRecord.getC_Async_Batch_ID()).append(" ; ")
				.append(COLUMNNAME_InvoiceRule).append(" : ").append(invoiceCandidateRecord.getInvoiceRule()).append(" ; ");

		logger.error("*** Error while looking for C_Invoice_Candidate record, see current context: \n" + message);
	}

	@NonNull
	private Boolean checkNotMarkedAsToRecompute(@NonNull final I_C_Invoice_Candidate invoiceCandidate)
	{
		return !invoiceCandDAO.isToRecompute(invoiceCandidate);
	}

	private void logCurrentContext(
			@NonNull final Supplier<ImmutableList<I_C_Invoice_Candidate>> candidatesSupplier,
			@NonNull final OrderId orderId)
	{
		final StringBuilder message = new StringBuilder();

		message.append("Looking for instance with:").append("\n")
				.append(COLUMNNAME_C_Order_ID).append(" : ").append(orderId).append("\n");

		message.append("C_Invoice_Candidate records:").append("\n");

		candidatesSupplier.get()
				.forEach(eventLogEntry -> message
						.append(COLUMNNAME_C_Invoice_Candidate_ID).append(" : ").append(eventLogEntry.getC_Invoice_Candidate_ID()).append(" ; ")
						.append(COLUMNNAME_M_Product_ID).append(" : ").append(eventLogEntry.getM_Product_ID()).append(" ; ")
						.append(COLUMNNAME_QtyEntered).append(" : ").append(eventLogEntry.getQtyEntered()).append(" ; ")
						.append(COLUMNNAME_QtyInvoiced).append(" : ").append(eventLogEntry.getQtyInvoiced()).append(" ; ")
						.append(COLUMNNAME_QtyOrdered).append(" : ").append(eventLogEntry.getQtyOrdered()).append(" ; ")
						.append(COLUMNNAME_QtyDelivered).append(" : ").append(eventLogEntry.getQtyDelivered()).append(" ; ")
						.append(COLUMNNAME_Processed).append(" : ").append(eventLogEntry.isProcessed()).append(" ; ")
						.append("\n"));

		logger.error("*** Error while looking for C_Invoice_Candidate records, see current context: \n" + message);
	}

	private void wrapInvoiceCandidateRelatedException(
			@NonNull final Throwable e,
			@NonNull final I_C_Invoice_Candidate invCandidate,
			@NonNull final StepDefDataIdentifier invoiceCandidateIdentifier)
	{
		final BigDecimal orderLineQtyDelivered = Optional
				.of(TableRecordReference.of(invCandidate.getAD_Table_ID(), invCandidate.getRecord_ID()))
				.filter(tableRecordReference -> I_C_OrderLine.Table_Name.equals(tableRecordReference.getTableName()))
				.map(tableRecordReference -> tableRecordReference.getModel(I_C_OrderLine.class))
				.map(I_C_OrderLine::getQtyDelivered)
				.orElse(null);

		final StringBuilder invoiceCandidateInOutLineBindings = new StringBuilder("The following C_InvoiceCandidate_InOutLine records exist for c_invoice_candidate_id=")
				.append(invCandidate.getC_Invoice_Candidate_ID())
				.append("\n");

		queryBL.createQueryBuilder(I_C_InvoiceCandidate_InOutLine.class)
				.addEqualsFilter(I_C_InvoiceCandidate_InOutLine.COLUMN_C_Invoice_Candidate_ID, invCandidate.getC_Invoice_Candidate_ID())
				.create()
				.stream()
				.forEach(record -> invoiceCandidateInOutLineBindings
						.append("QtyDelivered=").append(record.getQtyDelivered()).append(";")
						.append("M_InOutLine_ID=").append(record.getM_InOutLine_ID()).append("\n"));

		final String rawSQLQuery = "select * from c_invoice_candidate where c_invoice_candidate_id = " + invCandidate.getC_Invoice_Candidate_ID();

		final List<String> invCandidateDetailList = DB.retrieveRows(rawSQLQuery,
				new ArrayList<>(),
				(resultSet) -> getInvoiceCandidateExceptionDetails(invCandidate, resultSet, invoiceCandidateIdentifier));

		//query by id
		final String invCandDetails = invCandidateDetailList.get(0);

		throw AdempiereException.wrapIfNeeded(e)
				.appendParametersToMessage()
				.setParameter("InvoiceCandidateDetails", invCandDetails)
				.setParameter("OrderLineQtyDelivered", orderLineQtyDelivered)
				.setParameter("C_InvoiceCandidate_InOutLines", invoiceCandidateInOutLineBindings.toString());
	}

	@NonNull
	private static String getInvoiceCandidateExceptionDetails(
			@NonNull final I_C_Invoice_Candidate invoiceCandidate,
			@NonNull final ResultSet resultSet,
			@NonNull final StepDefDataIdentifier invoiceCandIdentifier) throws SQLException
	{
		return "["
				+ "C_Invoice_Candidate_ID:" + invoiceCandidate.getC_Invoice_Candidate_ID() + " - Identifier->" + invoiceCandIdentifier
				+ ", "
				+ COLUMNNAME_QtyToInvoice + ":" + "I_->" + invoiceCandidate.getQtyToInvoice() + " - ResultSet->" + resultSet.getBigDecimal(COLUMNNAME_QtyToInvoice)
				+ ", "
				+ COLUMNNAME_QtyDelivered + ":" + "I_->" + invoiceCandidate.getQtyDelivered() + " - ResultSet->" + resultSet.getBigDecimal(COLUMNNAME_QtyDelivered)
				+ ", "
				+ COLUMNNAME_QtyWithIssues_Effective + ":" + "I_->" + invoiceCandidate.getQtyWithIssues_Effective() + " - ResultSet->" + resultSet.getBigDecimal(COLUMNNAME_QtyWithIssues_Effective)
				+ "]";
	}
}
