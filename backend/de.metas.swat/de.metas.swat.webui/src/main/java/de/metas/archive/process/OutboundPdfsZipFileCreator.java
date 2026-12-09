/*
 * #%L
 * de.metas.swat.webui
 * %%
 * Copyright (C) 2026 metas GmbH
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
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessResultFile;
import de.metas.util.StreamUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.compiere.model.I_AD_Archive;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Writes the PDFs of {@link OutboundPdfToDownload}s into one temporary zip file. The archives are loaded chunk by chunk
 * while the entries are written; a PDF whose archive has no bytes (or was deleted meanwhile) gets no entry.
 */
@Builder
class OutboundPdfsZipFileCreator
{
	private static final DateTimeFormatter ZIP_NAME_TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	@NonNull private final IArchiveBL archiveBL;
	@NonNull private final String zipFileNamePrefix;
	@NonNull private final PInstanceId pinstanceId;
	/** each loaded {@code AD_Archive} record carries its PDF bytes, so this bounds how many PDFs are in memory at once */
	private final int archiveLookupChunkSize;

	@Value
	static class Result
	{
		/** null when no PDF had bytes */
		@Nullable ProcessResultFile zipFile;
		@NonNull ImmutableList<SelectedOutboundLog> logsWithoutData;
	}

	@Value
	private static class ZipEntryToWrite
	{
		@NonNull OutboundPdfToDownload pdf;
		@NonNull String entryName;

		ArchiveId getArchiveId() {return pdf.getArchiveId();}

		SelectedOutboundLog getLog() {return pdf.getLog();}
	}

	Result create(@NonNull final List<OutboundPdfToDownload> pdfs) throws IOException
	{
		final File zipFile = File.createTempFile("DownloadOutboundPdfs_" + pinstanceId.getRepoId(), ".zip");
		zipFile.deleteOnExit();

		final List<String> entryNames = OutboundPdfsZipWriter.makeUniqueEntryNames(
				pdfs.stream().map(OutboundPdfToDownload::getFileName).collect(ImmutableList.toImmutableList()));
		final List<ZipEntryToWrite> entries = new ArrayList<>(pdfs.size());
		for (int i = 0; i < pdfs.size(); i++)
		{
			entries.add(new ZipEntryToWrite(pdfs.get(i), entryNames.get(i)));
		}

		final ImmutableSet<String> entryNamesWithoutData = OutboundPdfsZipWriter.writeZip(
				zipFile,
				StreamUtils.dice(entries.stream(), archiveLookupChunkSize).flatMap(this::toNamedPdfs));
		final ImmutableList<SelectedOutboundLog> logsWithoutData = entries.stream()
				.filter(entry -> entryNamesWithoutData.contains(entry.getEntryName()))
				.map(ZipEntryToWrite::getLog)
				.collect(ImmutableList.toImmutableList());

		if (logsWithoutData.size() == pdfs.size())
		{
			// best effort: File.deleteOnExit() was registered above
			zipFile.delete();
			return new Result(null, logsWithoutData);
		}

		final ProcessResultFile zipResultFile = ProcessResultFile.builder()
				.filename(zipFileNamePrefix + "_" + SystemTime.asLocalDateTime().format(ZIP_NAME_TIMESTAMP) + ".zip")
				.contentType("application/zip")
				.tempFilePath(zipFile.getAbsolutePath())
				.build();
		return new Result(zipResultFile, logsWithoutData);
	}

	private Stream<OutboundPdfsZipWriter.NamedPdf> toNamedPdfs(@NonNull final List<ZipEntryToWrite> chunk)
	{
		final ImmutableMap<ArchiveId, I_AD_Archive> archivesById = archiveBL.getArchiveRecordsByIds(
				chunk.stream().map(ZipEntryToWrite::getArchiveId).collect(ImmutableList.toImmutableList()));
		return chunk.stream()
				.map(entry -> new OutboundPdfsZipWriter.NamedPdf(entry.getEntryName(), () -> getBinaryDataOrNull(archivesById.get(entry.getArchiveId()))));
	}

	/**
	 * @return {@code null} if the archive was deleted meanwhile or its storage has no bytes
	 */
	@Nullable
	private byte[] getBinaryDataOrNull(@Nullable final I_AD_Archive archive)
	{
		return archive != null ? archiveBL.getBinaryData(archive) : null;
	}
}
