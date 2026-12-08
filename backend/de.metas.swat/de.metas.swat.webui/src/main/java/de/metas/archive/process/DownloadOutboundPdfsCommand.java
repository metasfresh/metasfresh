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
import de.metas.common.util.time.SystemTime;
import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessResultFile;
import de.metas.util.Services;
import de.metas.util.StreamUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Archive;
import org.compiere.util.MimeType;

import java.io.File;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Collects the last archived PDF of each given {@code C_Doc_Outbound_Log} and turns them into download files:
 * separate PDFs, or one zip when more than {@code zipIfMoreThan} PDFs are found (0 = always zip).
 * Logs without an archived PDF are skipped and named in the summary message.
 */
class DownloadOutboundPdfsCommand
{
	private static final AdMessageKey MSG_SentAsSeparateFiles = AdMessageKey.of("DownloadOutboundPdfs.SentAsSeparateFiles");
	private static final AdMessageKey MSG_SentAsOneZip = AdMessageKey.of("DownloadOutboundPdfs.SentAsOneZip");
	private static final AdMessageKey MSG_SkippedWithoutPdf = AdMessageKey.of("DownloadOutboundPdfs.SkippedWithoutPdf");

	private static final DateTimeFormatter ZIP_NAME_TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

	/**
	 * Logs whose archives are looked up per query. Each loaded {@code AD_Archive} record carries its PDF bytes
	 * ({@code BinaryData} is not lazy-loaded), so this also bounds how many PDFs are in memory at once.
	 */
	private static final int ARCHIVE_LOOKUP_CHUNK_SIZE = 100;

	@NonNull private final IArchiveBL archiveBL = Services.get(IArchiveBL.class);
	@NonNull private final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
	@NonNull private final IMsgBL msgBL = Services.get(IMsgBL.class);
	@NonNull private final ArchiveFileNameService archiveFileNameService;

	@NonNull private final Stream<I_C_Doc_Outbound_Log> logs;
	private final int zipIfMoreThan;
	@NonNull private final String zipFileNamePrefix;
	@NonNull private final PInstanceId pinstanceId;
	@NonNull private final String adLanguage;

	@Builder
	private DownloadOutboundPdfsCommand(
			@NonNull final ArchiveFileNameService archiveFileNameService,
			@NonNull final Stream<I_C_Doc_Outbound_Log> logs,
			final int zipIfMoreThan,
			@NonNull final String zipFileNamePrefix,
			@NonNull final PInstanceId pinstanceId,
			@NonNull final String adLanguage)
	{
		this.archiveFileNameService = archiveFileNameService;
		this.logs = logs;
		this.zipIfMoreThan = zipIfMoreThan;
		this.zipFileNamePrefix = zipFileNamePrefix;
		this.pinstanceId = pinstanceId;
		this.adLanguage = adLanguage;
	}

	@Value
	@Builder
	static class Result
	{
		/** empty when no log has a PDF */
		@NonNull ImmutableList<ProcessResultFile> downloadFiles;
		@NonNull String summaryMessage;
	}

	@Value
	private static class PdfToDownload
	{
		@NonNull ArchiveId archiveId;
		@NonNull String fileName;
	}

	Result execute() throws IOException
	{
		final List<PdfToDownload> pdfs = new ArrayList<>();
		final List<String> skippedDocumentNos = new ArrayList<>();
		StreamUtils.dice(logs, ARCHIVE_LOOKUP_CHUNK_SIZE).forEach(chunk -> {
			final ImmutableMap<TableRecordReference, I_AD_Archive> lastArchives = archiveDAO.retrieveLastArchivesByRecordRef(
					chunk.stream().map(TableRecordReference::ofReferenced).collect(ImmutableList.toImmutableList()));
			for (final I_C_Doc_Outbound_Log log : chunk)
			{
				final I_AD_Archive archiveRecord = lastArchives.get(TableRecordReference.ofReferenced(log));
				if (archiveRecord != null)
				{
					// keep only the id and the name: the archive record holds the PDF bytes
					pdfs.add(new PdfToDownload(ArchiveId.ofRepoId(archiveRecord.getAD_Archive_ID()), archiveFileNameService.computePdfFileName(archiveRecord, log)));
				}
				else
				{
					skippedDocumentNos.add(log.getDocumentNo());
				}
			}
		});

		final ImmutableList<ProcessResultFile> downloadFiles;
		final StringBuilder summaryMessage = new StringBuilder();
		final int n = pdfs.size();
		if (n > 0)
		{
			final boolean zip = zipIfMoreThan == 0 || n > zipIfMoreThan;
			downloadFiles = zip ? ImmutableList.of(createZipFile(pdfs)) : toSeparateFiles(pdfs);
			summaryMessage.append(msgBL.getMsg(adLanguage, zip ? MSG_SentAsOneZip : MSG_SentAsSeparateFiles, new Object[] { String.valueOf(n) }));
		}
		else
		{
			downloadFiles = ImmutableList.of();
		}

		if (!skippedDocumentNos.isEmpty())
		{
			if (summaryMessage.length() > 0)
			{
				summaryMessage.append(". ");
			}
			summaryMessage.append(msgBL.getMsg(adLanguage, MSG_SkippedWithoutPdf,
					new Object[] { String.valueOf(skippedDocumentNos.size()), SkippedDocumentNosFormatter.formatCapped(skippedDocumentNos) }));
		}

		if (summaryMessage.length() == 0)
		{
			// every selected row vanished before the run: say so instead of an empty notification
			summaryMessage.append(msgBL.getMsg(adLanguage, MSG_SentAsSeparateFiles, new Object[] { "0" }));
		}

		return Result.builder()
				.downloadFiles(downloadFiles)
				.summaryMessage(summaryMessage.toString())
				.build();
	}

	private static ImmutableList<ProcessResultFile> toSeparateFiles(@NonNull final List<PdfToDownload> pdfs)
	{
		return pdfs.stream()
				.map(pdf -> ProcessResultFile.builder()
						.filename(pdf.getFileName())
						.contentType(MimeType.TYPE_PDF)
						.archiveId(pdf.getArchiveId())
						.build())
				.collect(ImmutableList.toImmutableList());
	}

	private ProcessResultFile createZipFile(@NonNull final List<PdfToDownload> pdfs) throws IOException
	{
		final File zipFile = File.createTempFile("DownloadOutboundPdfs_" + pinstanceId.getRepoId(), ".zip");
		zipFile.deleteOnExit();

		final List<String> entryNames = OutboundPdfsZipWriter.makeUniqueEntryNames(
				pdfs.stream().map(PdfToDownload::getFileName).collect(ImmutableList.toImmutableList()));
		final List<OutboundPdfsZipWriter.NamedPdf> namedPdfs = new ArrayList<>(pdfs.size());
		for (int i = 0; i < pdfs.size(); i++)
		{
			final ArchiveId archiveId = pdfs.get(i).getArchiveId();
			// loaded by id when its entry is written, so only one PDF is in memory at a time
			namedPdfs.add(new OutboundPdfsZipWriter.NamedPdf(entryNames.get(i),
					() -> archiveBL.getBinaryData(archiveDAO.retrieveArchive(archiveId, I_AD_Archive.class))));
		}
		OutboundPdfsZipWriter.writeZip(zipFile, namedPdfs);

		return ProcessResultFile.builder()
				.filename(zipFileNamePrefix + "_" + SystemTime.asLocalDateTime().format(ZIP_NAME_TIMESTAMP) + ".zip")
				.contentType("application/zip")
				.tempFilePath(zipFile.getAbsolutePath())
				.build();
	}
}
