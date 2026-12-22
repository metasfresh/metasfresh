/*
 * #%L
 * de.metas.swat.webui
 * %%
 * Copyright (C) 2024 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */


package de.metas.archive.process;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes PDFs into a zip file, one entry at a time, with unique entry names.
 */
final class OutboundPdfsZipWriter
{
	private static final String PDF_SUFFIX = ".pdf";

	private OutboundPdfsZipWriter() {}

	@Value
	static class NamedPdf
	{
		@NonNull String entryName;
		/** returns {@code null} when the PDF has no bytes (e.g. empty storage or a deleted archive) */
		@NonNull Supplier<byte[]> data;
	}

	/**
	 * The 2nd equal name becomes {@code <base> (2).pdf}, the 3rd {@code <base> (3).pdf} etc.
	 * A name without {@code .pdf} (any letter case) gets the suffix at its end.
	 * Names are equal regardless of letter case (unzip tools on Windows and macOS fold it), and a generated name
	 * never equals any other input name, earlier or later. Entry names are used as given, i.e. not trimmed or
	 * otherwise sanitized.
	 */
	static ImmutableList<String> makeUniqueEntryNames(@NonNull final List<String> names)
	{
		final Set<String> reservedKeys = names.stream().map(OutboundPdfsZipWriter::toKey).collect(Collectors.toSet());
		final Set<String> usedKeys = new HashSet<>();
		final ImmutableList.Builder<String> result = ImmutableList.builder();
		for (final String name : names)
		{
			String uniqueName = name;
			if (!usedKeys.add(toKey(uniqueName)))
			{
				final boolean hasPdfSuffix = name.regionMatches(true, name.length() - PDF_SUFFIX.length(), PDF_SUFFIX, 0, PDF_SUFFIX.length());
				final String base = hasPdfSuffix ? name.substring(0, name.length() - PDF_SUFFIX.length()) : name;
				final String ext = hasPdfSuffix ? name.substring(name.length() - PDF_SUFFIX.length()) : "";
				int counter = 2;
				do
				{
					uniqueName = base + " (" + counter++ + ")" + ext;
				}
				while (reservedKeys.contains(toKey(uniqueName)) || !usedKeys.add(toKey(uniqueName)));
			}
			result.add(uniqueName);
		}
		return result.build();
	}

	private static String toKey(final String name)
	{
		return name.toLowerCase(Locale.ROOT);
	}

	/**
	 * A PDF whose supplier returns {@code null} gets no entry.
	 *
	 * The PDFs are consumed one by one, so a lazy stream bounds how many are loaded at a time.
	 *
	 * @return the entry names of the PDFs left out because they had no bytes, in input order
	 */
	static ImmutableSet<String> writeZip(@NonNull final File target, @NonNull final Stream<NamedPdf> pdfs)
	{
		try
		{
			final ImmutableSet.Builder<String> entryNamesWithoutData = ImmutableSet.builder();
			try (final OutputStream out = Files.newOutputStream(target.toPath());
					final ZipOutputStream zip = new ZipOutputStream(out))
			{
				for (final Iterator<NamedPdf> pdfsIterator = pdfs.iterator(); pdfsIterator.hasNext(); )
				{
					final NamedPdf pdf = pdfsIterator.next();
					final byte[] data = pdf.getData().get();
					if (data == null)
					{
						entryNamesWithoutData.add(pdf.getEntryName());
						continue;
					}
					zip.putNextEntry(new ZipEntry(pdf.getEntryName()));
					zip.write(data);
					zip.closeEntry();
				}
			}
			return entryNamesWithoutData.build();
		}
		catch (final Throwable ex)
		{
			// the streams are already closed by try-with-resources
			if (!target.delete() && target.exists())
			{
				ex.addSuppressed(new IOException("Could not delete " + target));
			}
			if (ex instanceof Error)
			{
				throw (Error)ex;
			}
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}
}
