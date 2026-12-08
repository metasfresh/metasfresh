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
	private int orderTableId;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		archiveBL = Services.get(IArchiveBL.class);

		// TableRecordReference.ofReferenced resolves the table name by AD_Table_ID
		final I_AD_Table orderTable = InterfaceWrapperHelper.newInstance(I_AD_Table.class);
		orderTable.setTableName(I_C_Order.Table_Name);
		InterfaceWrapperHelper.saveRecord(orderTable);
		orderTableId = orderTable.getAD_Table_ID();
	}

	private I_C_Doc_Outbound_Log logWithArchive(final int orderId, @Nullable final byte[] pdf)
	{
		final I_C_Doc_Outbound_Log log = InterfaceWrapperHelper.newInstance(I_C_Doc_Outbound_Log.class);
		log.setAD_Table_ID(orderTableId);
		log.setRecord_ID(orderId);
		log.setDocumentNo("DOC-" + orderId);
		InterfaceWrapperHelper.saveRecord(log);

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

	private DownloadOutboundPdfsCommand.Result runZip(final I_C_Doc_Outbound_Log... logs) throws IOException
	{
		return DownloadOutboundPdfsCommand.builder()
				.archiveBL(archiveBL)
				.archiveFileNameService(ArchiveFileNameService.newInstanceForUnitTesting())
				.logs(Stream.of(logs))
				.zipIfMoreThan(0)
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
		final I_C_Doc_Outbound_Log withPdf1 = logWithArchive(1, new byte[] { 1 });
		final I_C_Doc_Outbound_Log withoutBytes = logWithArchive(2, null);
		final I_C_Doc_Outbound_Log withPdf2 = logWithArchive(3, new byte[] { 3 });

		final DownloadOutboundPdfsCommand.Result result = runZip(withPdf1, withoutBytes, withPdf2);

		assertThat(result.getDownloadFiles()).hasSize(1);
		final ProcessResultFile zipFile = result.getDownloadFiles().get(0);
		assertThat(zipFile.getContentType()).isEqualTo("application/zip");
		assertThat(zipEntryNames(zipFile)).hasSize(2).noneMatch(name -> name.contains("DOC-2"));
		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue).asString().contains("DOC-2");
	}

	@Test
	void noArchiveHasBytes_noFile_allNamed() throws IOException
	{
		final DownloadOutboundPdfsCommand.Result result = runZip(logWithArchive(1, null), logWithArchive(2, null));

		assertThat(result.getDownloadFiles()).isEmpty();
		assertThat(result.getSummaryMessage()).extracting(ITranslatableString::getDefaultValue).asString().contains("DOC-1", "DOC-2");
	}
}
