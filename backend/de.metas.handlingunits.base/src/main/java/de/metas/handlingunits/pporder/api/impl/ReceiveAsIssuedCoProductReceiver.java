/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2026 metas GmbH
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

package de.metas.handlingunits.pporder.api.impl;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import de.metas.common.util.CoalesceUtil;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsAttributeId;
import de.metas.handlingunits.IHUAssignmentDAO;
import de.metas.handlingunits.attribute.IHUAttributesDAO;
import de.metas.handlingunits.attribute.IHUPIAttributesDAO;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.model.I_M_HU_Attribute;
import de.metas.handlingunits.model.I_M_HU_PI_Attribute;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyBL;
import de.metas.material.planning.pporder.DraftPPOrderQuantities;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.ReceiveAsIssuedLine;
import de.metas.material.planning.pporder.ReceiveAsIssuedLines;
import de.metas.material.planning.pporder.ReceiveAsIssuedQtyCalculator;
import de.metas.material.planning.pporder.ReceiveAsIssuedService;
import de.metas.material.planning.pporder.impl.PPOrderBOMBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.mm.attributes.AttributeId;
import org.adempiere.mm.attributes.api.IAttributeDAO;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.util.lang.impl.TableRecordReferenceSet;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.compiere.util.TimeUtil;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPCostCollectorId;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.QtyCalculationsBOM;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Receives the co-/by-product lines with issue method "Receive as issued" right after a raw material issue was processed:
 * each such line gets the quantity {@link ReceiveAsIssuedQtyCalculator} computes from all processed issues of the order's raw lines
 * (Component lines and the Variant lines of a Component line's variant group, converted to the co-product line's UOM), minus what that line already received (processed and draft).
 * <p>
 * Runs in the caller's (thread-inherited) transaction.
 */
