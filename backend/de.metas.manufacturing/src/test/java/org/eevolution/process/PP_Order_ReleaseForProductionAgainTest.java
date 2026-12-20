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

package org.eevolution.process;

import com.google.common.collect.ImmutableList;
import de.metas.document.engine.DocStatus;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessInfo;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.process.SelectionSize;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.element.api.AdTabId;
import org.adempiere.ad.element.api.AdWindowId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_AD_PInstance;
import org.compiere.model.I_AD_Process;
import org.compiere.model.X_AD_Process;
import org.compiere.util.Env;
import org.eevolution.api.PPOrderPlanningStatus;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Covers the precondition gate and the effect of {@link PP_Order_ReleaseForProductionAgain}. */
@ExtendWith(AdempiereTestWatcher.class)
class PP_Order_ReleaseForProductionAgainTest
{
	@BeforeEach
	void setUp()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	void offered_forACompletedOrderWithCompletePlanning()
	{
		assertThat(checkPreconditions(ppOrder(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE)).isAccepted()).isTrue();
	}

	@Test
	void hidden_forAClosedOrder()
	{
		assertHidden(checkPreconditions(ppOrder(DocStatus.Closed, PPOrderPlanningStatus.COMPLETE)));
	}

	@Test
	void hidden_whenThePlanningIsNotComplete()
	{
		assertHidden(checkPreconditions(ppOrder(DocStatus.Completed, PPOrderPlanningStatus.PLANNING)));
		assertHidden(checkPreconditions(ppOrder(DocStatus.Completed, PPOrderPlanningStatus.REVIEW)));
	}

	@Test
	void hidden_forANotCompletedOrder()
	{
		assertHidden(checkPreconditions(ppOrder(DocStatus.Drafted, PPOrderPlanningStatus.COMPLETE)));
		assertHidden(checkPreconditions(ppOrder(DocStatus.InProgress, PPOrderPlanningStatus.COMPLETE)));
	}

	@Test
	void notOffered_whenNothingIsSelected()
	{
		assertThat(checkPreconditions().isRejected()).isTrue();
	}

	@Test
	void notOffered_whenMoreThanOneOrderIsSelected()
	{
		assertThat(checkPreconditions(
				ppOrder(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE),
				ppOrder(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE)).isRejected()).isTrue();
	}

	@Test
	void doIt_setsPlanningStatusPlanning_docStatusUnchanged() throws Exception
	{
		final I_PP_Order ppOrder = ppOrder(DocStatus.Completed, PPOrderPlanningStatus.COMPLETE);

		final PP_Order_ReleaseForProductionAgain process = new PP_Order_ReleaseForProductionAgain();
		process.init(processInfo(ppOrder));
		process.doIt();

		InterfaceWrapperHelper.refresh(ppOrder);
		assertThat(ppOrder.getPlanningStatus()).isEqualTo(PPOrderPlanningStatus.PLANNING.getCode());
		assertThat(ppOrder.getDocStatus()).isEqualTo(DocStatus.Completed.getCode());
	}

	private static void assertHidden(@NonNull final ProcessPreconditionsResolution resolution)
	{
		assertThat(resolution.isRejected()).isTrue();
		// internal: the action is simply not offered, no reason is shown
		assertThat(resolution.isInternal()).isTrue();
	}

	private static ProcessInfo processInfo(@NonNull final I_PP_Order ppOrder)
	{
		final I_AD_Process adProcess = InterfaceWrapperHelper.newInstance(I_AD_Process.class);
		adProcess.setValue("PP_Order_ReleaseForProductionAgain");
		adProcess.setName("Wieder für Produktion freigeben");
		adProcess.setClassname(PP_Order_ReleaseForProductionAgain.class.getName());
		adProcess.setType(X_AD_Process.TYPE_Java);
		InterfaceWrapperHelper.saveRecord(adProcess);

		final I_AD_PInstance pinstance = InterfaceWrapperHelper.newInstance(I_AD_PInstance.class);
		InterfaceWrapperHelper.saveRecord(pinstance);

		return ProcessInfo.builder()
				.setCtx(Env.getCtx())
				.setPInstanceId(PInstanceId.ofRepoId(pinstance.getAD_PInstance_ID()))
				.setAD_Process_ID(adProcess.getAD_Process_ID())
				.setRecord(I_PP_Order.Table_Name, ppOrder.getPP_Order_ID())
				.build();
	}

	private static I_PP_Order ppOrder(@NonNull final DocStatus docStatus, @NonNull final PPOrderPlanningStatus planningStatus)
	{
		final I_PP_Order ppOrder = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
		ppOrder.setDocStatus(docStatus.getCode());
		ppOrder.setPlanningStatus(planningStatus.getCode());
		InterfaceWrapperHelper.saveRecord(ppOrder);
		return ppOrder;
	}

	private static ProcessPreconditionsResolution checkPreconditions(@NonNull final I_PP_Order... selectedOrders)
	{
		return new PP_Order_ReleaseForProductionAgain()
				.checkPreconditionsApplicable(new PreconditionsContext(Arrays.asList(selectedOrders)));
	}

	/** minimal stand-in for the WebUI's document/view context */
	private static class PreconditionsContext implements IProcessPreconditionsContext
	{
		private final ImmutableList<I_PP_Order> selectedRecords;

		PreconditionsContext(@NonNull final List<I_PP_Order> selectedRecords)
		{
			this.selectedRecords = ImmutableList.copyOf(selectedRecords);
		}

		@Override
		public AdWindowId getAdWindowId() {return null;}

		@Override
		public AdTabId getAdTabId() {return null;}

		@Override
		public String getTableName() {return I_PP_Order.Table_Name;}

		@Override
		public <T> T getSelectedModel(final Class<T> modelClass) {throw new UnsupportedOperationException();}

		@Override
		public <T> List<T> getSelectedModels(final Class<T> modelClass) {throw new UnsupportedOperationException();}

		@NonNull
		@Override
		public <T> Stream<T> streamSelectedModels(@NonNull final Class<T> modelClass) {throw new UnsupportedOperationException();}

		@Override
		public int getSingleSelectedRecordId() {return selectedRecords.get(0).getPP_Order_ID();}

		@Override
		public SelectionSize getSelectionSize() {return SelectionSize.ofSize(selectedRecords.size());}

		@Override
		public <T> IQueryFilter<T> getQueryFilter(@NonNull final Class<T> recordClass) {throw new UnsupportedOperationException();}
	}
}
