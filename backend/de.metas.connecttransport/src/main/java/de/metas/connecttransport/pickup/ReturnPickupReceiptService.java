package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.handlingunits.IHUWarehouseDAO;
import de.metas.handlingunits.inout.returns.ReturnedGoodsWarehouseType;
import de.metas.handlingunits.inout.returns.ReturnsServiceFacade;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnLineCandidate;
import de.metas.inout.IInOutBL;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.order.OrderId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_InOutLine;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;

/**
 * "Ware erhalten" of a return pickup: the goods arrived at the warehouse. Allowed when the pickup is picked up, or when it went with the final send of its
 * run ({@link ReturnPickupFinalSendRule#isWithFinalSend}) and its delivery date passed (no result came; the goods are at the depot). Creates and completes the
 * customer return into the first quality-return warehouse (with the original shipment line and its order, if the pickup has one) and marks the pickup
 * received with it. Without a quality-return warehouse nothing is written.
 * <p>
 * A keyed pickup is decided under the lock of its run; the write is a compare-and-set on the stored row, in the same transaction as the return.
 */
@Service
@RequiredArgsConstructor
public class ReturnPickupReceiptService
{
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IHUWarehouseDAO huWarehouseDAO = Services.get(IHUWarehouseDAO.class);
	private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IInOutBL inOutBL = Services.get(IInOutBL.class);
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ReturnPickupRepository returnPickupRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final ReturnPickupFinalSendRule finalSendRule;
	@NonNull private final ReturnsServiceFacade returnsServiceFacade;

	/** Runs in the caller's transaction, or in a new one: the return and the status change are written together. */
	public void receive(@NonNull final ReturnPickupId id)
	{
		trxManager.runInThreadInheritedTrx(() -> receiveInTrx(id));
	}

	private void receiveInTrx(@NonNull final ReturnPickupId id)
	{
		final I_M_ReturnPickup pickup = runLock.readPickupUnderRunLock(() -> returnPickupRepository.getById(id));

		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(pickup.getReturnPickupStatus());
		if (!isReceivable(pickup, status))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotReceivable).markAsUserValidationError();
		}
		if (!huWarehouseDAO.retrieveQualityReturnWarehouseIdIfExists().isPresent())
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNoReturnWarehouse).markAsUserValidationError();
		}

		final InOutId customerReturnId = CollectionUtils.singleElement(returnsServiceFacade.createCustomerReturnsFromCandidates(ImmutableList.of(toCandidate(pickup))));
		if (!returnPickupRepository.markReceived(id, status, CTRun.ofReturnPickupOrNull(pickup), customerReturnId))
		{
			// changed since it was read: the exception rolls the customer return back
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotReceivable).markAsUserValidationError();
		}
	}

	private boolean isReceivable(@NonNull final I_M_ReturnPickup pickup, @NonNull final ReturnPickupStatus status)
	{
		if (status == ReturnPickupStatus.PICKED_UP)
		{
			return true;
		}
		return status == ReturnPickupStatus.SENT
				&& finalSendRule.isWithFinalSend(pickup)
				&& finalSendRule.isDeliveryDatePassed(pickup);
	}

	/** the original shipment line and its order only if the line is of the pickup's product (a record written without the window may differ) */
	private CustomerReturnLineCandidate toCandidate(@NonNull final I_M_ReturnPickup pickup)
	{
		final InOutLineId lineId = InOutLineId.ofRepoIdOrNull(pickup.getM_InOutLine_ID());
		final I_M_InOutLine shipmentLine = lineId != null ? inOutDAO.getLineByIdInTrx(lineId) : null;
		final boolean isLineOfProduct = shipmentLine != null && shipmentLine.getM_Product_ID() == pickup.getM_Product_ID();
		final OrgId orgId = OrgId.ofRepoId(pickup.getAD_Org_ID());
		return CustomerReturnLineCandidate.builder()
				.orgId(orgId)
				.productId(ProductId.ofRepoId(pickup.getM_Product_ID()))
				.returnedQty(Quantity.of(pickup.getQty(), uomDAO.getById(UomId.ofRepoId(pickup.getC_UOM_ID()))))
				.bPartnerLocationId(BPartnerLocationId.ofRepoId(pickup.getC_BPartner_ID(), pickup.getC_BPartner_Location_ID()))
				.returnedGoodsWarehouseType(ReturnedGoodsWarehouseType.QUALITY_ISSUE)
				.originalShipmentInOutLineId(isLineOfProduct ? lineId : null)
				.orderId(isLineOfProduct ? getOrderIdOrNull(shipmentLine) : null)
				.dateReceived(SystemTime.asZonedDateTime(orgDAO.getTimeZone(orgId)))
				.build();
	}

	/** the order of the line's order line (a consolidated shipment has no order on its header), else of the shipment */
	@Nullable
	private OrderId getOrderIdOrNull(@NonNull final I_M_InOutLine shipmentLine)
	{
		final I_C_Order order = inOutBL.getOrderByInOutLine(shipmentLine);
		if (order != null)
		{
			return OrderId.ofRepoId(order.getC_Order_ID());
		}
		return OrderId.ofRepoIdOrNull(inOutDAO.getById(InOutId.ofRepoId(shipmentLine.getM_InOut_ID())).getC_Order_ID());
	}
}
