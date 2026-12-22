package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTLateChange;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.Nested;
import org.mockito.ArgumentMatchers;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Applies the stop results of spec 1.9. The events are the ones {@code ct2m_events.js} builds from the neutral fixtures in
 * {@code de-metas-camel-scriptedadapter/src/test/resources/connecttransport/ct19} (same keys, codes and timestamps), on a neutral run of 2026-12-01.
 */
public class CTEventApplierTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final int LOCATION_1 = 1000101;
	private static final int LOCATION_2 = 1000105;
	private static final String KEY_1 = "20261201-N-" + LOCATION_1 + "-D-0-12345";
	private static final String KEY_2 = "20261201-N-" + LOCATION_2 + "-D-0-12345";

	private static final long T_FINISHED = 1796152215069L;
	private static final long T_CANCELLED = 1796160947958L;
	private static final long T_TOUR_CANCELLED = 1796143453134L;

	private CTDeliveryPlanningRepository planningRepository;
	private CTReEntryService reEntryService;
	private CTRunLock runLock;
	private CTNotifier notifier;
	private CTEventApplierImpl applier;
	private CTShipmentAttachmentService shipmentAttachmentService;
	private AttachmentEntryService attachmentService;
	private CTPickingStartedChecker pickingStartedChecker;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the creator of an attachment entry
		planningRepository = Mockito.spy(new CTDeliveryPlanningRepository());
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository()));
		notifier = Mockito.mock(CTNotifier.class);
		reEntryService = Mockito.spy(new CTReEntryService(runLock, planningRepository, new CTTourRepository()));
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		final CTPodAttachments podAttachments = new CTPodAttachments(attachmentService);
		shipmentAttachmentService = Mockito.spy(new CTShipmentAttachmentService(attachmentService, podAttachments, planningRepository, runLock, new CTIssueReporter()));
		pickingStartedChecker = Mockito.spy(new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()));
		applier = new CTEventApplierImpl(
				planningRepository,
				reEntryService,
				runLock,
				notifier,
				new CTTourRepository(),
				new CTTourInstanceRepository(),
				new CTPendingResultRepository(),
				podAttachments,
				new CTIssueReporter(),
				shipmentAttachmentService,
				pickingStartedChecker,
				new CTSendRepository());
	}

	@AfterEach
	public void resetTime()
	{
		SystemTime.resetTimeSource();
	}

	@Test
	public void orderFinished_delivered()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
		final I_M_Delivery_Planning sameStopOtherSchedule = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
		final I_M_Delivery_Planning otherStop = sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

		for (final I_M_Delivery_Planning stopPlanning : ImmutableList.of(planning, sameStopOtherSchedule))
		{
			refresh(stopPlanning);
			assertThat(stopPlanning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(stopPlanning.getCT_ResultCode()).isEqualTo(29999);
			assertThat(stopPlanning.getCT_ResultAt()).isEqualTo(new Timestamp(T_FINISHED));
			assertThat(stopPlanning.getCT_LastEventAt()).isEqualTo(new Timestamp(T_FINISHED));
			assertThat(stopPlanning.getCT_StopKey()).as("a delivered stop keeps its key").isEqualTo(KEY_1);
		}
		refresh(otherStop);
		assertThat(otherStop.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(otherStop.getCT_ResultCode()).isZero();
		assertThat(issues()).isZero();
	}

	@Test
	public void orderCancelled_notDeliveredWithReason_releasesAndReEnters()
	{
		final I_M_ShipmentSchedule schedule = schedule(LOCATION_1, true);
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, schedule, X_M_Delivery_Planning.CT_STATUS_P);
		final boolean[] wasFailedWhenReset = { false };
		Mockito.doAnswer(invocation -> {
			refresh(planning);
			wasFailedWhenReset[0] = X_M_Delivery_Planning.CT_STATUS_F.equals(planning.getCT_Status()) && planning.getCT_ResultCode() == 1210;
			return invocation.callRealMethod();
		}).when(reEntryService).reset(any(), eq(CTReEntryReason.CT_FAILED));

		applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

		assertThat(wasFailedWhenReset[0]).as("status F with the code is written before the re-entry").isTrue();
		refresh(planning);
		refresh(schedule);
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(planning.isCT_FinalSent()).isFalse();
		assertThat(planning.getCT_ReEntryFromRunDate()).isEqualTo(TimeUtil.asTimestamp(RUN_DATE));
		assertThat(planning.getCT_ResultCode()).isEqualTo(1210);
		assertThat(planning.getCT_ResultAt()).isEqualTo(new Timestamp(T_CANCELLED));
		assertThat(planning.getCT_LastEventAt()).isEqualTo(new Timestamp(T_CANCELLED));
		assertThat(schedule.isCT_Locked()).as("the order is released").isFalse();
		assertThat(issues()).isZero();
	}

	/** The note of a red stop is attached before the re-entry that follows the cancel */
	@Test
	public void orderCancelled_noteAttachedBeforeTheReEntry()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, schedule(LOCATION_1, true), X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

		final org.mockito.InOrder inOrder = Mockito.inOrder(shipmentAttachmentService, reEntryService);
		inOrder.verify(shipmentAttachmentService).attachCancelledResult(any(), eq(KEY_1), any(), eq(1210));
		inOrder.verify(reEntryService).reset(any(), eq(CTReEntryReason.CT_FAILED));
		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
	}

	/** A re-entered order never carries the tour of the run it left (the re-entry clears it, the next {@code tour_assigned} sets the new one). */
	@Test
	public void orderCancelled_clearsTheTourOfTheRun()
	{
		runInstance();
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_O);
		applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

		applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(planning.getCT_Tour_ID()).isLessThanOrEqualTo(0);
		assertThat(planning.getCT_StopSeqNo()).isZero();
		assertThat(planning.getCT_ETA_Arrived()).isNull();
		assertThat(planning.getCT_ETA_Done()).isNull();
		assertThat(planning.getCT_AssignedReceivedAt()).isNull();
		assertThat(planning.getCT_ResultCode()).isEqualTo(1210);
	}

	/** AC22: the tour whose stops are all cancelled is deactivated. */
	@Test
	public void tourCancelled_deactivatesTheEmptiedTour()
	{
		runInstance();
		sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_O);
		applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
		applier.apply(tourCancelled(KEY_1, "Z"));
		assertThat(ctTours()).hasSize(1);
		assertThat(ctTours().get(0).isActive()).as("no stop left on the tour").isFalse();
	}

	/** Fixture {@code tour_cancelled}: every stop is in the file with its pickup ({@code A_}) and its delivery ({@code Z_}) row, both with the tour code. */
	@Test
	public void tourCancelled_sparesDelivered()
	{
		final I_M_Delivery_Planning delivered = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_D);
		delivered.setCT_ResultCode(29999);
		// delivered BEFORE the tour was cancelled: only the rule "a delivered stop is spared" keeps it, not the ordering of the timestamps
		delivered.setCT_LastEventAt(new Timestamp(T_TOUR_CANCELLED - 1));
		saveRecord(delivered);
		final I_M_Delivery_Planning open = sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_P);

		for (final String key : ImmutableList.of(KEY_1, KEY_2))
		{
			applier.apply(tourCancelled(key, "A"));
			applier.apply(tourCancelled(key, "Z"));
		}

		refresh(delivered);
		assertThat(delivered.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(delivered.getCT_StopKey()).isEqualTo(KEY_1);
		assertThat(delivered.getCT_ResultCode()).isEqualTo(29999);
		assertThat(delivered.getCT_LastEventAt()).isEqualTo(new Timestamp(T_TOUR_CANCELLED - 1));
		refresh(open);
		assertThat(open.getCT_StopKey()).isNull();
		assertThat(open.getCT_ResultCode()).as("the tour code").isEqualTo(1098);
		assertThat(open.getCT_ResultAt()).isEqualTo(new Timestamp(T_TOUR_CANCELLED));
		assertThat(open.getCT_ReEntryFromRunDate()).isEqualTo(TimeUtil.asTimestamp(RUN_DATE));
		verify(reEntryService, times(1)).reset(any(), eq(CTReEntryReason.CT_CANCELLED));
		verify(notifier, times(1)).notifyNotDelivered(any());
		assertThat(issues()).as("the second row of a stop (A_ then Z_) is the same stop again: nothing to report").isZero();
	}

	/** The reason of a cancelled tour may stand on one row of the stop only; the first row (A_) already takes the planning off the run. */
	@Test
	public void tourCancelled_textOnTheDeliveryRowOnly_isInTheNote()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.applyAll(ImmutableList.of(tourCancelled(KEY_1, "A"), tourCancelled(KEY_1, "Z", "Zustellung entfallen")));

		assertThat(noteContent(planning)).contains("Zustellung entfallen").doesNotContain("DeliveryNoteTourCancelled");
		assertThat(issues()).isZero();
	}

	/** Both rows have a text: the one of the customer side counts, whatever the order of the rows */
	@Test
	public void tourCancelled_textOnBothRows_customerSideTextIsInTheNote()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.applyAll(ImmutableList.of(tourCancelled(KEY_1, "A", "Depot-Text"), tourCancelled(KEY_1, "Z", "Kunden-Text")));

		assertThat(noteContent(planning)).contains("Kunden-Text").doesNotContain("Depot-Text");
	}

	/** A file with the pickup row only still cancels, and its text counts */
	@Test
	public void tourCancelled_pickupRowOnly_cancelsWithItsText()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.applyAll(ImmutableList.of(tourCancelled(KEY_1, "A", "Depot-Text")));

		assertThat(noteContent(planning)).contains("Depot-Text");
		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
	}

	/** A row without a key is not ours: it is ignored and does not stop the rest of the file */
	@Test
	public void tourCancelled_rowWithoutKey_isIgnored()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.applyAll(ImmutableList.of(tourCancelled(null, "Z", "Text"), tourCancelled(KEY_1, "Z", "Kunden-Text")));

		assertThat(noteContent(planning)).contains("Kunden-Text");
	}

	/** The pickup is red-marked at the depot, later the delivery: the second report finds the planning already off its run and adds its reason to the note */
	@Nested
	public class CancelOfTheOtherLeg
	{
		private static final long T_DELIVERY = T_CANCELLED + 60_000;

		private I_M_Delivery_Planning planning;
		private I_M_InOut shipment;

		@BeforeEach
		public void cancelThePickup()
		{
			planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
			issuedInSend(planning, KEY_1);
			shipment = CTShipmentTestHelper.completedShipment(RUN_DATE);
			CTShipmentTestHelper.carry(shipment, planning);
			applier.apply(orderCancelled("A", "1110", "Depot zu", T_CANCELLED));
		}

		@Test
		public void deliveryCancel_bothReasonsLabelled_noIssue()
		{
			applier.apply(orderCancelled("Z", "1210", "Kunde weg", T_DELIVERY));

			for (final Object record : ImmutableList.of(planning, shipment))
			{
				assertThat(noteContent(record)).containsSubsequence(
						"DeliveryNoteLegPickup:", "1110", "Depot zu",
						"DeliveryNoteLegDelivery:", "1210", "Kunde weg");
			}
			assertThat(issues()).isZero();
			verify(notifier, never()).notifyImportError(any());
			refresh(planning);
			assertThat(planning.getCT_ResultCode()).as("the applied result is not rewritten").isEqualTo(1110);
		}

		@Test
		public void theSameReportAgain_andAnOlderOne_changeNothing()
		{
			applier.apply(orderCancelled("Z", "1210", "Kunde weg", T_DELIVERY));
			final String content = noteContent(planning);

			applier.apply(orderCancelled("Z", "1210", "Kunde weg", T_DELIVERY));
			applier.apply(orderCancelled("Z", "1220", "Veraltet", T_DELIVERY - 1));
			applier.apply(orderCancelled("A", "1110", "Depot zu", T_CANCELLED));

			assertThat(noteContent(planning)).isEqualTo(content);
			assertThat(issues()).isZero();
		}

		@Test
		public void deliveryCancelWithoutText_keepsTheNote_noIssue()
		{
			final String content = noteContent(planning);

			applier.apply(orderCancelled("Z", "1210", "", T_DELIVERY));

			assertThat(noteContent(planning)).isEqualTo(content);
			assertThat(issues()).isZero();
		}

		/** Another report of the same leg is not the other leg: reported as before */
		@Test
		public void anotherPickupCancel_isReported()
		{
			applier.apply(orderCancelled("A", "1120", "Nochmal", T_DELIVERY));

			assertThat(noteContent(planning)).doesNotContain("Nochmal");
			assertThat(issues()).isEqualTo(1);
		}

		private JsonCTEvent orderCancelled(final String side, final String code, final String text, final long timestamp)
		{
			return JsonCTEvent.builder()
					.eventType("order_cancelled")
					.eventTimestamp(timestamp)
					.orderKey(KEY_1)
					.side(side)
					.resultCode(code)
					.resultText(text)
					.pdfFileName("")
					.resultSignee("")
					.build();
		}
	}

	/** A tour cancel re-enters many orders: one notification for the whole file, each order once (A_ and Z_ row of a stop). */
	@Test
	public void tourCancelled_manyOrders_oneNotificationPerBatch()
	{
		sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_P);
		sentPlanning(KEY_2, scheduleOfOrder(LOCATION_2, "SO-2"), X_M_Delivery_Planning.CT_STATUS_P);

		applier.applyAll(ImmutableList.of(
				tourCancelled(KEY_1, "A"), tourCancelled(KEY_2, "A"), tourCancelled(KEY_1, "Z"), tourCancelled(KEY_2, "Z")));

		verify(notifier, times(1)).notifyNotDelivered(
				ImmutableList.of("SO-1: 1098 Abbruch: Problem melden", "SO-2: 1098 Abbruch: Problem melden"));
	}

	@Test
	public void olderEventIgnored()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
		applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

		applier.apply(cancelled(KEY_1, "Z", "1210", T_FINISHED - 1));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		assertThat(planning.getCT_StopKey()).isEqualTo(KEY_1);
		assertThat(issues()).isZero();
	}

	@Test
	public void newerEventWins_theHighestTimestampCounts()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
		applier.apply(finished(KEY_1, "Z", "210", T_FINISHED));

		applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED + 1));

		refresh(planning);
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		assertThat(planning.getCT_LastEventAt()).isEqualTo(new Timestamp(T_FINISHED + 1));
	}

	/** The stop's rows of one event arrive with the same timestamp: an equal timestamp is applied (not skipped) and gives the same result. */
	@Test
	public void equalTimestamp_sameResult()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
		applier.apply(finished(KEY_1, "Z", "202", T_FINISHED));
		refresh(planning);
		final String stateOnce = state(planning);

		applier.apply(finished(KEY_1, "Z", "202", T_FINISHED));

		refresh(planning);
		assertThat(state(planning)).isEqualTo(stateOnce);
		applier.apply(finished(KEY_1, "Z", "210", T_FINISHED));
		refresh(planning);
		assertThat(planning.getCT_ResultCode()).as("equal timestamp is not 'older'").isEqualTo(210);
	}

	@Test
	public void minusOne_noResult()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(finished(KEY_1, "Z", "-1", T_FINISHED));
		applier.apply(cancelled(KEY_1, "Z", "-1", T_FINISHED + 1));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(planning.getCT_StopKey()).isEqualTo(KEY_1);
		assertThat(planning.getCT_LastEventAt()).as("nothing was applied").isNull();
		assertThat(issues()).isZero();
	}

	@Test
	public void resultEventWithoutNumericCode_isNotAppliedAndReported()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(finished(KEY_1, "Z", "", T_FINISHED));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(issues()).isEqualTo(1);
	}

	@Test
	public void nullEventTimestamp_notAppliedAndReported()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(finished(KEY_1, "Z", "29999", null));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(planning.getCT_LastEventAt()).isNull();
		assertThat(issues()).isEqualTo(1);
		assertThat(issueSummary()).contains(KEY_1);
	}

	/** A result of a stop of ours that Connect-Transport reports, but that has no planning: the dispatcher is told (the notifier writes the AD_Issue too). */
	@Test
	public void ownKeyWithoutPlanning_notifiesImportError()
	{
		applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

		verify(notifier).notifyImportError(ArgumentMatchers.contains(KEY_1));
		verify(notifier).notifyImportError(ArgumentMatchers.contains("no delivery planning"));
		assertThat(issues()).as("the notifier writes the issue, not the applier").isZero();
	}

	@Test
	public void foreignKey_noNotice()
	{
		sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(finished("351-70001-7700001", "Z", "29999", 1796200000000L));
		applier.apply(cancelled("351-70001-7700001", "Z", "1210", 1796200000001L));
		applier.apply(tourCancelled("351-70001-7700001", "Z"));
		applier.apply(assigned("351-70001-7700001", "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
		applier.apply(finished("9100001-10000001", "A", "29999", 1796200000002L));

		Mockito.verifyZeroInteractions(notifier);
		assertThat(issues()).isZero();
	}

	@Test
	public void foreignOrDepotKey_ignored()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(finished("351-70001-7700001", "Z", "29999", 1796200000000L));
		applier.apply(finished("9100001-10000001", "A", "29999", 1796200000001L));
		applier.apply(cancelled("351-70001-7700001", "Z", "1210", 1796200000002L));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(issues()).isZero();
	}

	@Test
	public void unknownEventTypes_areIgnored()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

		applier.apply(event("something_new", KEY_1, "Z", "29999", 1796153130890L));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(planning.getCT_LastEventAt()).isNull();
		assertThat(issues()).isZero();
	}

	/** CTRunLock: every writer of the run's plannings takes the lock of the run first (the send, the nightly re-entry, the re-entry service). */
	@Test
	public void apply_locksTheRunOfTheStop_beforeWriting()
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		final I_M_Tour_Instance run = newInstance(I_M_Tour_Instance.class);
		run.setM_Tour_ID(tour.getM_Tour_ID());
		run.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE));
		saveRecord(run);
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
		final boolean[] wasWrittenAtLockTime = { false };
		Mockito.doAnswer(invocation -> {
			refresh(planning);
			wasWrittenAtLockTime[0] |= planning.getCT_LastEventAt() != null;
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

		applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

		verify(runLock).lockById(TourInstanceId.ofRepoId(run.getM_Tour_Instance_ID()));
		assertThat(wasWrittenAtLockTime[0]).as("the run is locked before the planning is written").isFalse();
		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
	}

	/** The events before a failing one stay applied (and are not applied again by the retry): their re-entries must be announced anyway. */
	@Test
	public void batchFailingPartWay_stillAnnouncesTheReEntriesAlreadyDone()
	{
		sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_P);
		Mockito.doThrow(new IllegalStateException("boom")).when(planningRepository).getByStopKey(any(), eq(KEY_2));

		assertThatThrownBy(() -> applier.applyAll(ImmutableList.of(cancelled(KEY_1, "Z", "1210", T_CANCELLED), cancelled(KEY_2, "Z", "1210", T_CANCELLED))))
				.hasRootCauseInstanceOf(IllegalStateException.class)
				.hasRootCauseMessage("boom");

		verify(notifier).notifyNotDelivered(ImmutableList.of("SO-1: 1210 Abbruch (roter Stopp): Geopunkt falsch"));
	}

	@Test
	public void batchFailingPartWay_aFailingNotification_doesNotHideTheOriginalError()
	{
		sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_P);
		Mockito.doThrow(new IllegalStateException("boom")).when(planningRepository).getByStopKey(any(), eq(KEY_2));
		Mockito.doThrow(new IllegalArgumentException("notify failed")).when(notifier).notifyNotDelivered(any());

		assertThatThrownBy(() -> applier.applyAll(ImmutableList.of(cancelled(KEY_1, "Z", "1210", T_CANCELLED), cancelled(KEY_2, "Z", "1210", T_CANCELLED))))
				.hasRootCauseInstanceOf(IllegalStateException.class)
				.hasRootCauseMessage("boom");
	}

	@Nested
	public class OrderFinishedRules
	{
		@Test
		public void orderFinished_matchesTheKeyCaseInsensitive_neverByTourRef()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(JsonCTEvent.builder()
					.eventType("order_finished").eventTimestamp(T_FINISHED).orderKey(KEY_1.toLowerCase()).side("Z").resultCode("202")
					.tourRef("2026-12-01-Tour-21") // a tour name of the carrier: never used to find the stop
					.build());

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(planning.getCT_ResultCode()).isEqualTo(202);
		}

		@Test
		public void orderFinished_planningOfAnotherRunDate_isNotTheStop()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
			planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
			saveRecord(planning);

			applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			verify(notifier).notifyImportError(ArgumentMatchers.contains(KEY_1)); // an own key without a planning of its run
			assertThat(issues()).as("the notifier writes the issue, not the applier").isZero();
		}

		@Test
		public void orderFinished_unknownCode_isAppliedByEventType()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(finished(KEY_1, "Z", "77777", T_FINISHED));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(planning.getCT_ResultCode()).isEqualTo(77777);
			assertThat(issues()).as("a code that is not in the table is a trace for support").isEqualTo(1);
		}

		@Test
		public void orderFinished_withARedCode_isNotAppliedAndReported()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(finished(KEY_1, "Z", "1210", T_FINISHED));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(planning.getCT_LastEventAt()).isNull();
			assertThat(issues()).isEqualTo(1);
		}

		/** Code 100 is the pickup at the depot; the row is the delivery leg (Z_) of a delivery stop. */
		@Test
		public void orderFinished_pickupCodeOnTheDeliveryRow_notAppliedAndReported()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(finished(KEY_1, "Z", "100", T_FINISHED));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(issues()).isEqualTo(1);
		}

		/** The pickup at the depot is the other leg of a delivery stop: it is not the result of the delivery. */
		@Test
		public void orderFinished_ofTheDepotLeg_isNotTheDelivery()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(finished(KEY_1, "A", "100", T_FINISHED));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(planning.getCT_LastEventAt()).isNull();
			assertThat(issues()).isZero();
		}
	}

	@Nested
	public class OrderCancelledRules
	{
		@Test
		public void orderCancelled_aRedDepotLeg_cancelsTheStop()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(cancelled(KEY_1, "A", "1198", T_CANCELLED));

			refresh(planning);
			assertThat(planning.getCT_StopKey()).isNull();
			assertThat(planning.getCT_ResultCode()).isEqualTo(1198);
		}

		@Test
		public void orderCancelled_withAGreenCode_isNotAppliedAndReported()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(cancelled(KEY_1, "Z", "202", T_CANCELLED));

			refresh(planning);
			assertThat(planning.getCT_StopKey()).isEqualTo(KEY_1);
			assertThat(issues()).isEqualTo(1);
			verify(reEntryService, Mockito.never()).reset(any(), any());
		}

		/** AC23 / AC37: a delivered stop never re-enters, also not on a newer red result of the same stop. */
		@Test
		public void orderCancelled_afterDelivered_doesNotReEnter()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, schedule(LOCATION_1, true), X_M_Delivery_Planning.CT_STATUS_P);
			applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

			applier.apply(cancelled(KEY_1, "Z", "1210", T_FINISHED + 1));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(planning.getCT_StopKey()).isEqualTo(KEY_1);
			assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
			verify(reEntryService, Mockito.never()).reset(any(), any());
			verify(notifier, Mockito.never()).notifyNotDelivered(any());
			assertThat(issues()).as("the odd event is reported").isEqualTo(1);
		}

		@Test
		public void orderCancelled_reEnteredOrderIsAnnounced_withCodeAndText()
		{
			sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-4711"), X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			verify(notifier).notifyNotDelivered(ImmutableList.of("SO-4711: 1210 Abbruch (roter Stopp): Geopunkt falsch"));
		}
	}

	@Nested
	public class DuplicateRules
	{
		@Test
		public void duplicateOrderFinished_isANoOp()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_P);
			applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));
			Mockito.clearInvocations(planningRepository);

			applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

			verify(planningRepository, Mockito.never()).save(any());
			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(issues()).isZero();
		}

		/** After the first call the planning left the run (no stop key): the same file again must neither change anything nor raise an issue. */
		@Test
		public void duplicateOrderCancelled_isANoOpAndSilent()
		{
			final I_M_ShipmentSchedule schedule = schedule(LOCATION_1, true);
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, schedule, X_M_Delivery_Planning.CT_STATUS_P);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			Mockito.clearInvocations(planningRepository, reEntryService);
			// the order was meanwhile locked again by something else: a duplicate must not release it again
			schedule.setIsCT_Locked(true);
			saveRecord(schedule);

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			verify(reEntryService, Mockito.never()).reset(any(), any());
			verify(planningRepository, Mockito.never()).save(any());
			refresh(schedule);
			assertThat(schedule.isCT_Locked()).isTrue();
			refresh(planning);
			assertThat(planning.getCT_StopKey()).isNull();
			assertThat(issues()).isZero();
		}

		@Test
		public void duplicateOrderCancelled_ofAnotherStopWithoutPlanning_isStillNotified()
		{
			sentPlanning(KEY_1, schedule(LOCATION_1, true), X_M_Delivery_Planning.CT_STATUS_P);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			applier.apply(cancelled(KEY_2, "Z", "1210", T_CANCELLED));

			verify(notifier).notifyImportError(ArgumentMatchers.contains(KEY_2));
			assertThat(issues()).as("the notifier writes the issue, not the applier").isZero();
		}

		/** The next send keys the planning for another run (new key, run date, no re-entry mark); a late copy of the old cancel must not raise an issue. */
		@Test
		public void duplicateOrderCancelled_afterTheNextSendKeyedThePlanningAgain_isStillSilent()
		{
			final I_M_ShipmentSchedule schedule = schedule(LOCATION_1, true);
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, schedule, X_M_Delivery_Planning.CT_STATUS_P);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			refresh(planning);
			planning.setCT_StopKey("20261202-N-" + LOCATION_1 + "-D-0-12345");
			planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
			planning.setCT_ReEntryFromRunDate(null);
			planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
			saveRecord(planning);
			Mockito.clearInvocations(planningRepository, reEntryService, notifier);

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			assertThat(issues()).isZero();
			verify(reEntryService, Mockito.never()).reset(any(), any());
			verify(planningRepository, Mockito.never()).save(any());
			verify(notifier, Mockito.never()).notifyNotDelivered(any());
		}
	}

	// ------------------------------------------------------------------ late changes and import errors (R9)

	@Nested
	public class LateChangeRules
	{
		@Test
		public void repointAfterPickingStarted_notifies()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			pickingStarted(planning);

			applier.apply(assigned(KEY_1, "Z", 2, TOUR_B, "09:10", "09:15", "", T_ASSIGNED + 1000));

			verify(notifier).notifyAfterPickingStarted("SO-1", CTLateChange.REPOINTED, TOUR_B);
		}

		@Test
		public void repointBeforePickingStarted_noNotice_andFirstAssignmentAfterPickingStarted_isNoMove()
		{
			runInstance();
			final I_M_Delivery_Planning moved = sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			applier.apply(assigned(KEY_1, "Z", 2, TOUR_B, "09:10", "09:15", "", T_ASSIGNED + 1000));
			final I_M_Delivery_Planning first = sentPlanning(KEY_2, scheduleOfOrder(LOCATION_2, "SO-2"), X_M_Delivery_Planning.CT_STATUS_O);
			pickingStarted(first);

			applier.apply(assigned(KEY_2, "Z", 7, TOUR_A, "17:40", "17:45", "", T_ASSIGNED));

			verify(notifier, never()).notifyAfterPickingStarted(any(), any(), any());
			refresh(moved);
			assertThat(moved.getCT_StopSeqNo()).isEqualTo(2);
		}

		@Test
		public void sameTourAssignedAgainAfterPickingStarted_noNotice()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			pickingStarted(planning);

			applier.apply(assigned(KEY_1, "Z", 6, TOUR_A, "17:30", "17:35", "", T_ASSIGNED + 1000));

			verify(notifier, never()).notifyAfterPickingStarted(any(), any(), any());
		}

		@Test
		public void cancelAfterPickingStarted_notifies()
		{
			pickingStarted(sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_P));

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			verify(notifier).notifyAfterPickingStarted(ArgumentMatchers.eq("SO-1"), ArgumentMatchers.eq(CTLateChange.CANCELLED), ArgumentMatchers.contains("1210"));
		}

		@Test
		public void tourCancelAfterPickingStarted_notifiesOncePerOrder()
		{
			final I_M_ShipmentSchedule schedule = scheduleOfOrder(LOCATION_1, "SO-1");
			pickingStarted(sentPlanning(KEY_1, schedule, X_M_Delivery_Planning.CT_STATUS_P));
			pickingStarted(sentPlanning(KEY_1, schedule, X_M_Delivery_Planning.CT_STATUS_P));

			applier.apply(tourCancelled(KEY_1, "Z"));

			verify(notifier, times(1)).notifyAfterPickingStarted(ArgumentMatchers.eq("SO-1"), ArgumentMatchers.eq(CTLateChange.CANCELLED), any());
		}

		/** The picking check is one batch query for all plannings of the stop, not one per planning. */
		@Test
		public void cancelOfAStopWithManyPlannings_checksPickingInOneQuery()
		{
			pickingStarted(sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_P));
			sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-2"), X_M_Delivery_Planning.CT_STATUS_P);
			sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-3"), X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			verify(pickingStartedChecker, times(1)).getScheduleIdsInPicking(any());
			verify(notifier, times(1)).notifyAfterPickingStarted(any(), any(), any());
			verify(notifier).notifyAfterPickingStarted(ArgumentMatchers.eq("SO-1"), ArgumentMatchers.eq(CTLateChange.CANCELLED), any());
		}

		@Test
		public void cancelBeforePickingStarted_noPickingNotice()
		{
			sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_P);

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			verify(notifier, never()).notifyAfterPickingStarted(any(), any(), any());
			verify(notifier).notifyNotDelivered(any());
		}

		/** A delivered stop is not cancelled: nothing changes for the order, so there is nothing to tell about picking. */
		@Test
		public void cancelOfADeliveredStop_afterPickingStarted_noPickingNotice()
		{
			pickingStarted(sentPlanning(KEY_1, scheduleOfOrder(LOCATION_1, "SO-1"), X_M_Delivery_Planning.CT_STATUS_D));

			applier.apply(tourCancelled(KEY_1, "Z"));

			verify(notifier, never()).notifyAfterPickingStarted(any(), any(), any());
		}

		@Test
		public void tourFinishedWithoutPlanning_notifiesImportError()
		{
			runInstance();

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03"));

			verify(notifier).notifyImportError(ArgumentMatchers.contains(KEY_1));
		}

		/**
		 * A key metasfresh issued (it is in the snapshot of a send) whose planning was re-entered by a cancel is known but no longer planned:
		 * whatever Connect-Transport sends for it later, whatever its time, is an AD_Issue only.
		 */
		@Test
		public void staleTourAssignedAfterACancel_isAnIssueOnly_noNotice()
		{
			runInstance();
			final I_M_Delivery_Planning planning = issuedPlanning(KEY_1, LOCATION_1);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			assertThat(reload(planning).getCT_StopKey()).as("the cancel cleared the key").isNull();
			Mockito.clearInvocations(notifier);

			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

			assertNoNoticeButOneIssue("no delivery planning");
		}

		@Test
		public void tourFinishedAfterTheCancel_isAnIssueOnly_noNotice()
		{
			runInstance();
			issuedPlanning(KEY_1, LOCATION_1);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			Mockito.clearInvocations(notifier);

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03", T_CANCELLED + 3_600_000L)); // the tour ends after its stop was cancelled

			assertNoNoticeButOneIssue(KEY_1);
		}

		@Test
		public void tourCancelledAfterTheStopCancel_isAnIssueOnly_noNotice()
		{
			issuedPlanning(KEY_1, LOCATION_1);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			Mockito.clearInvocations(notifier);

			applier.apply(event("tour_cancelled", KEY_1, "Z", "1098", T_CANCELLED + 3_600_000L));

			assertNoNoticeButOneIssue(KEY_1);
		}

		@Test
		public void tourAssignedAgainAfterTheCancel_withALaterTime_isAnIssueOnly_noNotice()
		{
			runInstance();
			issuedPlanning(KEY_1, LOCATION_1);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			Mockito.clearInvocations(notifier);

			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_CANCELLED + 3_600_000L)); // the re-optimised tour still lists the stop

			assertNoNoticeButOneIssue(KEY_1);
		}

		/** The planning was keyed for another run by a later send: the old key is known, an event for it is an issue only. */
		@Test
		public void eventOfTheOldKey_afterTheNextSendKeyedThePlanningAgain_isAnIssueOnly_noNotice()
		{
			runInstance();
			final I_M_Delivery_Planning planning = issuedPlanning(KEY_1, LOCATION_1);
			planning.setCT_StopKey("20261202-N-" + LOCATION_1 + "-D-0-12345");
			planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
			saveRecord(planning);

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03", T_CANCELLED + 3_600_000L));

			assertNoNoticeButOneIssue(KEY_1);
		}

		@Test
		public void orderFinishedOfAKnownButUnplannedKey_isAnIssueOnly_noNotice()
		{
			issuedPlanning(KEY_1, LOCATION_1);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			Mockito.clearInvocations(notifier);

			applier.apply(finished(KEY_1, "Z", "29999", T_FINISHED));

			assertNoNoticeButOneIssue(KEY_1);
		}

		/** Only a key metasfresh never issued is an import error: the issued ones are of another address / run / tour type. */
		@Test
		public void keyNeverIssued_isNotified_evenIfOtherKeysWereIssued()
		{
			issuedPlanning(KEY_2, LOCATION_2); // another address, same run
			issuedPlanning("20261130-N-" + LOCATION_1 + "-D-0-12345", LOCATION_1); // same address, another run
			issuedPlanning("20261201-T-" + LOCATION_1 + "-D-0-12345", LOCATION_1); // same address and run, the other tour type

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03", T_CANCELLED + 3_600_000L));

			verify(notifier).notifyImportError(ArgumentMatchers.contains(KEY_1));
			assertThat(issues()).isZero();
		}

		/**
		 * The delivery address changed after the send: the next send keyed the planning at the new address. An event for the old key, which metasfresh
		 * really issued, is an issue only: the key is looked up as it was issued, not by the current address of the order.
		 */
		@Test
		public void eventOfTheOldKey_afterTheDeliveryAddressChanged_isAnIssueOnly_noNotice()
		{
			runInstance();
			final I_M_Delivery_Planning planning = issuedPlanning(KEY_1, LOCATION_1);
			final I_M_ShipmentSchedule schedule = load(planning.getM_ShipmentSchedule_ID(), I_M_ShipmentSchedule.class);
			schedule.setC_BPartner_Override_ID(1000001);
			schedule.setC_BP_Location_Override_ID(LOCATION_2);
			saveRecord(schedule);
			planning.setCT_StopKey(KEY_2); // the next send keyed it at the new address
			saveRecord(planning);
			issuedInSend(planning, KEY_2);

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03", T_CANCELLED + 3_600_000L));

			assertNoNoticeButOneIssue(KEY_1);
		}

		/** Events carry the key in any case. */
		@Test
		public void issuedKey_isFoundCaseInsensitive()
		{
			issuedPlanning(KEY_1.toLowerCase(), LOCATION_1);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			Mockito.clearInvocations(notifier);

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03", T_CANCELLED + 3_600_000L));

			assertNoNoticeButOneIssue(KEY_1);
		}

		/**
		 * A very late copy of an old cancel: the planning was re-entered and has since had newer events, so the cancel finds no planning under its key.
		 * It is an AD_Issue only, never a notice to the dispatcher.
		 */
		@Test
		public void veryLateCopyOfAnOldCancel_isAnIssueOnly_noNotice()
		{
			final I_M_Delivery_Planning planning = issuedPlanning(KEY_1, LOCATION_1);
			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));
			refresh(planning);
			planning.setCT_LastEventAt(new Timestamp(T_CANCELLED + 86_400_000L)); // a newer event of the next run
			planning.setCT_ResultCode(0);
			saveRecord(planning);
			Mockito.clearInvocations(notifier);

			applier.apply(cancelled(KEY_1, "Z", "1210", T_CANCELLED));

			assertNoNoticeButOneIssue(KEY_1);
		}

		private void assertNoNoticeButOneIssue(final String expectedInSummary)
		{
			Mockito.verifyZeroInteractions(notifier);
			assertThat(issues()).isEqualTo(1);
			assertThat(issueSummary()).contains(expectedInSummary);
		}
	}

	// ------------------------------------------------------------------ tour_assigned / tour_finished (spec 1.9)

	@Nested
	public class TourAssignedRules
	{
		/** Fixture {@code tour_assigned}: the stops with NR, ETAs (HH:mm), driver and the tour reference; {@code TOUR_START} is empty (the tour has not started). */
		@Test
		public void tourAssigned_ctTourPositionsDriverEta()
		{
			final I_M_Tour_Instance runInstance = runInstance();
			final I_M_Delivery_Planning first = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			final I_M_Delivery_Planning second = sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_O);
			SystemTime.setFixedTimeSource(RECEIVED_AT.atZone(SystemTime.zoneId()));

			applier.applyAll(ImmutableList.of(
					assigned(KEY_1, "A", 2, TOUR_A, "16:05", "16:05", "", T_ASSIGNED),
					assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED),
					assigned(KEY_2, "Z", 6, TOUR_A, "17:40", "17:45", "", T_ASSIGNED)));

			final List<I_CT_Tour> tours = ctTours();
			assertThat(tours).hasSize(1);
			final I_CT_Tour tour = tours.get(0);
			assertThat(tour.getM_Tour_Instance_ID()).isEqualTo(runInstance.getM_Tour_Instance_ID());
			assertThat(tour.getTourRef()).isEqualTo(TOUR_A);
			assertThat(tour.getDriverName()).isEqualTo("driver.one");
			assertThat(tour.getDriverEMail()).isEqualTo("driver.one@example.com");
			assertThat(tour.isFinished()).isFalse();
			assertThat(tour.isActive()).isTrue();
			assertThat(tour.getTourStart()).as("an unstarted tour has no start").isNull();
			refresh(first);
			refresh(second);
			assertThat(first.getCT_Tour_ID()).isEqualTo(tour.getCT_Tour_ID());
			assertThat(first.getCT_StopSeqNo()).isEqualTo(5);
			assertThat(first.getCT_ETA_Arrived()).isEqualTo(local("2026-12-01T17:28:00"));
			assertThat(first.getCT_ETA_Done()).isEqualTo(local("2026-12-01T17:33:00"));
			assertThat(first.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(first.getCT_AssignedReceivedAt()).isEqualTo(Timestamp.from(RECEIVED_AT));
			assertThat(first.getCT_LastEventAt()).isEqualTo(new Timestamp(T_ASSIGNED));
			assertThat(first.getCT_StopKey()).as("the key stays").isEqualTo(KEY_1);
			assertThat(second.getCT_Tour_ID()).isEqualTo(tour.getCT_Tour_ID());
			assertThat(second.getCT_StopSeqNo()).isEqualTo(6);
			assertThat(issues()).as("the pickup row of the stop is the other leg: no issue, no position").isZero();
		}

		/** Should Connect-Transport ever send a start with the assignment, it is taken. */
		@Test
		public void tourAssigned_withAStart_takesIt()
		{
			runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);

			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "2026-12-01 16:00:00", T_ASSIGNED));

			assertThat(ctTours().get(0).getTourStart()).as("local time without zone: the org zone applies").isEqualTo(local("2026-12-01T16:00:00"));
		}

		@Test
		public void tourAssigned_blankDriver_keepsTheStoredOne()
		{
			runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

			applier.apply(assignedBy("", "", KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", T_ASSIGNED + 1000));

			assertThat(ctTours()).hasSize(1);
			assertThat(ctTours().get(0).getDriverName()).isEqualTo("driver.one");
			assertThat(ctTours().get(0).getDriverEMail()).isEqualTo("driver.one@example.com");
		}

		@Test
		public void newerTourAssigned_repointsStop_oldTourDeactivated()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			refresh(planning);
			final int oldTourId = planning.getCT_Tour_ID();

			applier.apply(assigned(KEY_1, "Z", 2, TOUR_B, "09:10", "09:15", "", T_ASSIGNED + 1000));

			refresh(planning);
			assertThat(planning.getCT_Tour_ID()).isNotEqualTo(oldTourId);
			assertThat(planning.getCT_StopSeqNo()).isEqualTo(2);
			assertThat(planning.getCT_LastEventAt()).isEqualTo(new Timestamp(T_ASSIGNED + 1000));
			final I_CT_Tour oldTour = load(oldTourId, I_CT_Tour.class);
			assertThat(oldTour.getTourRef()).isEqualTo(TOUR_A);
			assertThat(oldTour.isActive()).as("the tour lost its last stop").isFalse();
			final I_CT_Tour newTour = load(planning.getCT_Tour_ID(), I_CT_Tour.class);
			assertThat(newTour.getTourRef()).isEqualTo(TOUR_B);
			assertThat(newTour.isActive()).isTrue();
		}

		@Test
		public void newerTourAssigned_oldTourWithOtherStops_staysActive()
		{
			runInstance();
			final I_M_Delivery_Planning moved = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			final I_M_Delivery_Planning stays = sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_O);
			applier.applyAll(ImmutableList.of(
					assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED),
					assigned(KEY_2, "Z", 6, TOUR_A, "17:40", "17:45", "", T_ASSIGNED)));
			refresh(stays);
			final int oldTourId = stays.getCT_Tour_ID();

			applier.apply(assigned(KEY_1, "Z", 2, TOUR_B, "09:10", "09:15", "", T_ASSIGNED + 1000));

			refresh(moved);
			refresh(stays);
			assertThat(moved.getCT_Tour_ID()).isNotEqualTo(oldTourId);
			assertThat(stays.getCT_Tour_ID()).isEqualTo(oldTourId);
			assertThat(load(oldTourId, I_CT_Tour.class).isActive()).isTrue();
		}

		@Test
		public void olderTourAssigned_isIgnored()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			refresh(planning);
			final String stateAfterNewest = tourState(planning);

			applier.apply(assigned(KEY_1, "Z", 2, TOUR_B, "09:10", "09:15", "", T_ASSIGNED - 1));

			refresh(planning);
			assertThat(tourState(planning)).isEqualTo(stateAfterNewest);
			assertThat(ctTours()).extracting(I_CT_Tour::getTourRef).containsExactly(TOUR_A);
			assertThat(issues()).isZero();
		}

		/** A stop that CT reported delivered is not touched by a later-arriving (newer) tour assignment. */
		@Test
		public void tourAssigned_ofADeliveredStop_isUntouched()
		{
			runInstance();
			final I_M_Delivery_Planning delivered = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_D);
			delivered.setCT_LastEventAt(new Timestamp(T_ASSIGNED - 1)); // delivered BEFORE this assignment: only the status rule spares it
			saveRecord(delivered);

			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

			refresh(delivered);
			assertThat(delivered.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(delivered.getCT_Tour_ID()).isZero();
			assertThat(delivered.getCT_LastEventAt()).isEqualTo(new Timestamp(T_ASSIGNED - 1));
			assertThat(ctTours()).isEmpty();
		}

		@Test
		public void tourAssignedWithoutTourRef_skippedAndReported()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);

			applier.apply(assigned(KEY_1, "Z", 5, "", "17:28", "17:33", "", T_ASSIGNED));

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_O);
			assertThat(planning.getCT_Tour_ID()).isZero();
			assertThat(planning.getCT_LastEventAt()).isNull();
			assertThat(ctTours()).isEmpty();
			assertThat(issues()).isEqualTo(1);
			assertThat(issueSummary()).contains("TOUR_REF").contains(KEY_1);
		}

		@Test
		public void tourAssigned_ownKeyWithoutPlanning_notifiesImportError()
		{
			runInstance();

			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

			assertThat(ctTours()).isEmpty();
			verify(notifier).notifyImportError(ArgumentMatchers.contains(KEY_1));
			verify(notifier).notifyImportError(ArgumentMatchers.contains("no delivery planning"));
			assertThat(issues()).as("the notifier writes the issue, not the applier").isZero();
		}

		/**
		 * ETAs are HH:mm without a date: a night tour starts in the evening of the run date, a time earlier than the one before it (along NR) is on the
		 * next day. The ETAs are local times of the org.
		 */
		@Test
		public void tourAssigned_crossingMidnight_etasRollToTheNextDay()
		{
			runInstance();
			final I_M_Delivery_Planning beforeMidnight = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			final I_M_Delivery_Planning afterMidnight = sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_O);

			applier.applyAll(ImmutableList.of(
					assigned(KEY_1, "A", 2, TOUR_A, "22:40", "22:45", "", T_ASSIGNED),
					assigned(KEY_1, "Z", 3, TOUR_A, "23:40", "23:50", "", T_ASSIGNED),
					assigned(KEY_2, "A", 4, TOUR_A, "23:55", "23:58", "", T_ASSIGNED),
					assigned(KEY_2, "Z", 5, TOUR_A, "00:20", "00:25", "", T_ASSIGNED)));

			refresh(beforeMidnight);
			refresh(afterMidnight);
			assertThat(beforeMidnight.getCT_ETA_Arrived()).isEqualTo(local("2026-12-01T23:40:00"));
			assertThat(beforeMidnight.getCT_ETA_Done()).isEqualTo(local("2026-12-01T23:50:00"));
			assertThat(afterMidnight.getCT_ETA_Arrived()).isEqualTo(local("2026-12-02T00:20:00"));
			assertThat(afterMidnight.getCT_ETA_Done()).isEqualTo(local("2026-12-02T00:25:00"));
			assertThat(issues()).isZero();
		}

		/** The pickup row of a stop is part of the drive: its time moves the clock, so the first customer row after midnight is on the next day. */
		@Test
		public void tourAssigned_theOtherLegAdvancesTheClock()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);

			applier.applyAll(ImmutableList.of(
					assigned(KEY_1, "A", 2, TOUR_A, "23:30", "23:35", "", T_ASSIGNED),
					assigned(KEY_1, "Z", 3, TOUR_A, "00:10", "00:15", "", T_ASSIGNED)));

			refresh(planning);
			assertThat(planning.getCT_ETA_Arrived()).isEqualTo(local("2026-12-02T00:10:00"));
		}

		/** A day tour departs on the delivery date of its stops (here Monday after a Friday run), not on the run date. */
		@Test
		public void tourAssigned_dayTourOfAFridayRun_etasOnTheDeliveryDate()
		{
			assertThat(FRIDAY_RUN.getDayOfWeek()).isEqualTo(DayOfWeek.FRIDAY);
			assertThat(FRIDAY_RUN.plusDays(3).getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
			runInstance(CTTourType.DAY, FRIDAY_RUN);
			final I_M_Delivery_Planning planning = sentPlanning(DAY_KEY, schedule(LOCATION_1, true), X_M_Delivery_Planning.CT_STATUS_O, CTTourType.DAY, FRIDAY_RUN, FRIDAY_RUN.plusDays(3));

			applier.applyAll(ImmutableList.of(
					assigned(DAY_KEY, "A", 2, TOUR_A, "08:05", "08:10", "", T_ASSIGNED),
					assigned(DAY_KEY, "Z", 3, TOUR_A, "09:10", "09:15", "", T_ASSIGNED)));

			refresh(planning);
			assertThat(planning.getCT_ETA_Arrived()).isEqualTo(local("2027-01-18T09:10:00"));
			assertThat(planning.getCT_ETA_Done()).isEqualTo(local("2027-01-18T09:15:00"));
		}

		/** A night tour departs in the evening of the run date, also when the run is on a Friday and the delivery date is Monday. */
		@Test
		public void tourAssigned_nightTourOfAFridayRun_etasOnTheRunDate()
		{
			runInstance(CTTourType.NIGHT, FRIDAY_RUN);
			final I_M_Delivery_Planning planning = sentPlanning(NIGHT_FRIDAY_KEY, schedule(LOCATION_1, true), X_M_Delivery_Planning.CT_STATUS_O, CTTourType.NIGHT, FRIDAY_RUN, FRIDAY_RUN.plusDays(3));

			applier.apply(assigned(NIGHT_FRIDAY_KEY, "Z", 3, TOUR_A, "23:10", "23:15", "", T_ASSIGNED));

			refresh(planning);
			assertThat(planning.getCT_ETA_Arrived()).isEqualTo(local("2027-01-15T23:10:00"));
		}

		/** The same file again (a failed delete): nothing is written, in particular not the time the assignment was received. */
		@Test
		public void duplicateTourAssigned_isANoOp()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			final ImmutableList<JsonCTEvent> file = ImmutableList.of(
					assigned(KEY_1, "A", 2, TOUR_A, "16:05", "16:05", "", T_ASSIGNED),
					assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			SystemTime.setFixedTimeSource(RECEIVED_AT.atZone(SystemTime.zoneId()));
			applier.applyAll(file);
			refresh(planning);
			final String stateOnce = tourState(planning);
			final I_CT_Tour tourOnce = ctTours().get(0);
			Mockito.clearInvocations(planningRepository);

			SystemTime.setFixedTimeSource(RECEIVED_AT.plusSeconds(600).atZone(SystemTime.zoneId()));
			applier.applyAll(file);

			refresh(planning);
			assertThat(tourState(planning)).isEqualTo(stateOnce);
			assertThat(planning.getCT_AssignedReceivedAt()).isEqualTo(Timestamp.from(RECEIVED_AT));
			verify(planningRepository, never()).save(any());
			assertThat(ctTours()).hasSize(1);
			assertThat(ctTours().get(0).getCT_Tour_ID()).isEqualTo(tourOnce.getCT_Tour_ID());
			assertThat(issues()).isZero();
		}

		/** CTRunLock: the run is locked before anything of the assignment is written. */
		@Test
		public void tourAssigned_locksTheRunOfTheStop_beforeWriting()
		{
			final I_M_Tour_Instance run = runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			final boolean[] wasWrittenAtLockTime = { false };
			Mockito.doAnswer(invocation -> {
				refresh(planning);
				wasWrittenAtLockTime[0] |= planning.getCT_Tour_ID() > 0 || !ctTours().isEmpty();
				return invocation.callRealMethod();
			}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

			verify(runLock).lockById(TourInstanceId.ofRepoId(run.getM_Tour_Instance_ID()));
			assertThat(wasWrittenAtLockTime[0]).as("the run is locked before the tour and the planning are written").isFalse();
			refresh(planning);
			assertThat(planning.getCT_Tour_ID()).isPositive();
		}
	}

	@Nested
	public class TourFinishedRules
	{
		/** The 1.9 example: the finish carries the actual start, and another tour name than the assignment. */
		@Test
		public void tourFinished_marksTourOnly_andTakesTheStart()
		{
			runInstance();
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			refresh(planning);
			final String stopBefore = tourState(planning);

			// the tour name of the finish event is not the one of the assignment (spec 1.9): the tour is found by its stop
			applier.applyAll(ImmutableList.of(
					finishedTour(KEY_1, "A", "2026-12-01 18:33:03"),
					finishedTour(KEY_1, "Z", "2026-12-01 18:33:03")));

			assertThat(ctTours()).hasSize(1);
			assertThat(ctTours().get(0).isFinished()).isTrue();
			assertThat(ctTours().get(0).getTourStart()).isEqualTo(local("2026-12-01T18:33:03"));
			assertThat(ctTours().get(0).getTourRef()).as("the name of the assignment stays").isEqualTo(TOUR_A);
			refresh(planning);
			assertThat(tourState(planning)).as("no stop change").isEqualTo(stopBefore);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(planning.getCT_LastEventAt()).isEqualTo(new Timestamp(T_ASSIGNED));
			assertThat(issues()).isZero();
		}

		/** A finish without start does not erase a start the tour already has. */
		@Test
		public void tourFinished_withoutStart_keepsTheStoredStart()
		{
			runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "2026-12-01 16:00:00", T_ASSIGNED));

			applier.apply(finishedTour(KEY_1, "Z", ""));

			assertThat(ctTours().get(0).isFinished()).isTrue();
			assertThat(ctTours().get(0).getTourStart()).isEqualTo(local("2026-12-01T16:00:00"));
		}

		/** A tour assigned through a tour offer has no {@code tour_assigned} (spec 1.9): its finish is reported once, not once per row. */
		@Test
		public void tourFinished_ofStopsOnNoTour_isReportedOncePerTour()
		{
			runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_O);

			applier.applyAll(ImmutableList.of(
					finishedTour(KEY_1, "A", "2026-12-01 18:33:03"), finishedTour(KEY_1, "Z", "2026-12-01 18:33:03"),
					finishedTour(KEY_2, "A", "2026-12-01 18:33:03"), finishedTour(KEY_2, "Z", "2026-12-01 18:33:03")));

			assertThat(ctTours()).isEmpty();
			assertThat(issues()).isEqualTo(1);
			assertThat(issueSummary()).contains(KEY_1).contains("no tour").contains(TOUR_FINISHED_NAME);
		}

		/** An unreadable start is reported once per tour (like the one of {@code tour_assigned}); the tour is finished anyway. */
		@Test
		public void tourFinished_withAnUnreadableStart_isReportedOncePerTour()
		{
			runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			sentPlanning(KEY_2, LOCATION_2, X_M_Delivery_Planning.CT_STATUS_O);
			applier.applyAll(ImmutableList.of(
					assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED),
					assigned(KEY_2, "Z", 6, TOUR_A, "17:40", "17:45", "", T_ASSIGNED)));

			applier.applyAll(ImmutableList.of(finishedTour(KEY_1, "Z", "yesterday 6pm"), finishedTour(KEY_2, "Z", "yesterday 6pm")));

			assertThat(ctTours().get(0).isFinished()).isTrue();
			assertThat(ctTours().get(0).getTourStart()).isNull();
			assertThat(issues()).isEqualTo(1);
			assertThat(issueSummary()).contains("TOUR_START").contains("yesterday 6pm");
		}

		/** Only the row of the customer side counts: the pickup row of a delivery stop is the other leg (its start would be the same, a report would be doubled). */
		@Test
		public void tourFinished_onTheOtherLeg_isNotApplied()
		{
			runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));

			applier.apply(finishedTour(KEY_1, "A", "2026-12-01 18:33:03"));

			assertThat(ctTours().get(0).isFinished()).isFalse();
			assertThat(ctTours().get(0).getTourStart()).isNull();
			assertThat(issues()).isZero();
		}

		/** CTRunLock: the run is locked before the tour is changed. */
		@Test
		public void tourFinished_locksTheRunOfTheStop_beforeWriting()
		{
			final I_M_Tour_Instance run = runInstance();
			sentPlanning(KEY_1, LOCATION_1, X_M_Delivery_Planning.CT_STATUS_O);
			applier.apply(assigned(KEY_1, "Z", 5, TOUR_A, "17:28", "17:33", "", T_ASSIGNED));
			Mockito.clearInvocations(runLock);
			final boolean[] wasFinishedAtLockTime = { false };
			Mockito.doAnswer(invocation -> {
				refresh(ctTours().get(0));
				wasFinishedAtLockTime[0] |= ctTours().get(0).isFinished();
				return invocation.callRealMethod();
			}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

			applier.apply(finishedTour(KEY_1, "Z", "2026-12-01 18:33:03"));

			verify(runLock).lockById(TourInstanceId.ofRepoId(run.getM_Tour_Instance_ID()));
			assertThat(wasFinishedAtLockTime[0]).isFalse();
			assertThat(ctTours().get(0).isFinished()).isTrue();
		}
	}

	// ------------------------------------------------------------------ helpers

	/** A zone no dev box or CI runner runs in: a read of the JVM zone instead of the org zone fails everywhere. */
	private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
	private static final Instant RECEIVED_AT = Instant.parse("2026-12-01T10:00:00Z");
	private static final String TOUR_A = "2026_12_01_Nachttour";
	private static final String TOUR_B = "2026_12_01_Nachttour_2";
	private static final String TOUR_FINISHED_NAME = "2026-12-01-Tour-21";
	private static final long T_ASSIGNED = 1796136351971L;
	private static final long T_TOUR_FINISHED = 1796153130889L;
	private static final LocalDate FRIDAY_RUN = LocalDate.of(2027, 1, 15);
	private static final String DAY_KEY = "20270115-T-" + LOCATION_1 + "-D-0-12345";
	private static final String NIGHT_FRIDAY_KEY = "20270115-N-" + LOCATION_1 + "-D-0-12345";

	/** The night run of {@link #RUN_DATE}: its tour instance belongs to an org with a time zone different from UTC. */
	private static I_M_Tour_Instance runInstance()
	{
		return runInstance(CTTourType.NIGHT, RUN_DATE);
	}

	private static I_M_Tour_Instance runInstance(final CTTourType tourType, final LocalDate runDate)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName("Run tour " + tourType.getCode());
		tour.setTourType(tourType.getCode());
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(tourType, tour);
		final I_M_Tour_Instance instance = new CTTourInstanceRepository().getOrCreateByRun(runDate, tourType);
		instance.setAD_Org_ID(AdempiereTestHelper.createOrgWithTimeZone(ZONE).getRepoId());
		saveRecord(instance);
		return instance;
	}

	private static I_M_Delivery_Planning sentPlanning(
			final String key, final I_M_ShipmentSchedule schedule, final String status,
			final CTTourType tourType, final LocalDate runDate, final LocalDate deliveryDate)
	{
		final I_M_Delivery_Planning planning = sentPlanning(key, schedule, status);
		planning.setCT_TourType(tourType.getCode());
		planning.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(deliveryDate));
		saveRecord(planning);
		return planning;
	}

	private static JsonCTEvent assigned(
			final String key, final String side, final int position, final String tourRef,
			final String etaArrived, final String etaDone, final String tourStart, final long timestamp)
	{
		return JsonCTEvent.builder()
				.eventType("tour_assigned")
				.eventTimestamp(timestamp)
				.orderKey(key)
				.side(side)
				.stopPosition(position)
				.tourRef(tourRef)
				.driverName("driver.one")
				.driverEMail("driver.one@example.com")
				.tourStart(tourStart)
				.etaArrived(etaArrived)
				.etaDone(etaDone)
				.resultCode("3050")
				.resultText("")
				.pdfFileName("")
				.build();
	}

	private static JsonCTEvent assignedBy(
			final String driverName, final String driverEMail, final String key, final String side, final int position, final String tourRef,
			final String etaArrived, final String etaDone, final long timestamp)
	{
		return JsonCTEvent.builder()
				.eventType("tour_assigned").eventTimestamp(timestamp).orderKey(key).side(side).stopPosition(position).tourRef(tourRef)
				.driverName(driverName).driverEMail(driverEMail).tourStart("").etaArrived(etaArrived).etaDone(etaDone)
				.resultCode("3050").resultText("").pdfFileName("")
				.build();
	}

	/** {@code tour_finished} as in the 1.9 example: the name of the tour at the finish, the actual start. */
	private static JsonCTEvent finishedTour(final String key, final String side, final String tourStart)
	{
		return finishedTour(key, side, tourStart, T_TOUR_FINISHED);
	}

	private static JsonCTEvent finishedTour(final String key, final String side, final String tourStart, final long timestamp)
	{
		return JsonCTEvent.builder()
				.eventType("tour_finished").eventTimestamp(timestamp).orderKey(key).side(side).tourRef(TOUR_FINISHED_NAME).tourStart(tourStart)
				.resultCode("3099").etaArrived("").etaDone("").resultText("").pdfFileName("")
				.build();
	}

	private static Timestamp local(final String localDateTime)
	{
		return Timestamp.from(LocalDateTime.parse(localDateTime).atZone(ZONE).toInstant());
	}

	private static List<I_CT_Tour> ctTours()
	{
		return POJOLookupMap.get().getRecords(I_CT_Tour.class);
	}

	private static String tourState(final I_M_Delivery_Planning planning)
	{
		return planning.getCT_Status() + "|" + planning.getCT_Tour_ID() + "|" + planning.getCT_StopSeqNo() + "|" + planning.getCT_ETA_Arrived() + "|"
				+ planning.getCT_ETA_Done() + "|" + planning.getCT_AssignedReceivedAt() + "|" + planning.getCT_LastEventAt() + "|" + planning.getCT_StopKey();
	}


	private static JsonCTEvent finished(final String key, final String side, final String code, final Long timestamp)
	{
		return event("order_finished", key, side, code, timestamp);
	}

	private static JsonCTEvent cancelled(final String key, final String side, final String code, final Long timestamp)
	{
		return event("order_cancelled", key, side, code, timestamp);
	}

	private static JsonCTEvent tourCancelled(final String key, final String side)
	{
		return event("tour_cancelled", key, side, "1098", T_TOUR_CANCELLED);
	}

	private static JsonCTEvent tourCancelled(final String key, final String side, final String resultText)
	{
		return JsonCTEvent.builder()
				.eventType("tour_cancelled")
				.eventTimestamp(T_TOUR_CANCELLED)
				.orderKey(key)
				.side(side)
				.resultCode("1098")
				.resultText(resultText)
				.pdfFileName("")
				.resultSignee("")
				.build();
	}

	private String noteContent(final Object record)
	{
		final List<AttachmentEntry> notes = attachmentService.getByReferencedRecord(record).stream()
				.filter(entry -> entry.getTags().hasTagSetToString("ct-doc", "note"))
				.collect(Collectors.toList());
		assertThat(notes).hasSize(1);
		return new String(attachmentService.retrieveData(notes.get(0).getId()), StandardCharsets.UTF_8);
	}

	private static JsonCTEvent event(final String type, final String key, final String side, final String code, final Long timestamp)
	{
		return JsonCTEvent.builder()
				.eventType(type)
				.eventTimestamp(timestamp)
				.orderKey(key)
				.side(side)
				.resultCode(code)
				.resultText("")
				.pdfFileName("")
				.build();
	}

	private static I_M_ShipmentSchedule scheduleOfOrder(final int locationId, final String orderNo)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setDocumentNo(orderNo);
		saveRecord(order);
		final I_M_ShipmentSchedule schedule = schedule(locationId, true);
		schedule.setC_Order_ID(order.getC_Order_ID());
		saveRecord(schedule);
		return schedule;
	}

	/** A planning that a send put into its file: the snapshot of the send names the key metasfresh issued for it. */
	private static I_M_Delivery_Planning issuedPlanning(final String key, final int locationId)
	{
		final I_M_Delivery_Planning planning = sentPlanning(key, scheduleOfOrder(locationId, "SO-" + locationId), X_M_Delivery_Planning.CT_STATUS_P);
		issuedInSend(planning, key);
		return planning;
	}

	private static void issuedInSend(final I_M_Delivery_Planning planning, final String key)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		send.setCT_TourType(CTTourType.NIGHT.getCode());
		saveRecord(send);
		final I_CT_Send_Planning snapshotLine = newInstance(I_CT_Send_Planning.class);
		snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
		snapshotLine.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		snapshotLine.setCT_StopKey(key);
		saveRecord(snapshotLine);
	}

	private static I_M_Delivery_Planning reload(final I_M_Delivery_Planning planning)
	{
		refresh(planning);
		return planning;
	}

	private static void pickingStarted(final I_M_Delivery_Planning planning)
	{
		final I_M_Picking_Job_Line jobLine = newInstance(I_M_Picking_Job_Line.class);
		jobLine.setM_ShipmentSchedule_ID(planning.getM_ShipmentSchedule_ID());
		saveRecord(jobLine);
	}

	private static I_M_ShipmentSchedule schedule(final int locationId, final boolean locked)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_BPartner_ID(1000001);
		schedule.setC_BPartner_Location_ID(locationId);
		schedule.setIsCT_Locked(locked);
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning sentPlanning(final String key, final int locationId, final String status)
	{
		return sentPlanning(key, schedule(locationId, true), status);
	}

	private static I_M_Delivery_Planning sentPlanning(final String key, final I_M_ShipmentSchedule schedule, final String status)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setIsCT_FinalSent(true);
		planning.setCT_StopKey(key);
		planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
		planning.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		planning.setCT_Status(status);
		saveRecord(planning);
		return planning;
	}

	private static String state(final I_M_Delivery_Planning planning)
	{
		return planning.getCT_Status() + "|" + planning.getCT_ResultCode() + "|" + planning.getCT_ResultAt() + "|" + planning.getCT_LastEventAt() + "|" + planning.getCT_StopKey();
	}

	private static int issues()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class).size();
	}

	private static String issueSummary()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary();
	}
}
