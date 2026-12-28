package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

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
 * The manual re-upload after the final send: when it is offered, and its refusal once picking started for an order of the run. No upload result
 * (success or failure) of a final send or a re-upload sends a notice about picking.
 */
public class CTReUploadTest
{
	private TimeZone jvmTimeZoneBackup;
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	/** the night run of {@link #RUN_DATE} delivers the next day */
	private static final LocalDate DELIVERY_DATE = RUN_DATE.plusDays(1);
	private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
	private static final Instant NOW = ZonedDateTime.parse("2026-11-23T16:00:00+01:00").toInstant();

	private CTNotifier notifier;
	private CTSendService sendService;
	private CTUploadResultService uploadResults;
	private I_M_Tour_Instance tourInstance;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// dates go to Timestamp in the time source's zone (TimeUtil.asTimestamp) and back in the JVM zone (Timestamp#toLocalDateTime):
		// pin both to the same zone, as they are in production
		jvmTimeZoneBackup = TimeZone.getDefault();
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));
		SystemTime.setFixedTimeSource(NOW.atZone(ZONE));

		notifier = Mockito.mock(CTNotifier.class);
		final CTSendTestServices services = CTSendTestServices.builder().notifier(notifier).build();
		uploadResults = services.newUploadResultService();
		sendService = services.newSendService(uploadResults);

		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(tour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(DELIVERY_DATE)); // the run's tour instance carries the delivery date
		saveRecord(tourInstance);
	}

	@AfterEach
	public void afterEach()
	{
		SystemTime.resetTimeSource();
		TimeZone.setDefault(jvmTimeZoneBackup);
	}

	// ---------------------------------------------------------------- refused once picking started

	@Test
	public void reUpload_afterPickingStartedForAnOrderOfTheRun_isRefused_withTheOrderNo_noSendCreated()
	{
		stampFinalSentAt();
		final I_CT_Send finalSend = newSend();
		// order A: two schedules, picking started for one of them; order B: not in picking
		final I_C_Order orderA = newOrder("ORD-A");
		pickingStarted(finallySent(newPlanning(newSchedule(orderA), finalSend)));
		finallySent(newPlanning(newSchedule(orderA), finalSend));
		finallySent(newPlanning(newSchedule(newOrder("ORD-B")), finalSend));
		final int sendCountBefore = sendCount();

		assertThatThrownBy(() -> sendService.reUpload(finalDueSend()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadPickingStarted.toAD_Message())
				.hasMessageContaining("ORD-A")
				.hasMessageNotContaining("ORD-B");
		assertThat(sendCount()).as("no send created").isEqualTo(sendCountBefore);
		Mockito.verifyZeroInteractions(notifier);
	}

	// ---------------------------------------------------------------- refused once Connect-Transport assigned a tour

	/**
	 * A {@code tour_assigned} comes only for a tour that is already planned in Connect-Transport, and Connect-Transport takes no file that
	 * touches a planned tour: once a planning of the run received one, the run is not re-uploaded any more.
	 */
	@Test
	public void refusedAfterTourAssigned()
	{
		stampFinalSentAt();
		final I_CT_Send finalSend = newSend();
		tourAssigned(finallySent(newPlanning(newSchedule(newOrder("ORD-A")), finalSend)));
		finallySent(newPlanning(newSchedule(newOrder("ORD-B")), finalSend));
		final int sendCountBefore = sendCount();

		assertThatThrownBy(() -> sendService.reUpload(finalDueSend()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadTourAssigned.toAD_Message());
		assertThat(sendCount()).as("no send created").isEqualTo(sendCountBefore);
		Mockito.verifyZeroInteractions(notifier);
	}

	/** Only a tour assignment of this run counts: one of another run date or of the other tour type does not refuse the re-upload. */
	@Test
	public void notRefused_byATourAssignedOfAnotherRun()
	{
		stampFinalSentAt();
		final I_CT_Send finalSend = newSend();
		pickingStarted(finallySent(newPlanning(newSchedule(newOrder("ORD-A")), finalSend))); // the next check refuses: proves this one passed
		final I_M_Delivery_Planning otherRunDate = tourAssigned(newPlanning(newSchedule(newOrder("ORD-B")), finalSend));
		otherRunDate.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE.minusDays(1)));
		saveRecord(otherRunDate);
		final I_M_Delivery_Planning otherTourType = tourAssigned(newPlanning(newSchedule(newOrder("ORD-C")), finalSend));
		otherTourType.setCT_TourType(X_CT_Send.CT_TOURTYPE_Day);
		saveRecord(otherTourType);

		assertThatThrownBy(() -> sendService.reUpload(finalDueSend()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadPickingStarted.toAD_Message())
				.hasMessageNotContaining(CTFinalSendNow.MSG_ReUploadTourAssigned.toAD_Message());
	}

	@Test
	public void reUploadError_orderInPicking_noNotice()
	{
		stampFinalSentAt();
		final I_CT_Send reUpload = newSend();
		pickingStarted(newPlanning(newSchedule(newOrder("ORD-A")), reUpload));

		uploadResults.markFileError(reUpload, "SFTP down");

		Mockito.verify(notifier).notifyUploadFailed(ArgumentMatchers.argThat(send -> send.getCT_Send_ID() == reUpload.getCT_Send_ID()));
		Mockito.verifyNoMoreInteractions(notifier);
	}

	@Test
	public void firstFinalSendSuccess_orderInPicking_noNotice()
	{
		final I_CT_Send finalSend = newSend();
		pickingStarted(newPlanning(newSchedule(newOrder("ORD-A")), finalSend));

		uploadResults.markFileSuccess(finalSend);

		// only the positive "final send imported" notice: nothing about picking
		Mockito.verify(notifier).notifyFinalImported(ArgumentMatchers.any());
		// the final send went through: its retried rejections are forgotten (no notice)
		Mockito.verify(notifier).forgetRetriedRejectionsOfFinalSend(ArgumentMatchers.any());
		Mockito.verifyNoMoreInteractions(notifier);
		refresh(tourInstance);
		assertThat(tourInstance.getCT_FinalSentAt()).isEqualTo(Timestamp.from(NOW));
	}

	/**
	 * Two final sends of a run pending at once while the run is not finally sent yet (the automatic final send plus an early "send final now"):
	 * the second success is not a re-upload. It sends no notice, even if picking started in between, and it does not move the final-sent time.
	 */
	@Test
	public void secondPendingFinalSend_succeedingAfterTheFirst_isNotAReUpload()
	{
		final I_CT_Send automaticFinal = newSend();
		final I_CT_Send sendFinalNow = newSend();
		// "send final now" keyed the planning last, so the planning is in its file
		final I_M_Delivery_Planning planning = newPlanning(newSchedule(newOrder("ORD-A")), sendFinalNow);

		uploadResults.markFileSuccess(automaticFinal);
		pickingStarted(planning);
		SystemTime.setFixedTimeSource(NOW.plusSeconds(60).atZone(ZONE));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(sendFinalNow.getCT_Send_ID(), I_CT_Send.class));

		// each file that was imported notifies "final send imported"; nothing about picking
		Mockito.verify(notifier, Mockito.times(2)).notifyFinalImported(ArgumentMatchers.any());
		// each final send that went through forgets its retried rejections (no notice)
		Mockito.verify(notifier, Mockito.times(2)).forgetRetriedRejectionsOfFinalSend(ArgumentMatchers.any());
		Mockito.verifyNoMoreInteractions(notifier);
		refresh(tourInstance);
		refresh(planning);
		assertThat(tourInstance.getCT_FinalSentAt()).as("set by the first success only").isEqualTo(Timestamp.from(NOW));
		assertThat(planning.isCT_FinalSent()).isTrue();
	}

	// ---------------------------------------------------------------- when the re-upload is offered

	@Test
	public void reUpload_notOffered_whileTheRunIsNotFinallySent()
	{
		final CTFinalSendNow finalSendNow = newFinalSendNow();

		assertThat(finalSendNow.isReUploadAllowed(tourInstance)).isFalse();
		assertThatThrownBy(() -> finalSendNow.reUpload(tourInstance, true))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadNotAllowed.toAD_Message());
	}

	/** Re-checked under the run's lock: a re-upload of a run without a successful final send is refused. */
	@Test
	public void reUpload_ofARunWithoutFinalSend_isRefusedBySendService()
	{
		final CTDueSend dueSend = CTDueSend.builder()
				.runDate(RUN_DATE)
				.deliveryDate(RUN_DATE.plusDays(1))
				.tourType(CTTourType.NIGHT)
				.isFinal(true)
				.slotStart(NOW)
				.build();

		assertThatThrownBy(() -> sendService.reUpload(dueSend))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadNotAllowed.toAD_Message());
	}

	@Test
	public void sendNow_ofATourInstanceOfANonCTTour_isRefused()
	{
		final I_M_Tour nonCTTour = newInstance(I_M_Tour.class);
		saveRecord(nonCTTour);
		final I_M_Tour_Instance nonCTInstance = newInstance(I_M_Tour_Instance.class);
		nonCTInstance.setM_Tour_ID(nonCTTour.getM_Tour_ID());
		nonCTInstance.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE));
		saveRecord(nonCTInstance);

		assertThatThrownBy(() -> newFinalSendNow().sendNow(nonCTInstance))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_NotACTTourInstance.toAD_Message());
	}

	/**
	 * Offered after the final send, also with picking started: once picking started, running it is refused with a message that tells the
	 * dispatcher why (a hidden process would not tell).
	 */
	@Test
	public void reUpload_offered_afterTheFinalSend_alsoWithPickingStarted_butRunningItIsRefused()
	{
		stampFinalSentAt();
		final I_CT_Send finalSend = newSend();
		pickingStarted(finallySent(newPlanning(newSchedule(newOrder("ORD-A")), finalSend)));
		final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
		final CTFinalSendNow finalSendNow = new CTFinalSendNow(sendService, calendar, new CTTourInstanceRepository());

		assertThat(finalSendNow.isReUploadAllowed(tourInstance)).isTrue();
		assertThatThrownBy(() -> finalSendNow.reUpload(tourInstance, true))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadPickingStarted.toAD_Message())
				.hasMessageContaining("ORD-A");
	}

	/** A run whose delivery is over (delivery date before today, shipper org time zone) is not re-uploaded: the nightly re-entry owns its open orders. */
	@Test
	public void reUpload_notOffered_forARunWhoseDeliveryIsOver()
	{
		stampFinalSentAt();
		newSend();
		final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
		Mockito.when(calendar.isDeliveryOver(Mockito.eq(CTRun.of(RUN_DATE, CTTourType.NIGHT, DELIVERY_DATE)), Mockito.any())).thenReturn(true);
		final CTFinalSendNow finalSendNow = new CTFinalSendNow(sendService, calendar, new CTTourInstanceRepository());

		assertThat(finalSendNow.isReUploadAllowed(tourInstance)).isFalse();
		assertThatThrownBy(() -> finalSendNow.reUpload(tourInstance, true))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadNotAllowed.toAD_Message());
	}

	/**
	 * Connect-Transport takes no file that touches a tour once its planning has begun: the dispatcher confirms that it has not, and the re-upload
	 * does not run without that confirmation (checked before any other refusal, nothing is sent).
	 */
	@Test
	public void refusedWithoutReUploadConfirmation()
	{
		stampFinalSentAt();
		final CTRunCalendar calendar = Mockito.mock(CTRunCalendar.class);
		Mockito.when(calendar.getDeliveryDate(RUN_DATE, CTTourType.NIGHT)).thenReturn(RUN_DATE.plusDays(1));
		final CTFinalSendNow finalSendNow = new CTFinalSendNow(sendService, calendar, new CTTourInstanceRepository());
		final int sendCountBefore = sendCount();

		assertThatThrownBy(() -> finalSendNow.reUpload(tourInstance, false))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadPlanningNotConfirmed.toAD_Message());
		assertThat(sendCount()).as("nothing sent").isEqualTo(sendCountBefore);
	}

	/**
	 * The re-upload is offered up to and including the run's real delivery date (the date of its tour instance), and refused from the day
	 * after: the run date is read from the instance's send, never from the instance's date.
	 */
	@Test
	public void reUploadAllowedUntilTheRealDeliveryDate()
	{
		stampFinalSentAt();
		newSend();
		final CTRunCalendar calendar = new CTRunCalendar(new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTSendRepository(), CTMasterDataLoader.newInstanceForUnitTesting());
		final CTFinalSendNow finalSendNow = new CTFinalSendNow(sendService, calendar, new CTTourInstanceRepository());

		SystemTime.setFixedTimeSource(DELIVERY_DATE.atTime(23, 30).atZone(ZONE));
		assertThat(finalSendNow.isReUploadAllowed(tourInstance)).as("on the delivery date").isTrue();

		SystemTime.setFixedTimeSource(DELIVERY_DATE.plusDays(1).atTime(0, 30).atZone(ZONE));
		assertThat(finalSendNow.isReUploadAllowed(tourInstance)).as("the day after the delivery date").isFalse();
	}

	// ---------------------------------------------------------------- fixtures

	private CTFinalSendNow newFinalSendNow()
	{
		return new CTFinalSendNow(sendService, Mockito.mock(CTRunCalendar.class), new CTTourInstanceRepository());
	}

	private void stampFinalSentAt()
	{
		tourInstance.setCT_FinalSentAt(Timestamp.from(NOW.minusSeconds(3600)));
		saveRecord(tourInstance);
	}

	private I_CT_Send newSend()
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		send.setDeliveryDate(TimeUtil.asTimestamp(DELIVERY_DATE));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		send.setIsCT_Final(true);
		send.setCT_StopCount(1); // an uploaded file has data rows; a file without any is not uploaded
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
		saveRecord(send);
		return send;
	}

	private static I_C_Order newOrder(final String documentNo)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setDocumentNo(documentNo);
		saveRecord(order);
		return order;
	}

	private static I_M_ShipmentSchedule newSchedule(final I_C_Order order)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning newPlanning(final I_M_ShipmentSchedule schedule, final I_CT_Send send)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setCT_Send_ID(send.getCT_Send_ID());
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		planning.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		planning.setCT_StopKey("KEY-" + schedule.getM_ShipmentSchedule_ID());
		saveRecord(planning);
		// the send's snapshot: the plannings its file was built from
		final I_CT_Send_Planning snapshotLine = newInstance(I_CT_Send_Planning.class);
		snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
		snapshotLine.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		saveRecord(snapshotLine);
		return planning;
	}

	private static I_M_Delivery_Planning finallySent(final I_M_Delivery_Planning planning)
	{
		planning.setIsCT_FinalSent(true);
		saveRecord(planning);
		return planning;
	}

	private static I_M_Delivery_Planning pickingStarted(final I_M_Delivery_Planning planning)
	{
		final I_M_Picking_Job_Line jobLine = newInstance(I_M_Picking_Job_Line.class);
		jobLine.setM_ShipmentSchedule_ID(planning.getM_ShipmentSchedule_ID());
		saveRecord(jobLine);
		return planning;
	}

	private static I_M_Delivery_Planning tourAssigned(final I_M_Delivery_Planning planning)
	{
		planning.setCT_AssignedReceivedAt(Timestamp.from(NOW.minusSeconds(600)));
		saveRecord(planning);
		return planning;
	}

	private static CTDueSend finalDueSend()
	{
		return CTDueSend.builder()
				.runDate(RUN_DATE)
				.deliveryDate(RUN_DATE.plusDays(1))
				.tourType(CTTourType.NIGHT)
				.isFinal(true)
				.slotStart(NOW)
				.build();
	}

	private static int sendCount()
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count();
	}
}
