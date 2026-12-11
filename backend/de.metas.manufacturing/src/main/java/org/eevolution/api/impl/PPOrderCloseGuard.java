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

import com.google.common.collect.ImmutableSet;
import de.metas.acct.api.IPostingService;
import de.metas.costing.methods.PPOrderCostDifferenceDistributor;
import de.metas.document.engine.DocStatus;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Refuses to close a manufacturing order whose close would leave a cost difference in work in progress (WIP).
 * <ul>
 *     <li>output (main, co- or by-product) without a manual issue: refused</li>
 *     <li>manual issue: refused, unless the cost difference was settled (see {@link #isSettled(PPOrderId)})</li>
 *     <li>nothing moved: allowed</li>
 * </ul>
 * Only applies when posting is enabled and the accounting schema keeps order costs.
 */
@Service
@RequiredArgsConstructor
public class PPOrderCloseGuard
{
	/** The cost collector types that move value on or off the order; the newest of them tells whether the order is settled. */
	private static final ImmutableSet<CostCollectorType> VALUE_MOVING_TYPES = ImmutableSet.of(
			CostCollectorType.MaterialReceipt,
			CostCollectorType.ComponentIssue,
			CostCollectorType.MethodChangeVariance,
			CostCollectorType.MixVariance,
			CostCollectorType.CostDifferenceDistribution);

	private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	private final IPPOrderBOMBL ppOrderBOMBL = Services.get(IPPOrderBOMBL.class);
	private final IPPCostCollectorDAO costCollectorDAO = Services.get(IPPCostCollectorDAO.class);
	private final IPostingService postingService = Services.get(IPostingService.class);

	@NonNull private final PPOrderCostDifferenceDistributor costDifferenceDistributor;

	public void assertCanClose(@NonNull final I_PP_Order order)
	{
		// closeIt() fires BEFORE_CLOSE before it returns early for an order that is already closed
		if (DocStatus.ofCode(order.getDocStatus()).isClosed()
				|| !postingService.isEnabled()
				|| !costDifferenceDistributor.hasOrderCosts(order))
		{
			return;
		}

		final PPOrderId orderId = PPOrderId.ofRepoId(order.getPP_Order_ID());
		final List<I_PP_Order_BOMLine> bomLines = ppOrderBOMBL.getOrderBOMLines(orderId);

		final boolean manualIssue = hasManualIssue(bomLines);
		final boolean output = hasOutput(order, bomLines);

		if (manualIssue)
		{
			if (!isSettled(orderId))
			{
				throw new AdempiereException("Produktionsauftrag " + order.getDocumentNo() + " hat eine nicht verrechnete Kostendifferenz."
						+ " Bitte mit «Nachberechnung» abschliessen.");
			}
		}
		else if (output)
		{
			throw new AdempiereException("Produktionsauftrag " + order.getDocumentNo() + " kann nicht geschlossen werden: Ausstoss ohne manuell zugeteiltes Material.");
		}
	}

	/** Only {@code QtyDeliveredActual} counts: the usage variance booked by the close itself is not a manual issue. */
	private static boolean hasManualIssue(@NonNull final List<I_PP_Order_BOMLine> bomLines)
	{
		return bomLines.stream()
				.anyMatch(bomLine -> BOMComponentType.ofNullableCodeOrComponent(bomLine.getComponentType()).isIssue()
						&& BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()) != BOMComponentIssueMethod.IssueOnlyForReceived
						&& bomLine.getQtyDeliveredActual().signum() != 0);
	}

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

	/**
	 * Settled = the newest value-moving cost collector of the order is the cost difference distribution.
	 * The difference itself cannot be read here: it is filled by posting, which runs after commit.
	 * A later issue or receipt makes the order unsettled again.
	 */
	private boolean isSettled(@NonNull final PPOrderId orderId)
	{
		// ordered by PP_Cost_Collector_ID
		final List<I_PP_Cost_Collector> costCollectors = costCollectorDAO.getByOrderId(orderId);

		CostCollectorType newest = null;
		for (final I_PP_Cost_Collector costCollector : costCollectors)
		{
			final CostCollectorType type = CostCollectorType.ofCode(costCollector.getCostCollectorType());
			if (VALUE_MOVING_TYPES.contains(type))
			{
				newest = type;
			}
		}
		return newest == CostCollectorType.CostDifferenceDistribution;
	}
}
