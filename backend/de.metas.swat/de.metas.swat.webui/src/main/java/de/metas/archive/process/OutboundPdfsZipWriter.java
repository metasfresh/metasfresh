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
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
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
		@NonNull Supplier<byte[]> data;
	}

	/**
	 * The 2nd equal name becomes {@code <base> (2).pdf}, the 3rd {@code <base> (3).pdf} etc.
	 * A name without {@code .pdf} gets the suffix at its end.
	 */
	static ImmutableList<String> makeUniqueEntryNames(@NonNull final List<String> names)
	{
		final Map<String, Integer> countsByName = new HashMap<>();
		final ImmutableList.Builder<String> result = ImmutableList.builder();
		for (final String name : names)
		{
			final int count = countsByName.merge(name, 1, Integer::sum);
			if (count == 1)
			{
				result.add(name);
			}
			else
			{
				final String base = name.endsWith(PDF_SUFFIX) ? name.substring(0, name.length() - PDF_SUFFIX.length()) : name;
				final String ext = name.endsWith(PDF_SUFFIX) ? PDF_SUFFIX : "";
				result.add(base + " (" + count + ")" + ext);
			}
		}
		return result.build();
	}

	static void writeZip(@NonNull final File target, @NonNull final List<NamedPdf> pdfs)
	{
		try
		{
			try (final OutputStream out = Files.newOutputStream(target.toPath());
					final ZipOutputStream zip = new ZipOutputStream(out))
			{
				for (final NamedPdf pdf : pdfs)
				{
					zip.putNextEntry(new ZipEntry(pdf.getEntryName()));
					zip.write(pdf.getData().get());
					zip.closeEntry();
				}
			}
		}
		catch (final Exception ex)
		{
			// the streams are already closed by try-with-resources
			if (!target.delete() && target.exists())
			{
				ex.addSuppressed(new IOException("Could not delete " + target));
			}
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}
}
