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

import com.google.common.collect.ImmutableList;
import de.metas.acct.api.IPostingService;
import de.metas.costing.methods.PPOrderCostDifferenceDistributor;
import de.metas.manufacturing.acct.PPOrderPostingService;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.PPOrderDocBaseType;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pins the call order «post, then calculate the cost remainder»: the cucumber background posts synchronously
 * ({@code documents are accounted immediately}), so no feature can show a wrong order.
 */
public class PPOrderCloseCostSettlementServiceTest
{
	private static final PPOrderId ppOrderId = PPOrderId.ofRepoId(1000);

	private PPOrderPostingService ppOrderPostingService;
	private PPOrderCostDifferenceDistributor costDifferenceDistributor;
	private IPostingService postingService;
	private IPPOrderBOMBL ppOrderBOMBL;
	private IPPCostCollectorDAO costCollectorDAO;
	private PPOrderCloseCostSettlementService service;
	private I_PP_Order ppOrder;

	@BeforeEach
	public void beforeEach()
	{
		ppOrderPostingService = Mockito.mock(PPOrderPostingService.class);
		costDifferenceDistributor = Mockito.mock(PPOrderCostDifferenceDistributor.class);
		postingService = Mockito.mock(IPostingService.class);
		ppOrderBOMBL = Mockito.mock(IPPOrderBOMBL.class);
		costCollectorDAO = Mockito.mock(IPPCostCollectorDAO.class);
		service = new PPOrderCloseCostSettlementService(ppOrderPostingService, costDifferenceDistributor, postingService, ppOrderBOMBL, costCollectorDAO);

		ppOrder = Mockito.mock(I_PP_Order.class);
		Mockito.when(ppOrder.getPP_Order_ID()).thenReturn(ppOrderId.getRepoId());

		// the default: everything for a settlement before the close is given
		Mockito.when(postingService.isEnabled()).thenReturn(true);
		Mockito.when(costDifferenceDistributor.hasOrderCosts(ppOrder)).thenReturn(true);
		givenBOMLines(bomLine(BOMComponentType.Component, BOMComponentIssueMethod.Backflush, "90"));
		Mockito.when(costCollectorDAO.getByOrderId(ppOrderId)).thenReturn(ImmutableList.of());
	}

	private void givenBOMLines(final I_PP_Order_BOMLine... bomLines)
	{
		final ImmutableList<I_PP_Order_BOMLine> bomLinesList = ImmutableList.copyOf(bomLines);
		Mockito.when(ppOrderBOMBL.getOrderBOMLines(ppOrderId)).thenReturn(bomLinesList);
	}

	private static I_PP_Order_BOMLine bomLine(final BOMComponentType componentType, final BOMComponentIssueMethod issueMethod, final String qtyDeliveredActual)
	{
		final I_PP_Order_BOMLine bomLine = Mockito.mock(I_PP_Order_BOMLine.class);
		Mockito.when(bomLine.getComponentType()).thenReturn(componentType.getCode());
		Mockito.when(bomLine.getIssueMethod()).thenReturn(issueMethod.getCode());
		Mockito.when(bomLine.getQtyDeliveredActual()).thenReturn(new BigDecimal(qtyDeliveredActual));
		return bomLine;
	}

	@Test
	public void postAndDistribute_postsBeforeItDistributes()
	{
		Mockito.when(costDifferenceDistributor.distribute(ppOrderId)).thenReturn(true);

		final boolean distributedAndClosed = service.postAndDistribute(ppOrderId);

		assertThat(distributedAndClosed).isTrue();
		final InOrder inOrder = Mockito.inOrder(ppOrderPostingService, costDifferenceDistributor);
		inOrder.verify(ppOrderPostingService).postOrderAndCostCollectorsIfNotPosted(ppOrderId);
		inOrder.verify(costDifferenceDistributor).distribute(ppOrderId);
	}

	@Test
	public void settleBeforeClose_postsBeforeItCreatesTheDistribution_andDoesNotClose()
	{
		Mockito.when(costDifferenceDistributor.createDistributionIfResidual(ppOrderId)).thenReturn(true);

		final boolean created = service.settleBeforeClose(ppOrder);

		assertThat(created).isTrue();
		final InOrder inOrder = Mockito.inOrder(ppOrderPostingService, costDifferenceDistributor);
		inOrder.verify(ppOrderPostingService).postOrderAndCostCollectorsIfNotPosted(ppOrderId);
		inOrder.verify(costDifferenceDistributor).createDistributionIfResidual(ppOrderId);
		Mockito.verify(costDifferenceDistributor, Mockito.never()).distribute(Mockito.any());
	}

	@Test
	public void settleBeforeClose_doesNothing_whenNoRawMaterialWasIssuedByHand()
	{
		// a packing line with "Issue only for what was received" is issued automatically at each receipt, never by hand
		givenBOMLines(bomLine(BOMComponentType.Packing, BOMComponentIssueMethod.IssueOnlyForReceived, "3"));

		final boolean created = service.settleBeforeClose(ppOrder);

		assertThat(created).isFalse();
		Mockito.verifyNoInteractions(ppOrderPostingService);
		Mockito.verify(costDifferenceDistributor, Mockito.never()).createDistributionIfResidual(Mockito.any());
	}

