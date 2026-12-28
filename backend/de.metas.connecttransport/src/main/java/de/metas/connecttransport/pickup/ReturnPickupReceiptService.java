package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.handlingunits.IHUWarehouseDAO;
import de.metas.handlingunits.inout.returns.ReturnedGoodsWarehouseType;
import de.metas.handlingunits.inout.returns.ReturnsServiceFacade;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnLineCandidate;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.order.OrderId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.List;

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
		final I_M_ReturnPickup pickup = runLock.readUnderRunLocksOfRuns(
				() -> returnPickupRepository.getById(id),
				read -> {
					final CTRun run = CTRun.ofReturnPickupOrNull(read);
					return run != null ? ImmutableSet.of(run) : ImmutableSet.of();
				});

		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(pickup.getReturnPickupStatus());
		if (!isReceivable(pickup, status))
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNotReceivable).markAsUserValidationError();
		}
		if (!huWarehouseDAO.retrieveQualityReturnWarehouseIdIfExists().isPresent())
		{
			throw new AdempiereException(ReturnPickupConstants.MSG_ReturnPickupNoReturnWarehouse).markAsUserValidationError();
		}

		final List<InOutId> returnIds = returnsServiceFacade.createCustomerReturnsFromCandidates(ImmutableList.of(toCandidate(pickup)));
		final InOutId customerReturnId = Check.assumeNotNull(returnIds.isEmpty() ? null : returnIds.get(0), "a customer return was created for {}", pickup);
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

	private CustomerReturnLineCandidate toCandidate(@NonNull final I_M_ReturnPickup pickup)
	{
		final InOutLineId shipmentLineId = InOutLineId.ofRepoIdOrNull(pickup.getM_InOutLine_ID());
		return CustomerReturnLineCandidate.builder()
				.orgId(OrgId.ofRepoId(pickup.getAD_Org_ID()))
				.productId(ProductId.ofRepoId(pickup.getM_Product_ID()))
				.returnedQty(Quantity.of(pickup.getQty(), uomDAO.getById(UomId.ofRepoId(pickup.getC_UOM_ID()))))
				.bPartnerLocationId(BPartnerLocationId.ofRepoId(pickup.getC_BPartner_ID(), pickup.getC_BPartner_Location_ID()))
				.returnedGoodsWarehouseType(ReturnedGoodsWarehouseType.QUALITY_ISSUE)
				.originalShipmentInOutLineId(shipmentLineId)
				.orderId(getOrderIdOrNull(shipmentLineId))
				.build();
	}

	@Nullable
	private OrderId getOrderIdOrNull(@Nullable final InOutLineId shipmentLineId)
	{
		if (shipmentLineId == null)
		{
			return null;
		}
		final I_M_InOutLine shipmentLine = inOutDAO.getLineByIdInTrx(shipmentLineId);
		final I_M_InOut shipment = inOutDAO.getById(InOutId.ofRepoId(shipmentLine.getM_InOut_ID()));
		return OrderId.ofRepoIdOrNull(shipment.getC_Order_ID());
	}
}
