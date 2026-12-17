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

import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IMutableHUContext;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.IWeightable;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.pporder.api.IHUPPCostCollectorBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyBL;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.ReceiveAsIssuedLine;
import de.metas.material.planning.pporder.ReceiveAsIssuedQtyCalculator;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.quantity.Quantitys;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.model.PlainContextAware;
import org.compiere.model.I_C_UOM;
import org.compiere.util.TimeUtil;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.QtyCalculationsBOM;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order_BOMLine;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Receives the co-/by-product lines with issue method "Receive as issued" right after a raw material issue was processed:
 * each such line gets the quantity {@link ReceiveAsIssuedQtyCalculator} computes from all processed issues of the order's raw lines
 * (Component and Variant lines in the co-product line's UOM), minus what that line already received (processed and draft).
 * <p>
 * Runs in the caller's (thread-inherited) transaction, so a failing receipt fails the issue.
 */
public class ReceiveAsIssuedCoProductReceiver
{
	private final IPPOrderBOMBL ppOrderBOMBL = Services.get(IPPOrderBOMBL.class);
	private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);
	private final IHUPPOrderQtyBL huPPOrderQtyBL = Services.get(IHUPPOrderQtyBL.class);
	private final IHUPPCostCollectorBL huPPCostCollectorBL = Services.get(IHUPPCostCollectorBL.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IPPCostCollectorDAO ppCostCollectorDAO = Services.get(IPPCostCollectorDAO.class);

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

		final List<I_PP_Order_BOMLine> orderBOMLines = ppOrderBOMBL.getOrderBOMLines(orderId);
		final ImmutableList<ReceiveAsIssuedLine> lineSnapshots = orderBOMLines.stream()
				.map(ReceiveAsIssuedCoProductReceiver::toReceiveAsIssuedLine)
				.collect(ImmutableList.toImmutableList());

		final ReceiveAsIssuedLine issuedLineSnapshot = lineSnapshots.stream()
				.filter(line -> PPOrderBOMLineId.equals(line.getId(), issuedLineId))
				.findFirst()
				.orElse(null);
		if (issuedLineSnapshot == null || !issuedLineSnapshot.getComponentType().isComponentOrVariant())
		{
			return;
		}

		// only the co-/by-product lines for which the issued line counts (same UOM)
		final UomId uomId = issuedLineSnapshot.getUomId();
		final ImmutableList<I_PP_Order_BOMLine> receiveAsIssuedLines = orderBOMLines.stream()
				.filter(ReceiveAsIssuedCoProductReceiver::isReceiveAsIssuedLine)
				.filter(coProductLine -> UomId.equals(UomId.ofRepoId(coProductLine.getC_UOM_ID()), uomId))
				.collect(ImmutableList.toImmutableList());
		if (receiveAsIssuedLines.isEmpty())
		{
			return;
		}

		// same for all receiving lines (they share the UOM), so computed once per processed issue
		final Map<PPOrderBOMLineId, BigDecimal> issuedQtyByLineId = computeIssuedQtyByLineId(orderId, lineSnapshots, uomId);

		// only needed when percentage and non-percentage lines are mixed
		final Supplier<QtyCalculationsBOM> qtyCalculationsBOMSupplier = Suppliers.memoize(
				() -> ppOrderBOMBL.getQtyCalculationsBOM(ppOrderBL.getById(orderId)));

		final ProcessedIssue processedIssue = new ProcessedIssue(issueCostCollector, lineSnapshots, issuedQtyByLineId, qtyCalculationsBOMSupplier);
		for (final I_PP_Order_BOMLine coProductLine : receiveAsIssuedLines)
		{
			receiveCoProductLine(processedIssue, coProductLine);
		}
	}

	/** what is the same for every co-/by-product line receiving because of one processed issue */
	@Value
	private static class ProcessedIssue
	{
		@NonNull I_PP_Cost_Collector issueCostCollector;
		@NonNull List<ReceiveAsIssuedLine> lineSnapshots;
		@NonNull Map<PPOrderBOMLineId, BigDecimal> issuedQtyByLineId;
		@NonNull Supplier<QtyCalculationsBOM> qtyCalculationsBOMSupplier;
	}

	private void receiveCoProductLine(@NonNull final ProcessedIssue processedIssue, @NonNull final I_PP_Order_BOMLine coProductLine)
	{
		final I_PP_Cost_Collector issueCostCollector = processedIssue.getIssueCostCollector();
		final List<ReceiveAsIssuedLine> lineSnapshots = processedIssue.getLineSnapshots();
		final UomId uomId = UomId.ofRepoId(coProductLine.getC_UOM_ID());
		final PPOrderBOMLineId coProductLineId = PPOrderBOMLineId.ofRepoId(coProductLine.getPP_Order_BOMLine_ID());
		final ReceiveAsIssuedLine coProductLineSnapshot = lineSnapshots.stream()
				.filter(line -> PPOrderBOMLineId.equals(line.getId(), coProductLineId))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("No snapshot for " + coProductLineId));

		final BigDecimal qtyToReceiveBD = ReceiveAsIssuedQtyCalculator.builder()
				.coProductLine(coProductLineSnapshot)
				.orderBOMLines(lineSnapshots)
				.issuedQtyByLineId(processedIssue.getIssuedQtyByLineId())
				.alreadyReceived(computeAlreadyReceived(coProductLine, uomId))
				.precision(uomDAO.getStandardPrecision(uomId).toInt())
				.qtyPerFinishedGoodResolver(lineId -> processedIssue.getQtyCalculationsBOMSupplier().get().getLineByOrderBOMLineId(lineId).getQtyRequiredForOneFinishedGood().toBigDecimal())
				.build()
				.computeQtyToReceiveNow();
		if (qtyToReceiveBD.signum() <= 0)
		{
			return;
		}

		final I_C_UOM uom = uomDAO.getById(uomId);
		huPPOrderBL.receivingByOrCoProduct(coProductLineId)
				.withPPOrderLocatorId()
				.movementDate(TimeUtil.asZonedDateTime(issueCostCollector.getMovementDate()))
				.receiveVHU(Quantity.of(qtyToReceiveBD, uom));
	}

	/**
	 * @return real issued quantity per raw line of the processed (not reversed) issue cost collectors of the order, in the given UOM
	 */
	private Map<PPOrderBOMLineId, BigDecimal> computeIssuedQtyByLineId(
			@NonNull final PPOrderId orderId,
			@NonNull final List<ReceiveAsIssuedLine> lineSnapshots,
			@NonNull final UomId uomId)
	{
		final Set<PPOrderBOMLineId> rawLineIds = lineSnapshots.stream()
				.filter(line -> line.countsAsRawIssueFor(uomId))
				.map(ReceiveAsIssuedLine::getId)
				.collect(ImmutableSet.toImmutableSet());

		final Map<PPOrderBOMLineId, BigDecimal> issuedQtyByLineId = new HashMap<>();
		for (final I_PP_Cost_Collector costCollector : ppCostCollectorDAO.getCompletedOrClosedByOrderId(orderId))
		{
			final PPOrderBOMLineId lineId = PPOrderBOMLineId.ofRepoIdOrNull(costCollector.getPP_Order_BOMLine_ID());
			if (lineId == null
					|| !rawLineIds.contains(lineId)
					|| !CostCollectorType.ofCode(costCollector.getCostCollectorType()).isComponentIssue())
			{
				continue;
			}
			issuedQtyByLineId.merge(lineId, computeRealIssuedQty(costCollector, uomId), BigDecimal::add);
		}
		return issuedQtyByLineId;
	}

	/**
	 * A catch-weight product (e.g. a cheese wheel stocked in pieces, weighed in kg) is booked on a kg line at pieces x nominal rate;
	 * its real quantity is the sum of the issued HUs' {@code WeightNet}. Otherwise the cost collector's quantity is the real one.
	 */
	private BigDecimal computeRealIssuedQty(@NonNull final I_PP_Cost_Collector issueCostCollector, @NonNull final UomId uomId)
	{
		final ProductId productId = ProductId.ofRepoId(issueCostCollector.getM_Product_ID());

		final UomId catchUomId = productBL.getCatchUOMId(productId).orElse(null);
		if (UomId.equals(catchUomId, uomId)
				&& !UomId.equals(catchUomId, productBL.getStockUOMId(productId)))
		{
			final Quantity totalWeightNet = getTotalWeightNetOrNull(issueCostCollector, productId, uomId);
			if (totalWeightNet != null)
			{
				return totalWeightNet.toBigDecimal();
			}
		}

		final Quantity movementQty = Quantitys.of(issueCostCollector.getMovementQty(), UomId.ofRepoId(issueCostCollector.getC_UOM_ID()));
		return uomConversionBL.convertQuantityTo(movementQty, productId, uomId).toBigDecimal();
	}

	/**
	 * Precondition: each issued HU is a whole HU or a CU split off for exactly the issued qty ({@code HUTransformService#husToNewCUs}, whose split scales {@code WeightNet} via {@code RedistributeQtyHUAttributeTransferStrategy}), so its {@code WeightNet} is the real weight of the issued qty.
	 *
	 * @return sum of the issued HUs' {@code WeightNet} in the given UOM, or {@code null} if any of them has no positive {@code WeightNet}
	 */
	private Quantity getTotalWeightNetOrNull(
			@NonNull final I_PP_Cost_Collector issueCostCollector,
			@NonNull final ProductId productId,
			@NonNull final UomId uomId)
	{
		final List<I_M_HU> hus = huPPCostCollectorBL.getTopLevelHUs(issueCostCollector);
		if (hus.isEmpty())
		{
			return null;
		}

		final IMutableHUContext huContext = handlingUnitsBL.createMutableHUContext(PlainContextAware.newWithThreadInheritedTrx());
		Quantity total = Quantitys.zero(uomId);
		for (final I_M_HU hu : hus)
		{
			final IAttributeStorage attributeStorage = huContext.getHUAttributeStorageFactory().getAttributeStorage(hu);
			final IWeightable weightable = Weightables.wrap(attributeStorage);
			if (!weightable.hasWeightNet())
			{
				return null;
			}
			final BigDecimal weightNetBD = weightable.getWeightNetOrNull();
			if (weightNetBD == null || weightNetBD.signum() <= 0)
			{
				return null;
			}

			final Quantity weightNetInUom = uomConversionBL.convertQuantityTo(Quantity.of(weightNetBD, weightable.getWeightNetUOM()), productId, uomId);
			total = total.add(weightNetInUom);
		}
		return total;
	}

	/**
	 * @return processed plus draft quantity the co-/by-product line already received, as a positive number in the given UOM
	 */
	private BigDecimal computeAlreadyReceived(@NonNull final I_PP_Order_BOMLine coProductLine, @NonNull final UomId uomId)
	{
		final ProductId productId = ProductId.ofRepoId(coProductLine.getM_Product_ID());

		final Quantity processed = ppOrderBOMBL.getQuantities(coProductLine).getQtyIssuedOrReceived_NegateBecauseIsCOProduct();
		BigDecimal alreadyReceivedBD = uomConversionBL.convertQuantityTo(processed, productId, uomId).toBigDecimal().abs();

		final Quantity draft = huPPOrderQtyBL.getDraftPPOrderQuantities(PPOrderId.ofRepoId(coProductLine.getPP_Order_ID()))
				.getQtyIssuedOrReceived(PPOrderBOMLineId.ofRepoId(coProductLine.getPP_Order_BOMLine_ID()))
				.orElse(null);
		if (draft != null)
		{
			alreadyReceivedBD = alreadyReceivedBD.add(uomConversionBL.convertQuantityTo(draft, productId, uomId).toBigDecimal().abs());
		}
		return alreadyReceivedBD;
	}

	private static boolean isReceiveAsIssuedLine(@NonNull final I_PP_Order_BOMLine line)
	{
		final BOMComponentType componentType = BOMComponentType.ofCode(line.getComponentType());
		if (!componentType.isByOrCoProduct())
		{
			return false;
		}
		final BOMComponentIssueMethod issueMethod = BOMComponentIssueMethod.ofNullableCode(line.getIssueMethod());
		return issueMethod != null && issueMethod.isReceiveAsIssued();
	}

	private static ReceiveAsIssuedLine toReceiveAsIssuedLine(@NonNull final I_PP_Order_BOMLine line)
	{
		return ReceiveAsIssuedLine.builder()
				.id(PPOrderBOMLineId.ofRepoId(line.getPP_Order_BOMLine_ID()))
				.componentType(BOMComponentType.ofCode(line.getComponentType()))
				.qtyPercentage(line.isQtyPercentage())
				.qtyBatch(line.getQtyBatch())
				.qtyBOM(line.getQtyBOM())
				.uomId(UomId.ofRepoId(line.getC_UOM_ID()))
				.build();
	}
}