	@Test
	public void settleBeforeClose_doesNothing_forARepairOrder()
	{
		// the spare parts of a repair order are issued by hand, but their cost goes to the repair project when the order is closed: no cost difference distribution
		Mockito.when(ppOrder.getDocBaseType()).thenReturn(PPOrderDocBaseType.REPAIR_ORDER.getCode());

		final boolean created = service.settleBeforeClose(ppOrder);

		assertThat(created).isFalse();
		Mockito.verifyNoInteractions(ppOrderPostingService);
		Mockito.verify(costDifferenceDistributor, Mockito.never()).createDistributionIfResidual(Mockito.any());
	}

	@Test
	public void settleBeforeClose_doesNothing_whenAccountingIsDisabled()
	{
		Mockito.when(postingService.isEnabled()).thenReturn(false);

		assertThat(service.settleBeforeClose(ppOrder)).isFalse();
		Mockito.verifyNoInteractions(ppOrderPostingService);
	}

	@Test
	public void settleBeforeClose_doesNothing_whenTheCostingMethodKeepsNoOrderCosts()
	{
		Mockito.when(costDifferenceDistributor.hasOrderCosts(ppOrder)).thenReturn(false);

		assertThat(service.settleBeforeClose(ppOrder)).isFalse();
		Mockito.verifyNoInteractions(ppOrderPostingService);
	}

	/** Mobile finish and «Nachberechnung» create the cost difference distribution and close in one transaction: no second one before the first is posted. */
	@Test
	public void settleBeforeClose_doesNothing_whenACostDifferenceDistributionIsNotPostedYet()
	{
		final I_PP_Cost_Collector notPostedDistribution = Mockito.mock(I_PP_Cost_Collector.class);
		Mockito.when(notPostedDistribution.isActive()).thenReturn(true);
		Mockito.when(notPostedDistribution.getCostCollectorType()).thenReturn(CostCollectorType.CostDifferenceDistribution.getCode());
		Mockito.when(notPostedDistribution.isPosted()).thenReturn(false);
		final ImmutableList<I_PP_Cost_Collector> costCollectors = ImmutableList.of(notPostedDistribution);
		Mockito.when(costCollectorDAO.getByOrderId(ppOrderId)).thenReturn(costCollectors);

		assertThat(service.settleBeforeClose(ppOrder)).isFalse();
		Mockito.verifyNoInteractions(ppOrderPostingService);
	}

	@Test
	public void hasRawMaterialIssuedByHand_countsOnlyQtyDeliveredActualOfAnIssueLine()
	{
		givenBOMLines(
				bomLine(BOMComponentType.Component, BOMComponentIssueMethod.Backflush, "0"),
				bomLine(BOMComponentType.CoProduct, BOMComponentIssueMethod.Backflush, "-5"));
		assertThat(service.hasRawMaterialIssuedByHand(ppOrderId)).isFalse();

		givenBOMLines(bomLine(BOMComponentType.Component, BOMComponentIssueMethod.Backflush, "0.5"));
		assertThat(service.hasRawMaterialIssuedByHand(ppOrderId)).isTrue();
	}

	@Test
	public void postingError_flagNotSet_rethrows()
	{
		Mockito.doThrow(new IllegalStateException("posting failed")).when(ppOrderPostingService).postOrderAndCostCollectorsIfNotPosted(ppOrderId);

		assertThatThrownBy(() -> service.settleBeforeClose(ppOrder))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("posting failed");
		Mockito.verify(costDifferenceDistributor, Mockito.never()).createDistributionIfResidual(Mockito.any());
	}

	@Test
	public void postingError_flagSet_createsNoDistribution()
	{
		Mockito.doThrow(new IllegalStateException("posting failed")).when(ppOrderPostingService).postOrderAndCostCollectorsIfNotPosted(ppOrderId);

		final boolean[] created = new boolean[] { true };
		PPOrderCloseCostSettlementService.runWithSettlementPostingErrorsTolerated(() -> created[0] = service.settleBeforeClose(ppOrder));

		assertThat(created[0]).isFalse();
		Mockito.verify(costDifferenceDistributor, Mockito.never()).createDistributionIfResidual(Mockito.any());
	}

	@Test
	public void postingErrorsTolerated_isOnlySetWhileTheCloseRuns()
	{
		Mockito.doThrow(new IllegalStateException("posting failed")).when(ppOrderPostingService).postOrderAndCostCollectorsIfNotPosted(ppOrderId);
		PPOrderCloseCostSettlementService.runWithSettlementPostingErrorsTolerated(() -> service.settleBeforeClose(ppOrder));

		// afterwards (also after a tolerated run) the next close is refused again
		assertThatThrownBy(() -> service.settleBeforeClose(ppOrder)).isInstanceOf(IllegalStateException.class);
	}
}
