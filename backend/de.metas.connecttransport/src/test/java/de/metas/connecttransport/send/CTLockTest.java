package de.metas.connecttransport.send;

import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.CTRunTourTestHelper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.process.PInstanceId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.TimeZone;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The final-send lock: the success callback, "send final now" and the final-send deadline notification.
 * (The schedule override block is covered by {@code M_ShipmentSchedule_DeliveryDataLockTest} in the swat module.)
 */
public class CTLockTest
{
	private TimeZone jvmTimeZoneBackup;
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	/** the night run of {@link #RUN_DATE} delivers the next day: its tour instance is keyed by that date */
	private static final LocalDate DELIVERY_DATE = RUN_DATE.plusDays(1);
	private static final Instant NOW = ZonedDateTime.parse("2026-11-23T15:45:00+01:00").toInstant();
	private static final int P_INSTANCE_ID = 777;

	private CTNotifier notifier;
	private CTRunLock runLock;
	private CTSendSuccessListener listener;

	private I_M_Tour tour;
	private I_M_Tour_Instance tourInstance;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// dates go to Timestamp in the time source's zone (TimeUtil.asTimestamp) and back in the JVM zone (Timestamp#toLocalDateTime):
		// pin both to the same zone, as they are in production
		jvmTimeZoneBackup = TimeZone.getDefault();
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));
		SystemTime.setFixedTimeSource(NOW.atZone(ZoneId.of("Europe/Berlin")));

		notifier = Mockito.mock(CTNotifier.class);
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		listener = new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), newUploadResults());

		tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(tour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(DELIVERY_DATE));
		saveRecord(tourInstance);
	}

	@AfterEach
	public void afterEach()
	{
		SystemTime.resetTimeSource();
		TimeZone.setDefault(jvmTimeZoneBackup);
	}

	private CTUploadResultService newUploadResults()
	{
		return new CTUploadResultService(Mockito.mock(CTExportInvoker.class), notifier, new CTTourInstanceRepository(), runLock, CTMasterDataLoader.newInstanceForUnitTesting(), new CTSendRepository(), new CTDeliveryPlanningRepository());
	}

	private CTSendService newSendService()
	{
		return new CTSendService(Mockito.mock(CTScheduleSelector.class), Mockito.mock(CTPlanningEnsurer.class), Mockito.mock(CTExportInvoker.class), notifier, new CTStopJsonMapper(CTMasterDataLoader.newInstanceForUnitTesting(), bpartnerIds -> ImmutableMap.of()), new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTTourInstanceRepository(), runLock, CTMasterDataLoader.newInstanceForUnitTesting(), new CTSendRepository(), new CTDeliveryPlanningRepository(), new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()), new CTStopBuilder(), new CTUploadLock(), newUploadResults());
	}

	// ---------------------------------------------------------------- success callback

	@Test
	public void appliesToEveryContext()
	{
		assertThat(listener.applies(ExternalSystemInvocationContext.UNKNOWN)).isTrue();
	}

	@Test
	public void finalSuccess_marksPlanningsFinalSent_locksSchedules_stampsTourInstance()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		final I_M_ShipmentSchedule schedule = newSchedule();
		final I_M_Delivery_Planning planning = newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1", send);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(send);
		refresh(planning);
		refresh(schedule);
		refresh(tourInstance);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(planning.isCT_FinalSent()).isTrue();
		assertThat(schedule.isDeliveryDataLocked()).isTrue();
		assertThat(tourInstance.getCT_FinalSentAt()).isEqualTo(Timestamp.from(NOW));
	}

	@Test
	public void finalSuccess_leavesPlanningsOfOtherRunsAndTourTypesAlone()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		// the plannings of the other run / tour type were keyed by the sends of that run / tour type, not by this final send
		final I_CT_Send otherRunSend = newSend(true, X_CT_Send.CT_SENDSTATUS_S, P_INSTANCE_ID + 1);
		final I_CT_Send otherTypeSend = newSend(true, X_CT_Send.CT_SENDSTATUS_S, P_INSTANCE_ID + 2);
		final I_M_ShipmentSchedule otherRunSchedule = newSchedule();
		final I_M_Delivery_Planning otherRun = newPlanning(otherRunSchedule, RUN_DATE.minusDays(1), X_CT_Send.CT_TOURTYPE_Night, "KEY-OLD", otherRunSend);
		final I_M_ShipmentSchedule otherTypeSchedule = newSchedule();
		final I_M_Delivery_Planning otherType = newPlanning(otherTypeSchedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Day, "KEY-DAY", otherTypeSend);
		newPlanning(newSchedule(), RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-OWN", send);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(otherRun);
		refresh(otherType);
		refresh(otherRunSchedule);
		refresh(otherTypeSchedule);
		assertThat(otherRun.isCT_FinalSent()).isFalse();
		assertThat(otherType.isCT_FinalSent()).isFalse();
		assertThat(otherRunSchedule.isDeliveryDataLocked()).isFalse();
		assertThat(otherTypeSchedule.isDeliveryDataLocked()).isFalse();
	}

	@Test
	public void finalSuccess_locksExactlyThePlanningsOfTheFinalSend_notALaterKeyedOne()
	{
		// the early "send final now" file carries order A; order B of the same run was keyed by another (hourly) send, or by none
		final I_CT_Send finalSend = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		final I_CT_Send hourlySend = newSend(false, X_CT_Send.CT_SENDSTATUS_S, P_INSTANCE_ID + 1);
		final I_M_ShipmentSchedule scheduleA = newSchedule();
		final I_M_Delivery_Planning planningA = newPlanning(scheduleA, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-A", finalSend);
		final I_M_ShipmentSchedule scheduleB = newSchedule();
		final I_M_Delivery_Planning planningB = newPlanning(scheduleB, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-B", hourlySend);
		final I_M_ShipmentSchedule scheduleC = newSchedule();
		final I_M_Delivery_Planning planningC = newPlanning(scheduleC, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-C");

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(planningA);
		refresh(planningB);
		refresh(planningC);
		refresh(scheduleA);
		refresh(scheduleB);
		refresh(scheduleC);
		assertThat(planningA.isCT_FinalSent()).isTrue();
		assertThat(scheduleA.isDeliveryDataLocked()).isTrue();
		assertThat(planningB.isCT_FinalSent()).as("keyed by an hourly send, not in the final file").isFalse();
		assertThat(scheduleB.isDeliveryDataLocked()).isFalse();
		assertThat(planningC.isCT_FinalSent()).as("keyed by no send, not in the final file").isFalse();
		assertThat(scheduleC.isDeliveryDataLocked()).isFalse();
	}

	/**
	 * The manual re-upload after the final send: its success locks the newly included (late) planning, the already locked one stays
	 * locked, and the run's final-sent time is not moved.
	 */
	@Test
	public void reUploadSuccess_keepsFinalSentAt_locksNewlyIncludedPlannings()
	{
		final Timestamp firstFinalSentAt = Timestamp.from(NOW.minusSeconds(3600));
		tourInstance.setCT_FinalSentAt(firstFinalSentAt);
		saveRecord(tourInstance);
		final I_CT_Send reUpload = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		final I_M_ShipmentSchedule finallySentSchedule = newSchedule();
		finallySentSchedule.setIsDeliveryDataLocked(true);
		saveRecord(finallySentSchedule);
		final I_M_Delivery_Planning finallySent = newPlanning(finallySentSchedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1", reUpload);
		finallySent.setIsCT_FinalSent(true);
		saveRecord(finallySent);
		final I_M_ShipmentSchedule lateSchedule = newSchedule();
		final I_M_Delivery_Planning late = newPlanning(lateSchedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-2", reUpload);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(tourInstance);
		refresh(finallySent);
		refresh(finallySentSchedule);
		refresh(late);
		refresh(lateSchedule);
		assertThat(tourInstance.getCT_FinalSentAt()).as("the re-upload does not move the final-sent time").isEqualTo(firstFinalSentAt);
		assertThat(late.isCT_FinalSent()).isTrue();
		assertThat(lateSchedule.isDeliveryDataLocked()).isTrue();
		assertThat(finallySent.isCT_FinalSent()).isTrue();
		assertThat(finallySentSchedule.isDeliveryDataLocked()).isTrue();
	}

	/** A planning that left the run (released) between the final send and its late success is in no file of the run any more: not locked. */
	@Test
	public void lateFinalSuccess_afterThePlanningWasReleased_doesNotLockIt()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		final I_M_ShipmentSchedule schedule = newSchedule();
		final I_M_Delivery_Planning planning = newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1", send);
		new CTReEntryService(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), new CTDeliveryPlanningRepository(), new CTTourRepository()).reset(
				ImmutableList.of(DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID())),
				CTReEntryReason.BACKOFFICE_RELEASE);

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(planning);
		refresh(schedule);
		assertThat(planning.isCT_FinalSent()).isFalse();
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
	}

	@Test
	public void hourlySuccess_setsStatusOnly_noLock()
	{
		final I_CT_Send send = newSend(false, X_CT_Send.CT_SENDSTATUS_P);
		final I_M_ShipmentSchedule schedule = newSchedule();
		final I_M_Delivery_Planning planning = newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1");

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(send);
		refresh(planning);
		refresh(schedule);
		refresh(tourInstance);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(planning.isCT_FinalSent()).isFalse();
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
		assertThat(tourInstance.getCT_FinalSentAt()).isNull();
	}

	@Test
	public void unknownPInstanceId_changesNothing()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		final I_M_ShipmentSchedule schedule = newSchedule();
		newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1");

		listener.onInvocationSuccess(PInstanceId.ofRepoId(999), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(send);
		refresh(schedule);
		refresh(tourInstance);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
		assertThat(tourInstance.getCT_FinalSentAt()).isNull();
	}

	@Test
	public void secondCallback_isNoop()
	{
		newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		newPlanning(newSchedule(), RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1");
		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		SystemTime.setFixedTimeSource(NOW.plusSeconds(60).atZone(ZoneId.of("Europe/Berlin")));
		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(tourInstance);
		assertThat(tourInstance.getCT_FinalSentAt()).as("the second callback must not re-stamp").isEqualTo(Timestamp.from(NOW));
	}

	@Test
	public void successAfterError_isNotApplied()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_E);
		final I_M_ShipmentSchedule schedule = newSchedule();
		newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1");

		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		refresh(send);
		refresh(schedule);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
	}

	/**
	 * The export reports a failure after the file was delivered, and the success callback commits first: the late error waits for the run
	 * lock, reads the send again and leaves the success alone (no E, no upload-failed notice).
	 */
	@Test
	public void lateError_afterTheSuccessCommitted_keepsTheSuccess_noFailureNotice()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_P);
		newPlanning(newSchedule(), RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1", send);
		final I_CT_Send readByTheErrorPath = InterfaceWrapperHelper.load(send.getCT_Send_ID(), I_CT_Send.class);
		listener.onInvocationSuccess(PInstanceId.ofRepoId(P_INSTANCE_ID), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);
		Mockito.clearInvocations(runLock);

		newUploadResults().markFileError(readByTheErrorPath, "late error");

		refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		Mockito.verify(notifier, Mockito.never()).notifyUploadFailed(Mockito.any());
		Mockito.verify(runLock).lockById(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()));
	}

	@Test
	public void error_ofAPendingSend_marksE_andNotifies()
	{
		final I_CT_Send send = newSend(true, X_CT_Send.CT_SENDSTATUS_P);

		newUploadResults().markFileError(send, "SFTP down");

		refresh(send);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("SFTP down");
		Mockito.verify(notifier).notifyUploadFailed(Mockito.argThat(notified -> notified.getCT_Send_ID() == send.getCT_Send_ID()));
	}

	// ---------------------------------------------------------------- send final now

	@Test
	public void sendFinalNow_noFinalSendYet_isOffered()
	{
		final CTFinalSendNow finalSendNow = newFinalSendNow();

		assertThat(finalSendNow.isAllowed(tourInstance)).isTrue();
		finalSendNow.assertAllowed(tourInstance);
	}

	@Test
	public void sendFinalNow_finalSent_noTour_noPickingJob_isNotOffered()
	{
		markFinallySent(newSchedule());

		assertNotOffered(newFinalSendNow());
	}

	@Test
	public void sendFinalNow_finalSent_pickingJobStarted_isNotOffered()
	{
		final I_M_ShipmentSchedule schedule = newSchedule();
		markFinallySent(schedule);
		final I_M_Picking_Job_Line jobLine = newInstance(I_M_Picking_Job_Line.class);
		jobLine.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		saveRecord(jobLine);

		assertNotOffered(newFinalSendNow());
	}

	@Test
	public void sendFinalNow_runFinallySentUnderTheLock_isRejected()
	{
		// the check before the lock passed; under the run's lock the send service found the run finally sent
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: "send final now" reads the run from the instance's send
		final CTSendService sendService = Mockito.mock(CTSendService.class);
		Mockito.when(sendService.send(Mockito.any())).thenReturn(CTSendResult.superseded());
		final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
		final CTFinalSendNow finalSendNow = new CTFinalSendNow(sendService, calendar, new CTTourInstanceRepository());

		assertThatThrownBy(() -> finalSendNow.sendNow(tourInstance))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_RunAlreadyFinallySent.toAD_Message());
	}

	/** Once the run is finally sent, "send final now" is neither offered nor runnable: the manual re-upload is the only way to send again. */
	private void assertNotOffered(final CTFinalSendNow finalSendNow)
	{
		assertThat(finalSendNow.isAllowed(tourInstance)).isFalse();
		assertThatThrownBy(() -> finalSendNow.assertAllowed(tourInstance))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_RunAlreadyFinallySent.toAD_Message());
	}

	@Test
	public void sendFinalNow_noFinalSentYet_pickingJobDoesNotBlock()
	{
		final I_M_ShipmentSchedule schedule = newSchedule();
		newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1"); // sent hourly, not finally
		final I_M_Picking_Job_Line jobLine = newInstance(I_M_Picking_Job_Line.class);
		jobLine.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		saveRecord(jobLine);

		assertThat(newFinalSendNow().isAllowed(tourInstance)).isTrue();
	}

	private CTFinalSendNow newFinalSendNow()
	{
		return new CTFinalSendNow(newSendService(), Mockito.mock(CTRunCalendar.class), new CTTourInstanceRepository());
	}

	/** the state after a successful final send: stamp on the instance, planning flagged, schedule locked */
	private void markFinallySent(final I_M_ShipmentSchedule schedule)
	{
		tourInstance.setCT_FinalSentAt(Timestamp.from(NOW.minusSeconds(3600)));
		saveRecord(tourInstance);
		final I_M_Delivery_Planning planning = newPlanning(schedule, RUN_DATE, X_CT_Send.CT_TOURTYPE_Night, "KEY-1");
		planning.setIsCT_FinalSent(true);
		saveRecord(planning);
		schedule.setIsDeliveryDataLocked(true);
		saveRecord(schedule);
	}

	// ---------------------------------------------------------------- deadline

	@Test
	public void deadlinePassed_noFinalSent_notifiesOnce_perRun()
	{
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: its instance came with its first send
		final CTRunCalendar calendar = deadlineCalendar(true);
		final CTFinalSendDeadlineMonitor monitor = new CTFinalSendDeadlineMonitor(calendar, notifier, new CTTourInstanceRepository(), new CTSendRepository());
		final ShipperId shipperId = ShipperId.ofRepoId(1);

		monitor.notifyIfDeadlinePassed(shipperId, NOW);
		monitor.notifyIfDeadlinePassed(shipperId, NOW.plusSeconds(300)); // next scheduler tick

		Mockito.verify(notifier, Mockito.times(1)).notifyFinalSendDeadlinePassed(Mockito.argThat(
				run -> run.getRunDate().equals(RUN_DATE) && run.getTourType() == CTTourType.NIGHT && run.isFinal()));
	}

	@Test
	public void deadlinePassed_twoShippers_bothNotifyOnce()
	{
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: its instance came with its first send
		final CTFinalSendDeadlineMonitor monitor = new CTFinalSendDeadlineMonitor(deadlineCalendar(true), notifier, new CTTourInstanceRepository(), new CTSendRepository());

		monitor.notifyIfDeadlinePassed(ShipperId.ofRepoId(1), NOW);
		monitor.notifyIfDeadlinePassed(ShipperId.ofRepoId(2), NOW);
		monitor.notifyIfDeadlinePassed(ShipperId.ofRepoId(1), NOW.plusSeconds(300));
		monitor.notifyIfDeadlinePassed(ShipperId.ofRepoId(2), NOW.plusSeconds(300));

		Mockito.verify(notifier, Mockito.times(2)).notifyFinalSendDeadlinePassed(Mockito.any());
	}

	@Test
	public void deadlineNotPassed_noNotification()
	{
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: its instance came with its first send
		new CTFinalSendDeadlineMonitor(deadlineCalendar(false), notifier, new CTTourInstanceRepository(), new CTSendRepository()).notifyIfDeadlinePassed(ShipperId.ofRepoId(1), NOW);

		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void deadlinePassed_butFinalSent_noNotification()
	{
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: its instance came with its first send
		tourInstance.setCT_FinalSentAt(Timestamp.from(NOW.minusSeconds(60)));
		saveRecord(tourInstance);

		new CTFinalSendDeadlineMonitor(deadlineCalendar(true), notifier, new CTTourInstanceRepository(), new CTSendRepository()).notifyIfDeadlinePassed(ShipperId.ofRepoId(1), NOW);

		Mockito.verifyZeroInteractions(notifier);
	}

	/** A tour instance of a shipper transportation on the delivery date (not created by Connect-Transport) is not the run. */
	@Test
	public void deadlinePassed_onlyATourInstanceOfAShipperTransportation_noNotification()
	{
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: its instance came with its first send
		tourInstance.setM_ShipperTransportation_ID(4711);
		saveRecord(tourInstance);

		new CTFinalSendDeadlineMonitor(deadlineCalendar(true), notifier, new CTTourInstanceRepository(), new CTSendRepository()).notifyIfDeadlinePassed(ShipperId.ofRepoId(1), NOW);

		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void deadlinePassed_noRunInstance_noNotification()
	{
		newSend(false, X_CT_Send.CT_SENDSTATUS_S); // the run was sent: its instance came with its first send
		InterfaceWrapperHelper.delete(tourInstance);

		new CTFinalSendDeadlineMonitor(deadlineCalendar(true), notifier, new CTTourInstanceRepository(), new CTSendRepository()).notifyIfDeadlinePassed(ShipperId.ofRepoId(1), NOW);

		Mockito.verifyZeroInteractions(notifier);
	}

	private CTRunCalendar deadlineCalendar(final boolean deadlinePassed)
	{
		final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
		Mockito.when(calendar.getRunDate(Mockito.any(), Mockito.any())).thenReturn(RUN_DATE);
		Mockito.when(calendar.isFinalSendDeadlinePassed(Mockito.any(), Mockito.any(), Mockito.any())).thenReturn(deadlinePassed);
		return calendar;
	}

	// ---------------------------------------------------------------- fixtures

	private I_CT_Send newSend(final boolean isFinal, final String status)
	{
		return newSend(isFinal, status, P_INSTANCE_ID);
	}

	private I_CT_Send newSend(final boolean isFinal, final String status, final int pInstanceId)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setAD_PInstance_ID(pInstanceId);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		send.setDeliveryDate(TimeUtil.asTimestamp(DELIVERY_DATE));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		send.setIsCT_Final(isFinal);
		send.setCT_SendStatus(status);
		saveRecord(send);
		return send;
	}

	private static I_M_ShipmentSchedule newSchedule()
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning newPlanning(final I_M_ShipmentSchedule schedule, final LocalDate runDate, final String tourType, final String stopKey)
	{
		return newPlanning(schedule, runDate, tourType, stopKey, null);
	}

	/** @param send the {@code CT_Send} that keyed the planning; {@code null} = none */
	private static I_M_Delivery_Planning newPlanning(final I_M_ShipmentSchedule schedule, final LocalDate runDate, final String tourType, final String stopKey, final I_CT_Send send)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setCT_Send_ID(send != null ? send.getCT_Send_ID() : -1);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(runDate.plusDays(1))); // as a send keys it: the night run (and Monday's day run) deliver the next day
		planning.setCT_TourType(tourType);
		planning.setCT_StopKey(stopKey);
		saveRecord(planning);
		if (send != null)
		{
			// the send's snapshot: the plannings its file was built from
			final I_CT_Send_Planning snapshotLine = newInstance(I_CT_Send_Planning.class);
			snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
			snapshotLine.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
			saveRecord(snapshotLine);
		}
		return planning;
	}
}
