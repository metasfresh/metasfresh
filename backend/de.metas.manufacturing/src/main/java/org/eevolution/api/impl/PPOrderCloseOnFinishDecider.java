/*
 * #%L
 * de.metas.manufacturing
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

package org.eevolution.api.impl;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import de.metas.acct.api.IPostingService;
import de.metas.costing.methods.PPOrderCostDifferenceDistributor;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.SpringContextHolder;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Decides whether finishing production (completing the last routing activity, e.g. on mobile) also closes the order.
 * Nothing here blocks a close: an order that is not closed on finish stays completed, and a responsible person resolves it.
 */
@Service
@RequiredArgsConstructor
public class PPOrderCloseOnFinishDecider
{
	private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	private final IPPOrderBOMBL ppOrderBOMBL = Services.get(IPPOrderBOMBL.class);
	private final IPostingService postingService = Services.get(IPostingService.class);

	@NonNull private final PPOrderCostDifferenceDistributor costDifferenceDistributor;

	@VisibleForTesting
	public static PPOrderCloseOnFinishDecider newInstanceForUnitTesting()
	{
		SpringContextHolder.assertUnitTestMode();
		return SpringContextHolder.getBeanOrSupply(
				PPOrderCloseOnFinishDecider.class,
				() -> new PPOrderCloseOnFinishDecider(SpringContextHolder.instance.getBean(PPOrderCostDifferenceDistributor.class)));
	}

	/**
	 * Without accounting, or with a costing method that keeps no order costs (e.g. Standard), there is never a cost difference on the order.
	 */
	public boolean isCostDifferenceTracked(@NonNull final I_PP_Order order)
	{
		return postingService.isEnabled() && costDifferenceDistributor.hasOrderCosts(order);
	}

	/**
	 * Raw material issued by hand = a component line whose issue method is not "issue only for what was received" has a non-zero
	 * {@code QtyDeliveredActual}. Only that column counts: issue collectors fill it, the close's usage variance fills {@code QtyDelivered} only.
	 */
	public boolean hasRawMaterialIssuedByHand(@NonNull final PPOrderId orderId)
	{
		return hasRawMaterialIssuedByHand(ppOrderBOMBL.getOrderBOMLines(orderId));
	}

	private static boolean hasRawMaterialIssuedByHand(@NonNull final List<I_PP_Order_BOMLine> bomLines)
	{
		return bomLines.stream()
				.anyMatch(bomLine -> isHandIssueLine(bomLine) && bomLine.getQtyDeliveredActual().signum() != 0);
	}

	/**
	 * Shape refused by the switch «Komponenten zuteilen erzwingen» (quantities only, regardless of cost tracking): the main product was
	 * received, the BOM has components to issue by hand, and none of them was issued.
	 * Component to issue by hand = a component, packaging or variant line (not phantom, not tools) whose issue method is not
	 * "issue only for what was received" and whose required quantity is not 0. A BOM without such a line is never refused, nor is
	 * one where any such line was issued, even in part. Whether the routing has an issue step at all is up to the caller.
	 */
	public boolean isFinishRefusalShapeReceivedWithoutIssue(@NonNull final I_PP_Order order)
	{
		if (!isMainProductReceived(order))
		{
			return false;
		}

		final List<I_PP_Order_BOMLine> componentsToIssueByHand = ppOrderBOMBL.getOrderBOMLines(PPOrderId.ofRepoId(order.getPP_Order_ID()))
				.stream()
				.filter(PPOrderCloseOnFinishDecider::isComponentToIssueByHand)
				.collect(ImmutableList.toImmutableList());
		return !componentsToIssueByHand.isEmpty()
				&& componentsToIssueByHand.stream().allMatch(bomLine -> bomLine.getQtyDeliveredActual().signum() == 0);
	}

