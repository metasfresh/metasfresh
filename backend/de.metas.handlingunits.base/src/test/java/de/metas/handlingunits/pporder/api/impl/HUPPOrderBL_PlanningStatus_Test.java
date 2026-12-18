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

import de.metas.document.engine.DocStatus;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderPlanningStatus;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Back to planning after production was finished: allowed while the order is completed (CO), so a later issue or receipt can be
 * processed; not for a closed order. Only the planning status changes, nothing is reversed.
 */
public class HUPPOrderBL_PlanningStatus_Test
{
	private HUPPOrderBL huPPOrderBL;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		huPPOrderBL = new HUPPOrderBL();
	}

	@Test
	public void completeToPlanning_completedOrder_allowed()
	{
		assertThat(huPPOrderBL.canChangePlanningStatus(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE, PPOrderPlanningStatus.PLANNING)).isTrue();
	}

	@Test
	public void completeToPlanning_closedOrder_refused()
	{
		assertThat(huPPOrderBL.canChangePlanningStatus(DocStatus.Closed, PPOrderPlanningStatus.COMPLETE, PPOrderPlanningStatus.PLANNING)).isFalse();
	}

	@Test
	public void completeToReview_refused()
	{
		assertThat(huPPOrderBL.canChangePlanningStatus(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE, PPOrderPlanningStatus.REVIEW)).isFalse();
	}

	@Test
	public void planningToComplete_unchanged()
	{
		assertThat(huPPOrderBL.canChangePlanningStatus(DocStatus.Completed, PPOrderPlanningStatus.PLANNING, PPOrderPlanningStatus.COMPLETE)).isTrue();
		assertThat(huPPOrderBL.canChangePlanningStatus(DocStatus.Completed, PPOrderPlanningStatus.REVIEW, PPOrderPlanningStatus.PLANNING)).isTrue();
	}

	@Test
	public void processPlanning_backToPlanning_completedOrder_setsPlanning()
	{
		final PPOrderId ppOrderId = givenOrder(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE);

		Services.get(ITrxManager.class).runInThreadInheritedTrx(() -> huPPOrderBL.processPlanning(PPOrderPlanningStatus.PLANNING, ppOrderId));

		assertThat(InterfaceWrapperHelper.load(ppOrderId, I_PP_Order.class).getPlanningStatus()).isEqualTo(PPOrderPlanningStatus.PLANNING.getCode());
	}

	@Test
	public void processPlanning_backToPlanning_closedOrder_refused()
	{
		final PPOrderId ppOrderId = givenOrder(DocStatus.Closed, PPOrderPlanningStatus.COMPLETE);

		assertThatThrownBy(() -> Services.get(ITrxManager.class).runInThreadInheritedTrx(() -> huPPOrderBL.processPlanning(PPOrderPlanningStatus.PLANNING, ppOrderId)))
				.hasMessageContaining("Cannot change planning status");

		assertThat(InterfaceWrapperHelper.load(ppOrderId, I_PP_Order.class).getPlanningStatus()).isEqualTo(PPOrderPlanningStatus.COMPLETE.getCode());
	}

	private PPOrderId givenOrder(final DocStatus docStatus, final PPOrderPlanningStatus planningStatus)
	{
		final I_PP_Order ppOrder = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
		ppOrder.setDocStatus(docStatus.getCode());
		ppOrder.setPlanningStatus(planningStatus.getCode());
		InterfaceWrapperHelper.saveRecord(ppOrder);
		return PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
	}
}
