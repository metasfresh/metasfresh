package de.metas.connecttransport.result;

import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.send.CTStopKey;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Decides whether a file of the carrier's feedback folders is ours (to process and delete) or foreign (to leave alone).
 * <ul>
 * <li>CSV: any {@code ORDER_KEY} (without its {@code A_}/{@code Z_} prefix) has the format of the keys metasfresh sends. Whether a planning exists is not asked.</li>
 * <li>PDF: the file name (without extension and side prefix) has that format.</li>
 * <li>ZIP: a {@code TOUR_REF} of a CSV inside equals a {@code CT_Tour.TourRef} ever stored (active or not).</li>
 * <li>anything else, and anything unreadable: foreign.</li>
 * </ul>
 * The file content is only read here: it is never stored and never logged here, because most of it is foreign;
 * the API audit is bypassed for the endpoint by migration 5841800.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTFileVerdictService
{
	private static final Pattern SIDE_PREFIX = Pattern.compile("^[AZ]_(.*)$", Pattern.CASE_INSENSITIVE);
	/** Bound against zip bombs: a feedback ZIP holds small CSVs. */
	private static final long MAX_ZIP_ENTRY_BYTES = 20L * 1024 * 1024;
	private static final int MAX_ZIP_ENTRIES = 1000;

	@NonNull private final CTTourRepository tourRepository;

	/**
	 * A file that cannot be read is foreign. A failure to look the content up in metasfresh is no verdict: it is thrown, so the poller keeps
	 * the file and asks again.
	 */
	@NonNull
	public CTFileVerdict getVerdict(@NonNull final String folder, @NonNull final String name, @NonNull final byte[] content)
	{
		switch (folder.toUpperCase(Locale.ROOT))
		{
			case "CSV":
				return isOwnCsv(content) ? CTFileVerdict.OWN : CTFileVerdict.FOREIGN;
			case "PDF":
				return isOwnPdfName(name) ? CTFileVerdict.OWN : CTFileVerdict.FOREIGN;
			case "ZIP":
				return isOwnZip(content) ? CTFileVerdict.OWN : CTFileVerdict.FOREIGN;
			default:
				return CTFileVerdict.FOREIGN;
		}
	}

	private static void logUnreadable(final String folder, final Exception e)
	{
		// no file name / content in the log: only the folder and the problem class
		log.debug("Unreadable {} file, treated as foreign: {}", folder, e.getClass().getSimpleName());
	}

	private static boolean isOwnCsv(final byte[] content)
	{
		final List<String> orderKeys;
		try
		{
			// a lastmileinfo row never makes a file ours: those files are left in the folder, whatever key they carry
			orderKeys = CTFeedbackCsv.columnValues(new String(content, StandardCharsets.ISO_8859_1), "ORDER_KEY",
					row -> !"lastmileinfo".equalsIgnoreCase(row.get("EVENT_TYPE")));
		}
		catch (final IllegalArgumentException e)
		{
			logUnreadable("CSV", e);
			return false;
		}
		return orderKeys.stream().anyMatch(key -> CTStopKey.isOwnFormat(stripSidePrefix(key)));
	}

	private static boolean isOwnPdfName(final String name)
	{
		final String lower = name.toLowerCase(Locale.ROOT);
		final String withoutExtension = lower.endsWith(".pdf") ? name.substring(0, name.length() - 4) : name;
		return CTStopKey.isOwnFormat(stripSidePrefix(withoutExtension));
	}

	private boolean isOwnZip(final byte[] content)
	{
		final Set<String> tourRefs;
		try
		{
			tourRefs = readTourRefs(content);
		}
		catch (final IOException | IllegalArgumentException e)
		{
			logUnreadable("ZIP", e);
			return false;
		}
		return tourRepository.isAnyTourRefKnown(tourRefs);
	}

	private static Set<String> readTourRefs(final byte[] content) throws IOException
	{
		final Set<String> tourRefs = new HashSet<>();
		try (InputStream in = new ByteArrayInputStream(content); ZipInputStream zip = new ZipInputStream(in))
		{
			int entries = 0;
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null && entries++ < MAX_ZIP_ENTRIES)
			{
				if (entry.isDirectory() || !entry.getName().toLowerCase(Locale.ROOT).endsWith(".csv"))
				{
					continue;
				}
				final byte[] bytes = readLimited(zip);
				try
				{
					tourRefs.addAll(CTFeedbackCsv.columnValues(new String(bytes, StandardCharsets.ISO_8859_1), "TOUR_REF"));
				}
				catch (final IllegalArgumentException e)
				{
					// a truncated CSV inside: the other entries still count
				}
			}
		}
		return tourRefs;
	}

	private static byte[] readLimited(final InputStream in) throws IOException
	{
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final byte[] buffer = new byte[8192];
		long total = 0;
		int read;
		while ((read = in.read(buffer)) > 0)
		{
			total += read;
			if (total > MAX_ZIP_ENTRY_BYTES)
			{
				throw new IOException("ZIP entry too large");
			}
			out.write(buffer, 0, read);
		}
		return out.toByteArray();
	}

	private static String stripSidePrefix(final String key)
	{
		final Matcher matcher = SIDE_PREFIX.matcher(key.trim());
		return matcher.matches() ? matcher.group(1) : key.trim();
	}
}
