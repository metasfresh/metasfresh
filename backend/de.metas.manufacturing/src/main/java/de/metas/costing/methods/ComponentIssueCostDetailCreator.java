package de.metas.costing.methods;

import de.metas.costing.CostAmount;
import de.metas.costing.CostDetailCreateRequest;
import de.metas.costing.CostDetailCreateResult;
import de.metas.costing.CostDetailPreviousAmounts;
import de.metas.costing.CostPrice;
import de.metas.costing.CostSegmentAndElement;
import de.metas.costing.CurrentCost;
import de.metas.quantity.Quantity;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.eevolution.api.IPPCostCollectorBL;
import org.eevolution.api.PPOrderCosts;
import org.eevolution.model.I_PP_Cost_Collector;

/**
 * Creates the cost detail of a component issue (or its reversal), updates the component's {@link CurrentCost}
 * and accumulates the issue to the {@link PPOrderCosts}.
 * <p>
 * If the cost collector is {@link IPPCostCollectorBL#isIssuedLikeComponent(I_PP_Cost_Collector) issued like a component},
 * a missing {@code MaterialIssue} order cost row is added first; for any other collector a missing row is an error.
 */
@RequiredArgsConstructor
class ComponentIssueCostDetailCreator
{
	@NonNull private final CostingMethodHandlerUtils utils;
	@NonNull private final IPPCostCollectorBL costCollectorsService;

	CostDetailCreateResult create(
			@NonNull final CostDetailCreateRequest request,
			@NonNull final I_PP_Cost_Collector cc,
			@NonNull final CurrentCost currentCosts,
			@NonNull final PPOrderCosts orderCosts)
	{
		final CostDetailPreviousAmounts previousCosts = CostDetailPreviousAmounts.of(currentCosts);

		final CostDetailCreateRequest requestEffective;
		final CostDetailCreateResult result;
		if (request.isReversal())
		{
			requestEffective = request;
			result = utils.createCostDetailRecordWithChangedCosts(requestEffective, previousCosts);
			currentCosts.addWeightedAverage(requestEffective.getAmt(), requestEffective.getQty(), utils.getQuantityUOMConverter());
		}
		else
		{
			// Value the issue at the component's CURRENT M_Cost; the request itself carries no amount.
			final CostPrice price = currentCosts.getCostPrice();
			final Quantity qty = utils.convertToUOM(request.getQty(), price.getUomId(), request.getProductId());
			final CostAmount amt = price.multiply(qty).roundToPrecisionIfNeeded(currentCosts.getPrecision());
			requestEffective = request.withAmountAndQty(amt, qty);
			result = utils.createCostDetailRecordWithChangedCosts(requestEffective, previousCosts);

			currentCosts.addToCurrentQtyAndCumulate(requestEffective.getQty(), requestEffective.getAmt());
		}

		final CostSegmentAndElement costSegmentAndElement = utils.extractCostSegmentAndElement(request);
		if (costCollectorsService.isIssuedLikeComponent(cc))
		{
			orderCosts.addMaterialIssueCostIfMissing(costSegmentAndElement, currentCosts.getCostPrice());
		}

		// NOTE: PP_Order_Cost keeps the stock-movement direction in the qty, but accumulates the cost that went
		// INTO the order with the opposite sign - hence the negate() on the amount only.
		orderCosts.accumulateInboundCostAmount(
				costSegmentAndElement,
				requestEffective.getAmt().negate(),
				requestEffective.getQty(),
				utils.getQuantityUOMConverter());

		return result;
	}
}
