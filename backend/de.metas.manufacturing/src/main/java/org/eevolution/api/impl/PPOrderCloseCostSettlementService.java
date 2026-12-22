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

import ch.qos.logback.classic.Level;
import com.google.common.annotations.VisibleForTesting;
import de.metas.acct.api.IPostingService;
import de.metas.costing.methods.PPOrderCostDifferenceDistributor;
import de.metas.logging.LogManager;
import de.metas.manufacturing.acct.PPOrderPostingService;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.util.Loggables;
import de.metas.util.Services;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.PPOrderDocBaseType;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Posts a manufacturing order and its cost collectors to accounting (amounts only) <b>before</b> the cost remainder
 * of the order is calculated, then creates the {@code CostDifferenceDistribution} collector
 * ({@code PP_Cost_Collector.CostCollectorType} = {@link CostCollectorType#CostDifferenceDistribution}).
 * <p>
 * The cost remainder is read from {@code PP_Order_Cost}, which only posting fills; without posting first, collectors
 * that are not posted yet (e.g. created earlier in the same transaction, or posted asynchronously) are missing in it.
 */
@Component
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PPOrderCloseCostSettlementService
{
	private static final Logger logger = LogManager.getLogger(PPOrderCloseCostSettlementService.class);

	/**
	 * Set (per thread) by {@link #runWithSettlementPostingErrorsTolerated(Runnable)}: a posting error while a close posts first does not refuse the close; the order is closed without the distribution.
	 */
	private static final ThreadLocal<Boolean> postingErrorsTolerated = ThreadLocal.withInitial(() -> false);

	@NonNull private final PPOrderPostingService ppOrderPostingService;
	@NonNull private final PPOrderCostDifferenceDistributor costDifferenceDistributor;
	@NonNull private final IPostingService postingService;
	@NonNull private final IPPOrderBOMBL ppOrderBOMBL;
	@NonNull private final IPPCostCollectorDAO costCollectorDAO;

	@Autowired
	public PPOrderCloseCostSettlementService(
			@NonNull final PPOrderPostingService ppOrderPostingService,
			@NonNull final PPOrderCostDifferenceDistributor costDifferenceDistributor)
	{
		this(ppOrderPostingService,
				costDifferenceDistributor,
				Services.get(IPostingService.class),
				Services.get(IPPOrderBOMBL.class),
				Services.get(IPPCostCollectorDAO.class));
	}

	/**
	 * Posts the order and its cost collectors, then creates the cost difference distribution and closes the order, if there is a cost remainder and
	 * the order has inbound costs.
	 *
	 * @return {@code true} if and only if it created the distribution and closed the order
	 */
	public boolean postAndDistribute(@NonNull final PPOrderId ppOrderId)
	{
		ppOrderPostingService.postOrderAndCostCollectorsIfNotPosted(ppOrderId);
		return costDifferenceDistributor.distribute(ppOrderId);
	}

	/**
	 * Posts the order and its cost collectors, then creates the cost difference distribution if the main product or a co-product has a cost remainder.
	 * Does not close the order. Does nothing for a repair order, when accounting is disabled, when the costing method keeps no order costs, when no raw material was issued by hand
	 * or when a cost difference distribution of the order is not posted yet. Creates nothing when the order has no inbound costs.
	 * <p>
	 * A posting error is rethrown, except inside {@link #runWithSettlementPostingErrorsTolerated(Runnable)}: there it is logged and no distribution is created.
	 *
	 * @return {@code true} if and only if it created the distribution
	 */
	public boolean settleBeforeClose(@NonNull final I_PP_Order order)
	{
		if (!isSettlementApplicable(order))
		{
			return false;
		}

		final PPOrderId ppOrderId = PPOrderId.ofRepoId(order.getPP_Order_ID());
		try
		{
			ppOrderPostingService.postOrderAndCostCollectorsIfNotPosted(ppOrderId);
		}
		catch (final RuntimeException postingError)
		{
			if (!postingErrorsTolerated.get())
			{
				throw postingError;
			}

			// The close goes on without a cost difference distribution. PPOrderPostingService records a posting error or timeout on the failing document;
			// this entry names the order and keeps the stack trace, also for any other failure of the posting call.
			Loggables.withLogger(logger, Level.WARN)
					.addLog("Posting before the close of PP_Order_ID={} failed, the order is closed without a cost difference distribution", ppOrderId.getRepoId(), postingError);
			return false;
		}

		return costDifferenceDistributor.createDistributionIfResidual(ppOrderId);
	}

	/**
	 * Runs the given close with posting errors of {@link #settleBeforeClose(I_PP_Order)} tolerated: the order is then closed without a cost difference
	 * distribution (the cost remainder stays in the order's {@code P_WIP_Acct} balance) instead of the close failing. Without it the posting error is rethrown.
	 */
	public static void runWithSettlementPostingErrorsTolerated(@NonNull final Runnable close)
	{
		final boolean previous = postingErrorsTolerated.get();
		postingErrorsTolerated.set(true);
		try
		{
			close.run();
		}
		finally
		{
			postingErrorsTolerated.set(previous);
		}
	}

	/**
	 * True when the order is not a repair order, accounting is enabled, the costing method keeps order costs ({@code PP_Order_Cost}), raw material was issued by hand and no
	 * {@code CostDifferenceDistribution} collector of the order is waiting to be posted: it was created earlier in the same transaction or by an earlier close,
	 * and a second one, calculated before the first is posted, could distribute the same cost remainder again.
	 */
	private boolean isSettlementApplicable(@NonNull final I_PP_Order order)
	{
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(order.getPP_Order_ID());
		return !isRepairOrder(order)
				&& postingService.isEnabled()
				&& hasRawMaterialIssuedByHand(ppOrderId)
				&& costDifferenceDistributor.hasOrderCosts(order)
				&& !hasNotPostedCostDifferenceDistribution(ppOrderId);
	}

	/** Repair orders are not settled at Close: the cost of their issued spare parts goes to the repair project when the order is closed. */
	private static boolean isRepairOrder(@NonNull final I_PP_Order order)
	{
		return PPOrderDocBaseType.optionalOfNullable(order.getDocBaseType()).orElse(PPOrderDocBaseType.MANUFACTURING_ORDER).isRepairOrder();
	}

	/**
	 * Only {@code QtyDeliveredActual} counts: issue collectors fill it, the close's usage variance fills {@code QtyDelivered} only.
	 */
	@VisibleForTesting
	boolean hasRawMaterialIssuedByHand(@NonNull final PPOrderId ppOrderId)
	{
		return ppOrderBOMBL.getOrderBOMLines(ppOrderId)
				.stream()
				.anyMatch(bomLine -> BOMComponentType.ofNullableCodeOrComponent(bomLine.getComponentType()).isIssue()
						&& BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()) != BOMComponentIssueMethod.IssueOnlyForReceived
						&& bomLine.getQtyDeliveredActual().signum() != 0);
	}

	private boolean hasNotPostedCostDifferenceDistribution(@NonNull final PPOrderId ppOrderId)
	{
		return costCollectorDAO.getByOrderId(ppOrderId)
				.stream()
				.filter(I_PP_Cost_Collector::isActive)
				.anyMatch(costCollector -> CostCollectorType.ofCode(costCollector.getCostCollectorType()).isCostDifferenceDistribution()
						&& !costCollector.isPosted());
	}
}
