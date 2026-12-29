package de.metas.handlingunits.pporder.api.impl;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUAssignmentBL;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.exceptions.HUException;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.pporder.api.FinishedGoodsReceivedHUsToLabel;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyDAO;
import de.metas.handlingunits.pporder.api.PPOrderQtyId;
import de.metas.handlingunits.pporder.api.UpdateDraftReceiptCandidateRequest;
import de.metas.handlingunits.pporder.api.impl.hu_pporder_issue_producer.ReverseDraftIssues;
import de.metas.material.planning.pporder.DraftPPOrderBOMLineQuantities;
import de.metas.material.planning.pporder.DraftPPOrderQuantities;
import de.metas.material.planning.pporder.PPOrderUtil;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.NonNull;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;

/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2017 metas GmbH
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

public class HUPPOrderQtyBL implements IHUPPOrderQtyBL
{
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IHUTrxBL huTrxBL = Services.get(IHUTrxBL.class);
	private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);
	private final IHUPPOrderQtyDAO huPPOrderQtyDAO = Services.get(IHUPPOrderQtyDAO.class);
	@NonNull private final IHUAssignmentBL huAssignmentBL = Services.get(IHUAssignmentBL.class);
	@NonNull private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);

	@Override
	@NonNull
	public List<I_PP_Order_Qty> retrieveOrderQtys(@NonNull final PPOrderId ppOrderId)
	{
		return huPPOrderQtyDAO.retrieveOrderQtys(ppOrderId);
	}

	@Override
	public void reverseDraftCandidate(final I_PP_Order_Qty candidate)
	{
		final I_PP_Order_BOMLine orderBOMLine = candidate.getPP_Order_BOMLine();
		if (orderBOMLine == null)
		{
			// Main product receipt
			reverseDraftReceipt(candidate);
		}
		else if (PPOrderUtil.isReceipt(orderBOMLine))
		{
			// Co/By Product receipt
			reverseDraftReceipt(candidate);
		}
		else
		{
			// Issue line
			reverseDraftIssue(candidate);
		}
	}

	private void reverseDraftIssue(final I_PP_Order_Qty candidate)
	{
		new ReverseDraftIssues().reverseDraftIssue(candidate);
	}

	private void reverseDraftReceipt(final I_PP_Order_Qty candidate)
	{
		//
		// Get the HU planned to be received and validate it (i.e. make sure it's still planning)
		final I_M_HU huToReceive = candidate.getM_HU();
		if (!X_M_HU.HUSTATUS_Planning.equals(huToReceive.getHUStatus()))
		{
			throw new HUException("Invalid HU Status")
					.setParameter("HUStatus", huToReceive.getHUStatus());
		}

		//
		// Destroy the planned HU
		huTrxBL.createHUContextProcessorExecutor()
				.run(huContext -> {
					handlingUnitsBL.markDestroyed(huContext, huToReceive);
				});

		//
		// Delete the candidate
		huPPOrderQtyDAO.delete(candidate);
	}

	@Override
	@NonNull
	public DraftPPOrderQuantities getDraftPPOrderQuantities(@NonNull final PPOrderId ppOrderId)
	{
		final boolean includeProcessedQty = false;
		return getPPOrderQuantities(ppOrderId, includeProcessedQty);
	}

	@Override
	@NonNull
	public DraftPPOrderQuantities getPPOrderQuantities(@NonNull final PPOrderId ppOrderId, final boolean includeProcessedQty)
	{
		Quantity finishedGood_QtyReceived = null;
		final HashMap<PPOrderBOMLineId, DraftPPOrderBOMLineQuantities> linesById = new HashMap<>();

		for (final I_PP_Order_Qty candidate : huPPOrderQtyDAO.retrieveOrderQtys(ppOrderId))
		{
			if (!includeProcessedQty && candidate.isProcessed())
			{
				continue;
			}

			final ProductId productId = ProductId.ofRepoId(candidate.getM_Product_ID());
			final Quantity qty = Quantitys.of(candidate.getQty(), UomId.ofRepoId(candidate.getC_UOM_ID()));
			final PPOrderBOMLineId orderBOMLineId = PPOrderBOMLineId.ofRepoIdOrNull(candidate.getPP_Order_BOMLine_ID());

			if (orderBOMLineId == null)
			{
				finishedGood_QtyReceived = finishedGood_QtyReceived != null
						? finishedGood_QtyReceived.add(uomConversionBL.convertQuantityTo(qty, productId, finishedGood_QtyReceived.getUomId()))
						: qty;
			}
			else
			{
				final DraftPPOrderBOMLineQuantities lineToAdd = DraftPPOrderBOMLineQuantities.builder()
						.productId(productId)
						.qtyIssuedOrReceived(qty)
						.build();

				linesById.compute(
						orderBOMLineId,
						(k, existingLine) -> existingLine != null ? existingLine.add(lineToAdd, uomConversionBL) : lineToAdd);
			}
		}

		return DraftPPOrderQuantities.builder()
				.qtyReceived(finishedGood_QtyReceived)
				.bomLineQtys(linesById)
				.build();
	}

	private DraftPPOrderBOMLineQuantities addToNullable(
			@Nullable final DraftPPOrderBOMLineQuantities line,
			@NonNull final DraftPPOrderBOMLineQuantities lineToAdd)
	{
		return line != null ? line.add(lineToAdd, uomConversionBL) : lineToAdd;
	}

	public boolean isReceipt(@NonNull final I_PP_Order_Qty ppOrderQty)
	{
		return ppOrderQty.getPP_Order_BOMLine_ID() <= 0;
	}

	@Override
	public void updateDraftReceiptCandidate(@NonNull UpdateDraftReceiptCandidateRequest request)
	{
		final PPOrderId pickingOrderId = request.getPickingOrderId();
		final HuId huId = request.getHuID();
		final Quantity qtyToUpdate = request.getQtyReceived();

		huPPOrderQtyDAO.retrieveOrderQtyForHu(pickingOrderId, huId)
				.filter(candidate -> !candidate.isProcessed() && isReceipt(candidate))
				.ifPresent(candidate -> {
					I_M_HU hu = candidate.getM_HU();
					candidate.setQty(qtyToUpdate.toBigDecimal());
					huPPOrderQtyDAO.save(candidate);
					updateAssignedQty(candidate);
				});
	}

	/**
	 * The order's assignment of the received HU shows what the draft will book. Does nothing if the HU is not assigned to the order,
	 * e.g. for the candidate of goods which were picked from a receipt.
	 */
	private void updateAssignedQty(@NonNull final I_PP_Order_Qty candidate)
	{
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(candidate.getPP_Order_ID());
		final HuId huId = HuId.ofRepoId(candidate.getM_HU_ID());

		final boolean isAssigned = huAssignmentBL.retrieveAssignmentsForHUsAndTable(ImmutableSet.of(huId), I_PP_Order.Table_Name)
				.stream()
				.anyMatch(assignment -> assignment.getRecord_ID() == ppOrderId.getRepoId()
						// top level, i.e. the rows which setAssignedQtys updates
						&& assignment.getM_LU_HU_ID() <= 0
						&& assignment.getM_TU_HU_ID() <= 0
						&& assignment.getVHU_ID() <= 0);
		if (!isAssigned)
		{
			return;
		}

		final I_PP_Order ppOrder = ppOrderBL.getById(ppOrderId);
		final Quantity qty = uomConversionBL.convertQuantityTo(
				Quantitys.of(candidate.getQty(), UomId.ofRepoId(candidate.getC_UOM_ID())),
				ProductId.ofRepoId(candidate.getM_Product_ID()),
				UomId.ofRepoId(ppOrder.getC_UOM_ID()));
		huAssignmentBL.setAssignedQtys(ppOrder, ImmutableMap.of(huId, qty.toBigDecimal()));
	}

	@Override
	@NonNull
	public FinishedGoodsReceivedHUsToLabel getFinishedGoodsReceivedHUsToLabel(@NonNull final PPOrderId ppOrderId)
	{
		final ImmutableSet.Builder<HuId> huIds = ImmutableSet.builder();
		final ImmutableSet.Builder<PPOrderQtyId> receiptCandidateIds = ImmutableSet.builder();
		huPPOrderQtyDAO.retrieveOrderQtyForFinishedGoodsReceive(ppOrderId)
				.stream()
				.filter(I_PP_Order_Qty::isProcessed)
				.filter(candidate -> !candidate.isHULabelPrinted())
				.forEach(processedCandidate -> {
					receiptCandidateIds.add(PPOrderQtyId.ofRepoId(processedCandidate.getPP_Order_Qty_ID()));

					final HuId huId = HuId.ofRepoId(processedCandidate.getM_HU_ID());
					huIds.add(huId);

					final I_M_HU parentHU = handlingUnitsBL.getTopLevelParent(huId);
					huIds.add(HuId.ofRepoId(parentHU.getM_HU_ID()));
				});

		return FinishedGoodsReceivedHUsToLabel.builder()
				.huIds(huIds.build())
				.receiptCandidateIds(receiptCandidateIds.build())
				.build();
	}

	@Override
	public void markHULabelPrinted(@NonNull final FinishedGoodsReceivedHUsToLabel husToLabel)
	{
		for (final PPOrderQtyId receiptCandidateId : husToLabel.getReceiptCandidateIds())
		{
			final I_PP_Order_Qty receiptCandidate = huPPOrderQtyDAO.retrieveById(receiptCandidateId);
			receiptCandidate.setIsHULabelPrinted(true);
			huPPOrderQtyDAO.save(receiptCandidate);
		}
	}
}