@Component
@RequiredArgsConstructor
public class ReceiveAsIssuedCoProductReceiver
{
	@NonNull private final IPPOrderBOMBL ppOrderBOMBL;
	@NonNull private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	@NonNull private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);
	@NonNull private final IHUPPOrderQtyBL huPPOrderQtyBL = Services.get(IHUPPOrderQtyBL.class);
	@NonNull private final IHUAttributesDAO huAttributesDAO = Services.get(IHUAttributesDAO.class);
	@NonNull private final IHUPIAttributesDAO huPIAttributesDAO = Services.get(IHUPIAttributesDAO.class);
	@NonNull private final IAttributeDAO attributeDAO = Services.get(IAttributeDAO.class);
	@NonNull private final IHUAssignmentDAO huAssignmentDAO = Services.get(IHUAssignmentDAO.class);
	@NonNull private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IPPCostCollectorDAO ppCostCollectorDAO = Services.get(IPPCostCollectorDAO.class);
	@NonNull private final ReceiveAsIssuedService receiveAsIssuedService;

	@VisibleForTesting
	public static ReceiveAsIssuedCoProductReceiver newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(
				ReceiveAsIssuedCoProductReceiver.class,
				() -> new ReceiveAsIssuedCoProductReceiver(
						PPOrderBOMBL.newInstanceForUnitTesting(),
						ReceiveAsIssuedService.newInstanceForUnitTesting()));
	}

	/**
	 * @param issueCostCollector the processed component issue cost collector that was just created
	 */
	public void receiveForIssue(@NonNull final I_PP_Cost_Collector issueCostCollector)
	{
		final PPOrderId orderId = PPOrderId.ofRepoId(issueCostCollector.getPP_Order_ID());
		final PPOrderBOMLineId issuedLineId = PPOrderBOMLineId.ofRepoIdOrNull(issueCostCollector.getPP_Order_BOMLine_ID());
		if (issuedLineId == null)
		{
			return;
		}

		final List<I_PP_Order_BOMLine> bomLines = ppOrderBOMBL.getOrderBOMLines(orderId);
		if (!hasReceiveAsIssuedLine(bomLines))
		{
			return;
		}

		final OrderBOM orderBOM = loadOrderBOM(orderId, bomLines);
		final ReceiveAsIssuedLines lines = orderBOM.getLines();
		if (!lines.isRawLine(issuedLineId))
		{
			return;
		}

		final ImmutableList<ReceiveAsIssuedLine> coProductLines = lines.getReceiveAsIssuedCoProductLines();
		if (coProductLines.isEmpty())
		{
			return;
		}

		final IssuedQtys issuedQtys = loadIssuedQtys(orderId, lines);
		final DraftPPOrderQuantities draftQuantities = huPPOrderQtyBL.getDraftPPOrderQuantities(orderId);
		for (final ReceiveAsIssuedLine coProductLine : coProductLines)
		{
			receiveCoProductLine(coProductLine, orderBOM, issuedQtys, draftQuantities, issueCostCollector);
		}
	}

	private void receiveCoProductLine(
			@NonNull final ReceiveAsIssuedLine coProductLine,
			@NonNull final OrderBOM orderBOM,
			@NonNull final IssuedQtys issuedQtys,
			@NonNull final DraftPPOrderQuantities draftQuantities,
			@NonNull final I_PP_Cost_Collector issueCostCollector)
	{
		if (!coProductLine.hasQtyPerFinishedGood())
		{
			return; // nothing to receive: the issued quantities, and their UOM conversions, do not matter
		}

		final UomId uomId = coProductLine.getUomId();
		final PPOrderBOMLineId coProductLineId = coProductLine.getIdNotNull();

		final Quantity qtyToReceive = ReceiveAsIssuedQtyCalculator.builder()
				.lines(orderBOM.getLines())
				.coProductLine(coProductLine)
				.issuedQtyByLineId(issuedQtys.getIssuedQtyByLineId(coProductLine))
				.alreadyReceived(computeAlreadyReceived(coProductLine, orderBOM, draftQuantities))
				.precision(uomDAO.getStandardPrecision(uomId))
				.receiveAsIssuedService(receiveAsIssuedService)
				.build()
				.computeQtyToReceiveNow();
		if (!qtyToReceive.isPositive())
		{
			return;
		}

		huPPOrderBL.receivingByOrCoProduct(coProductLineId)
				.withPPOrderLocatorId()
				.movementDate(TimeUtil.asZonedDateTime(issueCostCollector.getMovementDate()))
				.receiveVHU(qtyToReceive);
	}

	private static boolean hasReceiveAsIssuedLine(@NonNull final List<I_PP_Order_BOMLine> orderBOMLines)
	{
		return orderBOMLines.stream().anyMatch(bomLine -> BOMComponentIssueMethod.isReceiveAsIssued(bomLine.getIssueMethod()));
	}

	/**
	 * Builds the {@link ReceiveAsIssuedLines} snapshot of the given order BOM lines; everything after it works with that snapshot.
	 */
	private OrderBOM loadOrderBOM(@NonNull final PPOrderId orderId, @NonNull final List<I_PP_Order_BOMLine> orderBOMLines)
	{
		final I_PP_Order order = ppOrderBL.getById(orderId);
		final QtyCalculationsBOM qtyCalculationsBOM = ppOrderBOMBL.getQtyCalculationsBOM(order);

		final ImmutableList.Builder<ReceiveAsIssuedLine> lines = ImmutableList.builder();
		final ImmutableMap.Builder<PPOrderBOMLineId, Quantity> processedReceivedQtyByLineId = ImmutableMap.builder();
		for (final I_PP_Order_BOMLine bomLine : orderBOMLines)
		{
			final PPOrderBOMLineId lineId = PPOrderBOMLineId.ofRepoId(bomLine.getPP_Order_BOMLine_ID());
			final ReceiveAsIssuedLine line = ReceiveAsIssuedLine.ofBOMLineValues(
					lineId,
					ProductId.ofRepoId(bomLine.getM_Product_ID()),
					bomLine.getComponentType(),
					bomLine.getVariantGroup(),
					qtyCalculationsBOM.getLineByOrderBOMLineId(lineId).getQtyRequiredForOneFinishedGood(),
					bomLine.getIssueMethod());
			lines.add(line);

			if (line.isReceiveAsIssuedCoProduct())
			{
				processedReceivedQtyByLineId.put(lineId, ppOrderBOMBL.getQuantities(bomLine).getQtyIssuedOrReceived_NegateBecauseIsCOProduct().abs());
			}
		}
		return new OrderBOM(ReceiveAsIssuedLines.of(lines.build()), processedReceivedQtyByLineId.build());
	}

	@Value
	private static class OrderBOM
	{
		@NonNull ReceiveAsIssuedLines lines;
		@NonNull Map<PPOrderBOMLineId, Quantity> processedReceivedQtyByCoProductLineId;
	}

	/**
	 * @return processed plus draft quantity the co-/by-product line already received, as a positive quantity in its UOM
	 */
	private Quantity computeAlreadyReceived(
			@NonNull final ReceiveAsIssuedLine coProductLine,
			@NonNull final OrderBOM orderBOM,
			@NonNull final DraftPPOrderQuantities draftQuantities)
	{
		final UomId uomId = coProductLine.getUomId();
		final PPOrderBOMLineId lineId = coProductLine.getIdNotNull();

		Quantity alreadyReceived = uomConversionBL.convertQuantityTo(
				orderBOM.getProcessedReceivedQtyByCoProductLineId().get(lineId), coProductLine.getProductId(), uomId);

		final Quantity draft = draftQuantities.getQtyIssuedOrReceived(lineId).orElse(null);
		if (draft != null)
		{
			alreadyReceived = alreadyReceived.add(uomConversionBL.convertQuantityTo(draft.abs(), coProductLine.getProductId(), uomId));
		}
		return alreadyReceived;
	}

	/**
	 * What was issued on the raw lines, read once per processed issue: the processed (not reversed) issue cost collectors of the order
	 * and, for catch-weight products, the real weight of their issued HUs.
	 */
	private IssuedQtys loadIssuedQtys(@NonNull final PPOrderId orderId, @NonNull final ReceiveAsIssuedLines lines)
	{
		final ImmutableList.Builder<I_PP_Cost_Collector> issues = ImmutableList.builder();
		for (final I_PP_Cost_Collector costCollector : ppCostCollectorDAO.getCompletedOrClosedByOrderId(orderId))
		{
			final PPOrderBOMLineId lineId = PPOrderBOMLineId.ofRepoIdOrNull(costCollector.getPP_Order_BOMLine_ID());
			if (lineId != null
					&& lines.isRawLine(lineId)
					&& CostCollectorType.ofCode(costCollector.getCostCollectorType()).isComponentIssue())
			{
				issues.add(costCollector);
			}
		}
		final ImmutableList<I_PP_Cost_Collector> issueCostCollectors = issues.build();

		final Map<PPCostCollectorId, Quantity> catchWeightByCostCollectorId = loadCatchWeights(issueCostCollectors);

		final ImmutableList.Builder<IssuedQty> result = ImmutableList.builder();
		for (final I_PP_Cost_Collector costCollector : issueCostCollectors)
		{
			result.add(IssuedQty.builder()
					.lineId(PPOrderBOMLineId.ofRepoId(costCollector.getPP_Order_BOMLine_ID()))
					.productId(ProductId.ofRepoId(costCollector.getM_Product_ID()))
					.movementQty(Quantitys.of(costCollector.getMovementQty(), UomId.ofRepoId(costCollector.getC_UOM_ID())))
					.catchWeight(catchWeightByCostCollectorId.get(PPCostCollectorId.ofRepoId(costCollector.getPP_Cost_Collector_ID())))
					.build());
		}
		return new IssuedQtys(result.build());
	}

	/**
	 * A catch-weight product (e.g. a cheese wheel stocked in pieces, weighed in kg) has a cost collector {@code MovementQty} in pieces, which converted with the nominal piece-to-kg rate gives the nominal weight;
	 * its real quantity is the sum of the issued HUs' {@code WeightNet}.
	 * <p>
	 * Precondition: each issued HU is a whole HU or a CU split off for exactly the issued qty ({@code HUTransformService#husToNewCUs}, whose split scales {@code WeightNet} via {@code RedistributeQtyHUAttributeTransferStrategy}), so its {@code WeightNet} is the real weight of the issued qty.
	 *
	 * @return the real weight in the product's catch UOM per cost collector, only for the cost collectors of catch-weight products whose issued HUs all have a positive {@code WeightNet}
	 */
	private Map<PPCostCollectorId, Quantity> loadCatchWeights(@NonNull final List<I_PP_Cost_Collector> issueCostCollectors)
	{
		final Map<PPCostCollectorId, UomId> catchUomIdByCostCollectorId = new HashMap<>();
		for (final I_PP_Cost_Collector costCollector : issueCostCollectors)
		{
			receiveAsIssuedService.getWeighedCatchUomId(ProductId.ofRepoId(costCollector.getM_Product_ID()))
					.ifPresent(catchUomId -> catchUomIdByCostCollectorId.put(PPCostCollectorId.ofRepoId(costCollector.getPP_Cost_Collector_ID()), catchUomId));
		}
		if (catchUomIdByCostCollectorId.isEmpty())
		{
			return ImmutableMap.of();
		}

		// one read for the HUs assigned to all cost collectors, one for their attributes
		final ImmutableSetMultimap<TableRecordReference, HuId> huIdsByCostCollector = huAssignmentDAO.retrieveHUsByRecordRefs(
				TableRecordReferenceSet.of(I_PP_Cost_Collector.Table_Name, catchUomIdByCostCollectorId.keySet()));
		final Map<HuId, Quantity> weightNetByHuId = retrievePositiveWeightNets(ImmutableSet.copyOf(huIdsByCostCollector.values()));

		final Map<PPCostCollectorId, Quantity> result = new HashMap<>();
		for (final I_PP_Cost_Collector costCollector : issueCostCollectors)
		{
			final PPCostCollectorId costCollectorId = PPCostCollectorId.ofRepoId(costCollector.getPP_Cost_Collector_ID());
			final UomId catchUomId = catchUomIdByCostCollectorId.get(costCollectorId);
			if (catchUomId == null)
			{
				continue;
			}

			final Quantity totalWeightNet = sumWeightNet(
					huIdsByCostCollector.get(TableRecordReference.of(I_PP_Cost_Collector.Table_Name, costCollectorId)),
					weightNetByHuId,
					ProductId.ofRepoId(costCollector.getM_Product_ID()),
					catchUomId);
			if (totalWeightNet != null)
			{
				result.put(costCollectorId, totalWeightNet);
			}
		}
		return result;
	}

	/**
	 * @return the {@code WeightNet} of each given HU that has a positive one, in the UOM of its HU attribute (the UOM of the HU's packing instruction attribute, else the UOM of the attribute itself)
	 */
	private Map<HuId, Quantity> retrievePositiveWeightNets(@NonNull final Collection<HuId> huIds)
	{
		final AttributeId weightNetAttributeId = attributeDAO.getAttributeIdByCode(Weightables.ATTR_WeightNet);
		final UomId attributeUomId = attributeDAO.getAttributeById(weightNetAttributeId).getUomId();

		final List<I_M_HU_Attribute> weightNetRecords = huAttributesDAO.retrieveAllAttributesNoCache(huIds).stream()
				.filter(huAttribute -> AttributeId.equals(AttributeId.ofRepoId(huAttribute.getM_Attribute_ID()), weightNetAttributeId))
				.collect(ImmutableList.toImmutableList());

		final Set<Integer> piAttributeRepoIds = weightNetRecords.stream()
				.map(I_M_HU_Attribute::getM_HU_PI_Attribute_ID)
				.filter(piAttributeId -> piAttributeId > 0)
				.collect(ImmutableSet.toImmutableSet());
		// the DAO takes raw ids: they are wrapped as soon as they come back
		final Map<HuPackingInstructionsAttributeId, UomId> piAttributeUomIdById = new HashMap<>();
		for (final I_M_HU_PI_Attribute piAttribute : huPIAttributesDAO.retrievePIAttributesByIds(piAttributeRepoIds))
		{
			piAttributeUomIdById.put(HuPackingInstructionsAttributeId.ofRepoId(piAttribute.getM_HU_PI_Attribute_ID()), UomId.ofRepoIdOrNull(piAttribute.getC_UOM_ID()));
		}

		final Map<HuId, Quantity> result = new HashMap<>();
		for (final I_M_HU_Attribute weightNetRecord : weightNetRecords)
		{
			final UomId uomId = CoalesceUtil.coalesce(piAttributeUomIdById.get(HuPackingInstructionsAttributeId.ofRepoIdOrNull(weightNetRecord.getM_HU_PI_Attribute_ID())), attributeUomId);
			final BigDecimal weightNet = weightNetRecord.getValueNumber();
			if (uomId != null && weightNet != null && weightNet.signum() > 0)
			{
				result.put(HuId.ofRepoId(weightNetRecord.getM_HU_ID()), Quantitys.of(weightNet, uomId));
			}
		}
		return result;
	}

	/**
	 * @return sum of the HUs' {@code WeightNet} in the given UOM, or {@code null} if there is no HU or any of them has no positive {@code WeightNet}
	 */
	@Nullable
	private Quantity sumWeightNet(
			@NonNull final Collection<HuId> huIds,
			@NonNull final Map<HuId, Quantity> weightNetByHuId,
			@NonNull final ProductId productId,
			@NonNull final UomId uomId)
	{
		if (huIds.isEmpty())
		{
			return null;
		}

		Quantity total = Quantitys.zero(uomId);
		for (final HuId huId : huIds)
		{
			final Quantity weightNet = weightNetByHuId.get(huId);
			if (weightNet == null)
			{
				return null;
			}
			total = total.add(uomConversionBL.convertQuantityTo(weightNet, productId, uomId));
		}
		return total;
	}

	@Builder
	@Value
	private static class IssuedQty
	{
		@NonNull PPOrderBOMLineId lineId;
		@NonNull ProductId productId;
		@NonNull Quantity movementQty;
		/** real weight in the product's catch UOM; null if not a catch-weight product or an issued HU has no weight */
		@Nullable Quantity catchWeight;
	}

	@Value
	private class IssuedQtys
	{
		@NonNull ImmutableList<IssuedQty> issuedQtys;

		/**
		 * @return real issued quantity per raw line of the processed (not reversed) issue cost collectors of the order, in the UOM of the co-product line:
		 * the real weight if the issued HUs have one, else the cost collector's quantity, converted to that UOM
		 */
		Map<PPOrderBOMLineId, Quantity> getIssuedQtyByLineId(@NonNull final ReceiveAsIssuedLine coProductLine)
		{
			final Map<PPOrderBOMLineId, Quantity> result = new HashMap<>();
			for (final IssuedQty issuedQty : issuedQtys)
			{
				final Quantity catchWeight = issuedQty.getCatchWeight();
				final Quantity qtyInUom = receiveAsIssuedService.convertToCoProductUom(
						CoalesceUtil.coalesceNotNull(catchWeight, issuedQty.getMovementQty()),
						issuedQty.getProductId(),
						coProductLine);
				result.merge(issuedQty.getLineId(), qtyInUom, Quantity::add);
			}
			return result;
		}
	}
}
