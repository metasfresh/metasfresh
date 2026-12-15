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

import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.i18n.ITranslatableString;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessResultFile;
import de.metas.util.Services;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Archive;
import org.compiere.model.I_AD_Table;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

class DownloadOutboundPdfsCommandTest
{
	private IArchiveBL archiveBL;
	private ArchiveFileNameService archiveFileNameService;
	private int orderTableId;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		archiveBL = Services.get(IArchiveBL.class);
		archiveFileNameService = ArchiveFileNameService.newInstanceForUnitTesting();

		// TableRecordReference.ofReferenced resolves the table name by AD_Table_ID
		final I_AD_Table orderTable = InterfaceWrapperHelper.newInstance(I_AD_Table.class);
		orderTable.setTableName(I_C_Order.Table_Name);
		InterfaceWrapperHelper.saveRecord(orderTable);
		orderTableId = orderTable.getAD_Table_ID();
	}

	private I_C_Doc_Outbound_Log log(final int orderId, @Nullable final String documentNo)
	{
		final I_C_Doc_Outbound_Log log = InterfaceWrapperHelper.newInstance(I_C_Doc_Outbound_Log.class);
		log.setAD_Table_ID(orderTableId);
		log.setRecord_ID(orderId);
		InterfaceWrapperHelper.saveRecord(log);
		// set after the first save: a new record without a DocumentNo gets one from the document sequence
		log.setDocumentNo(documentNo);
		InterfaceWrapperHelper.saveRecord(log);
		return log;
	}

	private I_C_Doc_Outbound_Log logWithArchive(final int orderId, @Nullable final byte[] pdf)
	{
		final I_C_Doc_Outbound_Log log = log(orderId, "DOC-" + orderId);

		final I_AD_Archive archive = InterfaceWrapperHelper.newInstance(I_AD_Archive.class);
		archive.setAD_Table_ID(orderTableId);
		archive.setRecord_ID(orderId);
		InterfaceWrapperHelper.saveRecord(archive);
		if (pdf != null)
		{
			archiveBL.setBinaryData(archive, pdf);
			InterfaceWrapperHelper.saveRecord(archive);
		}
		return log;
	}

	private DownloadOutboundPdfsCommand.Result run(final int zipIfMoreThan, final I_C_Doc_Outbound_Log... logs) throws IOException
	{
		return DownloadOutboundPdfsCommand.builder()
				.archiveBL(archiveBL)
				.archiveFileNameService(archiveFileNameService)
				.logs(Stream.of(logs))
				.zipIfMoreThan(zipIfMoreThan)
				.zipFileNamePrefix("Download PDF")
				.pinstanceId(PInstanceId.ofRepoId(1))
				.build()
				.execute();
	}

	private static List<String> zipEntryNames(final ProcessResultFile zipFile) throws IOException
	{
		final List<String> names = new ArrayList<>();
		try (final ZipInputStream zis = new ZipInputStream(Files.newInputStream(new File(zipFile.getTempFilePath()).toPath())))
		{
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null)
			{
				names.add(entry.getName());
			}
		}
		return names;
	}

	@Test
	void archiveWithoutBytes_isSkippedAndNamed_othersAreZipped() throws IOException
	{
		final DownloadOutboundPdfsCommand.Result result = run(0, logWithArchive(1, new byte[] { 1 }), logWithArchive(2, null), logWithArchive(3, new byte[] { 3 }));

		assertThat(result.getDownloadFiles()).hasSize(1);
		final ProcessResultFile zipFile = result.getDownloadFiles().get(0);
		assertThat(zipFile.getContentType()).isEqualTo("application/zip");
		assertThat(zipEntryNames(zipFile)).containsExactly("null-DOC-1.pdf", "null-DOC-3.pdf");
		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue).isEqualTo("DownloadOutboundPdfs.SentAsOneZip - 2. DownloadOutboundPdfs.SkippedWithoutPdf - 1, DOC-2");
	}

	@Test
	void noArchiveHasBytes_noFile_allNamed() throws IOException
	{
		final DownloadOutboundPdfsCommand.Result result = run(0, logWithArchive(1, null), logWithArchive(2, null));

		assertThat(result.getDownloadFiles()).isEmpty();
		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue).isEqualTo("DownloadOutboundPdfs.SkippedWithoutPdf - 2, DOC-1, DOC-2");
	}

	@Test
	void skippedLogs_namedInSelectionOrder_whetherWithoutArchiveOrWithoutBytes() throws IOException
	{
		final DownloadOutboundPdfsCommand.Result result = run(0, logWithArchive(1, null), logWithArchive(2, new byte[] { 2 }), log(3, "DOC-3"));

		assertThat(result.getDownloadFiles()).hasSize(1);
		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue).isEqualTo("DownloadOutboundPdfs.SentAsOneZip - 1. DownloadOutboundPdfs.SkippedWithoutPdf - 2, DOC-1, DOC-3");
	}

	@Test
	void skippedLogWithoutDocumentNo_isCountedButNotNamed() throws IOException
	{
		final DownloadOutboundPdfsCommand.Result result = run(500, log(1, null), log(2, "DOC-2"));

		assertThat(result.getDownloadFiles()).isEmpty();
		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue).isEqualTo("DownloadOutboundPdfs.SkippedWithoutPdf - 2, DOC-2");
	}

	@Test
	void moreThanTenSkipped_withBlankDocumentNos_endingStillAppended() throws IOException
	{
		// 11 skipped rows, 2 without DocumentNo: only 9 numbers are named, but the ending is decided by the skipped rows (11 > 10)
		final List<I_C_Doc_Outbound_Log> logs = new ArrayList<>();
		for (int i = 1; i <= 11; i++)
		{
			logs.add(log(i, i <= 2 ? null : "D" + i));
		}

		final DownloadOutboundPdfsCommand.Result result = run(500, logs.toArray(new I_C_Doc_Outbound_Log[0]));

		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue)
				.isEqualTo("DownloadOutboundPdfs.SkippedWithoutPdf - 11, D3, D4, D5, D6, D7, D8, D9, D10, D11, …");
	}

	@Test
	void exactlyTenSkipped_withBlankDocumentNo_noEnding() throws IOException
	{
		final List<I_C_Doc_Outbound_Log> logs = new ArrayList<>();
		for (int i = 1; i <= 10; i++)
		{
			logs.add(log(i, i == 1 ? null : "D" + i));
		}

		final DownloadOutboundPdfsCommand.Result result = run(500, logs.toArray(new I_C_Doc_Outbound_Log[0]));

		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue)
				.isEqualTo("DownloadOutboundPdfs.SkippedWithoutPdf - 10, D2, D3, D4, D5, D6, D7, D8, D9, D10");
	}
}
