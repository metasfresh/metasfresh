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

import de.metas.business.BusinessTestHelper;
import de.metas.costing.methods.PPOrderCostDifferenceDistributor;
import de.metas.organization.ClientAndOrgId;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ISysConfigDAO;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Finishing production closes the order only when that cannot leave a cost difference in WIP. Order of 6 pieces;
 * "received" = main product received, "by-product" = by-product received on its own BOM line.
 */
class PPOrderCloseOnFinishDeciderTest
{
	private PPOrderCostDifferenceDistributor distributor;
	private PPOrderCloseOnFinishDecider decider;
	private I_C_UOM uom;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		uom = BusinessTestHelper.createUomPCE();

		distributor = mock(PPOrderCostDifferenceDistributor.class);
		when(distributor.hasOrderCosts(any())).thenReturn(true);
		SpringContextHolder.registerJUnitBean(PPOrderCostDifferenceDistributor.class, distributor);

		decider = PPOrderCloseOnFinishDecider.newInstanceForUnitTesting();
	}

	@Test
	void nothingIssuedNothingReceived_closes()
	{
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "0"));

		assertThat(decider.isCloseOnFinish(order)).isTrue();
	}

	@Test
	void issuedByHandNothingReceived_closes()
	{
		// the issued value goes to cost of goods sold through the existing settlement
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "30"));

		assertThat(decider.isCloseOnFinish(order)).isTrue();
		verify(distributor, never()).isCostDifferenceLeftAfterDistribution(any());
	}

	@Test
	void issuedByHandMainProductReceived_noDifferenceLeft_closes()
	{
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "30"));
		when(distributor.isCostDifferenceLeftAfterDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(false);

		assertThat(decider.isCloseOnFinish(order)).isTrue();
	}

	@Test
	void issuedByHandMainProductReceived_differenceLeft_staysOpen()
	{
		// e.g. a rework co-product received below its carve while the finished good is balanced
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "30"));
		when(distributor.isCostDifferenceLeftAfterDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(true);

		assertThat(decider.isCloseOnFinish(order)).isFalse();
	}

	@Test
	void mainProductReceivedWithoutIssue_differenceLeft_staysOpen()
	{
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "0"));
		when(distributor.isCostDifferenceLeftWithoutDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(true);

		assertThat(decider.isCloseOnFinish(order)).isFalse();
	}

	@Test
	void mainProductReceivedWithoutIssue_noDifference_closes()
	{
		// nothing is settled without an issue by hand, so the WIP as it is decides
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "0"));
		when(distributor.isCostDifferenceLeftWithoutDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(false);

		assertThat(decider.isCloseOnFinish(order)).isTrue();
		verify(distributor, never()).isCostDifferenceLeftAfterDistribution(any());
	}

	@Test
	void mainProductReceived_onlyIssueForReceivedLineIssued_differenceLeft_staysOpen()
	{
		// label-only order: the foil is issued automatically with the receipt, which is not an issue by hand
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.IssueOnlyForReceived, "6"));
		when(distributor.isCostDifferenceLeftWithoutDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(true);

		assertThat(decider.isCloseOnFinish(order)).isFalse();
	}

	@Test
	void mainProductReceived_onlyIssueForReceivedLineIssued_noDifference_closes()
	{
		// repacking order: the receipt is valued at exactly what was issued automatically with it
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.IssueOnlyForReceived, "6"));
		when(distributor.isCostDifferenceLeftWithoutDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(false);

		assertThat(decider.isCloseOnFinish(order)).isTrue();
		verify(distributor, never()).isCostDifferenceLeftAfterDistribution(any());
	}

	@Test
	void mainProductReceived_usageVarianceOnly_differenceLeft_staysOpen()
	{
		// the close's usage variance fills QtyDelivered only, never QtyDeliveredActual
		final I_PP_Order order = givenOrder("6", bomLine(BOMComponentType.Component, BOMComponentIssueMethod.Issue, "30", "0"));
		when(distributor.isCostDifferenceLeftWithoutDistribution(PPOrderId.ofRepoId(order.getPP_Order_ID()))).thenReturn(true);

		assertThat(decider.isCloseOnFinish(order)).isFalse();
	}

	@Test
	void issuedByHand_byProductReceived_noMainProduct_staysOpen()
	{
		// reference case: raw material issued by hand, by-product received on a zero-planned line, no main product
		final I_PP_Order order = givenOrder("0",
				rawLine(BOMComponentIssueMethod.Issue, "30"),
				bomLine(BOMComponentType.ByProduct, BOMComponentIssueMethod.Issue, "-6", "-6"));

		assertThat(decider.isCloseOnFinish(order)).isFalse();
		verify(distributor, never()).isCostDifferenceLeftAfterDistribution(any());
	}

	@Test
	void issuedByHand_mainProductOnlyScrapped_nothingReceived_staysOpen()
	{
		// scrap is output: the scrapped main product has to be settled by a responsible person, not written off to cost of goods sold on finish
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "30"));
		order.setQtyScrap(new BigDecimal("6"));
		InterfaceWrapperHelper.saveRecord(order);

		assertThat(decider.isCloseOnFinish(order)).isFalse();
		assertThat(decider.isCloseOnFinishPossible(order)).isFalse();
		verify(distributor, never()).isCostDifferenceLeftAfterDistribution(any());
	}

	@Test
	void byProductReceivedWithoutIssue_staysOpen()
	{
		final I_PP_Order order = givenOrder("0",
				rawLine(BOMComponentIssueMethod.Issue, "0"),
				bomLine(BOMComponentType.ByProduct, BOMComponentIssueMethod.Issue, "-6", "-6"));

		assertThat(decider.isCloseOnFinish(order)).isFalse();
	}

	@Test
	void issuedByHand_coProductReceived_noMainProduct_staysOpen()
	{
		final I_PP_Order order = givenOrder("0",
				rawLine(BOMComponentIssueMethod.Issue, "30"),
				bomLine(BOMComponentType.CoProduct, BOMComponentIssueMethod.Issue, "-6", "-6"));

		assertThat(decider.isCloseOnFinish(order)).isFalse();
	}

	@Test
	void mainProductReceivedWithoutIssue_postingDisabled_closes()
	{
		Services.get(ISysConfigDAO.class).setValue("org.adempiere.acct.Enabled", "N", ClientAndOrgId.SYSTEM);
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "0"));

		assertThat(decider.isCloseOnFinish(order)).isTrue();
	}

	@Test
	void mainProductReceivedWithoutIssue_costingWithoutOrderCosts_closes()
	{
		// e.g. Standard costing: nothing accumulates into PP_Order_Cost, so there is never a difference on the order
		when(distributor.hasOrderCosts(any())).thenReturn(false);
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "0"));

		assertThat(decider.isCloseOnFinish(order)).isTrue();
	}

	@Test
	void issuedByHand_byProductReceived_noMainProduct_closeNotPossible()
	{
		// stays open whatever the costs are, so the caller need not post the order before deciding
		final I_PP_Order order = givenOrder("0",
				rawLine(BOMComponentIssueMethod.Issue, "30"),
				bomLine(BOMComponentType.ByProduct, BOMComponentIssueMethod.Issue, "-6", "-6"));

		assertThat(decider.isCloseOnFinishPossible(order)).isFalse();
	}

	@Test
	void issuedByHandNothingReceived_closePossible()
	{
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "30"));

		assertThat(decider.isCloseOnFinishPossible(order)).isTrue();
	}

	@Test
	void issuedByHandMainProductReceived_closePossible()
	{
		// whether it closes depends on the costs, which only posting fills
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "30"));

		assertThat(decider.isCloseOnFinishPossible(order)).isTrue();
		verify(distributor, never()).isCostDifferenceLeftAfterDistribution(any());
	}

	@Test
	void byProductReceivedNoMainProduct_postingDisabled_closePossible()
	{
		Services.get(ISysConfigDAO.class).setValue("org.adempiere.acct.Enabled", "N", ClientAndOrgId.SYSTEM);
		final I_PP_Order order = givenOrder("0",
				rawLine(BOMComponentIssueMethod.Issue, "30"),
				bomLine(BOMComponentType.ByProduct, BOMComponentIssueMethod.Issue, "-6", "-6"));

		assertThat(decider.isCloseOnFinishPossible(order)).isTrue();
	}

	@Test
	void receivedWithoutIssue_handIssueLineNotIssued_refusalShape()
	{
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Backflush, "0").required("30"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isTrue();
	}

	@Test
	void receivedWithoutIssue_onlyIssueForReceivedLines_noRefusalShape()
	{
		// label-only BOM without raw material: the foil is issued with the receipt
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.IssueOnlyForReceived, "6").required("6"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isFalse();
	}

	@Test
	void receivedWithoutIssue_handIssueLinePartlyIssued_noRefusalShape()
	{
		final I_PP_Order order = givenOrder("6",
				rawLine(BOMComponentIssueMethod.Issue, "10").required("30"),
				rawLine(BOMComponentIssueMethod.Issue, "0").required("12"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isFalse();
	}

	@Test
	void receivedWithoutIssue_packagingLineNotIssued_refusalShape()
	{
		// packaging issued by hand counts as a component to issue
		final I_PP_Order order = givenOrder("6", bomLine(BOMComponentType.Packing, BOMComponentIssueMethod.Issue, "0", "0").required("6"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isTrue();
	}

	@Test
	void receivedWithoutIssue_onlyToolsAndPhantomLinesNotIssued_noRefusalShape()
	{
		final I_PP_Order order = givenOrder("6",
				bomLine(BOMComponentType.Tools, BOMComponentIssueMethod.Issue, "0", "0").required("1"),
				bomLine(BOMComponentType.Phantom, BOMComponentIssueMethod.Issue, "0", "0").required("6"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isFalse();
	}

	@Test
	void receivedWithoutIssue_handIssueLineRequiringNothing_noRefusalShape()
	{
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "0").required("0"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isFalse();
	}

	@Test
	void nothingReceived_handIssueLineNotIssued_noRefusalShape()
	{
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "0").required("30"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isFalse();
	}

	@Test
	void receivedWithoutIssue_postingDisabled_stillRefusalShape()
	{
		// quantities only: the switch applies regardless of cost tracking
		Services.get(ISysConfigDAO.class).setValue("org.adempiere.acct.Enabled", "N", ClientAndOrgId.SYSTEM);
		when(distributor.hasOrderCosts(any())).thenReturn(false);
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "0").required("30"));

		assertThat(decider.isFinishRefusalShapeReceivedWithoutIssue(order)).isTrue();
	}

	@Test
	void onlyToolsOrPhantomLineIssued_notIssuedByHand()
	{
		// the same lines count as "issued by hand" as for the switch «Komponenten zuteilen erzwingen»: component, packaging, variant
		final I_PP_Order order = givenOrder("0",
				bomLine(BOMComponentType.Tools, BOMComponentIssueMethod.Issue, "1", "1"),
				bomLine(BOMComponentType.Phantom, BOMComponentIssueMethod.Issue, "6", "6"));

		assertThat(decider.hasRawMaterialIssuedByHand(PPOrderId.ofRepoId(order.getPP_Order_ID()))).isFalse();
	}

	@Test
	void packagingLineIssuedByHand_issuedByHand()
	{
		final I_PP_Order order = givenOrder("0", bomLine(BOMComponentType.Packing, BOMComponentIssueMethod.Issue, "6", "6"));

		assertThat(decider.hasRawMaterialIssuedByHand(PPOrderId.ofRepoId(order.getPP_Order_ID()))).isTrue();
	}

	@Test
	void postingNeeded_mainProductReceivedWithoutIssue()
	{
		// the close decision reads the residual
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.IssueOnlyForReceived, "6"));

		assertThat(decider.isPostingNeededBeforeFinish(order)).isTrue();
	}

	@Test
	void postingNeeded_issuedByHandNothingReceived()
	{
		// the settlement books the issued value
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "30"));

		assertThat(decider.isPostingNeededBeforeFinish(order)).isTrue();
	}

	@Test
	void postingNotNeeded_issuedByHand_byProductReceived_noMainProduct()
	{
		// stays open whatever its costs are
		final I_PP_Order order = givenOrder("0",
				rawLine(BOMComponentIssueMethod.Issue, "30"),
				bomLine(BOMComponentType.ByProduct, BOMComponentIssueMethod.Issue, "-6", "-6"));

		assertThat(decider.isPostingNeededBeforeFinish(order)).isFalse();
	}

	@Test
	void postingNotNeeded_nothingIssuedNothingReceived()
	{
		final I_PP_Order order = givenOrder("0", rawLine(BOMComponentIssueMethod.Issue, "0"));

		assertThat(decider.isPostingNeededBeforeFinish(order)).isFalse();
	}

	@Test
	void postingNotNeeded_mainProductReceived_costingWithoutOrderCosts()
	{
		when(distributor.hasOrderCosts(any())).thenReturn(false);
		final I_PP_Order order = givenOrder("6", rawLine(BOMComponentIssueMethod.Issue, "30"));

		assertThat(decider.isPostingNeededBeforeFinish(order)).isFalse();
	}

	private BomLineSpec rawLine(final BOMComponentIssueMethod issueMethod, final String qtyIssued)
	{
		return bomLine(BOMComponentType.Component, issueMethod, qtyIssued, qtyIssued);
	}

	private BomLineSpec bomLine(final BOMComponentType componentType, final BOMComponentIssueMethod issueMethod, final String qtyDelivered, final String qtyDeliveredActual)
	{
		return new BomLineSpec(componentType, issueMethod, new BigDecimal(qtyDelivered), new BigDecimal(qtyDeliveredActual));
	}

	private I_PP_Order givenOrder(final String qtyReceived, final BomLineSpec... bomLineSpecs)
	{
		final I_PP_Order order = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
		order.setM_Product_ID(BusinessTestHelper.createProductId("finished good", uom).getRepoId());
		order.setC_UOM_ID(uom.getC_UOM_ID());
		order.setQtyOrdered(new BigDecimal("6"));
		order.setQtyDelivered(new BigDecimal(qtyReceived));
		InterfaceWrapperHelper.saveRecord(order);

		for (final BomLineSpec spec : bomLineSpecs)
		{
			final I_PP_Order_BOMLine bomLine = InterfaceWrapperHelper.newInstance(I_PP_Order_BOMLine.class);
			bomLine.setPP_Order_ID(order.getPP_Order_ID());
			bomLine.setM_Product_ID(BusinessTestHelper.createProductId("component", uom).getRepoId());
			bomLine.setC_UOM_ID(uom.getC_UOM_ID());
			bomLine.setComponentType(spec.componentType.getCode());
			bomLine.setIssueMethod(spec.issueMethod.getCode());
			bomLine.setQtyDelivered(spec.qtyDelivered);
			bomLine.setQtyDeliveredActual(spec.qtyDeliveredActual);
			bomLine.setQtyRequiered(spec.qtyRequired);
			InterfaceWrapperHelper.saveRecord(bomLine);
		}

		return order;
	}

	private static class BomLineSpec
	{
		final BOMComponentType componentType;
		final BOMComponentIssueMethod issueMethod;
		final BigDecimal qtyDelivered;
		final BigDecimal qtyDeliveredActual;
		BigDecimal qtyRequired = BigDecimal.ZERO;

		BomLineSpec(final BOMComponentType componentType, final BOMComponentIssueMethod issueMethod, final BigDecimal qtyDelivered, final BigDecimal qtyDeliveredActual)
		{
			this.componentType = componentType;
			this.issueMethod = issueMethod;
			this.qtyDelivered = qtyDelivered;
			this.qtyDeliveredActual = qtyDeliveredActual;
		}

		BomLineSpec required(final String qtyRequired)
		{
			this.qtyRequired = new BigDecimal(qtyRequired);
			return this;
		}
	}
}
