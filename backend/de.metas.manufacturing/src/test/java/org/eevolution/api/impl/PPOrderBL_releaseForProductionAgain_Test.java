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

import de.metas.document.engine.DocStatus;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderPlanningStatus;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * «Wieder für Produktion freigeben»: a completed (not closed) order whose planning is complete goes back to planning, so a later
 * issue or receipt can be processed with the next «Verarbeiten». Only the planning status changes; nothing is reversed.
 */
class PPOrderBL_releaseForProductionAgain_Test
{
	private IPPOrderBL ppOrderBL;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		ppOrderBL = Services.get(IPPOrderBL.class);
	}

	@Test
	void completedOrder_planningComplete_setsPlanning_docStatusUnchanged()
	{
		final PPOrderId ppOrderId = givenOrder(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE);

		ppOrderBL.releaseForProductionAgain(ppOrderId);

		final I_PP_Order ppOrder = InterfaceWrapperHelper.load(ppOrderId, I_PP_Order.class);
		assertThat(ppOrder.getPlanningStatus()).isEqualTo(PPOrderPlanningStatus.PLANNING.getCode());
		assertThat(ppOrder.getDocStatus()).isEqualTo(DocStatus.Completed.getCode());
	}

	@Test
	void closedOrder_refused()
	{
		assertRefused(givenOrder(DocStatus.Closed, PPOrderPlanningStatus.COMPLETE), PPOrderPlanningStatus.COMPLETE);
	}

	@Test
	void completedOrder_alreadyPlanning_refused()
	{
		assertRefused(givenOrder(DocStatus.Completed, PPOrderPlanningStatus.PLANNING), PPOrderPlanningStatus.PLANNING);
	}

	@Test
	void completedOrder_inReview_refused()
	{
		assertRefused(givenOrder(DocStatus.Completed, PPOrderPlanningStatus.REVIEW), PPOrderPlanningStatus.REVIEW);
	}

	@Test
	void draftedOrder_planningComplete_refused()
	{
		assertRefused(givenOrder(DocStatus.Drafted, PPOrderPlanningStatus.COMPLETE), PPOrderPlanningStatus.COMPLETE);
	}

	@Test
	void canReleaseForProductionAgain_onlyCompletedOrderWithCompletePlanning()
	{
		assertThat(ppOrderBL.canReleaseForProductionAgain(order(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE))).isTrue();

		assertThat(ppOrderBL.canReleaseForProductionAgain(order(DocStatus.Closed, PPOrderPlanningStatus.COMPLETE))).isFalse();
		assertThat(ppOrderBL.canReleaseForProductionAgain(order(DocStatus.Drafted, PPOrderPlanningStatus.COMPLETE))).isFalse();
		assertThat(ppOrderBL.canReleaseForProductionAgain(order(DocStatus.Completed, PPOrderPlanningStatus.PLANNING))).isFalse();
		assertThat(ppOrderBL.canReleaseForProductionAgain(order(DocStatus.Completed, PPOrderPlanningStatus.REVIEW))).isFalse();
	}

	private void assertRefused(final PPOrderId ppOrderId, final PPOrderPlanningStatus planningStatusBefore)
	{
		assertThatThrownBy(() -> ppOrderBL.releaseForProductionAgain(ppOrderId))
				.hasMessageContaining("Only a completed manufacturing order whose planning is complete can be released for production again");

		assertThat(InterfaceWrapperHelper.load(ppOrderId, I_PP_Order.class).getPlanningStatus()).isEqualTo(planningStatusBefore.getCode());
	}

	private PPOrderId givenOrder(final DocStatus docStatus, final PPOrderPlanningStatus planningStatus)
	{
		return PPOrderId.ofRepoId(order(docStatus, planningStatus).getPP_Order_ID());
	}

	private I_PP_Order order(final DocStatus docStatus, final PPOrderPlanningStatus planningStatus)
	{
		final I_PP_Order ppOrder = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
		ppOrder.setDocStatus(docStatus.getCode());
		ppOrder.setPlanningStatus(planningStatus.getCode());
		InterfaceWrapperHelper.saveRecord(ppOrder);
		return ppOrder;
	}
}
