package de.metas.connecttransport.result.interceptor;

import com.google.common.collect.ImmutableList;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryService;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.connecttransport.result.CTPodAttachments;
import de.metas.connecttransport.result.CTShipmentTestHelper;
import de.metas.connecttransport.result.CTShipmentAttachmentService;
import de.metas.connecttransport.result.async.CTShipmentLinkEnqueuer;
import de.metas.inout.InOutId;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static de.metas.connecttransport.result.CTShipmentTestHelper.carry;
import static de.metas.connecttransport.result.CTShipmentTestHelper.completedShipment;
import static de.metas.connecttransport.result.CTShipmentTestHelper.stopPlanning;
import static de.metas.connecttransport.result.CTShipmentTestHelper.toTimestamp;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * A stop whose result came before its shipment: when the shipment is completed, the proof of delivery and the delivery note of the stop's plannings are linked to it.
 */
public class CTShipmentCompleteInterceptorTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final LocalDate DELIVERY_DATE = RUN_DATE.plusDays(1);
	private static final String KEY_1 = "20261201-N-1000101-D-0-12345";
	private static final String OLD_KEY = "20261130-N-1000101-D-0-12345";
	private static final String PDF_1 = "Z_" + KEY_1 + ".pdf";
	private static final byte[] PDF_BYTES = "%PDF-1.4 first".getBytes(StandardCharsets.ISO_8859_1);

	private AttachmentEntryService attachmentService;
	private CTPodAttachments podAttachments;
	private CTShipmentAttachmentService service;
	private M_InOut_CTStopAttachments interceptor;
	private CTShipmentLinkEnqueuer linkEnqueuer;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100);
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		podAttachments = new CTPodAttachments(attachmentService);
		service = new CTShipmentAttachmentService(
				attachmentService,
				podAttachments,
				new CTDeliveryPlanningRepository(),
				new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()),
				new CTIssueReporter());
		// the work package that the interceptor enqueues runs the link
		linkEnqueuer = Mockito.mock(CTShipmentLinkEnqueuer.class);
		Mockito.doAnswer(invocation -> {
			service.linkToCompletedShipment(InOutId.ofRepoId(((I_M_InOut)invocation.getArgument(0)).getM_InOut_ID()));
			return null;
		}).when(linkEnqueuer).enqueue(Mockito.any());
		interceptor = new M_InOut_CTStopAttachments(linkEnqueuer);
	}

	@Test
	public void completedShipment_getsPodAndNoteOfThePlanningsOfItsSchedules()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		final I_M_Delivery_Planning otherSchedule = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		attachResult(planning, otherSchedule);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		interceptor.linkStopAttachments(shipment);

		assertThat(names(shipment)).containsExactlyInAnyOrder(PDF_1, "Zustellhinweis-" + KEY_1 + ".txt");
		assertThat(attachmentService.getByReferencedRecord(shipment).get(0).getLinkedRecords()).hasSize(3);
	}

	/** The planning names its shipment, the allocation is not there (yet) */
	@Test
	public void shipmentNamedByThePlanning_getsTheEntries()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		attachResult(planning);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		planning.setM_InOut_ID(shipment.getM_InOut_ID());
		saveRecord(planning);

		interceptor.linkStopAttachments(shipment);

		assertThat(names(shipment)).containsExactlyInAnyOrder(PDF_1, "Zustellhinweis-" + KEY_1 + ".txt");
	}

	/** A planning that left its run (stop key cleared) keeps the entries of the old stop: they belong to a stop that did not deliver, not to this shipment */
	@Test
	public void planningThatLeftItsRun_entriesOfTheOldStop_notLinked()
	{
		final I_M_Delivery_Planning planning = stopPlanning(OLD_KEY, RUN_DATE.minusDays(1), RUN_DATE);
		attachResult(OLD_KEY, "Niemand angetroffen", planning);
		planning.setCT_StopKey(null);
		planning.setCT_RunDate(null);
		planning.setCT_DeliveryDate(null);
		saveRecord(planning);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		interceptor.linkStopAttachments(shipment);

		assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
	}

	/** A planning in a new run: only the entries of its current stop are linked, not those of the stop it had before */
	@Test
	public void planningInANewRun_onlyEntriesOfTheCurrentStop()
	{
		final I_M_Delivery_Planning planning = stopPlanning(OLD_KEY, RUN_DATE.minusDays(1), RUN_DATE);
		attachResult(OLD_KEY, "Niemand angetroffen", planning);
		planning.setCT_StopKey(KEY_1);
		planning.setCT_RunDate(toTimestamp(RUN_DATE));
		planning.setCT_DeliveryDate(toTimestamp(DELIVERY_DATE));
		saveRecord(planning);
		attachResult(KEY_1, "Beim Nachbarn abgegeben", planning);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		interceptor.linkStopAttachments(shipment);

		assertThat(names(shipment)).containsExactlyInAnyOrder(PDF_1, "Zustellhinweis-" + KEY_1 + ".txt");
	}

	@Test
	public void shipmentOutsideTheWindowOfTheStop_getsNothing()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		attachResult(planning);
		final I_M_InOut tooLate = completedShipment(DELIVERY_DATE.plusDays(3));
		carry(tooLate, planning);

		interceptor.linkStopAttachments(tooLate);

		assertThat(attachmentService.getByReferencedRecord(tooLate)).isEmpty();
	}

	@Test
	public void shipmentOfNoStop_nothingHappens()
	{
		final I_M_InOut shipment = completedShipment(RUN_DATE);

		interceptor.linkStopAttachments(shipment);

		assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
		assertThat(issues()).isEmpty();
	}

	/** The entry of the stop is linked once, also when the shipment is completed again (a re-trigger) */
	@Test
	public void completedTwice_linkedOnce()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		attachResult(planning);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		interceptor.linkStopAttachments(shipment);
		interceptor.linkStopAttachments(shipment);

		assertThat(names(shipment)).hasSize(2);
	}

	/** The newest PDF only: the plannings of a finished-again stop hold both */
	@Test
	public void finishedAgainStop_newestPdfOnly()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES).docKind(CTPodAttachments.DOC_POD).build());
		final byte[] newer = "%PDF-1.4 newer".getBytes(StandardCharsets.ISO_8859_1);
		podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(newer).docKind(CTPodAttachments.DOC_POD).build());
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);

		interceptor.linkStopAttachments(shipment);

		final List<AttachmentEntry> pods = attachmentService.getByReferencedRecord(shipment);
		assertThat(pods).hasSize(1);
		assertThat(attachmentService.retrieveData(pods.get(0).getId())).isEqualTo(newer);
	}

	@Test
	public void completedShipment_enqueuesTheLink()
	{
		final I_M_InOut shipment = completedShipment(RUN_DATE);

		interceptor.linkStopAttachments(shipment);

		Mockito.verify(linkEnqueuer).enqueue(shipment);
	}

	/** A receipt (not a shipment) is none of ours */
	@Test
	public void notASalesTransaction_isSkipped()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		attachResult(planning);
		final I_M_InOut receipt = completedShipment(RUN_DATE);
		receipt.setIsSOTrx(false);
		saveRecord(receipt);
		carry(receipt, planning);

		interceptor.linkStopAttachments(receipt);

		Mockito.verifyZeroInteractions(linkEnqueuer);
		assertThat(attachmentService.getByReferencedRecord(receipt)).isEmpty();
	}

	private void attachResult(final I_M_Delivery_Planning... plannings)
	{
		attachResult(KEY_1, "Beim Nachbarn abgegeben", plannings);
	}

	/** The result of the stop as the feedback import leaves it on the plannings: the PDF and the delivery note */
	private void attachResult(final String stopKey, final String text, final I_M_Delivery_Planning... plannings)
	{
		podAttachments.attach(ImmutableList.copyOf(plannings), CTPodAttachments.StopDocument.builder().stopKey(stopKey).fileName("Z_" + stopKey + ".pdf").content(("%PDF-1.4 " + stopKey).getBytes(StandardCharsets.ISO_8859_1)).docKind(CTPodAttachments.DOC_POD).build());
		service.attachFinishedResult(ImmutableList.copyOf(plannings), stopKey, JsonCTEvent.builder()
				.eventType("order_finished").eventTimestamp(1796152215069L).orderKey(stopKey).side("Z")
				.resultCode("29999").resultText(text).pdfFileName("Z_" + stopKey + ".pdf").resultSignee("").build(), 29999);
	}

	private List<String> names(final I_M_InOut shipment)
	{
		return attachmentService.getByReferencedRecord(shipment).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList());
	}

	private static List<I_AD_Issue> issues()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class);
	}
}
