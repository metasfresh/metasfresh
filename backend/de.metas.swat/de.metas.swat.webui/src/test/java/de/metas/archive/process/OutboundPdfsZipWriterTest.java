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
import org.adempiere.exceptions.AdempiereException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class OutboundPdfsZipWriterTest
{
	@TempDir
	File tempDir;

	@Nested
	class MakeUniqueEntryNames
	{
		@Test
		void numbersDuplicates()
		{
			assertEquals(ImmutableList.of("A.pdf", "A (2).pdf", "B.pdf", "A (3).pdf"),
					OutboundPdfsZipWriter.makeUniqueEntryNames(ImmutableList.of("A.pdf", "A.pdf", "B.pdf", "A.pdf")));
		}

		@Test
		void generatedNameNeverEqualsEarlierInputName()
		{
			assertEquals(ImmutableList.of("A.pdf", "A (2).pdf", "A (3).pdf"),
					OutboundPdfsZipWriter.makeUniqueEntryNames(ImmutableList.of("A.pdf", "A (2).pdf", "A.pdf")));
		}

		@Test
		void generatedNameNeverEqualsLaterInputName()
		{
			assertEquals(ImmutableList.of("A.pdf", "A (3).pdf", "A (2).pdf"),
					OutboundPdfsZipWriter.makeUniqueEntryNames(ImmutableList.of("A.pdf", "A.pdf", "A (2).pdf")));
		}

		@Test
		void namesDifferingOnlyInCaseAreDuplicates()
		{
			assertEquals(ImmutableList.of("a.pdf", "A (2).pdf"),
					OutboundPdfsZipWriter.makeUniqueEntryNames(ImmutableList.of("a.pdf", "A.pdf")));
		}

		@Test
		void upperCasePdfExtensionKeepsItsPosition()
		{
			assertEquals(ImmutableList.of("A.PDF", "A (2).PDF"),
					OutboundPdfsZipWriter.makeUniqueEntryNames(ImmutableList.of("A.PDF", "A.PDF")));
		}

		@Test
		void nameWithoutPdfExtension()
		{
			assertEquals(ImmutableList.of("A", "A (2)"),
					OutboundPdfsZipWriter.makeUniqueEntryNames(ImmutableList.of("A", "A")));
		}
	}

	@Nested
	class WriteZip
	{
		@Test
		void writesAllEntries() throws IOException
		{
			final File target = new File(tempDir, "out.zip");
			OutboundPdfsZipWriter.writeZip(target, Stream.of(
					new OutboundPdfsZipWriter.NamedPdf("a.pdf", () -> new byte[] { 1, 2, 3 }),
					new OutboundPdfsZipWriter.NamedPdf("b.pdf", () -> new byte[] { 4 }),
					new OutboundPdfsZipWriter.NamedPdf("c.pdf", () -> new byte[] { 5, 6 })));

			final Map<String, byte[]> entries = readEntries(target);
			assertEquals(ImmutableList.of("a.pdf", "b.pdf", "c.pdf"), new ArrayList<>(entries.keySet()));
			assertArrayEquals(new byte[] { 1, 2, 3 }, entries.get("a.pdf"));
			assertArrayEquals(new byte[] { 4 }, entries.get("b.pdf"));
			assertArrayEquals(new byte[] { 5, 6 }, entries.get("c.pdf"));
		}

		@Test
		void entryWithoutData_isLeftOutAndReturned() throws IOException
		{
			final File target = new File(tempDir, "partial.zip");
			final Set<String> entryNamesWithoutData = OutboundPdfsZipWriter.writeZip(target, Stream.of(
					new OutboundPdfsZipWriter.NamedPdf("a.pdf", () -> new byte[] { 1 }),
					new OutboundPdfsZipWriter.NamedPdf("b.pdf", () -> null),
					new OutboundPdfsZipWriter.NamedPdf("c.pdf", () -> new byte[] { 3 })));

			assertEquals(ImmutableSet.of("b.pdf"), entryNamesWithoutData);
			final Map<String, byte[]> entries = readEntries(target);
			assertEquals(ImmutableList.of("a.pdf", "c.pdf"), new ArrayList<>(entries.keySet()));
		}

		@Test
		void failureOnSecondEntry_deletesTarget()
		{
			final File target = new File(tempDir, "failing.zip");
			final List<OutboundPdfsZipWriter.NamedPdf> pdfs = ImmutableList.of(
					new OutboundPdfsZipWriter.NamedPdf("a.pdf", () -> new byte[] { 1 }),
					new OutboundPdfsZipWriter.NamedPdf("b.pdf", () -> {
						throw new RuntimeException("boom");
					}));

			assertThrows(AdempiereException.class, () -> OutboundPdfsZipWriter.writeZip(target, pdfs.stream()));
			assertFalse(target.exists());
		}

		@Test
		void errorWhileWriting_deletesTargetAndRethrowsTheError()
		{
			final File target = new File(tempDir, "error.zip");
			final List<OutboundPdfsZipWriter.NamedPdf> pdfs = ImmutableList.of(
					new OutboundPdfsZipWriter.NamedPdf("a.pdf", () -> new byte[] { 1 }),
					new OutboundPdfsZipWriter.NamedPdf("b.pdf", () -> {
						throw new OutOfMemoryError("boom");
					}));

			assertThrows(OutOfMemoryError.class, () -> OutboundPdfsZipWriter.writeZip(target, pdfs.stream()));
			assertFalse(target.exists());
		}
	}

	private static Map<String, byte[]> readEntries(final File zipFile) throws IOException
	{
		final Map<String, byte[]> entries = new LinkedHashMap<>();
		try (final ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipFile.toPath())))
		{
			ZipEntry e;
			while ((e = zis.getNextEntry()) != null)
			{
				entries.put(e.getName(), readAll(zis));
			}
		}
		return entries;
	}

	private static byte[] readAll(final ZipInputStream zis) throws IOException
	{
		final ByteArrayOutputStream bos = new ByteArrayOutputStream();
		final byte[] buf = new byte[1024];
		int n;
		while ((n = zis.read(buf)) > 0)
		{
			bos.write(buf, 0, n);
		}
		return bos.toByteArray();
	}
}
