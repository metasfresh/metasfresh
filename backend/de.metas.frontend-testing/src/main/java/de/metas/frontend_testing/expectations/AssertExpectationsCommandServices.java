package de.metas.frontend_testing.expectations;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.costing.ICurrentCostsRepository;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.generichumodel.HUType;
import de.metas.handlingunits.inout.IHUInOutDAO;
import de.metas.handlingunits.inventory.Inventory;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.I_M_Inventory_Candidate;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobId;
import de.metas.handlingunits.picking.job.service.PickingJobService;
import de.metas.handlingunits.picking.slot.PickingSlotQueue;
import de.metas.handlingunits.picking.slot.PickingSlotService;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyDAO;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.storage.IHUProductStorage;
import de.metas.handlingunits.storage.IHUStorage;
import de.metas.allocation.api.IAllocationDAO;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.service.IInvoiceDAO;
import de.metas.inout.InOutLineId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocBL;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocDAO;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.ShipmentScheduleAllocQuery;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateRepository;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inventory.InventoryCandidateService;
import de.metas.inventory.InventoryId;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.api.IInvoiceCandDAO;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.order.compensationGroup.OrderGroupRepository;
import de.metas.material.planning.pporder.IPPOrderBOMDAO;
import de.metas.material.planning.pporder.PPOrderUtil;
import de.metas.picking.api.PickingSlotId;
import de.metas.pos.POSCardPaymentStatus;
import de.metas.pos.POSCashJournal;
import de.metas.pos.POSOrder;
import de.metas.pos.POSOrderQuery;
import de.metas.pos.POSOrdersRepository;
import de.metas.pos.POSPaymentId;
import de.metas.pos.POSService;
import de.metas.pos.POSTerminalId;
import de.metas.pos.invoice_settlement.card.POSInvoiceCardSettlement;
import de.metas.pos.invoice_settlement.card.POSInvoiceCardSettlementRepository;
import de.metas.pos.returns.POSReturnRepository;
import de.metas.printing.api.IPrintingDAO;
import de.metas.process.AdProcessId;
import de.metas.product.ProductId;
import de.metas.quantity.StockQtyAndUOMQty;
import de.metas.tax.api.ITaxDAO;
import de.metas.tax.api.TaxId;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.uom.X12DE355;
import de.metas.user.UserId;
import de.metas.util.collections.CollectionUtils;
import de.metas.util.Services;
import de.metas.util.lang.Percent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.mmovement.MovementLineQuery;
import org.adempiere.mmovement.api.IMovementDAO;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.compiere.model.I_C_Order_CompensationGroup;
import de.metas.adempiere.model.I_C_Invoice;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_Payment;
import org.compiere.model.I_C_InvoiceLine;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.eevolution.api.PPOrderBOMLineId;
import lombok.Value;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.eevolution.api.PPOrderId;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class AssertExpectationsCommandServices
{
	@NonNull private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	@NonNull private final IShipmentScheduleAllocBL shipmentScheduleAllocBL = Services.get(IShipmentScheduleAllocBL.class);
	@NonNull private final IShipmentScheduleAllocDAO shipmentScheduleAllocDAO = Services.get(IShipmentScheduleAllocDAO.class);
	@NonNull private final IShipmentScheduleInvalidateRepository invalidationRepository = Services.get(IShipmentScheduleInvalidateRepository.class);
	@NonNull public final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	@NonNull private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	@NonNull private final IHUPPOrderQtyDAO huPPOrderQtyDAO = Services.get(IHUPPOrderQtyDAO.class);
	@NonNull private final IHUInOutDAO huInOutDAO = Services.get(IHUInOutDAO.class);
	@NonNull private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);
	@NonNull private final IMovementDAO movementDAO = Services.get(IMovementDAO.class);
	@NonNull private final IInvoiceDAO invoiceDAO = Services.get(IInvoiceDAO.class);
	@NonNull private final IInvoiceCandDAO invoiceCandDAO = Services.get(IInvoiceCandDAO.class);
	@NonNull private final ITaxDAO taxDAO = Services.get(ITaxDAO.class);
	@NonNull private final IAllocationDAO allocationDAO = Services.get(IAllocationDAO.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IAttributeSetInstanceBL attributeSetInstanceBL = Services.get(IAttributeSetInstanceBL.class);
	@NonNull private final InventoryService inventoryService;
	@NonNull private final InventoryCandidateService inventoryCandidateService;
	@NonNull public final ICurrentCostsRepository currentCostsRepository;
	@NonNull private final IPPOrderBOMDAO ppOrderBOMDAO = Services.get(IPPOrderBOMDAO.class);
	@NonNull private final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
	@NonNull private final IPrintingDAO printingDAO = Services.get(IPrintingDAO.class);
	@NonNull private final PickingJobService pickingJobService;
	@NonNull private final HUQRCodesService huQRCodeService;
	@NonNull private final PickingSlotService pickingSlotService;
	@NonNull private final OrderGroupRepository orderGroupRepository;
	@NonNull private final POSOrdersRepository posOrdersRepository;
	@NonNull private final POSReturnRepository posReturnRepository;
	@NonNull private final POSService posService;
	@NonNull private final POSInvoiceCardSettlementRepository posInvoiceCardSettlementRepository;

	public PickingJob getPickingJobById(final PickingJobId pickingJobId)
	{
		return pickingJobService.getById(pickingJobId);
	}

	public Collection<I_M_ShipmentSchedule> getShipmentSchedulesByIds(final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		return shipmentScheduleBL.getByIds(shipmentScheduleIds).values();
	}

	public List<I_M_ShipmentSchedule_QtyPicked> getShipmentScheduleQtyPickedRecords(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		return shipmentScheduleAllocDAO.retrieveAllQtyPickedRecords(shipmentScheduleIds, I_M_ShipmentSchedule_QtyPicked.class);
	}

	public StockQtyAndUOMQty extractQtyPicked(@NonNull final I_M_ShipmentSchedule_QtyPicked alloc, @NonNull final ProductId productId)
	{
		return shipmentScheduleAllocBL.extractQtyPicked(alloc, productId);
	}

	public I_M_HU getHUById(@NonNull final HuId huId)
	{
		return handlingUnitsBL.getById(huId);
	}

	public HuId getHuIdByQRCode(@NonNull final HUQRCode qrCode)
	{
		return getHuIdByQRCode(huQRCodeService, qrCode);
	}

	/**
	 * Resolves through soft-deleted QR-code assignments too: destroying an HU deactivates its
	 * {@code M_HU_QRCode_Assignment} row, so the scan-time (active-only) lookup stops finding the HU — but a
	 * destroyed HU must stay assertable, e.g. {@code Backend.expect({hus: {qrCode: {huStatus: 'D'}}})}.
	 * A QR code with no assignment at all still fails with the very same "no HU found" error as before.
	 */
	@VisibleForTesting
	static HuId getHuIdByQRCode(@NonNull final HUQRCodesService huQRCodeService, @NonNull final HUQRCode qrCode)
	{
		final HuId activeHuId = huQRCodeService.getHuIdByQRCodeIfExists(qrCode).orElse(null);
		if (activeHuId != null)
		{
			return activeHuId;
		}

		return huQRCodeService.getHuIdByQRCodeIncludingInactiveIfExists(qrCode)
				// nothing at all resolves => let the service raise its standard not-found error
				.orElseGet(() -> huQRCodeService.getHuIdByQRCode(qrCode));
	}

	public HUType getHUUnitType(@NonNull final I_M_HU hu)
	{
		return handlingUnitsBL.getHUUnitType(hu);
	}

	public IHUStorage getHUStorage(@NonNull final HuId huId)
	{
		return handlingUnitsBL.getStorageFactory().getStorage(handlingUnitsBL.getById(huId));
	}

	public IHUProductStorage getSingleProductStorage(@NonNull final I_M_HU hu)
	{
		return handlingUnitsBL.getSingleHUProductStorage(hu);
	}

	public ImmutableAttributeSet getAsiAttributes(@NonNull final AttributeSetInstanceId asiId)
	{
		return attributeSetInstanceBL.getImmutableAttributeSetById(asiId);
	}

	public ImmutableAttributeSet getAttributes(@NonNull final I_M_HU hu)
	{
		return handlingUnitsBL.getImmutableAttributeSet(hu);
	}

	public PickingSlotQueue getPickingSlotQueue(@NonNull final PickingSlotId pickingSlotId)
	{
		return pickingSlotService.getPickingSlotQueue(pickingSlotId);
	}

	public List<I_PP_Order_Qty> getPPOrderQtyForFinishedGoodsReceive(@NonNull final PPOrderId ppOrderId)
	{
		return huPPOrderQtyDAO.retrieveOrderQtyForFinishedGoodsReceive(ppOrderId);
	}

	public List<I_PP_Order_Qty> getPPOrderQtyForCoProductReceive(@NonNull final PPOrderId ppOrderId)
	{
		return huPPOrderQtyDAO.retrieveOrderQtys(ppOrderId)
				.stream()
				.filter(candidate -> {
					final PPOrderBOMLineId bomLineId = PPOrderBOMLineId.ofRepoIdOrNull(candidate.getPP_Order_BOMLine_ID());
					return bomLineId != null && PPOrderUtil.isReceipt(ppOrderBOMDAO.getOrderBOMLineById(bomLineId));
				})
				.collect(ImmutableList.toImmutableList());
	}

	public List<I_PP_Order_Qty> getPPOrderQtyForComponentIssue(@NonNull final PPOrderId ppOrderId)
	{
		return huPPOrderQtyDAO.retrieveOrderQtys(ppOrderId)
				.stream()
				.filter(candidate -> candidate.getPP_Order_BOMLine_ID() > 0)
				.collect(ImmutableList.toImmutableList());
	}

	public List<I_M_HU> getIncludedHUs(@NonNull final HuId huId)
	{
		return handlingUnitsBL.retrieveIncludedHUs(huId);
	}

	/**
	 * @return the TU count of the packing instruction item (of the parent LU) via which the given HU is attached to its LU,
	 * or {@code null} if the HU has no parent item or that item has no packing instruction item
	 */
	@Nullable
	public Integer getParentPIItemQtyTUs(@NonNull final HuId huId)
	{
		final I_M_HU_Item parentItem = handlingUnitsDAO.retrieveParentItem(handlingUnitsBL.getById(huId));
		return parentItem != null && parentItem.getM_HU_PI_Item_ID() > 0
				? parentItem.getM_HU_PI_Item().getQty().intValueExact()
				: null;
	}

	public List<I_M_HU> getCUs(final HuId huId) {return handlingUnitsBL.getVHUs(huId);}

	public List<de.metas.handlingunits.model.I_M_InOutLine> getInOutLinesForHU(@NonNull final I_M_HU hu)
	{
		return huInOutDAO.retrieveInOutLinesForHU(hu);
	}

	public boolean isAllValid(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		return invalidationRepository.isAllValid(shipmentScheduleIds);
	}

	public List<I_M_InOut> getInOutsByOrderId(@NonNull final OrderId orderId)
	{
		return inOutDAO.retrieveInOutsByOrderId(orderId);
	}

	public List<I_M_InOutLine> getInOutLines(@NonNull final I_M_InOut inOut)
	{
		return inOutDAO.retrieveLines(inOut);
	}

	public List<I_C_Order_CompensationGroup> getOrderCompensationGroups(@NonNull final OrderId orderId)
	{
		return orderGroupRepository.retrieveGroupRecordsByOrderId(orderId);
	}

	public List<I_C_OrderLine> getOrderLines(@NonNull final OrderId orderId)
	{
		return orderDAO.retrieveOrderLines(orderId, I_C_OrderLine.class);
	}

	public Set<OrderLineId> getOrderLineIdsByOrderId(@NonNull final OrderId orderId)
	{
		return orderDAO.retrieveOrderLines(orderId)
				.stream()
				.map(line -> OrderLineId.ofRepoId(line.getC_OrderLine_ID()))
				.collect(Collectors.toSet());
	}

	public List<I_M_InOutLine> getProcessedShipmentLinesByOrderLineIds(@NonNull final Set<OrderLineId> orderLineIds)
	{
		return inOutDAO.retrieveProcessedLinesForOrderLineIds(orderLineIds);
	}

	/**
	 * Inventory lines booked on exactly this HU. {@code retrieveAllLinesForHU} widens to included HUs,
	 * {@code M_InventoryLine_HU} and HU assignments, so the result is narrowed back to lines whose own
	 * {@code M_HU_ID} is this HU: an assertion must not be satisfied by an unrelated inventory elsewhere
	 * in the HU's graph.
	 * <p>
	 * {@code retrieveAllLinesForHU} loads the HU first, so a fixture naming an HU that does not exist fails
	 * loudly here instead of silently satisfying an {@code isExists: false} expectation.
	 */
	public List<I_M_InventoryLine> getInventoryLinesByHUId(@NonNull final HuId huId)
	{
		return inventoryService.retrieveAllLinesForHU(huId)
				.stream()
				.filter(line -> line.getM_HU_ID() == huId.getRepoId())
				.sorted(Comparator.comparing(I_M_InventoryLine::getM_InventoryLine_ID))
				.collect(ImmutableList.toImmutableList());
	}

	public List<I_M_Inventory_Candidate> getInventoryCandidatesByHUId(@NonNull final HuId huId)
	{
		return inventoryCandidateService.getInventoryCandidatesByHUId(huId);
	}

	public int countActiveHUsByProductId(@NonNull final ProductId productId)
	{
		return handlingUnitsBL.countActiveHUsByProductId(productId);
	}

	public Inventory getInventoryById(@NonNull final InventoryId inventoryId)
	{
		return inventoryService.getById(inventoryId);
	}

	/** The packing-material product of the HU; which packing material counts is the BL's decision, not the harness'. */
	public ProductId getPackingMaterialProductId(@NonNull final HuId huId)
	{
		return handlingUnitsBL.getFirstPackingMaterialProductId(huId)
				.orElseThrow(() -> new AdempiereException("HU has no packing material product").setParameter("huId", huId));
	}

	/**
	 * Whether a completed {@code M_Movement} exists with an {@code M_MovementLine} moving the given
	 * product from a locator of {@code fromWarehouseId} to a locator of {@code toWarehouseId}.
	 */
	public boolean hasCompletedMovementLine(
			@NonNull final ProductId productId,
			@NonNull final WarehouseId fromWarehouseId,
			@NonNull final WarehouseId toWarehouseId)
	{
		return !movementDAO.retrieveLinesByQuery(MovementLineQuery.builder()
						.productId(productId)
						.fromLocatorIds(toLocatorIds(fromWarehouseId))
						.toLocatorIds(toLocatorIds(toWarehouseId))
						.movementDocStatus(DocStatus.Completed)
						.build())
				.isEmpty();
	}

	private Set<LocatorId> toLocatorIds(@NonNull final WarehouseId warehouseId)
	{
		return warehouseBL.getLocatorIdsByWarehouseId(warehouseId);
	}

	public POSOrder getSinglePOSOrder(@NonNull final POSTerminalId posTerminalId, @NonNull final UserId cashierId)
	{
		final List<POSOrder> posOrders = posOrdersRepository.list(POSOrderQuery.builder()
				.posTerminalId(posTerminalId)
				.cashierId(cashierId)
				.build());
		return CollectionUtils.singleElement(posOrders);
	}

	public I_C_Order getOrderById(@NonNull final OrderId orderId)
	{
		return orderDAO.getById(orderId);
	}

	public List<POSCardPaymentStatus> getCardPaymentStatusesByTerminalId(@NonNull final POSTerminalId posTerminalId)
	{
		return posOrdersRepository.listCardPaymentStatusesByTerminalId(posTerminalId);
	}

	public List<String> getIssueErrorCodesByPaymentId(@NonNull final POSPaymentId posPaymentId)
	{
		return posOrdersRepository.listIssueErrorCodesByPaymentId(posPaymentId);
	}

	public List<POSInvoiceCardSettlement> getCardSettlementsByInvoiceId(@NonNull final InvoiceId invoiceId)
	{
		return posInvoiceCardSettlementRepository.listByInvoiceId(invoiceId);
	}

	public List<I_C_Invoice> getInvoicesByOrderId(@NonNull final OrderId orderId)
	{
		return invoiceDAO.getInvoicesForOrderIds(ImmutableList.of(orderId));
	}

	/**
	 * Finds the {@code M_InOut} a POS return produced, by the SAME {@code ExternalId} convention
	 * {@code POSReturnService#createReturn} uses ({@code "POSReturn-" + <the client's externalId>}) — the return
	 * document carries no direct FK to its POS terminal, so the externalId the client generated for the return
	 * (and passed to {@code POST /api/v2/pos/returns}) is the only handle back to it.
	 */
	@NonNull
	public InOutId getPOSReturnInOutIdByExternalId(@NonNull final String externalId)
	{
		return posReturnRepository.findReturnIdByExternalId("POSReturn-" + externalId)
				.orElseThrow(() -> new AdempiereException("No POS return found for externalId " + externalId));
	}

	public I_M_InOut getInOutById(@NonNull final InOutId inOutId)
	{
		return inOutDAO.getById(inOutId);
	}

	/**
	 * Finds the credit memo a POS return's line was invoiced into, via its invoice candidate's own
	 * {@code C_InvoiceLine} back-reference — the SAME chain {@code POSReturnService#ensureCreditMemo} itself
	 * uses (a return line's {@code C_Invoice_Candidate} → the invoice line {@code InvoiceCandBLCreateInvoices}
	 * created from it). Any one line of the return resolves to the SAME credit memo (a POS return is always its
	 * own standalone, single-invoice document), so the first line with a resolvable invoice line wins.
	 */
	@NonNull
	public InvoiceId getCreditMemoIdForPOSReturn(@NonNull final InOutId returnInOutId)
	{
		final I_M_InOut returnRecord = getInOutById(returnInOutId);
		for (final I_M_InOutLine returnLine : inOutDAO.retrieveLines(returnRecord))
		{
			for (final I_C_Invoice_Candidate ic : invoiceCandDAO.retrieveInvoiceCandidatesForInOutLine(returnLine))
			{
				final InvoiceCandidateId icId = InvoiceCandidateId.ofRepoId(ic.getC_Invoice_Candidate_ID());
				for (final I_C_InvoiceLine il : invoiceCandDAO.retrieveIlForIc(icId))
				{
					return InvoiceId.ofRepoId(il.getC_Invoice_ID());
				}
			}
		}
		throw new AdempiereException("No credit memo found for POS return " + returnInOutId);
	}

	public org.compiere.model.I_C_Invoice getInvoiceById(@NonNull final InvoiceId invoiceId)
	{
		return invoiceDAO.getByIdInTrx(invoiceId);
	}

	public List<de.metas.adempiere.model.I_C_InvoiceLine> getInvoiceLines(@NonNull final InvoiceId invoiceId)
	{
		return invoiceDAO.retrieveLines(invoiceId);
	}

	@NonNull
	public UomId getUomIdByX12DE355(@NonNull final X12DE355 x12de355)
	{
		return uomDAO.getUomIdByX12DE355(x12de355);
	}

	/**
	 * The credit memo's already-completed outbound settlement payment(s), via {@code C_AllocationLine} — see
	 * {@code POSReturnRepository#findSettlementPaymentIds}'s own Javadoc for why (never
	 * {@code C_Payment.C_Invoice_ID} directly, per de.metas.business's payment-linking Golden Rule). Reused here
	 * (not re-implemented) because this credit memo IS the POS-return flow's own artifact — the SAME repository
	 * cluster this query already belongs to.
	 */
	public boolean hasAllocatedPayment(@NonNull final InvoiceId invoiceId)
	{
		return !posReturnRepository.findSettlementPaymentIds(invoiceId).isEmpty();
	}

	/**
	 * Any payment (inbound or outbound) allocated to an ARBITRARY invoice — via the generic, already-existing
	 * {@link IAllocationDAO#retrieveInvoicePayments}, NOT {@code POSReturnRepository}'s own finder (that one is
	 * scoped to the POS-return flow's own credit memos; an invoice-settlement expectation, e.g. a plain sales
	 * invoice from T4, is a different flow with no POS-return artifact behind it).
	 */
	public List<I_C_Payment> getAllocatedPayments(@NonNull final org.compiere.model.I_C_Invoice invoice)
	{
		return allocationDAO.retrieveInvoicePayments(invoice);
	}

	@NonNull
	public BigDecimal getTaxRate(@NonNull final TaxId taxId)
	{
		final Percent rate = taxDAO.getRateById(taxId);
		return rate.toBigDecimal();
	}

	/**
	 * The terminal's current cash journal — resolved fresh (not cached) so a just-added refund/withdrawal line is
	 * visible to the assertion that follows it in the same request.
	 */
	@NonNull
	public POSCashJournal getCurrentCashJournal(@NonNull final POSTerminalId posTerminalId)
	{
		return posService.getCurrentCashJournal(posTerminalId)
				.orElseThrow(() -> new AdempiereException("No open cash journal for POS terminal " + posTerminalId));
	}

	/**
	 * @return one entry per active picked-qty record ({@code M_ShipmentSchedule_QtyPicked}) of the given LU ({@code M_LU_HU_ID});
	 * {@code docStatus} is the {@code M_InOut.DocStatus} of the record's shipment line, or {@code null} if no shipment line exists yet.
	 */
	public List<ShipmentAllocation> getShipmentAllocationsByLU(@NonNull final HuId luId)
	{
		final List<I_M_ShipmentSchedule_QtyPicked> allocs = new ArrayList<>();
		// the query requires an explicit shipped / not-shipped selector, so we ask for both
		for (final boolean alreadyShipped : new boolean[] { true, false })
		{
			allocs.addAll(shipmentScheduleAllocDAO.list(
					I_M_ShipmentSchedule_QtyPicked.class,
					ShipmentScheduleAllocQuery.builder().onlyLUIds(ImmutableSet.of(luId)).alreadyShipped(alreadyShipped).build()));
		}

		final Set<InOutLineId> inOutLineIds = allocs.stream()
				.map(alloc -> InOutLineId.ofRepoIdOrNull(alloc.getM_InOutLine_ID()))
				.filter(Objects::nonNull)
				.collect(Collectors.toSet());
		final Map<InOutLineId, I_M_InOutLine> linesById = inOutDAO.getLinesByIds(inOutLineIds, I_M_InOutLine.class).stream()
				.collect(Collectors.toMap(line -> InOutLineId.ofRepoId(line.getM_InOutLine_ID()), line -> line));
		final Set<InOutId> inOutIds = linesById.values().stream()
				.map(line -> InOutId.ofRepoId(line.getM_InOut_ID()))
				.collect(Collectors.toSet());
		final Map<InOutId, I_M_InOut> inOutsById = inOutDAO.getByIds(inOutIds, I_M_InOut.class).stream()
				.collect(Collectors.toMap(inout -> InOutId.ofRepoId(inout.getM_InOut_ID()), inout -> inout));

		final ArrayList<ShipmentAllocation> result = new ArrayList<>();
		for (final I_M_ShipmentSchedule_QtyPicked alloc : allocs)
		{
			final HuId tuId = HuId.ofRepoIdOrNull(alloc.getM_TU_HU_ID());
			final InOutLineId lineId = InOutLineId.ofRepoIdOrNull(alloc.getM_InOutLine_ID());
			final I_M_InOutLine line = lineId != null ? linesById.get(lineId) : null;
			final I_M_InOut inout = line != null ? inOutsById.get(InOutId.ofRepoId(line.getM_InOut_ID())) : null;
			result.add(new ShipmentAllocation(tuId, inout != null ? DocStatus.ofNullableCode(inout.getDocStatus()) : null));
		}
		return result;
	}

	@Value
	public static class ShipmentAllocation
	{
		/** {@code M_ShipmentSchedule_QtyPicked.M_TU_HU_ID}; may be null */
		@Nullable HuId tuId;
		/** {@code M_InOut.DocStatus} of the shipment; null if no shipment line yet */
		@Nullable DocStatus docStatus;

		public boolean isShipmentCompleted() {return docStatus != null && docStatus.isCompleted();}
	}

	/**
	 * @param processId if not {@code null}, only archives of this {@code AD_Archive.AD_Process_ID} are counted
	 */
	public int countArchivesOfHU(@NonNull final HuId huId, @Nullable final AdProcessId processId)
	{
		return archiveDAO.countArchives(TableRecordReference.of(I_M_HU.Table_Name, huId), processId);
	}

	/**
	 * @return the number of {@code C_Printing_Queue} records of the HU's {@code AD_Archive} records (only of the given process, if set)
	 */
	public int countPrintingQueueRecordsOfHU(@NonNull final HuId huId, @Nullable final AdProcessId processId)
	{
		return printingDAO.countPrintingQueueItems(TableRecordReference.of(I_M_HU.Table_Name, huId), processId);
	}
}
