package de.metas.connecttransport.send.process;

import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.send.CTFinalSendNow;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTSendService;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Send final now" and the re-upload are hidden on a tour instance of a tour without a Connect-Transport tour type; the re-upload also while the run may not be re-uploaded.
 */
public class M_Tour_Instance_CT_ProcessesTest
{
	private I_M_Tour_Instance nonCTTourInstance;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		SpringContextHolder.registerJUnitBean(CTFinalSendNow.class, new CTFinalSendNow(
				Mockito.mock(CTSendService.class),
				Mockito.mock(CTRunCalendar.class),
				new CTTourInstanceRepository()));

		final I_M_Tour tour = newInstance(I_M_Tour.class);
		saveRecord(tour);
		nonCTTourInstance = newInstance(I_M_Tour_Instance.class);
		nonCTTourInstance.setM_Tour_ID(tour.getM_Tour_ID());
		saveRecord(nonCTTourInstance);
	}

	@Test
	public void sendFinalNow_notOfferedOnANonCTTourInstance()
	{
		final ProcessPreconditionsResolution resolution = new M_Tour_Instance_CT_SendFinalNow().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTFinalSendNow.MSG_NotACTTourInstance.toAD_Message());
		assertThat(resolution.isInternal()).as("hidden, not shown disabled").isTrue();
	}

	@Test
	public void reUpload_notOfferedOnANonCTTourInstance()
	{
		final ProcessPreconditionsResolution resolution = new M_Tour_Instance_CT_ReUpload().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTFinalSendNow.MSG_NotACTTourInstance.toAD_Message());
		assertThat(resolution.isInternal()).as("hidden, not shown disabled").isTrue();
	}

	/** An ordinary tour with a tour type is not a Connect-Transport run tour: the CT processes are not offered on its instances. */
	@Test
	public void sendFinalNow_notOfferedOnAnOrdinaryTourWithATourType()
	{
		final I_M_Tour ordinaryTour = newInstance(I_M_Tour.class);
		ordinaryTour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(ordinaryTour);
		nonCTTourInstance.setM_Tour_ID(ordinaryTour.getM_Tour_ID());
		saveRecord(nonCTTourInstance);

		final ProcessPreconditionsResolution resolution = new M_Tour_Instance_CT_SendFinalNow().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTFinalSendNow.MSG_NotACTTourInstance.toAD_Message());
	}

	/** A run tour's instance without a send (e.g. created by hand) is no run's: "send final now" would fail on it, so it is not offered. */
	@Test
	public void sendFinalNow_notOfferedOnARunTourInstanceWithoutSend()
	{
		final I_M_Tour ctTour = newInstance(I_M_Tour.class);
		saveRecord(ctTour);
		Services.get(ISysConfigBL.class).setValue(CTTourInstanceRepository.getRunTourSysConfigName(CTTourType.NIGHT), ctTour.getM_Tour_ID(), ClientId.SYSTEM, OrgId.ANY);
		nonCTTourInstance.setM_Tour_ID(ctTour.getM_Tour_ID());
		saveRecord(nonCTTourInstance);

		final ProcessPreconditionsResolution resolution = new M_Tour_Instance_CT_SendFinalNow().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTFinalSendNow.MSG_NotACTTourInstance.toAD_Message());
		assertThat(resolution.isInternal()).as("hidden, not shown disabled").isTrue();
	}

	@Test
	public void reUpload_notOfferedOnARunWithoutFinalSend()
	{
		final I_M_Tour ctTour = newInstance(I_M_Tour.class);
		ctTour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(ctTour);
		Services.get(ISysConfigBL.class).setValue(CTTourInstanceRepository.getRunTourSysConfigName(CTTourType.NIGHT), ctTour.getM_Tour_ID(), ClientId.SYSTEM, OrgId.ANY);
		nonCTTourInstance.setM_Tour_ID(ctTour.getM_Tour_ID()); // now a Connect-Transport run, not finally sent
		saveRecord(nonCTTourInstance);

		final ProcessPreconditionsResolution resolution = new M_Tour_Instance_CT_ReUpload().checkPreconditionsApplicable(context());

		assertThat(resolution.isAccepted()).isFalse();
		assertThat(resolution.getRejectReason().getDefaultValue()).contains(CTFinalSendNow.MSG_ReUploadNotAllowed.toAD_Message());
		assertThat(resolution.isInternal()).as("hidden, not shown disabled").isTrue();
	}

	private IProcessPreconditionsContext context()
	{
		final IProcessPreconditionsContext context = Mockito.mock(IProcessPreconditionsContext.class);
		Mockito.when(context.isNoSelection()).thenReturn(false);
		Mockito.when(context.isSingleSelection()).thenReturn(true);
		Mockito.when(context.getSelectedModel(I_M_Tour_Instance.class)).thenReturn(nonCTTourInstance);
		return context;
	}
}
