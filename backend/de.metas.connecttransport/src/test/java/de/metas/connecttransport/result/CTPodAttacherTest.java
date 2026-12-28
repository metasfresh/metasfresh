package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryCreateRequest;
import de.metas.attachments.AttachmentEntryService;
import de.metas.attachments.AttachmentTags;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.result.process.CT_ApplyPendingResults;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.organization.OrgId;
import de.metas.process.RunOutOfTrx;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Collectors;

import static de.metas.connecttransport.result.CTShipmentTestHelper.carry;
import static de.metas.connecttransport.result.CTShipmentTestHelper.completedShipment;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

/**
 * The proof-of-delivery PDF of a stop: a green stop whose PDF is not attached yet waits for it, but only {@code PodWaitMinutes}; a PDF that arrives later is
 * attached all the same.
 */
public class CTPodAttacherTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final int LOCATION_1 = 1000101;
	private static final String KEY_1 = "20261201-N-" + LOCATION_1 + "-D-0-12345";
	private static final String PDF_1 = "Z_" + KEY_1 + ".pdf";
	/** the key of the stop the planning was on before it re-entered */
	private static final String KEY_EARLIER = "20261130-N-" + LOCATION_1 + "-D-0-12345";
	private static final long T_FINISHED = 1796152215069L;
	private static final long T_EARLY = 1000L;
	private static final long T_LATE = 2000L;
	private static final long T_FINISHED_AGAIN = T_FINISHED + 3_600_000L;
	private static final LocalDateTime RECEIVED_AT = LocalDateTime.of(2026, 12, 1, 20, 0, 0);
	private static final byte[] PDF_BYTES = "%PDF-1.4 first".getBytes(StandardCharsets.ISO_8859_1);
	private static final byte[] PDF_BYTES_2 = "%PDF-1.4 second".getBytes(StandardCharsets.ISO_8859_1);

	private AttachmentEntryService attachmentService;
	private CTRunLock runLock;
	private CTPendingResultRepository pendingResultRepository;
	private CTPendingResultService pendingResultService;
	private CTEventApplierImpl applier;
	private CTPodAttacherImpl attacher;
	private CTShipmentAttachmentService shipmentAttachmentService;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the creator of an attachment entry
		SystemTime.setFixedTimeSource(RECEIVED_AT.atZone(SystemTime.zoneId()));
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		final CTDeliveryPlanningRepository planningRepository = new CTDeliveryPlanningRepository();
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), planningRepository));
		pendingResultRepository = new CTPendingResultRepository();
		final CTPodAttachments podAttachments = new CTPodAttachments(attachmentService);
		shipmentAttachmentService = new CTShipmentAttachmentService(attachmentService, podAttachments, planningRepository, runLock, new CTIssueReporter());
		applier = new CTEventApplierImpl(
				planningRepository,
				new CTReEntryService(runLock, planningRepository, new CTRunTours(planningRepository, new CTTourRepository())),
				runLock,
				Mockito.mock(CTNotifier.class),
				new CTTourRepository(),
				new CTTourInstanceRepository(),
				pendingResultRepository,
				podAttachments,
				new CTIssueReporter(),
				shipmentAttachmentService,
				new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()),
				new CTSendRepository(),
				new ReturnPickupRepository());
		pendingResultService = new CTPendingResultService(pendingResultRepository, applier);
		attacher = new CTPodAttacherImpl(runLock, podAttachments, pendingResultService, new CTIssueReporter(), shipmentAttachmentService, new ReturnPickupRepository());
	}

	@AfterEach
	public void resetTime()
	{
		SystemTime.resetTimeSource();
	}

	/** The PDF is there before the result: the result is applied at once and the PDF is on every planning of the stop. */
	@Test
	public void pdfBeforeCsv_resultAppliedAtOnce_pdfOnEveryPlanning()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_Delivery_Planning sameStopOtherSchedule = sentPlanning(KEY_1);
		attacher.attach(PDF_1, PDF_BYTES);

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		for (final I_M_Delivery_Planning stopPlanning : ImmutableList.of(planning, sameStopOtherSchedule))
		{
			refresh(stopPlanning);
			assertThat(stopPlanning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(stopPlanning.getCT_ResultCode()).isEqualTo(29999);
			assertThat(podNames(stopPlanning)).containsExactly(PDF_1);
		}
		assertThat(pendingRows()).isEmpty();
	}

	/** An {@code order_finished} that names no PDF has nothing to wait for. */
	@Test
	public void csvWithoutPdfFileName_isAppliedAtOnce()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);

		applier.apply(finishedWithPdfName(KEY_1, T_FINISHED, ""));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(pendingRows()).isEmpty();
	}

	@Test
	public void csvDeliveredTwiceWhilePending_oneRow()
	{
		sentPlanning(KEY_1);

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		assertThat(pendingRows()).hasSize(1);
	}

	@Test
	public void pdfArrives_appliesThePendingResult_attaches_rowProcessed()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_Delivery_Planning sameStopOtherSchedule = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		attacher.attach(PDF_1, PDF_BYTES);

		for (final I_M_Delivery_Planning stopPlanning : ImmutableList.of(planning, sameStopOtherSchedule))
		{
			refresh(stopPlanning);
			assertThat(stopPlanning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(stopPlanning.getCT_ResultCode()).isEqualTo(29999);
			assertThat(stopPlanning.getCT_ResultAt()).isEqualTo(new Timestamp(T_FINISHED));
			assertThat(podNames(stopPlanning)).containsExactly(PDF_1);
		}
		assertThat(pendingRows()).hasSize(1);
		assertThat(pendingRows().get(0).isProcessed()).isTrue();
	}

	/** The key of the PDF name is matched without regard to case, like the key of an event. */
	@Test
	public void pdfNameInOtherCase_findsThePendingResult()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		attacher.attach("z_" + KEY_1.toUpperCase() + ".PDF", PDF_BYTES);

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(podNames(planning)).hasSize(1);
	}

	@Nested
	public class PodWaitTime
	{
		@Test
		public void pdfNeverComes_appliedAfterTimeout()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));
			final int applied = pendingResultService.applyDue();

			assertThat(applied).isEqualTo(1);
			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
			assertThat(planning.getCT_ResultAt()).isEqualTo(new Timestamp(T_FINISHED));
			assertThat(podNames(planning)).as("no PDF came").isEmpty();
			assertThat(pendingRows().get(0).isProcessed()).isTrue();
		}

		/** The wait is {@code PodWaitMinutes}, 30 unless configured: a result younger than that is not touched. */
		@Test
		public void beforeTheTimeout_nothingIsApplied()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(29).atZone(SystemTime.zoneId()));
			final int applied = pendingResultService.applyDue();

			assertThat(applied).isZero();
			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(pendingRows().get(0).isProcessed()).isFalse();
		}

		/** "Once the wait time has passed": at the minute itself the result is due. */
		@Test
		public void atExactlyTheWaitTime_isApplied()
		{
			sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(30).atZone(SystemTime.zoneId()));

			assertThat(pendingResultService.applyDue()).isEqualTo(1);
		}

		@Test
		public void waitIsConfigurable()
		{
			Services.get(ISysConfigBL.class).setValue("de.metas.connecttransport.PodWaitMinutes", "5", ClientId.SYSTEM, OrgId.ANY);
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(6).atZone(SystemTime.zoneId()));
			pendingResultService.applyDue();

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		}

		/** A second run of the scheduler finds nothing: the processed row is not applied again. */
		@Test
		public void aSecondRun_appliesNothingAgain()
		{
			sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));
			pendingResultService.applyDue();

			assertThat(pendingResultService.applyDue()).isZero();
		}

		/** The file of the result arrives again after the timeout applied it: no new row, nothing to wait for twice. */
		@Test
		public void csvAgainAfterTheTimeout_createsNoNewPendingRow()
		{
			sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));
			pendingResultService.applyDue();

			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			assertThat(pendingRows()).hasSize(1);
		}

		@Test
		public void latePdfAttached()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
			SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));
			pendingResultService.applyDue();

			SystemTime.setFixedTimeSource(RECEIVED_AT.plusHours(5).atZone(SystemTime.zoneId()));
			attacher.attach(PDF_1, PDF_BYTES);

			refresh(planning);
			assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
			assertThat(podNames(planning)).containsExactly(PDF_1);
			assertThat(pendingRows()).as("nothing was added or reopened").hasSize(1);
		}
	}

	/** The stop is finished again later (a newer result) and CT writes a new PDF: it is attached next to the old one. */
	@Test
	public void reFinishedStop_newPdfAttached_oldKept()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		attacher.attach(PDF_1, PDF_BYTES);

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED_AGAIN));
		attacher.attach(PDF_1, PDF_BYTES_2);

		refresh(planning);
		assertThat(planning.getCT_ResultAt()).isEqualTo(new Timestamp(T_FINISHED_AGAIN));
		assertThat(podEntries(planning)).hasSize(2);
		assertThat(podEntries(planning).stream().map(entry -> attachmentService.retrieveData(entry.getId())).collect(Collectors.toList()))
				.containsExactlyInAnyOrder(PDF_BYTES, PDF_BYTES_2);
	}

	/** The same file twice (a failed delete on the server): one entry. */
	@Test
	public void duplicatePdf_attachedOnce()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_Delivery_Planning other = sentPlanning(KEY_1);

		attacher.attach(PDF_1, PDF_BYTES);
		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(podEntries(planning)).hasSize(1);
		assertThat(podEntries(other)).hasSize(1);
		assertThat(podEntries(planning).get(0).getId()).as("one entry linked to both plannings").isEqualTo(podEntries(other).get(0).getId());
	}

	/** The PDF of a stop whose plannings are not all linked yet (a planning is added later): the missing one gets the entry, the others are not doubled. */
	@Test
	public void pdfTwice_planningAddedBetween_gotTheEntryOnly()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		attacher.attach(PDF_1, PDF_BYTES);
		final I_M_Delivery_Planning added = sentPlanning(KEY_1);

		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(podEntries(planning)).hasSize(1);
		assertThat(podEntries(added)).hasSize(1);
	}

	@Test
	public void pdfOfAnotherStop_isNotAttached()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final String otherKey = "20261201-N-1000105-D-0-12345";
		final I_M_Delivery_Planning other = sentPlanning(otherKey);

		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(podEntries(planning)).hasSize(1);
		assertThat(podEntries(other)).isEmpty();
	}

	@Test
	public void pdfWithoutPlanning_isReported_notThrown()
	{
		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains(KEY_1).contains("no delivery planning");
	}

	@Test
	public void pdfNameNotInTheKeyFormat_isReported_notThrown()
	{
		sentPlanning(KEY_1);

		attacher.attach("Z_legacy-12345.pdf", PDF_BYTES);

		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains("Z_legacy-12345.pdf");
	}

	/** CTRunLock: the PDF is attached and the pending result looked at under the lock of the run, like every writer of the run's plannings. */
	@Test
	public void attach_locksTheRunOfTheStop_beforeAttaching()
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		final I_M_Tour_Instance run = newInstance(I_M_Tour_Instance.class);
		run.setM_Tour_ID(tour.getM_Tour_ID());
		run.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1))); // the run instance is keyed by the delivery date of the run
		saveRecord(run);
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final boolean[] wasAttachedAtLockTime = { false };
		Mockito.doAnswer(invocation -> {
			wasAttachedAtLockTime[0] |= !podEntries(planning).isEmpty();
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

		attacher.attach(PDF_1, PDF_BYTES);

		verify(runLock).lockById(TourInstanceId.ofRepoId(run.getM_Tour_Instance_ID()));
		assertThat(wasAttachedAtLockTime[0]).as("the run is locked before the PDF is attached").isFalse();
		assertThat(podEntries(planning)).hasSize(1);
	}

	// ------------------------------------------------------------------ cancels during the wait, depot leg, failures

	/** A tour cancel that comes while the finish waits for its PDF spares the stop: it is delivered for Connect-Transport. */
	@Test
	public void tourCancelledWhileFinishWaitsForPdf_stopStaysDelivered()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_EARLY));

		applier.apply(cancelEvent("tour_cancelled", KEY_1, "A", "1098", T_LATE));
		applier.apply(cancelEvent("tour_cancelled", KEY_1, "Z", "1098", T_LATE));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(planning.getCT_StopKey()).as("not re-entered").isEqualTo(KEY_1);
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		assertThat(pendingRows().get(0).isProcessed()).as("the finish was applied").isTrue();
	}

	@Test
	public void orderCancelledWhileFinishWaitsForPdf_notApplied_reported()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_EARLY));

		applier.apply(cancelEvent("order_cancelled", KEY_1, "Z", "1210", T_LATE));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(planning.getCT_StopKey()).isEqualTo(KEY_1);
		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains("reported delivered");
		assertThat(pendingRows().get(0).isProcessed()).isTrue();
	}

	/**
	 * The tour is re-planned while the finish waits for its PDF: the newer {@code tour_assigned} finds the stop delivered (the finish is applied first) and
	 * does not make it "planned" again; the PDF that arrives later is attached to the delivered stop.
	 */
	@Test
	public void newerTourAssignedWhileFinishWaitsForPdf_stopStaysDelivered_pdfAttached()
	{
		sentRun();
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_EARLY));

		applier.apply(tourAssigned(KEY_1, T_LATE));
		attacher.attach(PDF_1, PDF_BYTES);

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		assertThat(planning.getCT_ResultAt()).isEqualTo(new Timestamp(T_EARLY));
		assertThat(planning.getCT_LastEventAt()).as("the assignment was not applied").isEqualTo(new Timestamp(T_EARLY));
		assertThat(podNames(planning)).containsExactly(PDF_1);
		assertThat(pendingRows()).allMatch(I_CT_PendingResult::isProcessed);
	}

	/**
	 * An older {@code tour_assigned} (files are not polled in time order) that comes while the finish waits for its PDF does not apply the finish: the stop is
	 * put on the tour and keeps waiting; the PDF then applies the newer finish, and the stop stays on its tour.
	 */
	@Test
	public void olderTourAssignedWhileFinishWaitsForPdf_stopAssigned_finishStillWaitsForPdf()
	{
		sentRun();
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_LATE));

		applier.apply(tourAssigned(KEY_1, T_EARLY));

		refresh(planning);
		assertThat(planning.getCT_Status()).as("planned, the finish still waits").isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(planning.getCT_Tour_ID()).as("on the tour").isPositive();
		final int tourId = planning.getCT_Tour_ID();
		assertThat(planning.getCT_LastEventAt()).isEqualTo(new Timestamp(T_EARLY));
		assertThat(pendingRows()).hasSize(1);
		assertThat(pendingRows().get(0).isProcessed()).as("the finish still waits for its PDF").isFalse();

		attacher.attach(PDF_1, PDF_BYTES);

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		assertThat(planning.getCT_ResultAt()).isEqualTo(new Timestamp(T_LATE));
		assertThat(planning.getCT_Tour_ID()).as("the tour is kept").isEqualTo(tourId);
		assertThat(podNames(planning)).containsExactly(PDF_1);
		assertThat(pendingRows()).allMatch(I_CT_PendingResult::isProcessed);
	}

	/** A cancel after the newer {@code tour_assigned} spares the stop as well: a stop that was delivered while its PDF was awaited never re-enters. */
	@Test
	public void tourCancelledAfterANewerTourAssigned_whileFinishWaitsForPdf_stopNotReEntered()
	{
		sentRun();
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_EARLY));
		applier.apply(tourAssigned(KEY_1, T_LATE));

		applier.apply(cancelEvent("tour_cancelled", KEY_1, "A", "1098", T_LATE + 1000L));
		applier.apply(cancelEvent("tour_cancelled", KEY_1, "Z", "1098", T_LATE + 1000L));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(planning.getCT_StopKey()).as("not re-entered").isEqualTo(KEY_1);
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		assertThat(pendingRows()).allMatch(I_CT_PendingResult::isProcessed);
	}

	/** A waiting finish that cannot be read is no reason to put a stop that may be delivered on a tour again: the assignment is not applied, the dispatcher gets an issue. */
	@Test
	public void tourAssignedWhileAWaitingFinishIsUnreadable_notApplied_reported()
	{
		sentRun();
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_CT_PendingResult broken = newInstance(I_CT_PendingResult.class);
		broken.setCT_StopKey(KEY_1.toUpperCase());
		broken.setEventTimestamp(new Timestamp(T_EARLY));
		broken.setEventPayload("{not json");
		broken.setReceivedAt(Timestamp.valueOf(RECEIVED_AT));
		saveRecord(broken);

		applier.apply(tourAssigned(KEY_1, T_LATE));

		refresh(planning);
		assertThat(planning.getCT_Tour_ID()).as("not assigned").isZero();
		assertThat(planning.getCT_LastEventAt()).isNull();
		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains(KEY_1.toUpperCase());
		refresh(broken);
		assertThat(broken.isProcessed()).isFalse();
	}

	/** A planning keeps its attachments when it re-enters: the PDF of its earlier (red) stop is no proof of delivery of the stop it is on now. */
	@Test
	public void podOfAnEarlierStopOfThePlanning_doesNotReleaseTheWait()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		attachmentService.createNewAttachment(planning, AttachmentEntryCreateRequest.builderFromByteArray("Z_" + KEY_EARLIER + ".pdf", PDF_BYTES)
				.tags(AttachmentTags.ofMap(ImmutableMap.of("ct-stop", KEY_EARLIER.toUpperCase(), "ct-doc", "pod")))
				.build());

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		refresh(planning);
		assertThat(planning.getCT_Status()).as("waits for the PDF of its own stop").isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(pendingRows()).hasSize(1);
	}

	/** The ePOC of the depot pickup ({@code A_}) is no proof of delivery: it does not release the wait, it is kept as a depot document. */
	@Test
	public void depotLegPdf_doesNotReleaseTheDeliveryResult()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		attacher.attach("A_" + KEY_1 + ".pdf", PDF_BYTES);

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		refresh(planning);
		assertThat(planning.getCT_Status()).as("still waiting for the delivery PDF").isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(pendingRows()).hasSize(1);
		assertThat(podEntries(planning)).isEmpty();
		assertThat(attachmentService.getByReferencedRecord(planning)).hasSize(1);
		assertThat(attachmentService.getByReferencedRecord(planning).get(0).getTags().getTagValueOrNull("ct-doc")).isEqualTo("poc-depot");

		attacher.attach(PDF_1, PDF_BYTES_2);
		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(podNames(planning)).containsExactly(PDF_1);
	}

	/** The carrier encodes the place id in the file name (space becomes {@code _}): the waiting result is found by the name its event stored. */
	@Test
	public void pdfNameWithEncodedPlaceId_foundByStoredPdfFileName()
	{
		final String key = "20261201-N-1000101-D-PLACE X";
		final I_M_Delivery_Planning planning = sentPlanning(key);
		applier.apply(finishedWithPdfName(key, T_FINISHED, "Z_20261201-N-1000101-D-PLACE_X.pdf"));

		attacher.attach("Z_20261201-N-1000101-D-PLACE_X.pdf", PDF_BYTES);

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(podEntries(planning)).hasSize(1);
		assertThat(issues()).isEmpty();
	}

	/** Stop reset, then finished again: both finishes wait, the PDF applies both in order, the newer result stays. */
	@Test
	public void twoFinishesWhilePending_pdfArrives_newerResultStored()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED_AGAIN));
		assertThat(pendingRows()).hasSize(2);

		attacher.attach(PDF_1, PDF_BYTES);

		refresh(planning);
		assertThat(planning.getCT_ResultAt()).isEqualTo(new Timestamp(T_FINISHED_AGAIN));
		assertThat(pendingRows()).allMatch(I_CT_PendingResult::isProcessed);
	}

	/** An entry of the stop that is no PoD (the delivery note carries the stop tag too) does not release the wait. */
	@Test
	public void entryOfTheStopWithoutPodTag_doesNotReleaseTheWait()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		attachmentService.createNewAttachment(planning, AttachmentEntryCreateRequest.builderFromByteArray("note.txt", PDF_BYTES)
				.tags(AttachmentTags.ofMap(ImmutableMap.of("ct-stop", KEY_1.toUpperCase())))
				.build());

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(pendingRows()).hasSize(1);
	}

	@Test
	public void emptyPdf_isReported_notAttached_doesNotReleaseTheWait()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		attacher.attach(PDF_1, new byte[0]);

		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(attachmentService.getByReferencedRecord(planning)).isEmpty();
		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains("empty");
	}

	/** The file name is {@code A_} or {@code Z_} + key: nothing else is a file of ours. */
	@Test
	public void fileNameWithOtherOrNoPrefix_isReported_notAttached()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);

		attacher.attach("X_" + KEY_1 + ".pdf", PDF_BYTES);
		attacher.attach(KEY_1 + ".pdf", PDF_BYTES);

		assertThat(attachmentService.getByReferencedRecord(planning)).isEmpty();
		assertThat(issues()).hasSize(2);
	}

	@Test
	public void processedRow_keepsNoPayload()
	{
		sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(pendingRows().get(0).isProcessed()).isTrue();
		assertThat(pendingRows().get(0).getEventPayload()).isNull();
	}

	/** One result that cannot be applied does not keep the others back and does not reopen them; the failure is thrown after all were tried. */
	@Test
	public void applyDue_firstRowFails_secondIsProcessed_firstStaysOpen_throws()
	{
		sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		final I_CT_PendingResult broken = newInstance(I_CT_PendingResult.class);
		broken.setCT_StopKey("20261201-N-1000999-D-0-1");
		broken.setEventTimestamp(new Timestamp(1));
		broken.setEventPayload("{not json");
		broken.setReceivedAt(Timestamp.valueOf(RECEIVED_AT.minusMinutes(10)));
		saveRecord(broken);
		SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));

		assertThatThrownBy(() -> pendingResultService.applyDue()).isInstanceOf(AdempiereException.class);

		refresh(broken);
		assertThat(broken.isProcessed()).isFalse();
		final I_CT_PendingResult ok = pendingRows().stream().filter(row -> row.getCT_StopKey().equals(KEY_1.toUpperCase())).findFirst().get();
		assertThat(ok.isProcessed()).isTrue();
	}

	/** The process applies the due results outside its own transaction: the processed flags survive a failing row. */
	@Test
	public void applyPendingResultsProcess_runsOutOfTrx() throws Exception
	{
		assertThat(CT_ApplyPendingResults.class.getDeclaredMethod("doIt")
				.isAnnotationPresent(RunOutOfTrx.class)).isTrue();
	}

	/** A waiting finish that cannot be read is no reason to let a cancel re-enter the stop: the cancel is not applied, the dispatcher gets an issue. */
	@Test
	public void cancelWhileAWaitingFinishIsUnreadable_stopNotReEntered_reported()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_CT_PendingResult broken = newInstance(I_CT_PendingResult.class);
		broken.setCT_StopKey(KEY_1.toUpperCase());
		broken.setEventTimestamp(new Timestamp(T_EARLY));
		broken.setEventPayload("{not json");
		broken.setReceivedAt(Timestamp.valueOf(RECEIVED_AT));
		saveRecord(broken);

		applier.apply(cancelEvent("tour_cancelled", KEY_1, "Z", "1098", T_LATE));

		refresh(planning);
		assertThat(planning.getCT_StopKey()).as("not re-entered").isEqualTo(KEY_1);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains(KEY_1.toUpperCase());
		refresh(broken);
		assertThat(broken.isProcessed()).isFalse();
	}

	/** A waiting finish older than what the planning carries already is not applied: it must not overwrite the newer result. */
	@Test
	public void waitingFinishOlderThanThePlanningsLastEvent_isNotApplied_byACancel()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_EARLY));
		planning.setCT_LastEventAt(new Timestamp(5000L));
		planning.setCT_ResultCode(111);
		saveRecord(planning);

		applier.apply(cancelEvent("order_cancelled", KEY_1, "Z", "1210", T_LATE));

		refresh(planning);
		assertThat(planning.getCT_ResultCode()).isEqualTo(111);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
	}

	/** A row that its PDF (or a cancel) processed after the snapshot comes back processed and without payload: it is skipped, the run succeeds. */
	@Test
	public void applyDue_rowProcessedMeanwhile_isSkipped_noError()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		final I_CT_PendingResult waiting = pendingRows().get(0);
		final I_CT_PendingResult processedMeanwhile = newInstance(I_CT_PendingResult.class);
		processedMeanwhile.setCT_StopKey("20261201-N-1000999-D-0-1");
		processedMeanwhile.setEventTimestamp(new Timestamp(1));
		processedMeanwhile.setProcessed(true);
		processedMeanwhile.setEventPayload(null);
		processedMeanwhile.setReceivedAt(Timestamp.valueOf(RECEIVED_AT.minusMinutes(10)));
		saveRecord(processedMeanwhile);
		final CTPendingResultRepository snapshotRepository = Mockito.spy(pendingResultRepository);
		Mockito.doReturn(ImmutableList.of(processedMeanwhile, waiting).iterator()).when(snapshotRepository).iterateOpenReceivedAtOrBefore(ArgumentMatchers.any());
		SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));

		final int applied = new CTPendingResultService(snapshotRepository, applier).applyDue();

		assertThat(applied).isEqualTo(1);
		refresh(planning);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
	}

	@Nested
	public class CsvWithoutPdf
	{
		@Test
		public void isPending_notApplied()
		{
			final I_M_Delivery_Planning planning = sentPlanning(KEY_1);

			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			refresh(planning);
			assertThat(planning.getCT_Status()).as("not applied yet").isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
			assertThat(planning.getCT_LastEventAt()).isNull();
			assertThat(pendingRows()).hasSize(1);
			final I_CT_PendingResult row = pendingRows().get(0);
			assertThat(row.getCT_StopKey()).isEqualTo(KEY_1.toUpperCase());
			assertThat(row.getEventTimestamp()).isEqualTo(new Timestamp(T_FINISHED));
			assertThat(row.getReceivedAt()).isEqualTo(Timestamp.valueOf(RECEIVED_AT));
			assertThat(row.getPdfFileName()).isEqualTo(PDF_1);
			assertThat(row.isProcessed()).isFalse();
			assertThat(row.getEventPayload()).contains("order_finished").contains(KEY_1);
		}

		/** The result arriving while the PDF of the same run is being attached sees the lock too: the pending decision is taken under the run lock. */
		@Test
		public void locksTheRunBeforeDecidingToWait()
		{
			final I_M_Tour tour = newInstance(I_M_Tour.class);
			tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
			saveRecord(tour);
			CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
			final I_M_Tour_Instance run = newInstance(I_M_Tour_Instance.class);
			run.setM_Tour_ID(tour.getM_Tour_ID());
			run.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1))); // the run instance is keyed by the delivery date of the run
			saveRecord(run);
			sentPlanning(KEY_1);
			final int[] rowsAtLockTime = { -1 };
			Mockito.doAnswer(invocation -> {
				rowsAtLockTime[0] = Math.max(rowsAtLockTime[0], pendingRows().size());
				return invocation.callRealMethod();
			}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

			applier.apply(finishedWithPdf(KEY_1, T_FINISHED));

			assertThat(rowsAtLockTime[0]).as("the run is locked before the row is written").isZero();
			assertThat(pendingRows()).hasSize(1);
		}
	}

	// ------------------------------------------------------------------ shipment of the stop

	/** The PDF arriving after the result was applied (the wait passed) goes on the shipment as well */
	@Test
	public void latePdf_isAttachedToTheShipmentOfTheStop()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		SystemTime.setFixedTimeSource(RECEIVED_AT.plusMinutes(31).atZone(SystemTime.zoneId()));
		pendingResultService.applyDue();
		assertThat(attachmentService.getByReferencedRecord(shipment)).as("no PDF yet").isEmpty();

		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(shipmentPodContents(shipment)).containsExactly(PDF_BYTES);
	}

	/** The spec reuses the file name when a stop is finished again: the new PDF replaces the old one on the shipment, the plannings keep both */
	@Test
	public void reFinishedStop_newPdfReplacesTheOldOneOnTheShipment()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		applier.apply(finishedWithPdf(KEY_1, T_FINISHED));
		attacher.attach(PDF_1, PDF_BYTES);
		assertThat(shipmentPodContents(shipment)).containsExactly(PDF_BYTES);

		applier.apply(finishedWithPdf(KEY_1, T_FINISHED_AGAIN));
		attacher.attach(PDF_1, PDF_BYTES_2);

		assertThat(shipmentPodContents(shipment)).containsExactly(PDF_BYTES_2);
		assertThat(podEntries(planning)).hasSize(2);
	}

	@Test
	public void pdfOfTheDepotLeg_isNotAttachedToTheShipment()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		attacher.attach("A_" + KEY_1 + ".pdf", PDF_BYTES);

		assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
	}

	/** The result with a text and a PDF: both are on the shipment, the note also on the planning */
	@Test
	public void appliedResultWithText_noteAndPdfOnTheShipment()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		attacher.attach(PDF_1, PDF_BYTES);
		applier.apply(finishedWithText(KEY_1, T_FINISHED, "Vor der Tür abgestellt"));

		assertThat(attachmentService.getByReferencedRecord(shipment).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList()))
				.containsExactlyInAnyOrder(PDF_1, "Zustellhinweis-" + KEY_1 + ".txt");
		assertThat(attachmentService.getByReferencedRecord(planning).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList()))
				.containsExactlyInAnyOrder(PDF_1, "Zustellhinweis-" + KEY_1 + ".txt");
	}

	/** The result waits for its PDF; when the PDF comes, the result is applied and note and PDF reach the shipment */
	@Test
	public void resultWaitedForThePdf_thenNoteAndPdfOnTheShipment()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		applier.apply(finishedWithText(KEY_1, T_FINISHED, "Vor der Tür abgestellt"));
		assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();

		attacher.attach(PDF_1, PDF_BYTES);

		assertThat(attachmentService.getByReferencedRecord(shipment).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList()))
				.containsExactlyInAnyOrder(PDF_1, "Zustellhinweis-" + KEY_1 + ".txt");
	}

	/** The finish that waited for its PDF is applied by a cancel first: its note is attached like that of any applied result */
	@Test
	public void waitingFinishAppliedByATourCancel_noteAttached()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithText(KEY_1, T_EARLY, "Vor der Tür abgestellt"));

		applier.apply(cancelEvent("tour_cancelled", KEY_1, "Z", "1098", T_LATE));

		assertThat(noteNames(planning)).containsExactly("Zustellhinweis-" + KEY_1 + ".txt");
	}

	/** A red stop: the planning re-enters (its stop key and dates are cleared) but keeps the note of the stop; a shipment of the stop gets it too */
	@Test
	public void redStop_noteKeptOnTheReEnteredPlanning_andOnTheShipment()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		applier.apply(JsonCTEvent.builder().eventType("order_cancelled").eventTimestamp(T_FINISHED).orderKey(KEY_1).side("Z")
				.resultCode("1210").resultText("Niemand angetroffen").pdfFileName("").build());

		refresh(planning);
		assertThat(planning.getCT_StopKey()).as("re-entered").isNull();
		assertThat(noteNames(planning)).containsExactly("Zustellhinweis-" + KEY_1 + ".txt");
		assertThat(shipmentNoteNames(shipment)).containsExactly("Zustellhinweis-" + KEY_1 + ".txt");
	}

	/** A red stop without shipment: plannings only */
	@Test
	public void redStopWithoutShipment_noteOnThePlanningOnly()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);

		applier.apply(JsonCTEvent.builder().eventType("order_cancelled").eventTimestamp(T_FINISHED).orderKey(KEY_1).side("Z")
				.resultCode("1210").resultText("Niemand angetroffen").pdfFileName("").build());

		assertThat(noteNames(planning)).hasSize(1);
		assertThat(POJOLookupMap.get().getRecords(I_M_InOut.class)).isEmpty();
	}

	/** A cancel of a stop reported delivered is not applied: its note is not attached either */
	@Test
	public void cancelOfADeliveredStop_noNote()
	{
		final I_M_Delivery_Planning planning = sentPlanning(KEY_1);
		applier.apply(finishedWithPdfName(KEY_1, T_EARLY, ""));

		applier.apply(JsonCTEvent.builder().eventType("order_cancelled").eventTimestamp(T_LATE).orderKey(KEY_1).side("Z")
				.resultCode("1210").resultText("Niemand angetroffen").pdfFileName("").build());

		assertThat(noteNames(planning)).isEmpty();
	}

	// ------------------------------------------------------------------ helpers

	private List<byte[]> shipmentPodContents(final I_M_InOut shipment)
	{
		return attachmentService.getByReferencedRecord(shipment).stream()
				.filter(entry -> entry.getTags().hasTagSetToString("ct-doc", "pod"))
				.map(entry -> attachmentService.retrieveData(entry.getId()))
				.collect(Collectors.toList());
	}

	private List<String> noteNames(final Object record)
	{
		return attachmentService.getByReferencedRecord(record).stream()
				.filter(entry -> entry.getTags().hasTagSetToString("ct-doc", "note"))
				.map(AttachmentEntry::getFilename)
				.collect(Collectors.toList());
	}

	private List<String> shipmentNoteNames(final I_M_InOut shipment)
	{
		return noteNames(shipment);
	}

	private static JsonCTEvent finishedWithText(final String key, final long timestamp, final String text)
	{
		return JsonCTEvent.builder()
				.eventType("order_finished")
				.eventTimestamp(timestamp)
				.orderKey(key)
				.side("Z")
				.resultCode("29999")
				.resultText(text)
				.pdfFileName("Z_" + key + ".pdf")
				.build();
	}

	// ---------------------------------------------------------------- return pickups

	private static final String KEY_PICKUP = "20261201-N-" + LOCATION_1 + "-P-0-12345";

	@Test
	public void pickupKeyCustomerSide_attachedToPickups()
	{
		final I_M_Tour runTour = newInstance(I_M_Tour.class);
		runTour.setName("Nachttour");
		saveRecord(runTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		final I_M_Tour_Instance tourInstance = new CTTourInstanceRepository().getOrCreateByRun(CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1)));
		final I_M_ReturnPickup pickup = sentPickup();
		final I_M_ReturnPickup sameStop = sentPickup();
		final I_M_Delivery_Planning delivery = sentPlanning(KEY_1);
		Mockito.doAnswer(invocation -> {
			assertThat(attachmentService.getByReferencedRecord(pickup)).as("not attached before the lock of the run is held").isEmpty();
			return invocation.callRealMethod();
		}).when(runLock).lockById(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()));

		attacher.attach("A_" + KEY_PICKUP + ".pdf", PDF_BYTES);

		Mockito.verify(runLock).lockById(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()));

		for (final I_M_ReturnPickup stopPickup : ImmutableList.of(pickup, sameStop))
		{
			assertThat(attachmentService.getByReferencedRecord(stopPickup))
					.extracting(entry -> entry.getFilename() + " " + entry.getTags().getTagValueOrNull("ct-doc"))
					.containsExactly("A_" + KEY_PICKUP + ".pdf pod");
		}
		assertThat(podEntries(delivery)).as("the delivery of the address does not get it").isEmpty();
		assertThat(pendingRows()).isEmpty();
		assertThat(issues()).isEmpty();
	}

	/** the depot side of a pickup stop is the delivery of the goods at the depot: kept by the poller, not the pickup's confirmation */
	@Test
	public void pickupKeyDepotSide_ignoredWithoutIssue()
	{
		final I_M_ReturnPickup pickup = sentPickup();

		attacher.attach("Z_" + KEY_PICKUP + ".pdf", PDF_BYTES);

		assertThat(attachmentService.getByReferencedRecord(pickup)).isEmpty();
		assertThat(issues()).isEmpty();
	}

	@Test
	public void pickupKeyWithoutRecord_issue()
	{
		attacher.attach("A_" + KEY_PICKUP + ".pdf", PDF_BYTES);

		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains(KEY_PICKUP).contains("no return pickup");
	}

	private static I_M_ReturnPickup sentPickup()
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setC_BPartner_Location_ID(LOCATION_1);
		pickup.setQty(BigDecimal.ONE);
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		pickup.setCT_StopKey(KEY_PICKUP);
		pickup.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
		pickup.setCT_TourType(CTTourType.NIGHT.getCode());
		saveRecord(pickup);
		return pickup;
	}

	private List<AttachmentEntry> podEntries(final I_M_Delivery_Planning planning)
	{
		return attachmentService.getByReferencedRecord(planning).stream()
				.filter(entry -> entry.getTags().hasTagSetToString("ct-doc", "pod"))
				.collect(Collectors.toList());
	}

	private List<String> podNames(final I_M_Delivery_Planning planning)
	{
		return podEntries(planning).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList());
	}

	private static List<I_CT_PendingResult> pendingRows()
	{
		return POJOLookupMap.get().getRecords(I_CT_PendingResult.class);
	}

	private static List<I_AD_Issue> issues()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class);
	}

	private static JsonCTEvent cancelEvent(final String type, final String key, final String side, final String code, final long timestamp)
	{
		return JsonCTEvent.builder().eventType(type).eventTimestamp(timestamp).orderKey(key).side(side).resultCode(code).resultText("").pdfFileName("").build();
	}

	private static JsonCTEvent finishedWithPdf(final String key, final long timestamp)
	{
		return finishedWithPdfName(key, timestamp, "Z_" + key + ".pdf");
	}

	private static JsonCTEvent finishedWithPdfName(final String key, final long timestamp, final String pdfFileName)
	{
		return JsonCTEvent.builder()
				.eventType("order_finished")
				.eventTimestamp(timestamp)
				.orderKey(key)
				.side("Z")
				.resultCode("29999")
				.resultText("")
				.pdfFileName(pdfFileName)
				.build();
	}

	/** {@code tour_assigned} of the customer-side row of the stop */
	private static JsonCTEvent tourAssigned(final String key, final long timestamp)
	{
		return JsonCTEvent.builder()
				.eventType("tour_assigned").eventTimestamp(timestamp).orderKey(key).side("Z").stopPosition(5).tourRef("2026_12_01_Nachttour")
				.driverName("driver.one").driverEMail("").tourStart("").etaArrived("17:28").etaDone("17:33")
				.resultCode("3050").resultText("").pdfFileName("")
				.build();
	}

	/** The night run of {@link #RUN_DATE}: its tour instance and the first send, through which a {@code tour_assigned} finds the run */
	private static void sentRun()
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		final I_M_Tour_Instance instance = new CTTourInstanceRepository().getOrCreateByRun(CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1)));
		instance.setAD_Org_ID(AdempiereTestHelper.createOrgWithTimeZone(ZoneId.of("Europe/Berlin")).getRepoId());
		saveRecord(instance);

		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		send.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
		send.setM_Tour_Instance_ID(instance.getM_Tour_Instance_ID());
		saveRecord(send);
	}

	private static I_M_Delivery_Planning sentPlanning(final String key)
	{
		return CTShipmentTestHelper.stopPlanning(key, RUN_DATE, RUN_DATE.plusDays(1));
	}
}
