package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.hash.Hashing;
import de.metas.attachments.AttachmentEntry;
import de.metas.attachments.AttachmentEntryCreateRequest;
import de.metas.attachments.AttachmentEntryService;
import de.metas.attachments.AttachmentEntryService.AttachmentEntryQuery;
import de.metas.attachments.AttachmentTags;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The proof-of-delivery PDFs of a stop, as attachments of the stop's delivery plannings. An entry is tagged {@value #TAG_STOP} (the stop key, upper case),
 * {@value #TAG_DOC}={@value #DOC_POD} (the document of the customer-side stop) or {@value #DOC_DEPOT_POC} (the confirmation of the depot leg, which is no
 * proof of delivery and never counts as one), {@value #TAG_FILE} (the file name) and {@value #TAG_SHA256} (the content), so a file that arrives twice is recognised by its content, not by its name: a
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
	public static final String TAG_FILE = "ct-file";
	public static final String TAG_SHA256 = "ct-sha256";

	@NonNull private final AttachmentEntryService attachmentEntryService;

	/** @return true if a proof of delivery is attached to any of the plannings */
	public boolean hasPod(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream().anyMatch(planning -> !getEntries(planning, DOC_POD).isEmpty());
	}

	/**
	 * Attaches the PDF as a document of the kind ({@link #DOC_POD} or {@link #DOC_DEPOT_POC}) to every planning that does not have it yet (same content).
	 *
	 * @return false if all plannings had it already
	 */
	public boolean attach(
			@NonNull final Collection<I_M_Delivery_Planning> plannings,
			@NonNull final String stopKey,
			@NonNull final String fileName,
			@NonNull final byte[] content,
			@NonNull final String docKind)
	{
		final String normalizedStopKey = CTPendingResultRepository.normalize(stopKey);
		final String sha256 = Hashing.sha256().hashBytes(content).toString();

		// one attachment query per planning: the attachment API queries one record at a time, and a stop has 1-3 plannings
		final ImmutableList.Builder<I_M_Delivery_Planning> withoutPdf = ImmutableList.builder();
		AttachmentEntry existingEntry = null;
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final Optional<AttachmentEntry> entry = getEntries(planning, docKind).stream()
					.filter(candidate -> sha256.equals(candidate.getTags().getTagValueOrNull(TAG_SHA256)))
					.findFirst();
			if (entry.isPresent())
			{
				existingEntry = entry.get();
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
						TAG_STOP, tagValue(normalizedStopKey),
						TAG_DOC, docKind,
						TAG_FILE, tagValue(fileName),
						TAG_SHA256, sha256)))
				.build();
		attachmentEntryService.createNewAttachment(toLink.size() == 1 ? toLink.get(0) : toLink, request);
		return true;
	}

	/** a tag value may not contain the separators of the tag text */
	private static String tagValue(final String text)
	{
		return text.replace('=', '_').replace('\n', '_');
	}

	private List<AttachmentEntry> getEntries(final I_M_Delivery_Planning planning, final String docKind)
	{
		return attachmentEntryService.getByQuery(AttachmentEntryQuery.builder()
						.referencedRecord(planning)
						.tagSetToAnyValue(TAG_STOP)
						.build())
				.stream()
				.filter(entry -> entry.getTags().hasTagSetToString(TAG_DOC, docKind))
				.collect(ImmutableList.toImmutableList());
	}
}