	private static boolean isComponentToIssueByHand(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		final BOMComponentType componentType = BOMComponentType.ofNullableCodeOrComponent(bomLine.getComponentType());
		return (componentType.isComponentOrPacking() || componentType.isVariant())
				&& BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()) != BOMComponentIssueMethod.IssueOnlyForReceived
				&& bomLine.getQtyRequiered().signum() != 0;
	}

	private static boolean isHandIssueLine(@NonNull final I_PP_Order_BOMLine bomLine)
	{
		return BOMComponentType.ofNullableCodeOrComponent(bomLine.getComponentType()).isIssue()
				&& BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()) != BOMComponentIssueMethod.IssueOnlyForReceived;
	}

	/**
	 * Decided before anything is settled; where a cost difference is tracked, the order and its cost collectors must be posted first.
	 * <ul>
	 *     <li>no cost difference tracked ({@link #isCostDifferenceTracked(I_PP_Order)}): close</li>
	 *     <li>nothing received (main, co- or by-product): close - with raw material issued by hand the existing settlement books it to cost of goods sold</li>
	 *     <li>raw material issued by hand and main product received: close only if the settlement leaves no difference (e.g. no co-product rest)</li>
	 *     <li>main product received without raw material issued by hand: nothing is settled, so close only if no main- or co-product residual is on WIP</li>
	 *     <li>anything else - co-/by-product or scrap without main product received: do not close</li>
	 * </ul>
	 */
	public boolean isCloseOnFinish(@NonNull final I_PP_Order order)
	{
		if (!isCostDifferenceTracked(order))
		{
			return true;
		}
		if (!isMainProductReceived(order))
		{
			return isCloseOnFinishWithoutMainProduct(order);
		}

		final PPOrderId orderId = PPOrderId.ofRepoId(order.getPP_Order_ID());
		return hasRawMaterialIssuedByHand(orderId)
				? !costDifferenceDistributor.isCostDifferenceLeftAfterDistribution(orderId)
				: !costDifferenceDistributor.isCostDifferenceLeftWithoutDistribution(orderId);
	}

	/**
	 * Decided without reading any costs: {@code false} = finishing never closes this order (output, but no main product received),
	 * so the caller need not post the order and its cost collectors before {@link #isCloseOnFinish(I_PP_Order)}.
	 */
	public boolean isCloseOnFinishPossible(@NonNull final I_PP_Order order)
	{
		return !isCostDifferenceTracked(order)
				|| isMainProductReceived(order)
				|| isCloseOnFinishWithoutMainProduct(order);
	}

	/**
	 * Whether finishing reads {@code PP_Order_Cost}, which only posting fills, so the order and its cost collectors must be posted first:
	 * the close decision reads the residual when the main product was received, and the settlement books it when raw material issued by hand
	 * is closed with nothing received. Not needed for an order that stays open whatever its costs are, nor where no cost difference is tracked.
	 */
	public boolean isPostingNeededBeforeFinish(@NonNull final I_PP_Order order)
	{
		if (!isCostDifferenceTracked(order))
		{
			return false;
		}
		if (isMainProductReceived(order))
		{
			return true;
		}
		return hasRawMaterialIssuedByHand(PPOrderId.ofRepoId(order.getPP_Order_ID()))
				&& isCloseOnFinishWithoutMainProduct(order);
	}

	/** Without main product received, the order closes only if nothing else was received either. */
	private boolean isCloseOnFinishWithoutMainProduct(@NonNull final I_PP_Order order)
	{
		return !hasOutput(order, ppOrderBOMBL.getOrderBOMLines(PPOrderId.ofRepoId(order.getPP_Order_ID())));
	}

	private boolean isMainProductReceived(@NonNull final I_PP_Order order)
	{
		return ppOrderBL.getQuantities(order).getQtyReceived().signum() != 0;
	}

	/** Output = main product received, scrapped or rejected, or a co-/by-product received. */
	private boolean hasOutput(@NonNull final I_PP_Order order, @NonNull final List<I_PP_Order_BOMLine> bomLines)
	{
		if (ppOrderBL.getQuantities(order).isSomethingReported())
		{
			return true;
		}

		return bomLines.stream()
				.filter(bomLine -> BOMComponentType.ofNullableCodeOrComponent(bomLine.getComponentType()).isByOrCoProduct())
				.map(ppOrderBOMBL::getQuantities)
				.anyMatch(OrderBOMLineQuantities::isSomethingReported);
	}
}
