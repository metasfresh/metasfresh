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
import de.metas.i18n.ITranslatableString;
import de.metas.i18n.TranslatableStringBuilder;
import de.metas.i18n.TranslatableStrings;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessResultFile;
import de.metas.util.StreamUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Archive;
import org.compiere.util.MimeType;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Collects the last archived PDF of each given {@code C_Doc_Outbound_Log} and turns them into download files:
 * separate PDFs, or one zip when more than {@code zipIfMoreThan} PDFs are found (0 = always zip).
 * Logs without an archived PDF, or (zip only) whose archive has no bytes when its entry is written, are skipped and named in the summary message.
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

	@NonNull private final IArchiveBL archiveBL;
	@NonNull private final ArchiveFileNameService archiveFileNameService;

	@NonNull private final Stream<I_C_Doc_Outbound_Log> logs;
	private final int zipIfMoreThan;
	@NonNull private final String zipFileNamePrefix;
	@NonNull private final PInstanceId pinstanceId;

	@Builder
	private DownloadOutboundPdfsCommand(
			@NonNull final IArchiveBL archiveBL,
			@NonNull final ArchiveFileNameService archiveFileNameService,
			@NonNull final Stream<I_C_Doc_Outbound_Log> logs,
			final int zipIfMoreThan,
			@NonNull final String zipFileNamePrefix,
			@NonNull final PInstanceId pinstanceId)
	{
		this.archiveBL = archiveBL;
		this.archiveFileNameService = archiveFileNameService;
		this.logs = logs;
		this.zipIfMoreThan = zipIfMoreThan;
		this.zipFileNamePrefix = zipFileNamePrefix;
		this.pinstanceId = pinstanceId;
	}

	@Value
	@Builder
	static class Result
	{
		/** empty when no log has a PDF */
		@NonNull ImmutableList<ProcessResultFile> downloadFiles;
		@NonNull ITranslatableString summaryMessage;
	}

	@Value
	private static class PdfToDownload
	{
		@NonNull ArchiveId archiveId;
		@NonNull String fileName;
		@Nullable String documentNo;
	}

	@Value
	private static class ZipFileResult
	{
		/** null when no PDF had bytes */
		@Nullable ProcessResultFile zipFile;
		/** may contain null: {@code C_Doc_Outbound_Log.DocumentNo} is optional */
		@NonNull List<String> documentNosWithoutData;
	}

	Result execute() throws IOException
	{
		final List<PdfToDownload> pdfs = new ArrayList<>();
		final List<String> skippedDocumentNos = new ArrayList<>();
		StreamUtils.dice(logs, ARCHIVE_LOOKUP_CHUNK_SIZE).forEach(chunk -> {
			final ImmutableMap<TableRecordReference, I_AD_Archive> lastArchives = archiveBL.getLastArchiveRecordsByRecordRef(
					chunk.stream().map(TableRecordReference::ofReferenced).collect(ImmutableList.toImmutableList()));
			for (final I_C_Doc_Outbound_Log log : chunk)
			{
				final I_AD_Archive archiveRecord = lastArchives.get(TableRecordReference.ofReferenced(log));
				if (archiveRecord != null)
				{
					// keep only the id and the name: the archive record holds the PDF bytes
					pdfs.add(new PdfToDownload(ArchiveId.ofRepoId(archiveRecord.getAD_Archive_ID()), archiveFileNameService.computePdfFileName(archiveRecord, log), log.getDocumentNo()));
				}
				else
				{
					skippedDocumentNos.add(log.getDocumentNo());
				}
			}
		});

		final ImmutableList<ProcessResultFile> downloadFiles;
		final TranslatableStringBuilder summaryMessage = TranslatableStrings.builder();
		final boolean isZip = !pdfs.isEmpty() && (zipIfMoreThan == 0 || pdfs.size() > zipIfMoreThan);
		if (isZip)
		{
			final ZipFileResult zipFileResult = createZipFile(pdfs);
			skippedDocumentNos.addAll(zipFileResult.getDocumentNosWithoutData());
			final ProcessResultFile zipFile = zipFileResult.getZipFile();
			downloadFiles = zipFile != null ? ImmutableList.of(zipFile) : ImmutableList.of();
			final int pdfsInZip = pdfs.size() - zipFileResult.getDocumentNosWithoutData().size();
			if (pdfsInZip > 0)
			{
				summaryMessage.appendADMessage(MSG_SentAsOneZip, String.valueOf(pdfsInZip));
			}
		}
		else if (!pdfs.isEmpty())
		{
			downloadFiles = pdfs.stream().map(DownloadOutboundPdfsCommand::toProcessResultFile).collect(ImmutableList.toImmutableList());
			summaryMessage.appendADMessage(MSG_SentAsSeparateFiles, String.valueOf(pdfs.size()));
		}
		else
		{
			downloadFiles = ImmutableList.of();
		}

		if (!skippedDocumentNos.isEmpty())
		{
			if (!summaryMessage.isEmpty())
			{
				summaryMessage.append(". ");
			}
			summaryMessage.appendADMessage(MSG_SkippedWithoutPdf, String.valueOf(skippedDocumentNos.size()), SkippedDocumentNosFormatter.formatCapped(skippedDocumentNos));
		}

		if (summaryMessage.isEmpty())
		{
			// every selected row vanished before the run: say so instead of an empty notification
			summaryMessage.appendADMessage(MSG_SentAsSeparateFiles, "0");
		}

		return Result.builder()
				.downloadFiles(downloadFiles)
				.summaryMessage(summaryMessage.build())
				.build();
	}

	private static ProcessResultFile toProcessResultFile(@NonNull final PdfToDownload pdf)
	{
		return ProcessResultFile.builder()
				.filename(pdf.getFileName())
				.contentType(MimeType.TYPE_PDF)
				.archiveId(pdf.getArchiveId())
				.build();
	}

	private ZipFileResult createZipFile(@NonNull final List<PdfToDownload> pdfs) throws IOException
	{
		final File zipFile = File.createTempFile("DownloadOutboundPdfs_" + pinstanceId.getRepoId(), ".zip");
		zipFile.deleteOnExit();

		final List<String> entryNames = OutboundPdfsZipWriter.makeUniqueEntryNames(
				pdfs.stream().map(PdfToDownload::getFileName).collect(ImmutableList.toImmutableList()));
		final List<OutboundPdfsZipWriter.NamedPdf> namedPdfs = new ArrayList<>(pdfs.size());
		final Map<String, String> documentNoByEntryName = new HashMap<>(pdfs.size());
		for (int i = 0; i < pdfs.size(); i++)
		{
			final PdfToDownload pdf = pdfs.get(i);
			final ArchiveId archiveId = pdf.getArchiveId();
			documentNoByEntryName.put(entryNames.get(i), pdf.getDocumentNo());
			// loaded by id when its entry is written, so only one PDF is in memory at a time
			namedPdfs.add(new OutboundPdfsZipWriter.NamedPdf(entryNames.get(i), () -> getBinaryDataOrNull(archiveId)));
		}
		final List<String> documentNosWithoutData = OutboundPdfsZipWriter.writeZip(zipFile, namedPdfs)
				.stream()
				.map(documentNoByEntryName::get)
				.collect(Collectors.toList());

		if (documentNosWithoutData.size() == pdfs.size())
		{
			// best effort: File.deleteOnExit() was registered above
			zipFile.delete();
			return new ZipFileResult(null, documentNosWithoutData);
		}

		final ProcessResultFile zipResultFile = ProcessResultFile.builder()
				.filename(zipFileNamePrefix + "_" + SystemTime.asLocalDateTime().format(ZIP_NAME_TIMESTAMP) + ".zip")
				.contentType("application/zip")
				.tempFilePath(zipFile.getAbsolutePath())
				.build();
		return new ZipFileResult(zipResultFile, documentNosWithoutData);
	}

	/**
	 * @return {@code null} if the archive was deleted meanwhile or its storage has no bytes
	 */
	@Nullable
	private byte[] getBinaryDataOrNull(@NonNull final ArchiveId archiveId)
	{
		final I_AD_Archive archive = archiveBL.getArchiveRecordByIdOrNull(archiveId);
		return archive != null ? archiveBL.getBinaryData(archive) : null;
	}
}
