package de.metas.connecttransport.reentry;

import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.send.CTTourType;
import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Send;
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

import static org.adempiere.model.InterfaceWrapperHelper.load;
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
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		service = new CTReEntryService(runLock, new CTDeliveryPlanningRepository(), new CTRunTours(new CTDeliveryPlanningRepository(), new CTTourRepository()));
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
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_O);
	}

	/**
	 * A re-entered order never carries the tour of the run it left: tour, position, ETAs and the time the assignment was received go with the run.
	 * The result of that run (code, time) stays for now.
	 */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_clearsTheTourOfTheRun_perReason(final CTReEntryReason reason)
	{
		final I_M_Delivery_Planning planning = newSentPlanning(newSchedule(true));
		final Timestamp resultAt = Timestamp.valueOf(LocalDate.of(2026, 11, 23).atTime(20, 0));
		planning.setCT_ResultCode(1210);
		planning.setCT_ResultAt(resultAt);
		saveRecord(planning);

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(planning);
		assertThat(planning.getCT_Tour_ID()).isLessThanOrEqualTo(0);
		assertThat(planning.getCT_StopSeqNo()).isZero();
		assertThat(planning.getCT_ETA_Arrived()).isNull();
		assertThat(planning.getCT_ETA_Done()).isNull();
		assertThat(planning.getCT_AssignedReceivedAt()).isNull();
		assertThat(planning.getCT_ResultCode()).as("result: waits for the decision").isEqualTo(1210);
		assertThat(planning.getCT_ResultAt()).isEqualTo(resultAt);
	}

	/** A tour left without stops (all of them re-entered) is deactivated, like a tour whose last stop is re-pointed. */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_deactivatesTheTourLeftWithoutStops(final CTReEntryReason reason)
	{
		final I_M_Delivery_Planning first = newSentPlanning(newSchedule(true));
		final I_M_Delivery_Planning second = newSentPlanning(newSchedule(true));
		second.setCT_Tour_ID(first.getCT_Tour_ID());
		saveRecord(second);
		final int tourId = first.getCT_Tour_ID();

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(first.getM_Delivery_Planning_ID()), DeliveryPlanningId.ofRepoId(second.getM_Delivery_Planning_ID())), reason);

		assertThat(load(tourId, I_CT_Tour.class).isActive()).isFalse();
	}

	@Test
	public void reset_keepsTheTourWithOtherStops()
	{
		final I_M_Delivery_Planning leaving = newSentPlanning(newSchedule(true));
		final I_M_Delivery_Planning staying = newSentPlanning(newSchedule(true));
		staying.setCT_Tour_ID(leaving.getCT_Tour_ID());
		saveRecord(staying);
		final int tourId = leaving.getCT_Tour_ID();

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(leaving.getM_Delivery_Planning_ID())), CTReEntryReason.CT_FAILED);

		assertThat(load(tourId, I_CT_Tour.class).isActive()).isTrue();
		refresh(staying);
		assertThat(staying.getCT_Tour_ID()).isEqualTo(tourId);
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

	/**
	 * A re-entered stop is a new stop of a new run: the picking gate applies to it again, so a manual release for picking given for the run it
	 * left goes with that run.
	 */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_clearsTheManualReleaseForPicking_perReason(final CTReEntryReason reason)
	{
		final I_M_Delivery_Planning planning = newSentPlanning(newSchedule(true));
		planning.setCT_PickingReleasedAt(Timestamp.valueOf(LocalDate.of(2026, 11, 23).atTime(21, 0)));
		saveRecord(planning);

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(planning);
		assertThat(planning.getCT_PickingReleasedAt()).isNull();
	}

	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_schedule_unlockedExceptNightly(final CTReEntryReason reason)
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		final I_M_Delivery_Planning planning = newSentPlanning(schedule);

		service.reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), reason);

		refresh(schedule);
		assertThat(schedule.isDeliveryDataLocked()).isEqualTo(reason == CTReEntryReason.NIGHTLY);
	}


	@Test
	public void reset_clearsTheStopKey()
	{
		final I_M_Delivery_Planning planning = newSentPlanning(newSchedule(true));

		new CTReEntryService(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), new CTDeliveryPlanningRepository(), new CTRunTours(new CTDeliveryPlanningRepository(), new CTTourRepository())).reset(ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())), CTReEntryReason.CT_FAILED);

		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
	}

	/** Every re-entry (also a CT cancel / CT failure) takes the lock of the planning's run before it writes the planning or its schedule. */
	@ParameterizedTest
	@EnumSource(CTReEntryReason.class)
	public void reset_locksThePlanningsRun_beforeWriting(final CTReEntryReason reason)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		final I_M_Tour_Instance run = newInstance(I_M_Tour_Instance.class);
		run.setM_Tour_ID(tour.getM_Tour_ID());
		run.setDeliveryDate(Timestamp.valueOf(LocalDate.of(2026, 11, 24).atStartOfDay())); // the run's delivery date (the planning's CT_DeliveryDate)
		saveRecord(run);
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		final I_M_Delivery_Planning planning = newSentPlanning(schedule);
		planning.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(planning);
		Mockito.doAnswer(invocation -> {
			refresh(planning);
			refresh(schedule);
			assertThat(planning.getCT_StopKey()).as("not written before the run lock").isEqualTo("KEY-1");
			assertThat(schedule.isDeliveryDataLocked()).as("not written before the run lock").isTrue();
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
		schedule.setIsDeliveryDataLocked(locked);
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning newSentPlanning(final I_M_ShipmentSchedule schedule)
	{
		final I_CT_Send ctSend = newInstance(I_CT_Send.class);
		saveRecord(ctSend);

		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setIsCT_FinalSent(true);
		planning.setCT_StopKey("KEY-1");
		planning.setCT_Send_ID(ctSend.getCT_Send_ID());
		planning.setCT_RunDate(Timestamp.valueOf(LocalDate.of(2026, 11, 23).atStartOfDay()));
		planning.setCT_DeliveryDate(Timestamp.valueOf(LocalDate.of(2026, 11, 24).atStartOfDay()));
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		final I_CT_Tour tour = newInstance(I_CT_Tour.class);
		saveRecord(tour);
		planning.setCT_Tour_ID(tour.getCT_Tour_ID());
		planning.setCT_StopSeqNo(5);
		planning.setCT_ETA_Arrived(Timestamp.valueOf(LocalDate.of(2026, 11, 24).atTime(9, 10)));
		planning.setCT_ETA_Done(Timestamp.valueOf(LocalDate.of(2026, 11, 24).atTime(9, 15)));
		planning.setCT_AssignedReceivedAt(Timestamp.valueOf(LocalDate.of(2026, 11, 23).atTime(19, 0)));
		saveRecord(planning);
		return planning;
	}
}
