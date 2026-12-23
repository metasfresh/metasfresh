package de.metas.material.planning.pporder;

/*
 * #%L
 * de.metas.adempiere.libero.libero
 * %%
 * Copyright (C) 2015 metas GmbH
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

import com.google.common.collect.ImmutableSet;
import de.metas.document.sequence.DocSequenceId;
import de.metas.material.planning.exception.MrpException;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.UomId;
import de.metas.util.ISingletonService;
import de.metas.util.lang.Percent;
import lombok.NonNull;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.QtyCalculationsBOM;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.I_PP_Product_BOMLine;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

public interface IPPOrderBOMBL extends ISingletonService
{
	I_PP_Order_BOMLine getOrderBOMLineById(PPOrderBOMLineId orderBOMLineId);

	List<I_PP_Order_BOMLine> getOrderBOMLinesByIds(@NonNull Set<PPOrderBOMLineId> orderBOMLineIds);

	List<I_PP_Order_BOMLine> getOrderBOMLines(PPOrderId orderId);

	<T extends I_PP_Order_BOMLine> List<T> getOrderBOMLines(PPOrderId orderId, Class<T> orderBOMLineClass);

	PPOrderQuantities getQuantities(
			@NonNull I_PP_Order ppOrder,
			@NonNull UomId targetUOMId);

	PPOrderQuantities getQuantities(@NonNull I_PP_Order ppOrder);

	void setQuantities(
			@NonNull I_PP_Order ppOrder,
			@NonNull PPOrderQuantities from);

	void changeQuantities(
			@NonNull I_PP_Order ppOrder,
			@NonNull UnaryOperator<PPOrderQuantities> updater);

	void createOrderBOMAndLines(I_PP_Order ppOrder);

	void explodePhantom(
			I_PP_Order_BOMLine orderBOMLine,
			Quantity qtyOrdered);

	I_C_UOM getBOMLineUOM(I_PP_Order_BOMLine bomLine);

	@NonNull
	UomId getBOMLineUOMId(@NonNull I_PP_Order_BOMLine bomLine);

	@NonNull
	UomId getBOMLineUOMId(PPOrderBOMLineId orderBOMLineId);

	OrderBOMLineQuantities getQuantities(I_PP_Order_BOMLine orderBOMLine);

	/**
	 * Gets Qty Open (i.e. Qty To Issue).
	 *
	 * @return Qty Open (Standard Required - Delivered)
	 */
	Quantity getQtyToIssue(I_PP_Order_BOMLine orderBOMLine);

	/**
	 * Gets how much may be issued in total on the given line. That is the line's required quantity, except in a variant group
	 * (a Component or Packing line and the Variant lines without quantity which may replace it): there, the lines share the quantity.
	 *
	 * @param orderBOMLines all BOM lines of the order
	 */
	BOMLineQtyToIssue getTotalQtyToIssue(I_PP_Order_BOMLine orderBOMLine, List<I_PP_Order_BOMLine> orderBOMLines);

	/**
	 * Gets qty which is required to issue (i.e. target quantity), without considering how much was issued until now.
	 *
	 * @return qty required to issue (positive value)
	 */
	Quantity getQtyRequiredToIssue(I_PP_Order_BOMLine orderBOMLine);

	void setQtyRequiredToIssueOrReceive(
			I_PP_Order_BOMLine orderBOMLine,
			Quantity qtyRequired);

	/**
	 * Gets Qty To Receive
	 *
	 * @return Qty To Receive (positive)
	 * @throws MrpException if BOM Line is not of type receipt
	 */
	Quantity getQtyToReceive(I_PP_Order_BOMLine orderBOMLine);

	/**
	 * Gets qty which is required to receive (i.e. target quantity).
	 *
	 * @return Qty required to receive (positive)
	 * @throws MrpException if BOM Line is not of type receipt
	 */
	Quantity getQtyRequiredToReceive(I_PP_Order_BOMLine orderBOMLine);

	/**
	 * @return {@code M_Product.CoProductCostDistributionPercent} of the co-product carried by this order BOM line,
	 * read live from the product; {@link Percent#ZERO} when unset.
	 */
	Percent getCoProductCostDistributionPercent(I_PP_Order_BOMLine orderBOMLine);

	void addQty(OrderBOMLineQtyChangeRequest request);

	Quantity getQtyRequired(ComputeQtyRequiredRequest computeQtyRequiredRequest);

	Quantity computeQtyRequiredByQtyOfFinishedGoods(
			I_PP_Product_BOMLine productBOMLine,
			Quantity qtyFinishedGood);

	/**
	 * Calculates how much qty we STILL have to issue to cover proportionally the quantity of finished goods that was already received.
	 *
	 * @return qty to issue (in given <code>targetUOM</code>)
	 */
	Quantity computeQtyToIssueBasedOnFinishedGoodReceipt(
			@NonNull I_PP_Order_BOMLine orderBOMLine,
			@NonNull I_C_UOM targetUOM,
			@NonNull DraftPPOrderQuantities draftQuantities);

	void voidBOMLine(I_PP_Order_BOMLine line);

	/** @param orderBOMLines all BOM lines of the order */
	void validateBeforeClose(I_PP_Order_BOMLine line, List<I_PP_Order_BOMLine> orderBOMLines);

	void close(I_PP_Order_BOMLine line);

	void unclose(I_PP_Order_BOMLine line);

	boolean isSomethingReported(final I_PP_Order ppOrder);

	Optional<DocSequenceId> getSerialNoSequenceId(PPOrderId ppOrderId);

	QtyCalculationsBOM getQtyCalculationsBOM(I_PP_Order order);

	void save(I_PP_Order_BOMLine orderBOMLine);

	Set<ProductId> getProductIdsToIssue(PPOrderId ppOrderId);

	ImmutableSet<WarehouseId> getIssueFromWarehouseIds(@NonNull final I_PP_Order ppOrder);

	ImmutableSet<WarehouseId> getIssueFromWarehouseIds(WarehouseId ppOrderWarehouseId);

	/**
	 * Updates the issuing tolerance specification for a BOM line.
	 * This method does NOT save the BOM line - caller is responsible for saving.
	 *
	 * @param orderBOMLine the BOM line to update
	 * @param toleranceSpec the tolerance specification to apply, or null to clear tolerance
	 */
	void updateIssuingToleranceSpec(
			@NonNull I_PP_Order_BOMLine orderBOMLine,
			@javax.annotation.Nullable de.metas.product.IssuingToleranceSpec toleranceSpec);
}
