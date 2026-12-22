package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import de.metas.organization.OrgId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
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
	private static final long T_FINISHED = 1796152215069L;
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

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the creator of an attachment entry
		SystemTime.setFixedTimeSource(RECEIVED_AT.atZone(SystemTime.zoneId()));
		attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		final CTDeliveryPlanningRepository planningRepository = new CTDeliveryPlanningRepository();
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository()));
		pendingResultRepository = new CTPendingResultRepository();
		final CTPodAttachments podAttachments = new CTPodAttachments(attachmentService);
		applier = new CTEventApplierImpl(
				planningRepository,
				new CTReEntryService(runLock, planningRepository, new CTTourRepository()),
				runLock,
				Mockito.mock(CTNotifier.class),
				new CTTourRepository(),
				new CTTourInstanceRepository(),
				pendingResultRepository,
				podAttachments);
		pendingResultService = new CTPendingResultService(pendingResultRepository, applier);
		attacher = new CTPodAttacherImpl(planningRepository, runLock, podAttachments, pendingResultService);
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
		run.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE));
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
			run.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE));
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

	// ------------------------------------------------------------------ helpers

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

	private static I_M_Delivery_Planning sentPlanning(final String key)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_BPartner_ID(1000001);
		schedule.setC_BPartner_Location_ID(Integer.parseInt(key.split("-")[2]));
		schedule.setIsCT_Locked(true);
		saveRecord(schedule);

		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setIsCT_FinalSent(true);
		planning.setCT_StopKey(key);
		planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
		planning.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(planning);
		return planning;
	}
}
