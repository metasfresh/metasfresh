package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryCreateRequest;
import de.metas.attachments.AttachmentEntryService;
import de.metas.attachments.AttachmentTags;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.i18n.Language;
import de.metas.inout.InOutId;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.trx.api.impl.MockedTrx;
import org.adempiere.ad.trx.api.impl.MockedTrxManager;
import org.adempiere.ad.trx.api.OnTrxMissingPolicy;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.DBDeadLockDetectedException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.model.X_M_InOut;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import static de.metas.connecttransport.result.CTShipmentTestHelper.carry;
import static de.metas.connecttransport.result.CTShipmentTestHelper.completedShipment;
import static de.metas.connecttransport.result.CTShipmentTestHelper.shipment;
import static de.metas.connecttransport.result.CTShipmentTestHelper.stopPlanning;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The proof of delivery and the delivery note of a stop on the shipment(s) of the stop: which shipments a stop has, what is attached, what a newer result replaces.
 */
public class CTShipmentAttachmentServiceTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final LocalDate DELIVERY_DATE = RUN_DATE.plusDays(1);
	private static final String KEY_1 = "20261201-N-1000101-D-0-12345";
	private static final String KEY_2 = "20261201-N-1000105-D-0-12345";
	private static final String PDF_1 = "Z_" + KEY_1 + ".pdf";
	private static final byte[] PDF_BYTES = "%PDF-1.4 first".getBytes(StandardCharsets.ISO_8859_1);
	private static final byte[] PDF_BYTES_2 = "%PDF-1.4 second".getBytes(StandardCharsets.ISO_8859_1);
	private static final String NOTE_LANGUAGE = "en_US";
	private static final String MSG_PREFIX = NOTE_LANGUAGE + "_de.metas.connecttransport.";
	private static final long T_FINISHED = 1796152215069L;
	private static final long T_FINISHED_AGAIN = T_FINISHED + 3_600_000L;
	private static final long T_BEFORE = T_FINISHED - 3_600_000L;

	private AttachmentEntryService attachmentService;
	private CTPodAttachments podAttachments;
	private CTShipmentAttachmentService service;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the creator of an attachment entry
		CTShipmentTestHelper.registerNoteLanguage(NOTE_LANGUAGE);
		attachmentService = Mockito.spy(AttachmentEntryService.createInstanceForUnitTesting());
		podAttachments = new CTPodAttachments(attachmentService);
		service = new CTShipmentAttachmentService(
				attachmentService,
				podAttachments,
				new CTDeliveryPlanningRepository(),
				new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()),
				new CTIssueReporter());
	}

	// ------------------------------------------------------------------ which shipments a stop has

	@Nested
	public class ShipmentsOfAStop
	{
		/** The planning names its shipment (M_Delivery_Planning.M_InOut_ID) */
		@Test
		public void shipmentOfThePlanning_getsThePod()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			planning.setM_InOut_ID(shipment.getM_InOut_ID());
			saveRecord(planning);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(podNames(shipment)).containsExactly(PDF_1);
		}

		/** The shipment is booked at loading: the planning does not know it, the allocation of the schedule does */
		@Test
		public void completedShipmentReachedByTheAllocation_getsThePod()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(podNames(shipment)).containsExactly(PDF_1);
		}

		@Test
		public void movementDateOnTheRunDateAndOnTheDeliveryDate_areInsideTheWindow()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut onRunDate = completedShipment(RUN_DATE);
			final I_M_InOut onDeliveryDate = completedShipment(DELIVERY_DATE);
			carry(onRunDate, planning);
			carry(onDeliveryDate, planning);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(podNames(onRunDate)).hasSize(1);
			assertThat(podNames(onDeliveryDate)).hasSize(1);
		}

		/** Draft, reversed, voided shipments and shipments moved before the run date or after the delivery date are no shipments of the stop */
		@Test
		public void draftReversedAndOutOfWindowShipments_areIgnored()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut draft = shipment(X_M_InOut.DOCSTATUS_Drafted, RUN_DATE);
			final I_M_InOut reversed = shipment(X_M_InOut.DOCSTATUS_Reversed, RUN_DATE);
			final I_M_InOut voided = shipment(X_M_InOut.DOCSTATUS_Voided, RUN_DATE);
			final I_M_InOut tooEarly = completedShipment(RUN_DATE.minusDays(1));
			final I_M_InOut tooLate = completedShipment(DELIVERY_DATE.plusDays(1));
			final ImmutableList<I_M_InOut> ignored = ImmutableList.of(draft, reversed, voided, tooEarly, tooLate);
			ignored.forEach(shipment -> carry(shipment, planning));
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			ignored.forEach(shipment -> assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty());
		}

		/** A reversed shipment that the planning still names gets nothing either */
		@Test
		public void reversedShipmentNamedByThePlanning_isIgnored()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut reversed = shipment(X_M_InOut.DOCSTATUS_Reversed, RUN_DATE);
			planning.setM_InOut_ID(reversed.getM_InOut_ID());
			saveRecord(planning);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(attachmentService.getByReferencedRecord(reversed)).isEmpty();
		}

		/** A draft shipment is no shipment of the stop, also when the planning names it: the completion links the entries */
		@Test
		public void draftShipmentNamedByThePlanning_isIgnored()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut draft = shipment(X_M_InOut.DOCSTATUS_Drafted, RUN_DATE);
			planning.setM_InOut_ID(draft.getM_InOut_ID());
			saveRecord(planning);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(attachmentService.getByReferencedRecord(draft)).isEmpty();
		}

		@Test
		public void shipmentOfAnotherStop_getsNothing()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_Delivery_Planning otherStop = stopPlanning(KEY_2, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipmentOfOtherStop = completedShipment(RUN_DATE);
			carry(shipmentOfOtherStop, otherStop);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(attachmentService.getByReferencedRecord(shipmentOfOtherStop)).isEmpty();
		}

		/** One shipment carrying the goods of two orders of the stop, and named by one of the plannings: one link, not two */
		@Test
		public void oneShipmentForTwoPlannings_oneEntryLinkedOnce()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_Delivery_Planning otherSchedule = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			carry(shipment, otherSchedule);
			planning.setM_InOut_ID(shipment.getM_InOut_ID());
			saveRecord(planning);
			attachPod(planning, otherSchedule);

			service.linkPodToShipments(ImmutableList.of(planning, otherSchedule), KEY_1);

			assertThat(podNames(shipment)).containsExactly(PDF_1);
		}

		/** Two shipments of the stop: one entry linked to both */
		@Test
		public void twoShipments_oneEntryLinkedToBoth()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_Delivery_Planning otherSchedule = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut first = completedShipment(RUN_DATE);
			final I_M_InOut second = completedShipment(RUN_DATE);
			carry(first, planning);
			carry(second, otherSchedule);
			attachPod(planning, otherSchedule);

			service.linkPodToShipments(ImmutableList.of(planning, otherSchedule), KEY_1);

			assertThat(podEntries(first)).hasSize(1);
			assertThat(podEntries(second)).hasSize(1);
			assertThat(podEntries(first).get(0).getId()).isEqualTo(podEntries(second).get(0).getId());
		}

		@Test
		public void callingTwice_attachesOnce()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachPod(planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);
			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(podEntries(shipment)).hasSize(1);
		}
	}

	// ------------------------------------------------------------------ the PoD

	@Nested
	public class Pod
	{
		/** The confirmation of the depot leg is no proof of delivery: it never goes on the shipment */
		@Test
		public void depotLegPdf_neverOnTheShipment()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName("A_" + KEY_1 + ".pdf").content(PDF_BYTES).docKind(CTPodAttachments.DOC_DEPOT_POC).build());

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
		}

		@Test
		public void noPodYet_nothingAttached()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
		}

		/** The spec reuses the file name when a stop is finished again: the shipment holds the newest PDF only; the plannings keep both */
		@Test
		public void newPdfOfAFinishedAgainStop_replacesTheOldOneOnTheShipment()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES).docKind(CTPodAttachments.DOC_POD).build());
			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES_2).docKind(CTPodAttachments.DOC_POD).build());
			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(podEntries(shipment)).hasSize(1);
			assertThat(attachmentService.retrieveData(podEntries(shipment).get(0).getId())).isEqualTo(PDF_BYTES_2);
			assertThat(podEntries(planning)).hasSize(2);
		}

		/** Only the entries of the stop are replaced: other attachments of the shipment, also with a stop tag of another stop, stay */
		@Test
		public void otherAttachmentsOfTheShipment_areNeverTouched()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachmentService.createNewAttachment(shipment, "delivery-note.pdf", PDF_BYTES);
			attachmentService.createNewAttachment(shipment, AttachmentEntryCreateRequest.builderFromByteArray("other.pdf", PDF_BYTES_2)
					.tags(AttachmentTags.ofMap(ImmutableMap.of("ct-stop", KEY_2, "ct-doc", "pod")))
					.build());
			podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES).docKind(CTPodAttachments.DOC_POD).build());
			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);
			podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES_2).docKind(CTPodAttachments.DOC_POD).build());

			service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

			assertThat(attachmentService.getByReferencedRecord(shipment).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList()))
					.containsExactlyInAnyOrder("delivery-note.pdf", "other.pdf", PDF_1);
		}
	}

	// ------------------------------------------------------------------ the delivery note

	@Nested
	public class DeliveryNote
	{
		@Test
		public void textNotEmpty_noteFileAttachedToPlanningAndShipment_oneEntry()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			planning.setAD_Org_ID(CTShipmentTestHelper.orgWithLocation(ZoneId.of("Europe/Berlin")).getRepoId());
			saveRecord(planning);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Vor der Tür abgestellt", "M. Muster"));

			assertThat(noteEntries(planning)).hasSize(1);
			assertThat(noteEntries(shipment)).hasSize(1);
			final AttachmentEntry note = noteEntries(shipment).get(0);
			assertThat(note.getId()).isEqualTo(noteEntries(planning).get(0).getId());
			assertThat(note.getFilename()).isEqualTo("Zustellhinweis-" + KEY_1 + ".txt");
			assertThat(note.getTags().getTagValueOrNull("ct-stop")).isEqualTo(KEY_1.toUpperCase());
			assertThat(note.getTags().getTagValueOrNull("ct-doc")).isEqualTo("note");
			final String content = new String(attachmentService.retrieveData(note.getId()), StandardCharsets.UTF_8);
			assertThat(content)
					.contains(MSG_PREFIX + "DeliveryNoteResult: 29999")
					.contains(MSG_PREFIX + "DeliveryNoteTime: ")
					.contains(MSG_PREFIX + "DeliveryNoteText: Vor der Tür abgestellt")
					.contains(MSG_PREFIX + "DeliveryNoteSignee: M. Muster")
					.contains("Abschluss (grüner Stopp): Abstellgenehmigung")
					.contains("Vor der Tür abgestellt")
					.contains("M. Muster")
					.contains("2026-12-01");
		}

		/** The time of the note is the time of the result in the time zone of the planning's org */
		@Test
		public void noteTime_isInTheTimeZoneOfTheOrg()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			planning.setAD_Org_ID(CTShipmentTestHelper.orgWithLocation(ZoneId.of("Pacific/Kiritimati")).getRepoId());
			saveRecord(planning);

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));

			// 1796152215069 ms = 2026-12-01T19:10:15Z, Kiritimati is UTC+14
			assertThat(noteContent(planning)).contains(MSG_PREFIX + "DeliveryNoteTime: 2026-12-02 09:10:15\n");
		}

		/** An org without a business partner location has no language to take: the labels are in the base language */
		@Test
		public void orgWithoutBusinessPartnerLocation_labelsInTheBaseLanguage()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			planning.setAD_Org_ID(AdempiereTestHelper.createOrgWithTimeZone(ZoneId.of("Europe/Berlin")).getRepoId());
			saveRecord(planning);

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));

			assertThat(noteContent(planning)).contains(Language.getBaseLanguage().getAD_Language() + "_de.metas.connecttransport.DeliveryNoteText: Hinweis");
		}

		@Test
		public void textEmpty_noNoteFile()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "  ", "M. Muster"));

			assertThat(attachmentService.getByReferencedRecord(planning)).isEmpty();
			assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
		}

		@Test
		public void signeeEmpty_noSigneeLine()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));

			assertThat(noteContent(planning)).contains("Hinweis").doesNotContain("DeliveryNoteSignee");
		}

		/** No shipment yet: the entry stays on the plannings; it is linked when the shipment is completed */
		@Test
		public void noShipment_noteOnThePlanningsOnly()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_Delivery_Planning otherSchedule = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);

			attachNote(ImmutableList.of(planning, otherSchedule), KEY_1, finished(T_FINISHED, "Hinweis", ""));

			assertThat(noteEntries(planning)).hasSize(1);
			assertThat(noteEntries(otherSchedule)).hasSize(1);
			assertThat(noteEntries(planning).get(0).getId()).isEqualTo(noteEntries(otherSchedule).get(0).getId());
		}

		/** A red stop with a shipment (it was loaded, then failed): the note goes on the shipment as well */
		@Test
		public void redStop_noteOnPlanningAndShipment()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);

			attachNote(ImmutableList.of(planning), KEY_1, cancelled(T_FINISHED, "Niemand angetroffen"));

			assertThat(noteEntries(shipment)).hasSize(1);
			assertThat(noteContent(shipment)).contains("1210").contains("Abbruch (roter Stopp): Geopunkt falsch").contains("Niemand angetroffen");
		}

		@Test
		public void newerResult_replacesTheNoteEverywhere()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachNote(ImmutableList.of(planning), KEY_1, cancelled(T_FINISHED, "Niemand angetroffen"));

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED_AGAIN, "Beim Nachbarn abgegeben", ""));

			assertThat(noteEntries(planning)).hasSize(1);
			assertThat(noteEntries(shipment)).hasSize(1);
			assertThat(noteContent(shipment)).contains("Beim Nachbarn abgegeben").doesNotContain("Niemand angetroffen");
			assertThat(noteContent(planning)).contains("Beim Nachbarn abgegeben");
		}

		@Test
		public void olderResult_doesNotReplaceTheNewerNote()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Neuer Hinweis", ""));

			attachNote(ImmutableList.of(planning), KEY_1, cancelled(T_BEFORE, "Alter Hinweis"));

			assertThat(noteContent(shipment)).contains("Neuer Hinweis").doesNotContain("Alter Hinweis");
			assertThat(noteContent(planning)).contains("Neuer Hinweis");
		}

		/** The newer result has no text: the old note belongs to a result that no longer counts */
		@Test
		public void newerResultWithoutText_removesTheOldNote()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachNote(ImmutableList.of(planning), KEY_1, cancelled(T_FINISHED, "Niemand angetroffen"));

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED_AGAIN, "", ""));

			assertThat(attachmentService.getByReferencedRecord(planning)).isEmpty();
			assertThat(attachmentService.getByReferencedRecord(shipment)).isEmpty();
		}

		/** A cancelled tour has usually no driver text: the note states the reason "tour cancelled" */
		@Test
		public void tourCancelledWithoutText_noteStatesTourCancelled()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			planning.setAD_Org_ID(CTShipmentTestHelper.orgWithLocation(ZoneId.of("Europe/Berlin")).getRepoId());
			saveRecord(planning);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);

			attachNote(ImmutableList.of(planning), KEY_1, tourCancelled(T_FINISHED, ""));

			assertThat(noteContent(planning)).contains(MSG_PREFIX + "DeliveryNoteText: " + MSG_PREFIX + "DeliveryNoteTourCancelled\n");
			assertThat(noteEntries(shipment)).hasSize(1);
		}

		/** A driver text of a cancelled tour is kept as it is */
		@Test
		public void tourCancelledWithText_noteKeepsTheText()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);

			attachNote(ImmutableList.of(planning), KEY_1, tourCancelled(T_FINISHED, "Zustellung entfallen"));

			assertThat(noteContent(planning)).contains("Zustellung entfallen").doesNotContain("DeliveryNoteTourCancelled");
		}

		/** The same result again, after the shipment appeared: the shipment gets the entry, nothing is doubled */
		@Test
		public void sameResultAgain_shipmentAppearedMeanwhile_linkedNotDoubled()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));

			assertThat(noteEntries(planning)).hasSize(1);
			assertThat(noteEntries(shipment)).hasSize(1);
		}

		@Test
		public void otherAttachmentsOfTheShipmentAndOfAnotherStop_areNeverTouched()
		{
			final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
			final I_M_InOut shipment = completedShipment(RUN_DATE);
			carry(shipment, planning);
			attachmentService.createNewAttachment(shipment, "delivery-note.pdf", PDF_BYTES);
			attachmentService.createNewAttachment(shipment, AttachmentEntryCreateRequest.builderFromByteArray("Zustellhinweis-other.txt", PDF_BYTES_2)
					.tags(AttachmentTags.ofMap(ImmutableMap.of("ct-stop", KEY_2, "ct-doc", "note")))
					.build());
			attachNote(ImmutableList.of(planning), KEY_1, cancelled(T_FINISHED, "Erst"));

			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED_AGAIN, "Dann", ""));

			assertThat(attachmentService.getByReferencedRecord(shipment).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList()))
					.containsExactlyInAnyOrder("delivery-note.pdf", "Zustellhinweis-other.txt", "Zustellhinweis-" + KEY_1 + ".txt");
		}
	}

	// ------------------------------------------------------------------ failures

	/** The attachment of a shipment is no reason to lose the result of the stop: a failure is reported, not thrown */
	@Test
	public void attachmentFailure_isReported_notThrown()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		Mockito.doThrow(new IllegalStateException("attachment store down")).when(attachmentService).createNewAttachment(Mockito.<Object>any(), Mockito.any(AttachmentEntryCreateRequest.class));

		attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));

		assertThat(issues()).hasSize(1);
		assertThat(issues().get(0).getIssueSummary()).contains(KEY_1);
	}

	/** A failure after the new PoD was attached must not leave the shipment without a PoD: the old one is unlinked only after the new one is linked */
	@Test
	public void linkOfTheNewPodFails_oldPodStaysOnTheShipment()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES).docKind(CTPodAttachments.DOC_POD).build());
		service.linkPodToShipments(ImmutableList.of(planning), KEY_1);
		podAttachments.attach(ImmutableList.of(planning), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES_2).docKind(CTPodAttachments.DOC_POD).build());
		Mockito.doAnswer(invocation -> {
			if (((Collection<?>)invocation.getArgument(1)).iterator().next() instanceof I_M_InOut)
			{
				throw new IllegalStateException("attachment store down");
			}
			return invocation.callRealMethod();
		}).when(attachmentService).createAttachmentLinks(Mockito.anyCollection(), Mockito.anyCollection());

		service.linkPodToShipments(ImmutableList.of(planning), KEY_1);

		assertThat(podEntries(shipment)).hasSize(1);
		assertThat(attachmentService.retrieveData(podEntries(shipment).get(0).getId())).isEqualTo(PDF_BYTES);
		assertThat(issues()).hasSize(1);
	}

	/** In a running transaction the work runs under a savepoint that a failure rolls back to (a failed SQL statement aborts the transaction otherwise, and the result of the stop is lost with it) */
	@Test
	public void runningTransaction_failure_rollsBackToTheSavepoint()
	{
		final ITrxManager trxManager = useMockedTrxManager();
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		Mockito.doThrow(new IllegalStateException("attachment store down")).when(attachmentService).createNewAttachment(Mockito.<Object>any(), Mockito.any(AttachmentEntryCreateRequest.class));

		final MockedTrx trx = trxManager.callInNewTrx(() -> {
			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));
			return (MockedTrx)trxManager.getThreadInheritedTrx(OnTrxMissingPolicy.Fail);
		});

		assertThat(trx.getRollbacksToSavePoint()).as("only the failed step is rolled back").hasSize(1);
		assertThat(trx.getCreatedSavepoints()).contains(trx.getRollbacksToSavePoint().get(0));
		assertThat(trx.hasActiveSavepoints()).isFalse();
		assertThat(issues()).hasSize(1);
	}

	/** What worked stays: the savepoint is released, the transaction is not rolled back */
	@Test
	public void runningTransaction_success_releasesTheSavepoint()
	{
		final ITrxManager trxManager = useMockedTrxManager();
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);

		final MockedTrx trx = trxManager.callInNewTrx(() -> {
			attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Hinweis", ""));
			return (MockedTrx)trxManager.getThreadInheritedTrx(OnTrxMissingPolicy.Fail);
		});

		assertThat(trx.getCreatedSavepoints()).isNotEmpty();
		assertThat(trx.getRollbacksToSavePoint()).isEmpty();
		assertThat(trx.hasActiveSavepoints()).isFalse();
		assertThat(noteEntries(planning)).hasSize(1);
	}

	/** Registers the transaction manager that records savepoint calls and builds the service on it (the service reads the manager when it is created) */
	private ITrxManager useMockedTrxManager()
	{
		final MockedTrxManager trxManager = new MockedTrxManager();
		Services.registerService(ITrxManager.class, trxManager);
		service = new CTShipmentAttachmentService(attachmentService, podAttachments, new CTDeliveryPlanningRepository(), new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), new CTIssueReporter());
		return trxManager;
	}

	/** The text of the note holds a signee and driver free text: neither goes to the issue text */
	@Test
	public void attachmentFailure_issueTextHoldsNoNoteContent()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		Mockito.doThrow(new IllegalStateException("attachment store down")).when(attachmentService).createNewAttachment(Mockito.<Object>any(), Mockito.any(AttachmentEntryCreateRequest.class));

		attachNote(ImmutableList.of(planning), KEY_1, finished(T_FINISHED, "Geheimer Fahrertext", "Erika Mustermann"));

		assertThat(issues().get(0).getIssueSummary()).doesNotContain("Geheimer Fahrertext").doesNotContain("Erika Mustermann");
	}

	/** The link on completion is no best-effort step: its failure goes to the caller (the work package fails and stays in the queue) */
	@Test
	public void linkToCompletedShipment_failure_isThrown()
	{
		assertThatThrownBy(() -> service.linkToCompletedShipment(InOutId.ofRepoId(999999))).isInstanceOf(RuntimeException.class);
	}

	/**
	 * The link locks the runs of all the stops the shipment belongs to, so it can deadlock with another writer that locks several runs: the whole link
	 * is run again, each attempt in a transaction of its own.
	 */
	@Test
	public void linkToCompletedShipment_retriesOnDeadlock()
	{
		final I_M_Delivery_Planning planning = stopPlanning(KEY_1, RUN_DATE, DELIVERY_DATE);
		attachPod(planning);
		final I_M_InOut shipment = completedShipment(RUN_DATE);
		carry(shipment, planning);
		final CTRunLock runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		final ITrxManager trxManager = Services.get(ITrxManager.class);
		final List<String> trxNamesOfReads = new ArrayList<>();
		Mockito.doAnswer(invocation -> {
					trxNamesOfReads.add(trxManager.getThreadInheritedTrxName());
					if (trxNamesOfReads.size() == 1)
					{
						throw new DBDeadLockDetectedException(new SQLException("deadlock detected", "40P01"), null);
					}
					return invocation.callRealMethod();
				})
				.when(runLock).readUnderRunLocks(Mockito.any(), Mockito.any());
		final CTShipmentAttachmentService retryingService = new CTShipmentAttachmentService(
				attachmentService, podAttachments, new CTDeliveryPlanningRepository(), runLock, new CTIssueReporter(), DeadlockRetryPolicy.builder().backoffMillis(0).build());

		retryingService.linkToCompletedShipment(InOutId.ofRepoId(shipment.getM_InOut_ID()));

		assertThat(attachmentService.getByReferencedRecord(shipment)).extracting(AttachmentEntry::getFilename).containsExactly(PDF_1);
		assertThat(trxNamesOfReads).hasSize(2).doesNotContainNull();
		assertThat(trxNamesOfReads.get(1)).as("a deadlocked transaction is not reused").isNotEqualTo(trxNamesOfReads.get(0));
	}

	// ------------------------------------------------------------------ helpers

	private void attachNote(final Collection<I_M_Delivery_Planning> plannings, final String stopKey, final JsonCTEvent event)
	{
		if ("order_finished".equals(event.getEventType()))
		{
			service.attachFinishedResult(plannings, stopKey, event, Integer.parseInt(event.getResultCode()));
		}
		else
		{
			service.attachCancelledResult(plannings, stopKey, event, Integer.parseInt(event.getResultCode()));
		}
	}

	private void attachPod(final I_M_Delivery_Planning... plannings)
	{
		podAttachments.attach(ImmutableList.copyOf(plannings), CTPodAttachments.StopDocument.builder().stopKey(KEY_1).fileName(PDF_1).content(PDF_BYTES).docKind(CTPodAttachments.DOC_POD).build());
	}

	private List<AttachmentEntry> podEntries(final Object record)
	{
		return entries(record, "pod");
	}

	private List<AttachmentEntry> noteEntries(final Object record)
	{
		return entries(record, "note");
	}

	private List<AttachmentEntry> entries(final Object record, final String docKind)
	{
		return attachmentService.getByReferencedRecord(record).stream()
				.filter(entry -> entry.getTags().hasTagSetToString("ct-doc", docKind))
				.collect(Collectors.toList());
	}

	private List<String> podNames(final Object record)
	{
		return podEntries(record).stream().map(AttachmentEntry::getFilename).collect(Collectors.toList());
	}

	private String noteContent(final Object record)
	{
		return new String(attachmentService.retrieveData(noteEntries(record).get(0).getId()), StandardCharsets.UTF_8);
	}

	private static List<I_AD_Issue> issues()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class);
	}

	private static JsonCTEvent finished(final long timestamp, final String text, final String signee)
	{
		return JsonCTEvent.builder()
				.eventType("order_finished")
				.eventTimestamp(timestamp)
				.orderKey(KEY_1)
				.side("Z")
				.resultCode("29999")
				.resultText(text)
				.pdfFileName(PDF_1)
				.resultSignee(signee)
				.build();
	}

	private static JsonCTEvent cancelled(final long timestamp, final String text)
	{
		return JsonCTEvent.builder()
				.eventType("order_cancelled")
				.eventTimestamp(timestamp)
				.orderKey(KEY_1)
				.side("Z")
				.resultCode("1210")
				.resultText(text)
				.pdfFileName("")
				.resultSignee("")
				.build();
	}

	/** A stop of a cancelled tour: the tour code, the driver text usually empty */
	private static JsonCTEvent tourCancelled(final long timestamp, final String text)
	{
		return JsonCTEvent.builder()
				.eventType("tour_cancelled")
				.eventTimestamp(timestamp)
				.orderKey(KEY_1)
				.side("Z")
				.resultCode("1098")
				.resultText(text)
				.pdfFileName("")
				.resultSignee("")
				.build();
	}
}
