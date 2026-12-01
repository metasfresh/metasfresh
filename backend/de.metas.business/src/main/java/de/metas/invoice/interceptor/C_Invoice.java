package de.metas.invoice.interceptor;

import com.google.common.collect.ImmutableSet;
import de.metas.adempiere.model.I_C_Invoice;
import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.allocation.api.IAllocationBL;
import de.metas.allocation.api.IAllocationDAO;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.common.util.CoalesceUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.document.DocTypeId;
import de.metas.document.IDocTypeDAO;
import de.metas.document.engine.DocStatus;
import de.metas.document.location.DocumentLocation;
import de.metas.document.location.IDocumentLocationBL;
import de.metas.document.location.adapter.IDocumentLocationAdapter;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.inout.location.adapter.InOutDocumentLocationAdapterFactory;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.IsPartialInvoice;
import de.metas.invoice.due_date.InvoiceDueDateProviderService;
import de.metas.invoice.export.async.C_Invoice_CreateExportData;
import de.metas.invoice.location.InvoiceLocationsUpdater;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.invoice.service.IInvoiceDAO;
import de.metas.location.LocationId;
import de.metas.logging.LogManager;
import de.metas.money.CurrencyId;
import de.metas.money.Money;
import de.metas.order.IOrderBL;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.payment.PaymentId;
import de.metas.payment.PaymentRule;
import de.metas.payment.api.IPaymentBL;
import de.metas.payment.api.IPaymentDAO;
import de.metas.payment.paymentterm.PaymentTermId;
import de.metas.payment.paymentterm.repository.IPaymentTermRepository;
import de.metas.payment.reservation.PaymentReservationCaptureRequest;
import de.metas.payment.reservation.PaymentReservationService;
import de.metas.pricing.PriceListId;
import de.metas.pricing.service.IPriceListDAO;
import de.metas.pricing.service.ProductPrices;
import de.metas.product.ProductId;
import de.metas.tax.api.TaxId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.DocValidate;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ISysConfigBL;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_Payment;
import org.compiere.model.I_C_Tax;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.X_C_Tax;
import org.compiere.model.I_M_PriceList_Version;
import org.compiere.model.ModelValidator;
import org.compiere.util.TimeUtil;
import org.slf4j.Logger;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Interceptor(I_C_Invoice.class)
@Component
@RequiredArgsConstructor
public class C_Invoice // 03771
{
	private static final Logger log = LogManager.getLogger(C_Invoice.class);

	/**
	 * Error key for the readonly-after-Complete guard on IsPartialInvoice.
	 */
	static final AdMessageKey MSG_IsPartialInvoiceReadOnlyAfterComplete = AdMessageKey.of("de.metas.invoice.IsPartialInvoiceReadOnlyAfterComplete");

	/**
	 * Error shown when a credit memo is completed while at least one line is missing its {@code Line_CreditMemoReason}.
	 * The single parameter is the comma-separated list of offending line numbers.
	 */
	static final AdMessageKey MSG_CreditMemoReasonMandatory = AdMessageKey.of("de.metas.invoice.CreditMemoReasonMandatory");

	/**
	 * Error shown when a tax-free intra-Community line is shipped to a location that carries no VAT ID of its own.
	 */
	static final AdMessageKey MSG_BuyerVATaxIDMissing = AdMessageKey.of("C_Invoice_BuyerVATaxIDMissing");

	/**
	 * CSV of {@code C_DocType_ID}s for which the {@code Line_CreditMemoReason} is mandatory before a credit memo can be
	 * completed. Empty/unset (the core default) disables the validation entirely.
	 */
	static final String SYSCONFIG_CreditMemoReasonMandatory_DocTypeIDs = "C_Invoice.CreditMemoReasonMandatory_DocTypeIDs";

	@NonNull private final PaymentReservationService paymentReservationService;
	@NonNull private final IDocumentLocationBL documentLocationBL;
	@NonNull private final InvoiceDueDateProviderService invoiceDueDateProviderService;

	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IPaymentTermRepository paymentTermRepository = Services.get(IPaymentTermRepository.class);
	@NonNull private final IPriceListDAO priceListDAO = Services.get(IPriceListDAO.class);
	@NonNull private final IPaymentDAO paymentDAO = Services.get(IPaymentDAO.class);
	@NonNull private final IPaymentBL paymentBL = Services.get(IPaymentBL.class);
	@NonNull private final IAllocationBL allocationBL = Services.get(IAllocationBL.class);
	@NonNull private final IInvoiceBL invoiceBL = Services.get(IInvoiceBL.class);
	@NonNull private final IInvoiceDAO invoiceDAO = Services.get(IInvoiceDAO.class);
	@NonNull private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	@NonNull private final IAllocationDAO allocationDAO = Services.get(IAllocationDAO.class);
	@NonNull private final IOrderBL orderBL = Services.get(IOrderBL.class);
	@NonNull private final IDocTypeDAO docTypeDAO = Services.get(IDocTypeDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);

