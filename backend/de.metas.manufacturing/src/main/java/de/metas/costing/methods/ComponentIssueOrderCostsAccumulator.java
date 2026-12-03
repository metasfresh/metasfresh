package de.metas.costing.methods;

import de.metas.costing.CostDetailCreateRequest;
import de.metas.costing.CostPrice;
import de.metas.costing.CostSegmentAndElement;
import de.metas.quantity.QuantityUOMConverter;
import lombok.Builder;
import lombok.NonNull;
import org.eevolution.api.PPOrderCosts;

/**
 * Accumulates a component issue (or its reversal) to the {@link PPOrderCosts} of the manufacturing order.
 * Shared by the manufacturing costing method handlers.
 */
@Builder
class ComponentIssueOrderCostsAccumulator
{
	@NonNull private final PPOrderCosts orderCosts;
	@NonNull private final CostSegmentAndElement costSegmentAndElement;
	@NonNull private final CostDetailCreateRequest requestEffective;
	@NonNull private final QuantityUOMConverter uomConverter;
	/**
	 * Set for a collector that is issued like a component: its missing {@code MaterialIssue} order cost row is added, priced at this price.
	 * {@code null} for any other collector (e.g. co-/by-product): a missing row stays an error.
	 */
	private final CostPrice materialIssuePriceIfRowMissing;

	void accumulate()
	{
		if (materialIssuePriceIfRowMissing != null)
		{
			orderCosts.addMaterialIssueCostIfMissing(costSegmentAndElement, materialIssuePriceIfRowMissing);
		}

		// NOTE: PP_Order_Cost keeps the stock-movement direction in the qty, but accumulates the cost that went
		// INTO the order with the opposite sign - hence the negate() on the amount only.
		orderCosts.accumulateInboundCostAmount(
				costSegmentAndElement,
				requestEffective.getAmt().negate(),
				requestEffective.getQty(),
				uomConverter);
	}
}
