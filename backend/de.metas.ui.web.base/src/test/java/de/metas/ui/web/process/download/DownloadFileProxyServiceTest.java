/*
 * #%L
 * de.metas.ui.web.base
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

package de.metas.ui.web.process.download;

import com.google.common.base.Ticker;
import de.metas.process.ProcessResultFile;
import de.metas.organization.OrgId;
import de.metas.user.UserId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.archive.api.impl.ArchiveDAO;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.apache.commons.io.IOUtils;
import org.compiere.model.I_AD_Archive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class DownloadFileProxyServiceTest
{
	private static final UserId USER = UserId.ofRepoId(100);
	private static final UserId OTHER_USER = UserId.ofRepoId(101);
	private static final byte[] BYTES = "pdf-bytes".getBytes();

	private ISysConfigBL sysConfigBL;
	private IArchiveBL archiveBL;
	private long nowNanos;
	private DownloadFileProxyService service;
	private File tempFile;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		// The in-memory lookup throws a plain RuntimeException for a missing id; production's load returns null.
		// Emulate production: what the tests pin is the service's handling of that null.
		Services.registerService(IArchiveDAO.class, new ArchiveDAO()
		{
			@Override
			@Nullable
			public I_AD_Archive retrieveArchive(@NonNull final ArchiveId archiveId)
			{
				try
				{
					return super.retrieveArchive(archiveId);
				}
				catch (final RuntimeException e)
				{
					return null;
				}
			}
		});
		sysConfigBL = Services.get(ISysConfigBL.class);
		archiveBL = Services.get(IArchiveBL.class);
		nowNanos = 0;
		service = newService();
	}

	private DownloadFileProxyService newService()
	{
		return new DownloadFileProxyService(new Ticker()
		{
			@Override
			public long read()
			{
				return nowNanos;
			}
		});
	}

	private void setExpirationSysConfig(final int minutes)
	{
		sysConfigBL.setValue(DownloadFileProxyService.SYSCONFIG_FileExpirationTimeoutInMinutes, minutes, ClientId.SYSTEM, OrgId.ANY);
	}

	@AfterEach
	void afterEach()
	{
		if (tempFile != null)
		{
			tempFile.delete();
		}
	}

	private void advanceMinutes(final long minutes)
	{
		nowNanos += TimeUnit.MINUTES.toNanos(minutes);
	}

	private ArchiveId createArchive(@Nullable final byte[] data, final boolean isActive)
	{
		final I_AD_Archive archive = InterfaceWrapperHelper.newInstance(I_AD_Archive.class);
		archive.setIsActive(isActive);
		InterfaceWrapperHelper.save(archive);
		if (data != null)
		{
			archiveBL.setBinaryData(archive, data);
			InterfaceWrapperHelper.save(archive);
		}
		return ArchiveId.ofRepoId(archive.getAD_Archive_ID());
	}

	private static ProcessResultFile archiveFile(final ArchiveId archiveId)
	{
		return ProcessResultFile.builder().filename("a.pdf").contentType("application/pdf").archiveId(archiveId).build();
	}

	private ProcessResultFile tempFileResult() throws IOException
	{
		tempFile = File.createTempFile("DownloadFileProxyServiceTest", ".zip");
		Files.write(tempFile.toPath(), BYTES);
		return ProcessResultFile.builder().filename("a.zip").contentType("application/zip").tempFilePath(tempFile.getAbsolutePath()).build();
	}

	private static byte[] bytesOf(final DownloadFileProxyService.DownloadFile file) throws IOException
	{
		try (InputStream in = file.getData().getInputStream())
		{
			return IOUtils.toByteArray(in);
		}
	}

	@Test
	void unknownToken_isEmpty()
	{
		assertThat(service.getFile(DownloadFileToken.ofString("0123456789abcdef0123456789abcdef"), USER)).isEmpty();
	}

	@Test
	void otherUser_isEmpty()
	{
		final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, true)), USER);
		assertThat(service.getFile(token, OTHER_USER)).isEmpty();
		assertThat(service.getFile(token, USER)).isPresent();
	}

	@Test
	void after61MinutesWithoutAccess_isEmpty()
	{
		final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, true)), USER);
		advanceMinutes(61);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void archiveSource_returnsBytesNameAndContentType() throws IOException
	{
		final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, true)), USER);
		final DownloadFileProxyService.DownloadFile file = service.getFile(token, USER).orElseThrow(() -> new AssertionError("file expected"));
		assertThat(file.getFilename()).isEqualTo("a.pdf");
		assertThat(file.getContentType()).isEqualTo("application/pdf");
		assertThat(bytesOf(file)).isEqualTo(BYTES);
	}

	@Test
	void inactiveArchive_isEmpty()
	{
		final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, false)), USER);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void unknownArchiveId_isEmpty()
	{
		final DownloadFileToken token = service.register(archiveFile(ArchiveId.ofRepoId(999999)), USER);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void archiveWithNullBinaryData_isEmpty()
	{
		final DownloadFileToken token = service.register(archiveFile(createArchive(null, true)), USER);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void tempFileSource_sameBytesOnTwoGets() throws IOException
	{
		final DownloadFileToken token = service.register(tempFileResult(), USER);
		assertThat(bytesOf(service.getFile(token, USER).get())).isEqualTo(BYTES);
		assertThat(bytesOf(service.getFile(token, USER).get())).isEqualTo(BYTES);
	}

	@Test
	void missingTempFile_isEmpty() throws IOException
	{
		final DownloadFileToken token = service.register(tempFileResult(), USER);
		assertThat(tempFile.delete()).isTrue();
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void expiredTempFile_isDeletedByTheNextRegister() throws IOException
	{
		service.register(tempFileResult(), USER);
		assertThat(tempFile).exists();

		advanceMinutes(61);
		service.register(archiveFile(createArchive(BYTES, true)), USER);

		assertThat(tempFile).doesNotExist();
	}

	@Nested
	class Expiry
	{
		@Test
		void isMeasuredFromTheLastAccess()
		{
			final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, true)), USER);

			advanceMinutes(50);
			assertThat(service.getFile(token, USER)).isPresent();
			advanceMinutes(50); // 100 min after registration, 50 min after the last access
			assertThat(service.getFile(token, USER)).isPresent();
			advanceMinutes(61); // 161 min, 61 min after the last access
			assertThat(service.getFile(token, USER)).isEmpty();
		}

		@Test
		void usesTheConfiguredMinutes()
		{
			setExpirationSysConfig(5);
			service = newService();
			final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, true)), USER);

			advanceMinutes(4);
			assertThat(service.getFile(token, USER)).isPresent();
			advanceMinutes(6);
			assertThat(service.getFile(token, USER)).isEmpty();
		}

		@Test
		void zeroOrNegativeConfiguredMinutes_fallBackTo60()
		{
			for (final int configured : new int[] { 0, -5 })
			{
				setExpirationSysConfig(configured);
				service = newService();
				nowNanos = 0;
				final DownloadFileToken token = service.register(archiveFile(createArchive(BYTES, true)), USER);

				advanceMinutes(59);
				assertThat(service.getFile(token, USER)).as("configured %s", configured).isPresent();
				advanceMinutes(61);
				assertThat(service.getFile(token, USER)).as("configured %s", configured).isEmpty();
			}
		}
	}

	@Test
	void tokens_areUnique_and32HexChars()
	{
		final ProcessResultFile file = archiveFile(ArchiveId.ofRepoId(1));
		final Set<DownloadFileToken> tokens = new HashSet<>();
		for (int i = 0; i < 1000; i++)
		{
			final DownloadFileToken token = service.register(file, USER);
			assertThat(token.getAsString()).matches("[0-9a-f]{32}");
			tokens.add(token);
		}
		assertThat(tokens).hasSize(1000);
	}
}
