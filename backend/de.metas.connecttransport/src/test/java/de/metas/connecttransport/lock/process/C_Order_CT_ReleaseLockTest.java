package de.metas.connecttransport.lock.process;

import de.metas.comments.CommentsRepository;
import de.metas.connecttransport.lock.CTLockService;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.result.CTEventApplier;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.ProcessPreconditionsResolution;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Order;
import org.compiere.util.Env;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import org.compiere.model.I_M_Delivery_Planning;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The release action is offered only for an order that was ever keyed for Connect-Transport, i.e. has an active schedule whose delivery planning
 * is in the snapshot ({@code CT_Send_Planning}) of a send.
 */
public class C_Order_CT_ReleaseLockTest
{
	private I_C_Order order;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// like every business record: the core shipment schedule repository only reads the METASFRESH client's schedules
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_Client_ID, ClientId.METASFRESH.getRepoId());
		// the real service on the real repository: the precondition's query is under test, the release itself is not
		SpringContextHolder.registerJUnitBean(CTLockService.class, new CTLockService(
				Mockito.mock(CTPlanningEnsurer.class),
				Mockito.mock(DeliveryPlanningService.class),
				Mockito.mock(CTReEntryService.class),
				Mockito.mock(CommentsRepository.class),
				Mockito.mock(CTRunLock.class),
				new CTDeliveryPlanningRepository(),
				Mockito.mock(CTEventApplier.class)));

		order = newInstance(I_C_Order.class);
		order.setIsSOTrx(true);
		saveRecord(order);
	}

	@Test
	public void orderWithoutCTRelevantSchedule_isRejected()
	{
		newSchedule(false);

		final ProcessPreconditionsResolution resolution = new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTLockService.MSG_OrderNotCTRelevant.toAD_Message());
		assertThat(resolution.isInternal()).as("hidden, not shown disabled").isTrue();
	}

	@Test
	public void purchaseOrder_isRejected()
	{
		order.setIsSOTrx(false);
		saveRecord(order);
		newSchedule(true);

		final ProcessPreconditionsResolution resolution = new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTLockService.MSG_OrderNotCTRelevant.toAD_Message());
		assertThat(resolution.isInternal()).as("hidden, not shown disabled").isTrue();
	}

	@Test
	public void orderWithoutAnySchedule_isRejected()
	{
		assertThat(new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context()).isAccepted()).isFalse();
	}

	@Test
	public void orderWithCTRelevantSchedule_isAccepted()
	{
		newSchedule(false);
		newSchedule(true);

		assertThat(new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context()).isAccepted()).isTrue();
	}

	@Test
	public void ctRelevantScheduleOfAnotherOrder_isRejected()
	{
		final I_C_Order otherOrder = newInstance(I_C_Order.class);
		otherOrder.setIsSOTrx(true);
		saveRecord(otherOrder);
		newSchedule(otherOrder, true, true);

		assertThat(new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context()).isAccepted()).isFalse();
	}

	@Test
	public void inactiveCTRelevantSchedule_isRejected()
	{
		newSchedule(order, true, false);

		assertThat(new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context()).isAccepted()).isFalse();
	}

	@Test
	public void unsavedOrder_isRejected()
	{
		order = newInstance(I_C_Order.class);
		order.setIsSOTrx(true);

		assertThat(new C_Order_CT_ReleaseLock().checkPreconditionsApplicable(context()).isAccepted()).isFalse();
	}

	private IProcessPreconditionsContext context()
	{
		final IProcessPreconditionsContext context = mock(IProcessPreconditionsContext.class);
		when(context.isNoSelection()).thenReturn(false);
		when(context.isSingleSelection()).thenReturn(true);
		when(context.getSelectedModel(I_C_Order.class)).thenReturn(order);
		return context;
	}

	private void newSchedule(final boolean ctRelevant)
	{
		newSchedule(order, ctRelevant, true);
	}

	private void newSchedule(final I_C_Order scheduleOrder, final boolean ctRelevant, final boolean active)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(scheduleOrder.getC_Order_ID());
		schedule.setIsActive(active);
		saveRecord(schedule);

		// every schedule has a planning; only a Connect-Transport relevant one was in the file (snapshot) of a send
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		saveRecord(planning);
		if (ctRelevant)
		{
			final I_CT_Send send = newInstance(I_CT_Send.class);
			saveRecord(send);
			final I_CT_Send_Planning snapshotLine = newInstance(I_CT_Send_Planning.class);
			snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
			snapshotLine.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
			saveRecord(snapshotLine);
		}
	}
}
