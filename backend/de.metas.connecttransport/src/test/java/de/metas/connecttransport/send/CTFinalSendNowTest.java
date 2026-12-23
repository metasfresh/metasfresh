package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** "Send final now" reads the run of a tour instance from the instance's own sends, not from its date (the delivery date). */
public class CTFinalSendNowTest
{
	private static final LocalDate FRIDAY = LocalDate.of(2026, 11, 27);
	private static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);

	private CTSendService sendService;
	private CTFinalSendNow finalSendNow;
	private I_M_Tour_Instance tourInstance;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		sendService = Mockito.mock(CTSendService.class);
		Mockito.when(sendService.send(Mockito.any())).thenReturn(new CTSendResult(CTSendId.ofRepoId(1), CTSendResult.superseded().getSelection()));
		finalSendNow = new CTFinalSendNow(sendService, Mockito.mock(CTRunCalendar.class), new CTTourInstanceRepository());

		final I_M_Tour dayRunTour = newInstance(I_M_Tour.class);
		saveRecord(dayRunTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, dayRunTour);
		tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(dayRunTour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(MONDAY));
		saveRecord(tourInstance);
	}

	/** The day run of Friday delivers on Monday: its instance is dated Monday, and "send final now" sends Friday's run. */
	@Test
	public void runIsDerivedFromTheInstancesSend()
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(FRIDAY));
		send.setCT_TourType(CTTourType.DAY.getCode());
		send.setDeliveryDate(TimeUtil.asTimestamp(MONDAY));
		saveRecord(send);

		finalSendNow.sendNow(tourInstance);

		final ArgumentCaptor<CTDueSend> dueSend = ArgumentCaptor.forClass(CTDueSend.class);
		Mockito.verify(sendService).send(dueSend.capture());
		assertThat(dueSend.getValue().getRunDate()).isEqualTo(FRIDAY);
		assertThat(dueSend.getValue().getDeliveryDate()).isEqualTo(MONDAY);
		assertThat(dueSend.getValue().getTourType()).isEqualTo(CTTourType.DAY);
		assertThat(dueSend.getValue().isFinal()).isTrue();
	}

	/** Every run instance is created together with its first send: an instance of a run tour without a send is no run's. */
	@Test
	public void instanceWithoutSend_isNotACTTourInstance()
	{
		assertThatThrownBy(() -> finalSendNow.sendNow(tourInstance))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_NotACTTourInstance.toAD_Message());
		Mockito.verifyZeroInteractions(sendService);
	}
}