	// ==========================================================================
	// Default IsPartialInvoice from C_DocType on BEFORE_NEW
	// ==========================================================================

	/**
	 * Defaults {@code IsPartialInvoice} on a new invoice from its document type.
	 * <p>
	 * The safe-default direction is Partial: forgetting to mark Final only strands prepay
	 * (visible, recoverable); forgetting to mark Partial on the wrong default would silently
	 * consume all prepay on the first invoice.
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW })
	public void defaultIsPartialInvoiceFromDocType_interceptor(@NonNull final I_C_Invoice invoice)
	{
		defaultIsPartialInvoiceFromDocType(invoice);
	}

	/**
	 * Package-private instance helper — testable via a constructed {@link C_Invoice} interceptor.
	 * Copies the doctype's {@code IsPartialInvoice} (Y / N / NULL = NA) to the invoice — see
	 * {@link de.metas.invoice.IsPartialInvoice}. Leaves the field as NULL (= NA, legacy semantic)
	 * when no doctype is set, or when the doctype's flag is itself NULL.
	 *
	 * <p>The 3-state nullable redesign (migration {@code 5801950}) means the absence of explicit
	 * intent is the correct default — legacy behaviour was a hardcoded "safe default: Partial",
	 * which masked the design intent and propagated spurious {@code 'Y'} values into all invoices
	 * created without a matching doctype.
	 *
	 * <p>Skips the defaulting when the caller already set {@code IsPartialInvoice} explicitly
	 * (detected via {@link InterfaceWrapperHelper#isValueChanged}). This lets callers — e.g.
	 * the IC pipeline or Cucumber step defs — set a specific flag without it being silently
	 * overwritten by the BEFORE_NEW interceptor.
	 */
	void defaultIsPartialInvoiceFromDocType(@NonNull final I_C_Invoice invoice)
	{
		// Skip if already explicitly set by the caller before the first save
		if (InterfaceWrapperHelper.isValueChanged(invoice, org.compiere.model.I_C_Invoice.COLUMNNAME_IsPartialInvoice))
		{
			return;
		}

		final DocTypeId docTypeId = DocTypeId.ofRepoIdOrNull(invoice.getC_DocType_ID());
		if (docTypeId != null)
		{
			final I_C_DocType docType = docTypeDAO.getById(docTypeId);
			final IsPartialInvoice docTypeIntent = IsPartialInvoice.fromValue(docType.getIsPartialInvoice());
			invoice.setIsPartialInvoice(docTypeIntent.toCode());
		}
		// else: no doctype → leave NULL (= NA = legacy behaviour in closePartiallyInvoiced_InvoiceCandidates)
	}

	// ==========================================================================
	// IsPartialInvoice readonly after Complete
	// ==========================================================================

	/**
	 * Rejects changes to {@code IsPartialInvoice} once the invoice is no longer in
	 * Drafted ({@code DR}) or In-Progress ({@code IP}) state.
	 * <p>
	 * The field is editable while {@code DocStatus IN ('DR','IP')}; readonly otherwise.
	 * Server-side guard complements the AD_Field ReadOnlyLogic that controls the UI.
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_CHANGE },
			// FQ required: COLUMNNAME_IsPartialInvoice on org.compiere base, simple name shadowed by de.metas extension
			ifColumnsChanged = org.compiere.model.I_C_Invoice.COLUMNNAME_IsPartialInvoice)
	public void rejectIsPartialInvoiceChangeAfterComplete_interceptor(@NonNull final I_C_Invoice invoice)
	{
		assertIsPartialInvoiceEditableForDocStatus(DocStatus.ofNullableCodeOrUnknown(invoice.getDocStatus()));
	}

	/**
	 * Package-private static helper — testable without Spring context.
	 * Throws {@link AdempiereException} if the given {@code docStatus} is not editable
	 * (i.e., not {@code DR} or {@code IP}).
	 */
	static void assertIsPartialInvoiceEditableForDocStatus(@NonNull final DocStatus docStatus)
	{
		if (!docStatus.isDraftedOrInProgress())
		{
			throw new AdempiereException(MSG_IsPartialInvoiceReadOnlyAfterComplete)
					.markAsUserValidationError();
		}
	}

