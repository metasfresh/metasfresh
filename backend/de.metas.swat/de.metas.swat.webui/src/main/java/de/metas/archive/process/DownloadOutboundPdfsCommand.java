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
import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.ITranslatableString;
import de.metas.i18n.TranslatableStringBuilder;
import de.metas.i18n.TranslatableStrings;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessResultFile;
import de.metas.util.Check;
import de.metas.util.StreamUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_AD_Archive;
import org.compiere.util.MimeType;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Collects the last archived PDF of each given {@code C_Doc_Outbound_Log} and turns them into download files:
 * separate PDFs, or one zip when more than {@code zipIfMoreThan} PDFs are found (0 = always zip).
 * Logs without an archived PDF, or (zip only) whose archive has no bytes when its entry is written, are skipped; the summary message gives their number and the first 10 of their document numbers.
 * <p>
 * Single use: {@link #execute()} once per instance.
 */
class DownloadOutboundPdfsCommand
{
	private static final AdMessageKey MSG_SentAsSeparateFiles = AdMessageKey.of("DownloadOutboundPdfs.SentAsSeparateFiles");
	private static final AdMessageKey MSG_SentAsOneZip = AdMessageKey.of("DownloadOutboundPdfs.SentAsOneZip");
	private static final AdMessageKey MSG_SkippedWithoutPdf = AdMessageKey.of("DownloadOutboundPdfs.SkippedWithoutPdf");

	/**
	 * Logs, resp. zip entries, whose archives are loaded per query. Each loaded {@code AD_Archive} record carries its PDF bytes
	 * ({@code BinaryData} is not lazy-loaded), so this also bounds how many PDFs are in memory at once.
	 */
	private static final int ARCHIVE_LOOKUP_CHUNK_SIZE = 100;

	@NonNull private final IArchiveBL archiveBL;
	@NonNull private final ArchiveFileNameService archiveFileNameService;

	@NonNull private final Stream<I_C_Doc_Outbound_Log> logs;
	private final int zipIfMoreThan;
	@NonNull private final String zipFileNamePrefix;
	@NonNull private final PInstanceId pinstanceId;

	private final List<OutboundPdfToDownload> pdfs = new ArrayList<>();
	private final List<SelectedOutboundLog> skippedLogs = new ArrayList<>();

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

	Result execute() throws IOException
	{
		int selectionIndex = 0;
		for (final Iterator<List<I_C_Doc_Outbound_Log>> chunks = StreamUtils.dice(logs, ARCHIVE_LOOKUP_CHUNK_SIZE).iterator(); chunks.hasNext(); )
		{
			final List<I_C_Doc_Outbound_Log> chunk = chunks.next();
			collectPdfs(chunk, selectionIndex);
			selectionIndex += chunk.size();
		}

		final ImmutableList<ProcessResultFile> downloadFiles;
		final TranslatableStringBuilder summaryMessage = TranslatableStrings.builder();
		final boolean isZip = !pdfs.isEmpty() && (zipIfMoreThan == 0 || pdfs.size() > zipIfMoreThan);
		if (isZip)
		{
			final OutboundPdfsZipFileCreator.Result zipResult = OutboundPdfsZipFileCreator.builder()
					.archiveBL(archiveBL)
					.zipFileNamePrefix(zipFileNamePrefix)
					.pinstanceId(pinstanceId)
					.archiveLookupChunkSize(ARCHIVE_LOOKUP_CHUNK_SIZE)
					.build()
					.create(pdfs);
			skippedLogs.addAll(zipResult.getLogsWithoutData());
			final ProcessResultFile zipFile = zipResult.getZipFile();
			downloadFiles = zipFile != null ? ImmutableList.of(zipFile) : ImmutableList.of();
			final int pdfsInZip = pdfs.size() - zipResult.getLogsWithoutData().size();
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

		if (!skippedLogs.isEmpty())
		{
			if (!summaryMessage.isEmpty())
			{
				summaryMessage.append(". ");
			}
			summaryMessage.appendADMessage(MSG_SkippedWithoutPdf, String.valueOf(skippedLogs.size()), SkippedDocumentNosFormatter.formatCapped(getSkippedDocumentNosInSelectionOrder(), skippedLogs.size()));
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

	private void collectPdfs(@NonNull final List<I_C_Doc_Outbound_Log> chunk, final int firstSelectionIndex)
	{
		final ImmutableMap<TableRecordReference, I_AD_Archive> lastArchives = archiveBL.getLastArchiveRecordsByRecordRef(
				chunk.stream().map(TableRecordReference::ofReferenced).collect(ImmutableList.toImmutableList()));
		for (int i = 0; i < chunk.size(); i++)
		{
			final I_C_Doc_Outbound_Log log = chunk.get(i);
			final SelectedOutboundLog selectedLog = new SelectedOutboundLog(firstSelectionIndex + i, log.getDocumentNo());
			final I_AD_Archive archiveRecord = lastArchives.get(TableRecordReference.ofReferenced(log));
			if (archiveRecord != null)
			{
				pdfs.add(new OutboundPdfToDownload(selectedLog, ArchiveId.ofRepoId(archiveRecord.getAD_Archive_ID()), archiveFileNameService.computePdfFileName(archiveRecord, log)));
			}
			else
			{
				skippedLogs.add(selectedLog);
			}
		}
	}

	/**
	 * The document numbers of the skipped logs in selection order; logs without a document number are left out.
	 */
	private ImmutableList<String> getSkippedDocumentNosInSelectionOrder()
	{
		return skippedLogs.stream()
				.sorted(Comparator.comparingInt(SelectedOutboundLog::getSelectionIndex))
				.map(SelectedOutboundLog::getDocumentNo)
				.filter(Check::isNotBlank)
				.collect(ImmutableList.toImmutableList());
	}

	private static ProcessResultFile toProcessResultFile(@NonNull final OutboundPdfToDownload pdf)
	{
		return ProcessResultFile.builder()
				.filename(pdf.getFileName())
				.contentType(MimeType.TYPE_PDF)
				.archiveId(pdf.getArchiveId())
				.build();
	}
}
