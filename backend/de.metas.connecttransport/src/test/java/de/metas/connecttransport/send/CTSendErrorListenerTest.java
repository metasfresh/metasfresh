package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;

public class CTSendErrorListenerTest
{
	private CTNotifier notifier;
	private CTSendErrorListener listener;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		notifier = Mockito.mock(CTNotifier.class);
		listener = new CTSendErrorListener(
				new CTSendLookup(new CTSendRepository()),
				new CTSendService(Mockito.mock(CTScheduleSelector.class), Mockito.mock(CTPlanningEnsurer.class), Mockito.mock(CTExportInvoker.class), notifier, new CTStopJsonMapper(CTMasterDataLoader.newInstanceForUnitTesting(), bpartnerIds -> ImmutableMap.of()), new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTTourInstanceRepository(), new CTRunLock(new CTTourInstanceRepository()), CTMasterDataLoader.newInstanceForUnitTesting(), new CTSendRepository(), new CTDeliveryPlanningRepository(), PickingJobRepository.newInstanceForUnitTesting(), new CTStopBuilder()));
	}

	private static I_CT_Send newSend(final int pInstanceId, final String status)
	{
		// M_Tour_Instance_ID is mandatory: the error handling locks the send's run
		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		InterfaceWrapperHelper.saveRecord(tourInstance);

		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setAD_PInstance_ID(pInstanceId);
		send.setCT_SendStatus(status);
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	@Test
	public void appliesToEveryContext()
	{
		assertThat(listener.applies(ExternalSystemInvocationContext.UNKNOWN)).isTrue();
	}

	@Test
	public void matchedSend_setToError_andNotified()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, "put failed");

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("put failed");
		final ArgumentCaptor<I_CT_Send> captor = ArgumentCaptor.forClass(I_CT_Send.class);
		Mockito.verify(notifier).notifyUploadFailed(captor.capture());
		assertThat(captor.getValue().getCT_Send_ID()).isEqualTo(send.getCT_Send_ID());
	}

	@Test
	public void unmatchedPInstance_nothing()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(999), ExternalSystemInvocationContext.UNKNOWN, "put failed");

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void alreadySucceededSend_isNotTouched()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_S);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, "late duplicate error");

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void secondErrorOnAlreadyErroredSend_isNoop()
	{
		final I_CT_Send send = newSend(555, X_CT_Send.CT_SENDSTATUS_P);

		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, "first failure");
		listener.onInvocationError(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, "second failure");

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("first failure");
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadFailed(Mockito.any());
	}
}