	@DocValidate(timings = { ModelValidator.TIMING_AFTER_COMPLETE })
	public void onAfterComplete(final I_C_Invoice invoice)
	{
		// FIXME: This Kills performance. Please ask for extra budget next time you have to work around this area.
		// We're calling `testAndMarkAsPaid` multiple times, just to set the invoice.IsPaid flag.
		// That kills the performance as each time we have to read multiple allocations from db.
		// - Please see the PR: https://github.com/metasfresh/metasfresh/pull/9876 and its comments and reviews
		//
		// The problem I'm trying to fix here is that during allocation of an Invoice, we have allocated the correct payment with amount, and also created an *extra* *wrong* allocation with amt=0 for a different payment.
		// I could never reproduce this locally :(.
		// Please contact teo on possible solutions to fix this in a performant way (hint testAndMarkAsPaid should be called once at the end)
		testAndMarkAsPaid(invoice);
		allocateInvoiceAgainstCreditMemo(invoice);
		linkInvoiceToPaymentIfNeeded(invoice);
		allocateInvoiceAgainstPaymentIfNeeded(invoice);
		autoAllocateAvailablePayments(invoice);
		captureMoneyIfNeeded(invoice);
		ensureUOMsAreNotNull(invoice);

		C_Invoice_CreateExportData.scheduleOnTrxCommit(invoice);
	}

	private void autoAllocateAvailablePayments(final I_C_Invoice invoice)
	{
		allocationBL.autoAllocateAvailablePayments(invoice);
	}

