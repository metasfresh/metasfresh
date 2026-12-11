package de.metas.connecttransport.reentry;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CTReEntryServiceTest
{
	private CTReEntryService service;
	private CTRunLock runLock;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository()));
		service = new CTReEntryService(runLock, new CTDeliveryPlanningRepository());
	}

	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_clearsPlanningFields_perReason(final CTReEntryReason reason)
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		final I_M_Delivery_Planning planning = newSentPlanning(schedule);

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(planning);
		assertThat(planning.isCT_FinalSent()).isFalse();
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(planning.getCT_Send_ID()).as("a late success of the old send must not lock the released planning again").isLessThanOrEqualTo(0);
		assertThat(planning.getCT_RunDate()).isNull();
		assertThat(planning.getCT_DeliveryDate()).isNull();
		assertThat(planning.getCT_Tour_ID()).isLessThanOrEqualTo(0);
		assertThat(InterfaceWrapperHelper.isNull(planning, I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo)).isTrue();
		assertThat(planning.getCT_ETA_Arrived()).isNull();
		assertThat(planning.getCT_ETA_Done()).isNull();
		assertThat(planning.getCT_AssignedReceivedAt()).isNull();
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_O);
	}

	/** A re-entered planning starts without the result of its old run: result code, text and time, and the time of the last event. */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_clearsTheResultOfTheOldRun(final CTReEntryReason reason)
	{
		final I_M_Delivery_Planning planning = newSentPlanning(newSchedule(true));
		final Timestamp ts = Timestamp.valueOf("2026-11-24 09:00:00");
		planning.setCT_ResultCode("F");
		planning.setCT_ResultText("customer not at home");
		planning.setCT_ResultAt(ts);
		planning.setCT_LastEventAt(ts);
		saveRecord(planning);

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(planning);
		assertThat(planning.getCT_ResultCode()).isNull();
		assertThat(planning.getCT_ResultText()).isNull();
		assertThat(planning.getCT_ResultAt()).isNull();
		assertThat(planning.getCT_LastEventAt()).isNull();
	}

	/**
	 * A planning that leaves its run by a CT cancel / CT failure / back-office release remembers that run date: the manual re-upload of
	 * that run leaves it out. The nightly re-entry of a past run does not.
	 */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_remembersTheRunDateItLeaves_exceptNightly(final CTReEntryReason reason)
	{
		final I_M_Delivery_Planning planning = newSentPlanning(newSchedule(true));

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(planning);
		if (reason == CTReEntryReason.NIGHTLY)
		{
			assertThat(planning.getCT_ReEntryFromRunDate()).isNull();
		}
		else
		{
			assertThat(planning.getCT_ReEntryFromRunDate()).isEqualTo(Timestamp.valueOf(LocalDate.of(2026, 11, 23).atStartOfDay()));
		}
	}

	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_schedule_unlockedExceptNightly(final CTReEntryReason reason)
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		final I_M_Delivery_Planning planning = newSentPlanning(schedule);

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(schedule);
		assertThat(schedule.isCT_Locked()).isEqualTo(reason == CTReEntryReason.NIGHTLY);
	}


	@Test
	public void reset_clearsTheStopKey()
	{
		final I_M_Delivery_Planning planning = newSentPlanning(newSchedule(true));

		new CTReEntryService(new CTRunLock(new CTTourInstanceRepository()), new CTDeliveryPlanningRepository()).reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), CTReEntryReason.CT_FAILED);

		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
	}

	/** Every re-entry (also a CT cancel / CT failure) takes the lock of the planning's run before it writes the planning or its schedule. */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_locksThePlanningsRun_beforeWriting(final CTReEntryReason reason)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setCT_TourType(X_CT_Send.CT_TOURTYPE_N);
		saveRecord(tour);
		final I_M_Tour_Instance run = newInstance(I_M_Tour_Instance.class);
		run.setM_Tour_ID(tour.getM_Tour_ID());
		run.setDeliveryDate(Timestamp.valueOf(LocalDate.of(2026, 11, 23).atStartOfDay()));
		saveRecord(run);
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		final I_M_Delivery_Planning planning = newSentPlanning(schedule);
		planning.setCT_TourType(X_CT_Send.CT_TOURTYPE_N);
		saveRecord(planning);
		Mockito.doAnswer(invocation -> {
			refresh(planning);
			refresh(schedule);
			assertThat(planning.getCT_StopKey()).as("not written before the run lock").isEqualTo("KEY-1");
			assertThat(schedule.isCT_Locked()).as("not written before the run lock").isTrue();
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		Mockito.verify(runLock).lockById(TourInstanceId.ofRepoId(run.getM_Tour_Instance_ID()));
		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
	}

	private static I_M_ShipmentSchedule newSchedule(final boolean locked)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setIsCT_Locked(locked);
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning newSentPlanning(final I_M_ShipmentSchedule schedule)
	{
		final I_CT_Tour ctTour = newInstance(I_CT_Tour.class);
		saveRecord(ctTour);

		final I_CT_Send ctSend = newInstance(I_CT_Send.class);
		saveRecord(ctSend);

		final Timestamp ts = Timestamp.valueOf("2026-11-23 10:00:00");
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setIsCT_FinalSent(true);
		planning.setCT_StopKey("KEY-1");
		planning.setCT_Send_ID(ctSend.getCT_Send_ID());
		planning.setCT_RunDate(Timestamp.valueOf(LocalDate.of(2026, 11, 23).atStartOfDay()));
		planning.setCT_DeliveryDate(Timestamp.valueOf(LocalDate.of(2026, 11, 24).atStartOfDay()));
		planning.setCT_Tour_ID(ctTour.getCT_Tour_ID());
		planning.setCT_StopSeqNo(3);
		planning.setCT_ETA_Arrived(ts);
		planning.setCT_ETA_Done(ts);
		planning.setCT_AssignedReceivedAt(ts);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(planning);
		return planning;
	}
}
