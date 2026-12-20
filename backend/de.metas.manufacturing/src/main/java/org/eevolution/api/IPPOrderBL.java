package org.eevolution.api;

import de.metas.document.DocSubType;
import de.metas.manufacturing.order.exportaudit.APIExportStatus;
import de.metas.material.planning.pporder.OrderQtyChangeRequest;
import de.metas.material.planning.pporder.PPOrderQuantities;
import de.metas.order.OrderLineId;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.product.ResourceId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.adempiere.exceptions.DocTypeNotFoundException;
import org.compiere.model.I_C_OrderLine;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public interface IPPOrderBL extends ISingletonService
{
	I_PP_Order getById(@NonNull PPOrderId id);

	List<I_PP_Order> getByIds(@NonNull Set<PPOrderId> ids);

	String getDocumentNoById(@NonNull PPOrderId ppOrderId);

	I_PP_Order_BOMLine getOrderBOMLineById(PPOrderBOMLineId orderBOMLineId);

	List<I_PP_Order_BOMLine> getOrderBOMLinesByIds(Set<PPOrderBOMLineId> orderBOMLineIds);

	List<I_PP_Order_BOMLine> getOrderBOMLines(PPOrderId orderId);

	void save(I_PP_Order ppOrder);

	I_PP_Order createOrder(PPOrderCreateRequest request);

	Stream<I_PP_Order> streamManufacturingOrders(ManufacturingOrderQuery query);

	void setDefaults(I_PP_Order ppOrder);

	void addDescription(
			I_PP_Order order,
			String description);

	/**
	 * Set QtyBatchSize and QtyBatchs using Workflow and QtyOrdered
	 *
	 * @param order                    MO
	 * @param alwaysUpdateQtyBatchSize if true, will set QtyBatchSize even if is already set (QtyBatchSize!=0)
	 */
	void updateQtyBatchs(
			@NonNull I_PP_Order order,
			boolean alwaysUpdateQtyBatchSize);

	/**
	 * @return true if ANY work was delivered for this MO (i.e. Stock Issue, Stock Receipt, Activity Control Report)
	 */
	boolean isSomethingProcessed(I_PP_Order ppOrder);

	void addQty(OrderQtyChangeRequest request);

	PPOrderQuantities getQuantities(I_PP_Order order);

	/**
	 * Gets the "direct" order line.
	 * <p>
	 * A "direct" order line is the order line that directly triggered this manufacturing order. In other words order line's Product and manufacturing order's Product shall match.
	 *
	 * @param ppOrder manufacturing order
	 * @return direct order line or null
	 */
	@Nullable
	I_C_OrderLine getDirectOrderLine(I_PP_Order ppOrder);

	/**
	 * Propagate Order's AD_Org_ID/Warehouse/Locator to BOM Lines
	 */
	void updateBOMOrderLinesWarehouseAndLocator(I_PP_Order ppOrder);

	/**
	 * Sets manufacturing order's document type(s).
	 *
	 * @throws DocTypeNotFoundException if no document type was found
	 */
	void setDocType(
			I_PP_Order ppOrder,
			PPOrderDocBaseType docBaseType,
			@Nullable DocSubType docSubType);

	void closeOrder(PPOrderId ppOrderId);

	void closeOrder(I_PP_Order ppOrder);

	/**
	 * @return whether {@link #releaseForProductionAgain(PPOrderId)} accepts the given order: completed (not closed) with a complete planning
	 */
	boolean canReleaseForProductionAgain(@NonNull I_PP_Order ppOrder);

	/**
	 * «Wieder für Produktion freigeben»: sets the planning status of a completed (not closed) order from complete back to planning, so that a
	 * later issue or receipt can be processed with the next «Verarbeiten». Changes the planning status only; nothing is reversed.
	 *
	 * @throws org.adempiere.exceptions.AdempiereException if the order is not completed or its planning is not complete
	 */
	void releaseForProductionAgain(@NonNull PPOrderId ppOrderId);

	void closeOrdersByIds(@NonNull Set<PPOrderId> ppOrderIds);

	/**
	 * Closes every manufacturing order of the given selection, each one in a transaction of its own, so that a
	 * failing order neither aborts the batch nor rolls back the orders already closed - unlike
	 * {@link #closeOrdersByIds(Set)}, which closes them in the caller's transaction.
	 */
	PPOrderCloseResult closeOrdersInSelection(@NonNull PInstanceId selectionId);

	/**
	 * Set QtyOrdered=QtyDelivered, QtyClosed=QtyOrdered(old) - QtyDelivered
	 */
	void closeQtyOrdered(I_PP_Order ppOrder);

	void uncloseQtyOrdered(I_PP_Order ppOrder);

	void changeScheduling(PPOrderScheduleChangeRequest request);

	void createOrderRouting(I_PP_Order ppOrder);

	void closeAllActivities(PPOrderId orderId);

	void uncloseActivities(@NonNull PPOrderId orderId);

	Optional<QtyCalculationsBOM> getOpenPickingOrderBOM(PPOrderId pickingOrderId);

	void updateCanBeExportedAfter(@NonNull I_PP_Order order);

	void updateCanBeExportedFrom(@NonNull I_PP_Order ppOrder);

	void updateExportStatus(@NonNull APIExportStatus newExportStatus, @NonNull PInstanceId pinstanceId);

	void setC_OrderLine(@NonNull PPOrderId ppOrderId, @NonNull OrderLineId orderLineId);

	void postPPOrderCreatedEvent(@NonNull I_PP_Order ppOrder);

	void completeDocument(@NonNull I_PP_Order ppOrder);

	Set<ProductId> getProductIdsToIssue(@NonNull PPOrderId ppOrderId);

	String getResourceName(@NonNull ResourceId resourceId);

	void updateDraftedOrdersMatchingBOM(@NonNull ProductBOMVersionsId bomVersionsId, @NonNull ProductBOMId newVersionId);
}
