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
import de.metas.common.util.time.SystemTime;
import de.metas.document.archive.DocOutboundLogId;
import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.process.IProcessPrecondition;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.process.ProcessResultFile;
import de.metas.ui.web.process.adprocess.ViewBasedProcessTemplate;
import de.metas.ui.web.view.IViewRow;
import de.metas.ui.web.window.datatypes.DocumentIdsSelection;
import de.metas.util.Services;
import de.metas.util.StreamUtils;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_AD_Archive;
import org.compiere.util.Env;
import org.compiere.util.MimeType;

import java.io.File;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Offers the last archived PDF of each selected {@code C_Doc_Outbound_Log} row for download,
 * as separate files or (above a threshold) as one zip.
 */
public class DownloadOutboundPdfs extends ViewBasedProcessTemplate implements IProcessPrecondition
{
	private static final String SYSCONFIG_MaxSelectionSize = "de.metas.archive.download.MaxSelectionSize";
	private static final String SYSCONFIG_ZipIfMoreThan = "de.metas.archive.download.ZipIfMoreThan";
	private static final int DEFAULT_MaxSelectionSize = 500;
	private static final int DEFAULT_ZipIfMoreThan = 500;

	private static final AdMessageKey MSG_SentAsSeparateFiles = AdMessageKey.of("DownloadOutboundPdfs.SentAsSeparateFiles");
	private static final AdMessageKey MSG_SentAsOneZip = AdMessageKey.of("DownloadOutboundPdfs.SentAsOneZip");
	private static final AdMessageKey MSG_SkippedWithoutPdf = AdMessageKey.of("DownloadOutboundPdfs.SkippedWithoutPdf");

	private static final DateTimeFormatter ZIP_NAME_TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private static final int CHUNK_SIZE = 500;

	private final IArchiveBL archiveBL = Services.get(IArchiveBL.class);
	private final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
	private final IDocOutboundDAO docOutboundDAO = Services.get(IDocOutboundDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	private final IMsgBL msgBL = Services.get(IMsgBL.class);
	private final ArchiveFileNameService archiveFileNameService = SpringContextHolder.instance.getBean(ArchiveFileNameService.class);

	@Value
	private static class PdfToDownload
	{
		@NonNull ArchiveId archiveId;
		@NonNull String fileName;
	}

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable()
	{
		final DocumentIdsSelection selectedRowIds = getSelectedRowIds();
		if (selectedRowIds.isEmpty())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}

		// do not use isMoreThanAllowedSelected(): it throws on select-all
		final long count = selectedRowIds.isAll() ? getView().size() : selectedRowIds.size();
		final int max = getSysConfigInt(SYSCONFIG_MaxSelectionSize, DEFAULT_MaxSelectionSize);
		if (max > 0 && count > max)
		{
			return ProcessPreconditionsResolution.rejectBecauseTooManyRecordsSelected(max);
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt() throws Exception
	{
		final List<PdfToDownload> pdfs = new ArrayList<>();
		final List<String> skippedDocumentNos = new ArrayList<>();
		streamLogs().forEach(log -> {
			final I_AD_Archive archiveRecord = archiveBL.getLastArchiveRecord(TableRecordReference.ofReferenced(log)).orElse(null);
			if (archiveRecord != null)
			{
				// keep only the id and the name: the archive record holds the PDF bytes (BinaryData is not lazy-loaded)
				pdfs.add(new PdfToDownload(ArchiveId.ofRepoId(archiveRecord.getAD_Archive_ID()), archiveFileNameService.computePdfFileName(archiveRecord, log)));
			}
			else
			{
				skippedDocumentNos.add(log.getDocumentNo());
			}
		});

		final int n = pdfs.size();
		final String adLanguage = Env.getADLanguageOrBaseLanguage(getCtx());
		final StringBuilder resultMsg = new StringBuilder();

		if (n > 0)
		{
			final int zipIfMoreThan = getSysConfigInt(SYSCONFIG_ZipIfMoreThan, DEFAULT_ZipIfMoreThan);
			final boolean zip = zipIfMoreThan == 0 || n > zipIfMoreThan;
			if (zip)
			{
				getResult().setDownloadFiles(ImmutableList.of(createZipFile(pdfs)));
			}
			else
			{
				getResult().setDownloadFiles(pdfs.stream()
						.map(pdf -> ProcessResultFile.builder()
								.filename(pdf.getFileName())
								.contentType(MimeType.TYPE_PDF)
								.archiveId(pdf.getArchiveId())
								.build())
						.collect(ImmutableList.toImmutableList()));
			}
			resultMsg.append(msgBL.getMsg(adLanguage, zip ? MSG_SentAsOneZip : MSG_SentAsSeparateFiles, new Object[] { String.valueOf(n) }));
		}

		if (!skippedDocumentNos.isEmpty())
		{
			if (resultMsg.length() > 0)
			{
				resultMsg.append(". ");
			}
			resultMsg.append(msgBL.getMsg(adLanguage, MSG_SkippedWithoutPdf,
					new Object[] { String.valueOf(skippedDocumentNos.size()), SkippedDocumentNosFormatter.formatCapped(skippedDocumentNos) }));
		}

		if (resultMsg.length() == 0)
		{
			// every selected row vanished before the run: say so instead of an empty notification
			resultMsg.append(msgBL.getMsg(adLanguage, MSG_SentAsSeparateFiles, new Object[] { "0" }));
		}

		return resultMsg.toString();
	}

	private ProcessResultFile createZipFile(@NonNull final List<PdfToDownload> pdfs) throws IOException
	{
		final File zipFile = File.createTempFile("DownloadOutboundPdfs_" + getPinstanceId().getRepoId(), ".zip");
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
				.filename(getProcessInfo().getTitle() + "_" + SystemTime.asLocalDateTime().format(ZIP_NAME_TIMESTAMP) + ".zip")
				.contentType("application/zip")
				.tempFilePath(zipFile.getAbsolutePath())
				.build();
	}

	private int getSysConfigInt(final String name, final int defaultValue)
	{
		return sysConfigBL.getIntValue(name, defaultValue, Env.getAD_Client_ID(getCtx()), Env.getAD_Org_ID(getCtx()));
	}

	@NonNull
	private Stream<I_C_Doc_Outbound_Log> streamLogs()
	{
		final DocumentIdsSelection selectedRowIds = getSelectedRowIds();
		if (selectedRowIds.isEmpty())
		{
			return Stream.empty(); // shall not happen
		}
		else if (selectedRowIds.isAll())
		{
			final Stream<? extends IViewRow> rows = getView().streamByIds(selectedRowIds, getViewOrderBys(), QueryLimit.NO_LIMIT);
			return StreamUtils.dice(rows, CHUNK_SIZE)
					.flatMap(chunk -> docOutboundDAO.streamByIdsInOrder(chunk.stream()
							.map(row -> row.getId().toId(DocOutboundLogId::ofRepoId))
							.collect(ImmutableList.toImmutableList())));
		}
		else
		{
			return docOutboundDAO.streamByIdsInOrder(selectedRowIds.toIdsList(DocOutboundLogId::ofRepoId));
		}
	}
}
