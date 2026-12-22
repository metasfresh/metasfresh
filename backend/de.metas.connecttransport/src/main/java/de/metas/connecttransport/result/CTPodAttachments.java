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
 * {@value #TAG_DOC}={@value #DOC_POD} and {@value #TAG_SHA256} (the content), so a file that arrives twice is recognised by its content, not by its name: a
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
	public static final String TAG_SHA256 = "ct-sha256";

	@NonNull private final AttachmentEntryService attachmentEntryService;

	/** @return true if a proof of delivery is attached to any of the plannings */
	public boolean hasPod(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream().anyMatch(planning -> !getPodEntries(planning).isEmpty());
	}

	/**
	 * Attaches the PDF to every planning that does not have it yet (same content).
	 *
	 * @return false if all plannings had it already
	 */
	public boolean attach(
			@NonNull final Collection<I_M_Delivery_Planning> plannings,
			@NonNull final String stopKey,
			@NonNull final String fileName,
			@NonNull final byte[] content)
	{
		final String normalizedStopKey = CTPendingResultRepository.normalize(stopKey);
		final String sha256 = Hashing.sha256().hashBytes(content).toString();

		final ImmutableList.Builder<I_M_Delivery_Planning> withoutPdf = ImmutableList.builder();
		AttachmentEntry existingEntry = null;
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final Optional<AttachmentEntry> entry = getPodEntries(planning).stream()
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
						TAG_STOP, normalizedStopKey,
						TAG_DOC, DOC_POD,
						TAG_SHA256, sha256)))
				.build();
		attachmentEntryService.createNewAttachment(toLink.size() == 1 ? toLink.get(0) : toLink, request);
		return true;
	}

	private List<AttachmentEntry> getPodEntries(final I_M_Delivery_Planning planning)
	{
		return attachmentEntryService.getByQuery(AttachmentEntryQuery.builder()
						.referencedRecord(planning)
						.tagSetToAnyValue(TAG_STOP)
						.build())
				.stream()
				.filter(entry -> entry.getTags().hasTagSetToString(TAG_DOC, DOC_POD))
				.collect(ImmutableList.toImmutableList());
	}
}
