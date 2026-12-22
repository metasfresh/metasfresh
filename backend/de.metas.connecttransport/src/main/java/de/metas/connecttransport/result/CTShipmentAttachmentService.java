package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryCreateRequest;
import de.metas.attachments.AttachmentEntryId;
import de.metas.attachments.AttachmentEntryService;
import de.metas.attachments.AttachmentTags;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.bpartner.service.IBPartnerOrgBL;
import de.metas.document.engine.IDocument;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.Language;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocDAO;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.trx.api.ITrxSavepoint;
import org.adempiere.ad.trx.api.OnTrxMissingPolicy;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Puts what Connect-Transport reports for a stop on the shipment(s) of the stop: the proof-of-delivery PDF ({@link CTPodAttachments#DOC_POD}) and, when the
 * result has a text (or is the cancel of a tour, whose note then states "tour cancelled"), the delivery note {@code Zustellhinweis-<stop key>.txt} ({@link CTPodAttachments#DOC_NOTE}: result code and its text, time, text, signee).
 * <ul>
 * <li>The shipments of a stop are the completed shipments its plannings name ({@code M_Delivery_Planning.M_InOut_ID}) and the completed, not reversed shipments that
 * carry the goods of the plannings' schedules ({@code M_ShipmentSchedule_QtyPicked} to {@code M_InOutLine}) and were moved between the run date and the
 * delivery date of the planning; every shipment once.</li>
 * <li>One entry is linked to the plannings and the shipments. The entries of a stop are replaced, never the other attachments of a shipment: a newer PDF
 * (the spec reuses the file name when a stop is finished again) replaces the old PDF on the shipments (the plannings keep both); a newer result
 * ({@code EVENT_TIMESTAMP}) replaces the note on plannings and shipments, an older one changes nothing, and a newer result without a note text removes the note.</li>
 * <li>No shipment yet: the entries stay on the plannings and are linked to the shipment when it is completed ({@link #linkToCompletedShipment}). Only the
 * entries of the stop a planning is in now are linked: a planning that left its run keeps those of the stop that did not deliver.</li>
 * <li>The labels of the delivery note are AD_Messages in the language of the org; the result-code text in it is the carrier's (spec 1.9, {@link CTResultCode}) and stays as it is.</li>
 * <li>The delivery note holds the signee and the driver's free text, which are personal data: neither goes to a log or an issue.</li>
 * <li>While a result or a PDF is applied, a failure is reported to {@code AD_Issue} and not thrown (under a savepoint of the running transaction): the result of a
 * stop must not be lost because its attachment failed. {@link #linkToCompletedShipment} throws.</li>
 * </ul>
 * Callers hold the lock of the run of the plannings ({@link CTRunLock}), except {@link #linkToCompletedShipment} which takes it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CTShipmentAttachmentService
{
	private static final DateTimeFormatter NOTE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	private static final AdMessageKey MSG_Result = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteResult");
	private static final AdMessageKey MSG_Time = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteTime");
	private static final AdMessageKey MSG_Text = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteText");
	private static final AdMessageKey MSG_Signee = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteSignee");
	private static final AdMessageKey MSG_TourCancelled = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteTourCancelled");
	private static final AdMessageKey MSG_LegPickup = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteLegPickup");
	private static final AdMessageKey MSG_LegDelivery = AdMessageKey.of("de.metas.connecttransport.DeliveryNoteLegDelivery");
	/** the {@code EVENT_TIMESTAMP} of the report of the other leg a note holds */
	private static final String TAG_OTHER_LEG_EVENT = "ct-event-other-leg";
	private static final String NOTE_FILE_NAME_PREFIX = "Zustellhinweis-";

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IShipmentScheduleAllocDAO shipmentScheduleAllocDAO = Services.get(IShipmentScheduleAllocDAO.class);
	@NonNull private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final IMsgBL msgBL = Services.get(IMsgBL.class);
	@NonNull private final IBPartnerOrgBL partnerOrgBL = Services.get(IBPartnerOrgBL.class);

	@NonNull private final AttachmentEntryService attachmentEntryService;
	@NonNull private final CTPodAttachments stopAttachments;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTRunLock runLock;
	@NonNull private final CTIssueReporter issueReporter;

	/** Links the youngest proof of delivery of the plannings to the shipments of the stop. */
	public void linkPodToShipments(@NonNull final Collection<I_M_Delivery_Planning> plannings, @NonNull final String stopKey)
	{
		if (plannings.isEmpty())
		{
			return;
		}
		runReportingFailure("stop " + stopKey, "the proof of delivery is not attached to the shipment", () -> {
			final AttachmentEntry pod = stopAttachments.getYoungestEntry(plannings, stopKey, CTPodAttachments.DOC_POD).orElse(null);
			if (pod != null)
			{
				keepOnly(getShipmentsOfStop(plannings), stopKey, CTPodAttachments.DOC_POD, pod);
			}
		});
	}

	/** The result of a green stop: its proof of delivery and its delivery note go to the shipments, see {@link #attachCancelledResult} for the note. */
	public void attachFinishedResult(
			@NonNull final Collection<I_M_Delivery_Planning> plannings,
			@NonNull final String stopKey,
			@NonNull final JsonCTEvent event,
			final int resultCode)
	{
		linkPodToShipments(plannings, stopKey);
		attachDeliveryNote(plannings, stopKey, event, resultCode);
	}

	/**
	 * Attaches the delivery note of a result of the stop to the plannings and the shipments, replacing the note of an older result.
	 *
	 * @param resultCode the code the result was applied with
	 * @param event      the result, with its {@code EVENT_TIMESTAMP}
	 */
	public void attachCancelledResult(
			@NonNull final Collection<I_M_Delivery_Planning> plannings,
			@NonNull final String stopKey,
			@NonNull final JsonCTEvent event,
			final int resultCode)
	{
		attachDeliveryNote(plannings, stopKey, event, resultCode);
	}

	private void attachDeliveryNote(
			@NonNull final Collection<I_M_Delivery_Planning> plannings,
			@NonNull final String stopKey,
			@NonNull final JsonCTEvent event,
			final int resultCode)
	{
		if (plannings.isEmpty())
		{
			return;
		}
		runReportingFailure("stop " + stopKey, "the delivery note is not attached", () -> {
			final long eventAt = Check.assumeNotNull(event.getEventTimestamp(), "EVENT_TIMESTAMP of the result is set");
			final List<Object> records = new ArrayList<>(plannings);
			records.addAll(getShipmentsOfStop(plannings));

			final Map<AttachmentEntryId, AttachmentEntry> existingNotes = new LinkedHashMap<>();
			records.forEach(record -> stopAttachments.getEntries(record, stopKey, CTPodAttachments.DOC_NOTE)
					.forEach(entry -> existingNotes.putIfAbsent(entry.getId(), entry)));
			if (existingNotes.values().stream().anyMatch(note -> getEventAt(note) > eventAt))
			{
				return; // the note of a newer result stays
			}

			final String text = getNoteText(event, plannings);
			if (text == null)
			{
				records.forEach(record -> stopAttachments.getEntries(record, stopKey, CTPodAttachments.DOC_NOTE)
						.forEach(note -> attachmentEntryService.unattach(record, note)));
				return;
			}

			final byte[] content = formatNote(event, resultCode, text, getTimeZone(plannings), getNoteLanguage(plannings)).getBytes(StandardCharsets.UTF_8);
			final String sha256 = CTPodAttachments.sha256Of(content);
			AttachmentEntry note = existingNotes.values().stream()
					.filter(existing -> sha256.equals(existing.getTags().getTagValueOrNull(CTPodAttachments.TAG_SHA256)) && getEventAt(existing) == eventAt)
					.findFirst()
					.orElse(null);
			if (note == null)
			{
				note = createNote(records.get(0), stopKey, content, ImmutableMap.of(CTPodAttachments.TAG_EVENT, String.valueOf(eventAt)));
			}
			keepOnly(records, stopKey, CTPodAttachments.DOC_NOTE, note);
		});
	}

	/**
	 * Adds the reason the other leg of a red stop reports to the note of the stop: a section per leg under its heading, on the plannings and on whatever the note is
	 * linked to (the plannings have left the run, so their shipments are not found by their dates any more). A report that is not newer than the one the note
	 * already holds for that leg changes nothing; a report without text adds nothing.
	 *
	 * @param leg the leg of this report; the note so far is of the other one
	 */
	public void addReasonOfTheOtherLeg(
			@NonNull final Collection<I_M_Delivery_Planning> plannings,
			@NonNull final String stopKey,
			@NonNull final JsonCTEvent event,
			final int resultCode,
			@NonNull final CTResultCode.Kind leg)
	{
		final String text = StringUtils.trimBlankToNull(event.getResultText());
		if (text == null)
		{
			return;
		}
		runReportingFailure("stop " + stopKey, "the reason of the other leg is not added to the delivery note", () -> {
			final long eventAt = Check.assumeNotNull(event.getEventTimestamp(), "EVENT_TIMESTAMP of the result is set");
			final AttachmentEntry existing = stopAttachments.getYoungestEntry(plannings, stopKey, CTPodAttachments.DOC_NOTE).orElse(null);
			final String otherLegEventAt = existing != null ? existing.getTags().getTagValueOrNull(TAG_OTHER_LEG_EVENT) : null;
			if (otherLegEventAt != null && Long.parseLong(otherLegEventAt) >= eventAt)
			{
				return;
			}

			final String language = getNoteLanguage(plannings);
			final StringBuilder content = new StringBuilder();
			if (existing != null)
			{
				if (otherLegEventAt == null)
				{
					content.append(msgBL.getMsg(language, leg == CTResultCode.Kind.PICKUP ? MSG_LegDelivery : MSG_LegPickup)).append(":\n");
				}
				content.append(new String(attachmentEntryService.retrieveData(existing.getId()), StandardCharsets.UTF_8));
			}
			content.append(msgBL.getMsg(language, leg == CTResultCode.Kind.PICKUP ? MSG_LegPickup : MSG_LegDelivery)).append(":\n");
			content.append(formatNote(event, resultCode, text, getTimeZone(plannings), language));

			final Set<Object> records = new LinkedHashSet<>();
			plannings.forEach(planning -> records.add(TableRecordReference.of(planning)));
			if (existing != null)
			{
				records.addAll(existing.getLinkedRecords());
			}
			final AttachmentEntry note = createNote(records.iterator().next(), stopKey, content.toString().getBytes(StandardCharsets.UTF_8), ImmutableMap.of(
					CTPodAttachments.TAG_EVENT, String.valueOf(Math.max(eventAt, existing != null ? getEventAt(existing) : eventAt)),
					TAG_OTHER_LEG_EVENT, String.valueOf(eventAt)));
			keepOnly(records, stopKey, CTPodAttachments.DOC_NOTE, note);
		});
	}

	private AttachmentEntry createNote(final Object record, final String stopKey, final byte[] content, final Map<String, String> eventTags)
	{
		final String fileName = NOTE_FILE_NAME_PREFIX + toFileNamePart(stopKey) + ".txt";
		return attachmentEntryService.createNewAttachment(record, AttachmentEntryCreateRequest.builderFromByteArray(fileName, content)
				.tags(AttachmentTags.ofMap(ImmutableMap.<String, String>builder()
						.put(CTPodAttachments.TAG_STOP, CTPodAttachments.stopTag(stopKey))
						.put(CTPodAttachments.TAG_DOC, CTPodAttachments.DOC_NOTE)
						.put(CTPodAttachments.TAG_FILE, CTPodAttachments.tagValue(fileName))
						.put(CTPodAttachments.TAG_SHA256, CTPodAttachments.sha256Of(content))
						.putAll(eventTags)
						.build()))
				.build());
	}

	/** @return the driver's text; for a cancelled tour without one the reason "tour cancelled"; else {@code null}: the result has no note */
	private String getNoteText(final JsonCTEvent event, final Collection<I_M_Delivery_Planning> plannings)
	{
		final String text = StringUtils.trimBlankToNull(event.getResultText());
		if (text == null && CTEventApplierImpl.EVENT_TYPE_TOUR_CANCELLED.equals(StringUtils.trimBlankToNull(event.getEventType())))
		{
			return msgBL.getMsg(getNoteLanguage(plannings), MSG_TourCancelled);
		}
		return text;
	}

	/**
	 * Links the proof of delivery and the delivery note of the stops the shipment belongs to (their plannings carry the stop key) to the shipment. Takes the
	 * lock of the stops' runs, in a transaction of its own.
	 *
	 * @throws RuntimeException if the entries cannot be linked: the caller decides what to do (this is no best-effort step)
	 */
	public void linkToCompletedShipment(@NonNull final InOutId shipmentId)
	{
		trxManager.runInNewTrx(() -> {
			final I_M_InOut shipment = inOutDAO.getById(shipmentId);
			final List<I_M_Delivery_Planning> plannings = runLock.readUnderRunLocks(() -> getStopPlanningsOfShipment(shipment), Function.identity());
			final Map<String, List<I_M_Delivery_Planning>> planningsByStop = plannings.stream()
					.collect(Collectors.groupingBy(planning -> CTPendingResultRepository.normalize(planning.getCT_StopKey()), LinkedHashMap::new, Collectors.toList()));
			planningsByStop.forEach((stopKey, stopPlannings) -> {
				for (final String docKind : ImmutableList.of(CTPodAttachments.DOC_POD, CTPodAttachments.DOC_NOTE))
				{
					final AttachmentEntry entry = stopAttachments.getYoungestEntry(stopPlannings, stopKey, docKind).orElse(null);
					if (entry != null)
					{
						keepOnly(ImmutableList.of(shipment), stopKey, docKind, entry);
					}
				}
			});
		});
	}

	/** @return true if a planning that still carries a stop key names the shipment or has its schedule on it: only then there is anything to link */
	public boolean isShipmentOfAStop(@NonNull final I_M_InOut shipment)
	{
		return planningRepository.existsKeyedByInOutIdOrScheduleIds(InOutId.ofRepoId(shipment.getM_InOut_ID()), getScheduleIds(shipment));
	}

	// ------------------------------------------------------------------ shipments of a stop

	/** @return the shipments of the plannings, each once */
	private ImmutableList<I_M_InOut> getShipmentsOfStop(final Collection<I_M_Delivery_Planning> plannings)
	{
		final ImmutableSet<ShipmentScheduleId> scheduleIds = plannings.stream()
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		final ImmutableListMultimap<ShipmentScheduleId, I_M_ShipmentSchedule_QtyPicked> allocationsBySchedule = shipmentScheduleAllocDAO.retrieveOnShipmentLineRecordsByScheduleIds(scheduleIds);
		final Map<InOutLineId, InOutId> shipmentIdsByLineId = getShipmentIdsByLineId(allocationsBySchedule.values());

		final ImmutableSet.Builder<InOutId> candidateIds = ImmutableSet.builder();
		candidateIds.addAll(shipmentIdsByLineId.values());
		plannings.stream()
				.map(planning -> InOutId.ofRepoIdOrNull(planning.getM_InOut_ID()))
				.filter(Objects::nonNull)
				.forEach(candidateIds::add);
		final Map<InOutId, I_M_InOut> candidatesById = inOutDAO.getByIds(candidateIds.build(), I_M_InOut.class).stream()
				.collect(Collectors.toMap(shipment -> InOutId.ofRepoId(shipment.getM_InOut_ID()), Function.identity()));

		final Map<InOutId, I_M_InOut> result = new LinkedHashMap<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final ImmutableSet.Builder<InOutId> planningCandidateIds = ImmutableSet.builder();
			final InOutId plannedShipmentId = InOutId.ofRepoIdOrNull(planning.getM_InOut_ID());
			if (plannedShipmentId != null)
			{
				planningCandidateIds.add(plannedShipmentId);
			}
			final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID());
			if (scheduleId != null)
			{
				allocationsBySchedule.get(scheduleId).stream()
						.map(allocation -> shipmentIdsByLineId.get(InOutLineId.ofRepoIdOrNull(allocation.getM_InOutLine_ID())))
						.filter(Objects::nonNull)
						.forEach(planningCandidateIds::add);
			}

			for (final InOutId candidateId : planningCandidateIds.build())
			{
				final I_M_InOut candidate = candidatesById.get(candidateId);
				if (candidate != null && belongsToStop(candidate, planning))
				{
					result.putIfAbsent(candidateId, candidate);
				}
			}
		}
		return ImmutableList.copyOf(result.values());
	}

	private Map<InOutLineId, InOutId> getShipmentIdsByLineId(final Collection<I_M_ShipmentSchedule_QtyPicked> allocations)
	{
		final ImmutableSet<InOutLineId> lineIds = allocations.stream()
				.map(allocation -> InOutLineId.ofRepoIdOrNull(allocation.getM_InOutLine_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		if (lineIds.isEmpty())
		{
			return ImmutableMap.of();
		}
		return inOutDAO.getLinesByIds(lineIds, I_M_InOutLine.class).stream()
				.collect(ImmutableMap.toImmutableMap(
						line -> InOutLineId.ofRepoId(line.getM_InOutLine_ID()),
						line -> InOutId.ofRepoId(line.getM_InOut_ID())));
	}

	private ImmutableSet<ShipmentScheduleId> getScheduleIds(final I_M_InOut shipment)
	{
		return shipmentScheduleAllocDAO.retrieveSchedulesForInOut(shipment).stream()
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.collect(ImmutableSet.toImmutableSet());
	}

	/** @return the plannings that carry a stop key, name the shipment or have their schedule on it, and whose stop the shipment belongs to */
	private List<I_M_Delivery_Planning> getStopPlanningsOfShipment(final I_M_InOut shipment)
	{
		final InOutId shipmentId = InOutId.ofRepoId(shipment.getM_InOut_ID());
		final ImmutableSet<ShipmentScheduleId> scheduleIds = getScheduleIds(shipment);

		final Map<Integer, I_M_Delivery_Planning> planningsById = new LinkedHashMap<>();
		planningRepository.getKeyedByInOutId(shipmentId).forEach(planning -> planningsById.putIfAbsent(planning.getM_Delivery_Planning_ID(), planning));
		planningRepository.getKeyedByScheduleIds(scheduleIds).forEach(planning -> planningsById.putIfAbsent(planning.getM_Delivery_Planning_ID(), planning));
		return planningsById.values().stream()
				.filter(planning -> belongsToStop(shipment, planning))
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * A shipment is the shipment of the planning's stop if it is completed (or closed; a draft, reversed or voided one is none) and either the planning names
	 * it or it was moved between the run date and the delivery date of the planning; a planning without delivery date has the run date only.
	 */
	private static boolean belongsToStop(final I_M_InOut shipment, final I_M_Delivery_Planning planning)
	{
		final String docStatus = shipment.getDocStatus();
		if (!IDocument.STATUS_Completed.equals(docStatus) && !IDocument.STATUS_Closed.equals(docStatus))
		{
			return false;
		}
		if (planning.getM_InOut_ID() == shipment.getM_InOut_ID())
		{
			return true;
		}
		if (planning.getCT_RunDate() == null || shipment.getMovementDate() == null)
		{
			return false;
		}
		final LocalDate runDate = TimeUtil.asLocalDate(planning.getCT_RunDate());
		final LocalDate deliveryDate = planning.getCT_DeliveryDate() != null ? TimeUtil.asLocalDate(planning.getCT_DeliveryDate()) : runDate;
		final LocalDate movementDate = TimeUtil.asLocalDate(shipment.getMovementDate());
		return !movementDate.isBefore(runDate) && !movementDate.isAfter(deliveryDate);
	}

	// ------------------------------------------------------------------ entries

	/**
	 * Makes the entry the only one of the stop's document kind on each record: the others are unlinked from the record (an entry without links is deleted),
	 * the entry is linked to the records that do not have it.
	 *
	 * @param entry an entry as it was read in this transaction, after the last change of its links: saving it replaces the links of the stored entry
	 *              ({@link AttachmentEntryService#getById} reads outside the transaction and does not see an entry that was created in it)
	 */
	private void keepOnly(final Collection<?> records, final String stopKey, final String docKind, final AttachmentEntry entry)
	{
		final List<Object> recordsToLink = records.stream()
				.filter(record -> stopAttachments.getEntries(record, stopKey, docKind).stream().noneMatch(recordEntry -> entry.getId().equals(recordEntry.getId())))
				.collect(Collectors.toList());

		// the new entry first: a failure leaves the old one where it is
		if (!recordsToLink.isEmpty())
		{
			attachmentEntryService.createAttachmentLinks(ImmutableList.of(entry), recordsToLink);
		}

		// read again: an old entry linked to several records changes with every unlink, a snapshot read before would put the links back
		for (final Object record : records)
		{
			for (final AttachmentEntry recordEntry : stopAttachments.getEntries(record, stopKey, docKind))
			{
				if (!entry.getId().equals(recordEntry.getId()))
				{
					attachmentEntryService.unattach(record, recordEntry);
				}
			}
		}
	}

	private static long getEventAt(final AttachmentEntry note)
	{
		final String eventAt = note.getTags().getTagValueOrNull(CTPodAttachments.TAG_EVENT);
		try
		{
			return eventAt != null ? Long.parseLong(eventAt) : 0;
		}
		catch (final NumberFormatException ex)
		{
			return 0;
		}
	}

	// ------------------------------------------------------------------ note text

	private String formatNote(final JsonCTEvent event, final int resultCode, final String text, final ZoneId zone, final String adLanguage)
	{
		final CTResultCode known = CTResultCode.ofCodeOrNull(resultCode);
		final StringBuilder note = new StringBuilder();
		note.append(msgBL.getMsg(adLanguage, MSG_Result)).append(": ").append(resultCode);
		if (known != null)
		{
			note.append(' ').append(known.getDetail());
		}
		note.append('\n');
		note.append(msgBL.getMsg(adLanguage, MSG_Time)).append(": ").append(NOTE_TIME_FORMAT.format(Instant.ofEpochMilli(event.getEventTimestamp()).atZone(zone))).append('\n');
		note.append(msgBL.getMsg(adLanguage, MSG_Text)).append(": ").append(text).append('\n');
		final String signee = StringUtils.trimBlankToNull(event.getResultSignee());
		if (signee != null)
		{
			note.append(msgBL.getMsg(adLanguage, MSG_Signee)).append(": ").append(signee).append('\n');
		}
		return note.toString();
	}

	/** the language of the org of the first planning; the base language when the org has no business partner location to take it from */
	private String getNoteLanguage(final Collection<I_M_Delivery_Planning> plannings)
	{
		final OrgId orgId = OrgId.ofRepoIdOrAny(plannings.iterator().next().getAD_Org_ID());
		if (orgDAO.getOrgInfoById(orgId).getOrgBPartnerLocationId() == null)
		{
			return Language.getBaseLanguage().getAD_Language();
		}
		return partnerOrgBL.getOrgLanguageOrLoggedInUserLanguage(orgId);
	}

	private ZoneId getTimeZone(final Collection<I_M_Delivery_Planning> plannings)
	{
		return orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(plannings.iterator().next().getAD_Org_ID()));
	}

	/** the stop key may hold characters that a file name may not */
	private static String toFileNamePart(final String stopKey)
	{
		return stopKey.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
	}

	// ------------------------------------------------------------------ failures

	/** Runs the action under a savepoint of the running transaction: a failure rolls back to it, so that the transaction of the caller stays usable and nothing half-done is committed. */
	private void runReportingFailure(final String subject, final String consequence, final Runnable action)
	{
		final ITrx trx = trxManager.getThreadInheritedTrx(OnTrxMissingPolicy.ReturnTrxNone);
		final ITrxSavepoint savepoint = trxManager.isActive(trx) ? trx.createTrxSavepoint(null) : null;
		try
		{
			action.run();
			if (savepoint != null)
			{
				trx.releaseSavepoint(savepoint);
			}
		}
		catch (final RuntimeException ex)
		{
			if (savepoint != null)
			{
				rollbackToSavepoint(trx, savepoint);
			}
			// no message of the exception in the issue: nothing of the note (signee, driver text) may end up there
			issueReporter.report(CTShipmentAttachmentService.class, subject + ": " + consequence + " (" + ex.getClass().getSimpleName() + ")");
			log.warn("Connect-Transport {}: {}", subject, consequence, ex);
		}
	}

	private void rollbackToSavepoint(final ITrx trx, final ITrxSavepoint savepoint)
	{
		try
		{
			trx.rollback(savepoint);
		}
		catch (final RuntimeException ex)
		{
			log.warn("Failed rolling back to the savepoint of the Connect-Transport attachments", ex);
		}
	}
}
