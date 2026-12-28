package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSetMultimap;
import com.google.common.collect.Multimaps;
import com.google.common.hash.Hashing;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryCreateRequest;
import de.metas.attachments.AttachmentEntryId;
import de.metas.attachments.AttachmentEntryService;
import de.metas.attachments.AttachmentEntryService.AttachmentEntryQuery;
import de.metas.attachments.AttachmentTags;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import lombok.Value;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The proof-of-delivery PDFs and delivery notes of a stop, as attachments of the stop's delivery plannings (and, through {@link CTShipmentAttachmentService}, of its shipments). An entry is tagged {@value #TAG_STOP} (the stop key, upper case),
 * {@value #TAG_DOC}={@value #DOC_POD} (the document of the customer-side stop) or {@value #DOC_DEPOT_POC} (the confirmation of the depot leg, which is no
 * proof of delivery and never counts as one) or {@value #DOC_NOTE} (the delivery note of a result), {@value #TAG_FILE} (the file name) and {@value #TAG_SHA256} (the content), so a file that arrives twice is recognised by its content, not by its name: a
 * stop finished again gets a new PDF under the same name, which is added next to the old one.
 * <p>
 * Callers hold the lock of the run of the plannings ({@link de.metas.connecttransport.send.CTRunLock}).
 */
@Component
@RequiredArgsConstructor
public class CTPodAttachments
{
	public static final String TAG_STOP = "ct-stop";
	public static final String TAG_DOC = "ct-doc";
	public static final String DOC_POD = "pod";
	public static final String DOC_DEPOT_POC = "poc-depot";
	/** the delivery note of the stop's result ({@link CTShipmentAttachmentService}) */
	public static final String DOC_NOTE = "note";
	/** the {@code EVENT_TIMESTAMP} of the result a delivery note is made of */
	public static final String TAG_EVENT = "ct-event";
	public static final String TAG_FILE = "ct-file";
	public static final String TAG_SHA256 = "ct-sha256";

	@NonNull private final AttachmentEntryService attachmentEntryService;

	/** @return true if a proof of delivery of the stop is attached to any of the plannings (a planning keeps the PDFs of the stops it was on before it re-entered: they do not count) */
	public boolean hasPod(@NonNull final Collection<I_M_Delivery_Planning> plannings, @NonNull final String stopKey)
	{
		return plannings.stream().anyMatch(planning -> !getEntries(planning, stopKey, DOC_POD).isEmpty());
	}

	/**
	 * Attaches the PDF as a document of the kind ({@link #DOC_POD} or {@link #DOC_DEPOT_POC}) to every planning that does not have it yet (same content).
	 *
	 * @return false if all plannings had it already
	 */
	public boolean attach(@NonNull final Collection<I_M_Delivery_Planning> plannings, @NonNull final StopDocument document)
	{
		final String stopKey = document.getStopKey();
		final String fileName = document.getFileName();
		final byte[] content = document.getContent();
		final String docKind = document.getDocKind();
		final String sha256 = sha256Of(content);

		// one attachment query per planning: the attachment API queries one record at a time, and a stop has 1-3 plannings
		final ImmutableList.Builder<I_M_Delivery_Planning> withoutPdf = ImmutableList.builder();
		AttachmentEntry existingEntry = null;
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final AttachmentEntry entry = getEntries(planning, docKind).stream()
					.filter(candidate -> sha256.equals(candidate.getTags().getTagValueOrNull(TAG_SHA256)))
					.findFirst()
					.orElse(null);
			if (entry != null)
			{
				existingEntry = entry;
			}
			else
			{
				withoutPdf.add(planning);
			}
		}

		final List<I_M_Delivery_Planning> toLink = withoutPdf.build();
		if (toLink.isEmpty())
		{
			return false;
		}

		if (existingEntry != null)
		{
			attachmentEntryService.createAttachmentLinks(ImmutableList.of(existingEntry), toLink);
			return true;
		}

		final AttachmentEntryCreateRequest request = AttachmentEntryCreateRequest.builderFromByteArray(fileName, content)
				.tags(AttachmentTags.ofMap(ImmutableMap.of(
						TAG_STOP, stopTag(stopKey),
						TAG_DOC, docKind,
						TAG_FILE, tagValue(fileName),
						TAG_SHA256, sha256)))
				.build();
		attachmentEntryService.createNewAttachment(toLink.size() == 1 ? toLink.get(0) : toLink, request);
		return true;
	}

	/** A PDF of a stop: the proof of delivery ({@link #DOC_POD}) or the confirmation of the depot leg ({@link #DOC_DEPOT_POC}) */
	@Value
	@Builder
	public static class StopDocument
	{
		@NonNull String stopKey;
		@NonNull String fileName;
		@NonNull @ToString.Exclude byte[] content;
		@NonNull String docKind;
	}

	/** @return the value of the {@value #TAG_STOP} tag of the stop */
	@NonNull
	public static String stopTag(@NonNull final String stopKey)
	{
		return tagValue(CTPendingResultRepository.normalize(stopKey));
	}

	@NonNull
	public static String sha256Of(@NonNull final byte[] content)
	{
		return Hashing.sha256().hashBytes(content).toString();
	}

	/** a tag value may not contain the separators of the tag text */
	public static String tagValue(@NonNull final String text)
	{
		return text.replace('=', '_').replace('\n', '_');
	}

	/** @return the entries of the stop's document kind that are linked to the record, the youngest first */
	@NonNull
	public List<AttachmentEntry> getEntries(@NonNull final Object record, @NonNull final String stopKey, @NonNull final String docKind)
	{
		final String stopTag = stopTag(stopKey);
		return getEntries(record, docKind).stream()
				.filter(entry -> entry.getTags().hasTagSetToString(TAG_STOP, stopTag))
				.collect(ImmutableList.toImmutableList());
	}

	/** @return the youngest entry of the stop's document kind that is linked to any of the records */
	public Optional<AttachmentEntry> getYoungestEntry(@NonNull final Collection<?> records, @NonNull final String stopKey, @NonNull final String docKind)
	{
		return records.stream()
				.flatMap(record -> getEntries(record, stopKey, docKind).stream())
				.max(YOUNGEST_LAST);
	}

	/** @return per record, every entry of any stop and document kind linked to it, read for all records together; filter with {@link #youngestOf} */
	@NonNull
	public ImmutableSetMultimap<TableRecordReference, AttachmentEntry> getAllStopEntries(@NonNull final Collection<?> records)
	{
		final ImmutableSetMultimap<TableRecordReference, AttachmentEntry> entries = attachmentEntryService.getByReferencedRecords(TableRecordReference.ofCollection(records));
		return ImmutableSetMultimap.copyOf(Multimaps.filterValues(entries, entry -> entry.getTags().getTagValueOrNull(TAG_STOP) != null));
	}

	/** @return of the entries, the youngest of the stop's document kind */
	@NonNull
	public static Optional<AttachmentEntry> youngestOf(@NonNull final Collection<AttachmentEntry> entries, @NonNull final String stopKey, @NonNull final String docKind)
	{
		final String stopTag = stopTag(stopKey);
		return entries.stream()
				.filter(entry -> entry.getTags().hasTagSetToString(TAG_STOP, stopTag) && entry.getTags().hasTagSetToString(TAG_DOC, docKind))
				.max(YOUNGEST_LAST);
	}

	private static final Comparator<AttachmentEntry> YOUNGEST_LAST = Comparator.comparing((AttachmentEntry entry) -> entry.getCreatedUpdatedInfo().getCreated())
			.thenComparingInt(entry -> AttachmentEntryId.getRepoId(entry.getId()));

	private List<AttachmentEntry> getEntries(final Object record, final String docKind)
	{
		return attachmentEntryService.getByQuery(AttachmentEntryQuery.builder()
						.referencedRecord(record)
						.tagSetToAnyValue(TAG_STOP)
						.build())
				.stream()
				.filter(entry -> entry.getTags().hasTagSetToString(TAG_DOC, docKind))
				.collect(ImmutableList.toImmutableList());
	}
}
