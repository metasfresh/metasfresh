package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.upload.CTLateAnswer;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

public class CTSendSuccessListenerTest
{
	private CTNotifier notifier;
	private CTSendSuccessListener listener;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		notifier = Mockito.mock(CTNotifier.class);
		listener = new CTSendSuccessListener(
				new CTSendLookup(new CTSendRepository()),
				new CTUploadResultService(Mockito.mock(CTExportInvoker.class), notifier, new CTTourInstanceRepository(), new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), CTMasterDataLoader.newInstanceForUnitTesting(), new CTSendRepository(), new CTDeliveryPlanningRepository()));
	}

	private static I_CT_Send newPendingSend(final int pInstanceId, final boolean isFinal)
	{
		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		InterfaceWrapperHelper.saveRecord(tourInstance);

		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setAD_PInstance_ID(pInstanceId);
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
		send.setIsCT_Final(isFinal);
		send.setCT_StopCount(1); // an uploaded file has data rows; a file without any is not uploaded
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	@Test
	public void finalImported_positiveNotice()
	{
		final I_CT_Send send = newPendingSend(555, true);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		Mockito.verify(notifier, Mockito.times(1)).notifyFinalImported(Mockito.any());
	}

	/** The final send went through: a later re-upload of the run is a send of its own, so the retried rejections noticed so far are forgotten (a rejection is noticed once per send) */
	@Test
	public void finalImported_forgetsTheRetriedRejectionsOfTheFinalSend()
	{
		final I_CT_Send send = newPendingSend(555, true);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		Mockito.verify(notifier).forgetRetriedRejectionsOfFinalSend(Mockito.argThat(marked -> marked.getCT_Send_ID() == send.getCT_Send_ID()));
	}

	@Test
	public void hourlyImported_noNotice()
	{
		final I_CT_Send send = newPendingSend(555, false);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		Mockito.verifyZeroInteractions(notifier);
	}

	/** The callback can arrive twice: the notice goes out once. */
	@Test
	public void secondSuccessCallback_noSecondNotice()
	{
		newPendingSend(555, true);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);
		listener.onInvocationSuccess(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		Mockito.verify(notifier, Mockito.times(1)).notifyFinalImported(Mockito.any());
	}

	/** The answer "imported" arrives after the read timeout: the send is sent (S) and the dispatcher learns that the answer came. */
	@Test
	public void lateSuccess_afterUnknown_isApplied_andTheDispatcherIsTold()
	{
		final I_CT_Send send = newPendingSend(555, true);
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_U);
		InterfaceWrapperHelper.saveRecord(send);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(555), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		InterfaceWrapperHelper.refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		Mockito.verify(notifier).notifyUploadLateAnswer(Mockito.any(), Mockito.eq(CTLateAnswer.IMPORTED), Mockito.isNull());
		Mockito.verify(notifier, Mockito.never()).notifyFinalImported(Mockito.any());
	}
}