	private void ensureUOMsAreNotNull(@NonNull final I_C_Invoice invoice)
	{
		final IInvoiceBL invoiceBL = this.invoiceBL;
		invoiceBL.ensureUOMsAreNotNull(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()));
	}

	@DocValidate(timings = { ModelValidator.TIMING_AFTER_REVERSEACCRUAL, ModelValidator.TIMING_AFTER_REVERSECORRECT })
	public void onAfterReversal(final I_C_Invoice invoice)
	{
		invoiceBL.handleReversalForInvoice(invoice);
	}

	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE })
	public void beforeSave_updateCapturedLocationsAndRenderedAddresses(final I_C_Invoice invoice)
	{
		InvoiceLocationsUpdater.builder()
				.documentLocationBL(documentLocationBL)
				.record(invoice)
				.build()
				.updateAllIfNeeded();
	}

	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_CHANGE }
			// exclude columns which are not relevant if they change
			, ignoreColumnsChanged = {
			I_C_Invoice.COLUMNNAME_IsPaid
	})
	public void updateIsReadOnly(final I_C_Invoice invoice)
	{
		invoiceBL.updateInvoiceLineIsReadOnlyFlags(invoice);
	}

	/**
	 * 07634: Remove lines of products which are not in the invoice's price list / version.
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_CHANGE }, ifColumnsChanged = { I_C_Invoice.COLUMNNAME_M_PriceList_ID })
	public void removeMaterialLinesNotCorrespondingToPriceList(final I_C_Invoice invoice)
	{
		final DocStatus docStatus = DocStatus.ofNullableCode(invoice.getDocStatus());
		if (docStatus != null && docStatus.isCompletedOrClosedReversedOrVoided())
		{
			return; // some metasfresh instances are customized allow changing bpartner locations on completed orders; this might trigger pricelist-changes - don't ask
		}

		final ZoneId timeZone = orgDAO.getTimeZone(OrgId.ofRepoId(invoice.getAD_Org_ID()));
		final ZonedDateTime invoiceDate = CoalesceUtil.coalesceSuppliers(
				() -> TimeUtil.asZonedDateTime(invoice.getDateInvoiced(), timeZone),
				() -> SystemTime.asZonedDateTime(timeZone));

		final Boolean processedPLVFiltering = null; // task 09533: the user doesn't know about PLV's processed flag, so we can't filter by it

		@SuppressWarnings("ConstantConditions") final I_M_PriceList_Version priceListVersion = priceListDAO
				.retrievePriceListVersionOrNull(PriceListId.ofRepoId(invoice.getM_PriceList_ID()), invoiceDate, processedPLVFiltering); // can be null

		final String trxName = InterfaceWrapperHelper.getTrxName(invoice);

		final List<I_C_InvoiceLine> invoiceLines = invoiceDAO.retrieveLines(invoice, trxName);
		for (final I_C_InvoiceLine invoiceLine : invoiceLines)
		{
			final ProductId productId = ProductId.ofRepoIdOrNull(invoiceLine.getM_Product_ID());
			if (!ProductPrices.hasMainProductPrice(priceListVersion, productId))
			{
				InterfaceWrapperHelper.delete(invoiceLine);
			}
		}
	}

	/**
	 * In the workflow [order => invoice] : The new invoice must inherit the payment rule from the related order.
	 * When creating a manual invoice: The new invoice must inherit the payment rule from the BPartner.
	 * When cloning an invoice: all should be set as in the original invoice, so the payment rule should be the same as in the old invoice.
	 */
	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE }, ifColumnsChanged = { I_C_Invoice.COLUMNNAME_C_BPartner_ID })
	public void setPaymentRule(final I_C_Invoice invoice)
	{
		if (!InterfaceWrapperHelper.isUIAction(invoice) || InterfaceWrapperHelper.isCopying(invoice))
		{
			return;
		}

		final I_C_BPartner bpartner = bpartnerDAO.getById(invoice.getC_BPartner_ID());
		final PaymentRule paymentRule;
		if (invoice.isSOTrx() && bpartner != null && bpartner.getPaymentRule() != null)
		{
			paymentRule = PaymentRule.ofCode(bpartner.getPaymentRule());

		}
		else if (!invoice.isSOTrx() && bpartner != null && bpartner.getPaymentRulePO() != null)
		{
			paymentRule = PaymentRule.ofCode(bpartner.getPaymentRulePO());
		}
		else
		{
			paymentRule = invoiceBL.getDefaultPaymentRule();
		}

		invoice.setPaymentRule(paymentRule.getCode());
	}

	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW })
	public void setIsDiscountPrinted(final I_C_Invoice invoice)
	{
		// do nothing in case of PO invoice
		if (!invoice.isSOTrx())
		{
			return;
		}

		final boolean isDiscountPrinted;

		// in case the invoice is linked to an order, set the IsDiscountPrinted from there
		final I_C_Order order = invoice.getC_Order();

		if (order != null && order.getC_Order_ID() > 0)
		{
			isDiscountPrinted = order.isDiscountPrinted();
		}
		else
		{
			// in case the invoice is not linked to an order, take the value from the partner
			final I_C_BPartner partner = bpartnerDAO.getById(invoice.getC_BPartner_ID());

			isDiscountPrinted = partner.isDiscountPrinted();
		}

		invoice.setIsDiscountPrinted(isDiscountPrinted);
	}

	/**
	 * Mark invoice as paid if the grand total/open amount is 0
	 */
	private void testAndMarkAsPaid(final I_C_Invoice invoice)
	{
		// services
		final IInvoiceBL invoiceBL = this.invoiceBL;

		final boolean ignoreProcessed = true; // need to ignoreProcessed, because right now, Processed not yet set to true by the engine.
		invoiceBL.testAllocation(invoice, ignoreProcessed);
	}

	/**
	 * Allocate the credit memo against it's parent invoices.
	 * <p>
	 * Note: ATM, there should only be one parent invoice for a credit memo, but it's possible to have more in the future.
	 */
	private void allocateInvoiceAgainstCreditMemo(@NonNull final I_C_Invoice creditMemo)
	{
		// services
		final IInvoiceBL invoiceBL = this.invoiceBL;

		final boolean isCreditMemo = invoiceBL.isCreditMemo(creditMemo);

		if (!isCreditMemo)
		{
			// nothing to do
			return;
		}

		// The amount from the credit memo to be allocated to parent invoices
		final BigDecimal creditMemoLeft = creditMemo.getGrandTotal();

		// the parent invoice might be null if the credit memo was created manually
		if (creditMemo.getRef_Invoice_ID() > 0)
		{
			final I_C_Invoice parentInvoice = InterfaceWrapperHelper.create(creditMemo.getRef_Invoice(), I_C_Invoice.class);
			final BigDecimal invoiceOpenAmt = allocationDAO.retrieveOpenAmtInInvoiceCurrency(parentInvoice,
					false).toBigDecimal(); // creditMemoAdjusted = false

			final BigDecimal amtToAllocate = invoiceOpenAmt.min(creditMemoLeft);

			// Allocate the minimum between parent invoice open amt and what is left of the creditMemo's grand Total
			invoiceBL.allocateCreditMemo(parentInvoice, creditMemo, amtToAllocate);
		}
	}

	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_DELETE })
	public void onDeleteInvoice_DeleteLines(final I_C_Invoice invoice)
	{
		// services
		final IInvoiceBL invoiceBL = this.invoiceBL;

		// ONLY delete lines for status Draft or In Progress
		final DocStatus docStatus = DocStatus.ofCode(invoice.getDocStatus());
		if (!docStatus.isDraftedOrInProgress())
		{
			return;
		}

		// task 09026. Do not touch other invoices because it was not yet required.
		// ONLY delete lines for credit memo or adjustment charge
		final boolean isAdjustmentCharge = invoiceBL.isAdjustmentCharge(invoice);
		if (isAdjustmentCharge)
		{
			deleteInvoiceLines(invoice);
			return;
		}

		final boolean isCreditMemo = invoiceBL.isCreditMemo(invoice);
		if (isCreditMemo)
		{
			deleteInvoiceLines(invoice);
		}

	}

	/**
	 * task 09026
	 * We need to delete the Invoice Lines before deleting the Invoice itself.
	 * This is not a common thing to be done, therefore I will leave this method only here, as private (not in the DAO class).
	 * Currently, it shall only happen in case of uncompleted invoices that are adjustment charges or credit memos.
	 */
	private void deleteInvoiceLines(final I_C_Invoice invoice)
	{
		final List<I_C_InvoiceLine> lines = invoiceDAO.retrieveLines(invoice);
		for (final I_C_InvoiceLine line : lines)
		{
			InterfaceWrapperHelper.delete(line);
		}
	}

	private void linkInvoiceToPaymentIfNeeded(@NonNull final I_C_Invoice invoice)
	{
		final I_C_Order order = invoice.getC_Order();
		if (paymentBL.canAllocateOrderPaymentToInvoice(order))
		{
			final I_C_Payment payment = paymentBL.getById(PaymentId.ofRepoId(order.getC_Payment_ID()));
			payment.setC_Invoice_ID(invoice.getC_Invoice_ID());
			paymentDAO.save(payment);

			allocationBL.autoAllocateSpecificPayment(invoice, payment, true);
		}
	}

	private void allocateInvoiceAgainstPaymentIfNeeded(@NonNull final I_C_Invoice invoice)
	{
		final I_C_Order order = invoice.getC_Order();
		if (paymentBL.canAllocateOrderPaymentToInvoice(order))
		{
			final I_C_Payment payment = paymentBL.getById(PaymentId.ofRepoId(order.getC_Payment_ID()));
			allocationBL.autoAllocateSpecificPayment(invoice, payment, true);
		}
	}

	private void captureMoneyIfNeeded(@NonNull final I_C_Invoice salesInvoice)
	{
		//
		// We capture money only for sales invoices
		if (!salesInvoice.isSOTrx())
		{
			return;
		}

		//
		// Avoid reversals
		if (invoiceBL.isReversal(salesInvoice))
		{
			return;
		}

		//
		// We capture money only for regular invoices (not credit memos)
		// TODO: for credit memos we shall refund a part of already reserved money
		if (invoiceBL.isCreditMemo(salesInvoice))
		{
			return;
		}

		//
		//
		// If there is no order, we cannot capture money because we don't know which is the payment reservation
		final OrderId salesOrderId = OrderId.ofRepoIdOrNull(salesInvoice.getC_Order_ID());
		if (salesOrderId == null)
		{
			return;
		}

		//
		// No payment reservation
		if (!paymentReservationService.hasPaymentReservation(salesOrderId))
		{
			return;
		}

		final LocalDate dateTrx = TimeUtil.asLocalDate(salesInvoice.getDateInvoiced());
		final Money grandTotal = extractGrandTotal(salesInvoice);

		paymentReservationService.captureAmount(PaymentReservationCaptureRequest.builder()
				.salesOrderId(salesOrderId)
				.salesInvoiceId(InvoiceId.ofRepoId(salesInvoice.getC_Invoice_ID()))
				.customerId(BPartnerId.ofRepoId(salesInvoice.getC_BPartner_ID()))
				.dateTrx(dateTrx)
				.amount(grandTotal)
				.build());
	}

	private static Money extractGrandTotal(@NonNull final I_C_Invoice salesInvoice)
	{
		return Money.of(salesInvoice.getGrandTotal(), CurrencyId.ofRepoId(salesInvoice.getC_Currency_ID()));
	}

	@ModelChange(timings = { ModelValidator.TYPE_AFTER_NEW, ModelValidator.TYPE_AFTER_CHANGE }, ifColumnsChanged = { I_C_Invoice.COLUMNNAME_M_Warehouse_ID, I_C_Invoice.COLUMNNAME_DateInvoiced })
	public void updateInvoiceLinesTax(@NonNull final I_C_Invoice invoice)
	{
		invoiceBL.setInvoiceLineTaxes(invoice);
	}

	@DocValidate(timings = { ModelValidator.TIMING_AFTER_COMPLETE })
	public void updateOrderPaySchedules(@NonNull final I_C_Invoice invoice)
	{
		final OrderId orderId = OrderId.ofRepoIdOrNull(invoice.getC_Order_ID());
		if (orderId != null && invoice.getDateInvoiced() != null)
		{
			orderBL.syncDateInvoicedFromInvoice(orderId, invoice);
		}
	}

	@ModelChange(timings = { ModelValidator.TYPE_BEFORE_NEW, ModelValidator.TYPE_BEFORE_CHANGE },
			ifColumnsChanged = { I_C_Invoice.COLUMNNAME_C_DocTypeTarget_ID, I_C_Invoice.COLUMNNAME_C_DocType_ID })
	public void onDocTypeChange(@NonNull final I_C_Invoice invoice)
	{
		invoice.setIsFinancial(invoiceBL.getInvoiceDocBaseType(invoice).isFinancial());
	}

	/**
	 * Blocks completing a credit memo while any of its lines is missing the {@code Line_CreditMemoReason}.
	 * <p>
	 * Only applies to credit memos ({@code DocBaseType} ARC/APC) whose document type is listed in the
	 * {@link #SYSCONFIG_CreditMemoReasonMandatory_DocTypeIDs} SysConfig. The SysConfig is empty by default, so the
	 * validation is disabled unless an instance explicitly opts in (see dt204/me03#31242).
	 */
	@DocValidate(timings = { ModelValidator.TIMING_BEFORE_COMPLETE })
	public void validateCreditMemoReason(@NonNull final I_C_Invoice invoice)
	{
		if (!invoiceBL.isCreditMemo(invoice))
		{
			return;
		}

		final ImmutableSet<DocTypeId> mandatoryDocTypeIds = sysConfigBL.getCommaSeparatedRepoIdAwares(
				SYSCONFIG_CreditMemoReasonMandatory_DocTypeIDs, DocTypeId::ofRepoIdOrNull);
		if (mandatoryDocTypeIds.isEmpty())
		{
			return; // validation disabled
		}

		// The effective doc type resolves C_DocType_ID (post-prepareIt) and falls back to C_DocTypeTarget_ID
		// (pre-complete state), so we never have to probe the set with a null key.
		final DocTypeId docTypeId = invoiceBL.getDocTypeIdEffectiveOrNull(invoice);
		if (!mandatoryDocTypeIds.contains(docTypeId))
		{
			return;
		}

		// I_C_InvoiceLine (de.metas.adempiere.model) extends org.compiere.model.I_C_InvoiceLine, so
		// getLine_CreditMemoReason()/getLine() are inherited directly — no re-wrapping needed.
		final String linesWithoutReason = invoiceBL.getLines(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()))
				.stream()
				.filter(line -> Check.isBlank(line.getLine_CreditMemoReason()))
				.map(line -> Integer.toString(line.getLine()))
				.collect(Collectors.joining(", "));

		if (!linesWithoutReason.isEmpty())
		{
			throw new AdempiereException(MSG_CreditMemoReasonMandatory, linesWithoutReason);
		}
	}

	/**
	 * Snapshots the buyer's own VAT ID and the final destination of a sales invoice with tax-free intra-Community
	 * lines (EN 16931 category K); blocks completion when the ship-to location carries no VAT ID of its own.
	 * Recomputed on every completion, so values copied from another invoice never survive.
	 */
	@DocValidate(timings = { ModelValidator.TIMING_BEFORE_COMPLETE })
	public void snapshotBuyerVATaxID(@NonNull final I_C_Invoice invoice)
	{
		if (!invoice.isSOTrx())
		{
			return;
		}

		if (invoiceBL.isReversal(invoice))
		{
			copyBuyerVATSnapshot(invoiceDAO.getByIdInTrx(InvoiceId.ofRepoId(invoice.getReversal_ID())), invoice);
			return;
		}

		final List<I_C_InvoiceLine> intraCommunityTaxFreeLines = invoiceBL.getLines(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()))
				.stream()
				.filter(C_Invoice::isIntraCommunityTaxFree)
				.sorted(Comparator.comparingInt(I_C_InvoiceLine::getLine))
				.collect(Collectors.toList());

		final BPartnerLocationId shipToLocationId = intraCommunityTaxFreeLines.stream()
				.map(this::getShipmentShipToLocationIdOrNull)
				.filter(Objects::nonNull)
				.findFirst()
				.orElse(null);

		if (shipToLocationId != null)
		{
			setBuyerVATSnapshot(invoice, shipToLocationId);
			return;
		}

		final InvoiceId sourceInvoiceId = InvoiceId.ofRepoIdOrNull(invoice.getRef_Invoice_ID());
		if (!intraCommunityTaxFreeLines.isEmpty() && sourceInvoiceId != null)
		{
			copyBuyerVATSnapshot(invoiceDAO.getByIdInTrx(sourceInvoiceId), invoice);
		}
		else
		{
			clearBuyerVATSnapshot(invoice);
		}
	}

	private static boolean isIntraCommunityTaxFree(@NonNull final I_C_InvoiceLine line)
	{
		final TaxId taxId = TaxId.ofRepoIdOrNull(line.getC_Tax_ID());
		return taxId != null
				&& X_C_Tax.EN16931VATCATEGORY_K.equals(InterfaceWrapperHelper.load(taxId, I_C_Tax.class).getEN16931VATCategory());
	}

	@Nullable
	private BPartnerLocationId getShipmentShipToLocationIdOrNull(@NonNull final I_C_InvoiceLine line)
	{
		final InOutLineId shipmentLineId = InOutLineId.ofRepoIdOrNull(line.getM_InOutLine_ID());
		if (shipmentLineId == null)
		{
			return null;
		}

		final I_M_InOutLine shipmentLine = inOutDAO.getLineByIdInTrx(shipmentLineId);
		final I_M_InOut shipment = inOutDAO.getById(InOutId.ofRepoId(shipmentLine.getM_InOut_ID()));
		final IDocumentLocationAdapter shipToAdapter = InOutDocumentLocationAdapterFactory.locationAdapter(shipment);
		return BPartnerLocationId.ofRepoIdOrNull(shipToAdapter.getC_BPartner_ID(), shipToAdapter.getC_BPartner_Location_ID());
	}

	private void setBuyerVATSnapshot(@NonNull final I_C_Invoice invoice, @NonNull final BPartnerLocationId shipToLocationId)
	{
		// the location's own VAT ID only: the partner header may belong to a warehouse operator, never to the buyer
		final String buyerVATaxID = StringUtils.trimBlankToNull(bpartnerDAO.getBPartnerLocationByIdEvenInactive(shipToLocationId).getVATaxID());
		if (buyerVATaxID == null)
		{
			throw new AdempiereException(MSG_BuyerVATaxIDMissing).markAsUserValidationError();
		}

		final DocumentLocation deliverTo = documentLocationBL.getDocumentLocation(shipToLocationId);
		invoice.setBuyerVATaxID(buyerVATaxID);
		invoice.setDeliverTo_Location_ID(LocationId.toRepoId(deliverTo.getLocationId()));
		invoice.setDeliverToName(bpartnerDAO.getById(shipToLocationId.getBpartnerId()).getName());
		invoice.setDeliverToAddress(deliverTo.getBpartnerAddress());
	}

	private static void copyBuyerVATSnapshot(@NonNull final org.compiere.model.I_C_Invoice from, @NonNull final I_C_Invoice to)
	{
		to.setBuyerVATaxID(from.getBuyerVATaxID());
		to.setDeliverTo_Location_ID(from.getDeliverTo_Location_ID());
		to.setDeliverToName(from.getDeliverToName());
		to.setDeliverToAddress(from.getDeliverToAddress());
	}

	private static void clearBuyerVATSnapshot(@NonNull final I_C_Invoice invoice)
	{
		invoice.setBuyerVATaxID(null);
		invoice.setDeliverTo_Location_ID(-1);
		invoice.setDeliverToName(null);
		invoice.setDeliverToAddress(null);
	}

	@DocValidate(timings = { ModelValidator.TIMING_BEFORE_COMPLETE })
	public void validateNonFinancialInvoices(@NonNull final I_C_Invoice invoice)
	{
		if (invoice.isFinancial())
		{
			return;
		}
		final OrderId orderId = OrderId.ofRepoIdOrNull(invoice.getC_Order_ID());
		if (orderId != null)
		{
			throw new AdempiereException("Non-financial (proforma) invoices must not have OrderId set.")
					.setParameter("C_Invoice_ID", invoice.getC_Invoice_ID());
		}
		invoiceBL.getLines(InvoiceId.ofRepoId(invoice.getC_Invoice_ID())).forEach(this::assertNoOrderLineSet);
	}

	private void assertNoOrderLineSet(@NonNull final I_C_InvoiceLine invoiceLine)
	{
		final OrderLineId orderLineId = OrderLineId.ofRepoIdOrNull(invoiceLine.getC_OrderLine_ID());
		final OrderId orderId = OrderId.ofRepoIdOrNull(invoiceLine.getC_Order_ID());
		final InOutLineId inOutLineId = InOutLineId.ofRepoIdOrNull(invoiceLine.getM_InOutLine_ID());
		if (orderLineId != null || orderId != null || inOutLineId != null)
		{
			throw new AdempiereException("Non-financial (proforma) invoices must not have OrderId, OrderLineId and InOutLineId set.")
					.setParameter("C_InvoiceLine_ID", invoiceLine.getC_InvoiceLine_ID())
					.setParameter("C_Order_ID", invoiceLine.getC_Order_ID())
					.setParameter("M_InOutLine_ID", invoiceLine.getM_InOutLine_ID());
		}
	}

	/**
	 * Sets the DueDate on the invoice at AFTER_PREPARE, honouring the payment term's
	 * IsAllowOverrideDueDate flag and writing with the org's timezone.
	 */
	@DocValidate(timings = { ModelValidator.TIMING_AFTER_PREPARE })
	public void setDueDate(final I_C_Invoice invoice)
	{
		final Timestamp dueDateBefore = invoice.getDueDate();
		setDueDateOnInvoice(invoice, invoiceDueDateProviderService, paymentTermRepository, orgDAO);
		if (!Objects.equals(dueDateBefore, invoice.getDueDate()))
		{
			InterfaceWrapperHelper.save(invoice);
		}
	}

	/**
	 * When DueDate is null, it is computed via the provider chain and written using the org's timezone.
	 * When DueDate is already set and the payment term does not allow overriding it (IsAllowOverrideDueDate=N),
	 * the computed value replaces the stored one.
	 * UI readonly logic is client-side only; REST/EDI calls and stale drafts bypass it and
	 * can store a value that does not match the payment term. Enforcing here keeps the stored
	 * date consistent with the payment term regardless of how the invoice was completed.
	 * When IsAllowOverrideDueDate=Y, the user-supplied date is left untouched — the override is intentional.
	 * When no payment term is set, flag enforcement is skipped; the provider chain owns fallbacks
	 * for the null-DueDate case.
	 */
	static void setDueDateOnInvoice(
			@NonNull final I_C_Invoice invoice,
			@NonNull final InvoiceDueDateProviderService invoiceDueDateProviderService,
			@NonNull final IPaymentTermRepository paymentTermRepository,
			@NonNull final IOrgDAO orgDAO)
	{
		final InvoiceId invoiceId = InvoiceId.ofRepoId(invoice.getC_Invoice_ID());
		final ZoneId orgZone = orgDAO.getTimeZone(OrgId.ofRepoId(invoice.getAD_Org_ID()));

		if (invoice.getDueDate() == null)
		{
			final LocalDate computed = invoiceDueDateProviderService.provideDueDateFor(invoiceId);
			invoice.setDueDate(TimeUtil.asTimestamp(computed, orgZone));
			return;
		}

		// DueDate already set — only enforce the flag when a payment term is present
		final PaymentTermId paymentTermId = PaymentTermId.ofRepoIdOrNull(invoice.getC_PaymentTerm_ID());
		if (paymentTermId == null)
		{
			// Defensive: no payment term → nothing to enforce
			return;
		}

		if (paymentTermRepository.isAllowOverrideDueDate(paymentTermId))
		{
			return;
		}

		// flag=N — recompute and replace if the stored value differs
		final LocalDate computed = invoiceDueDateProviderService.provideDueDateFor(invoiceId);
		final Timestamp computedTs = TimeUtil.asTimestamp(computed, orgZone);
		if (!computedTs.equals(invoice.getDueDate()))
		{
			log.info("Overriding DueDate on invoice {} because IsAllowOverrideDueDate=N: {} -> {}",
					invoiceId, invoice.getDueDate(), computedTs);
			invoice.setDueDate(computedTs);
		}
	}
}
