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
import de.metas.user.UserId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.archive.ArchiveId;
import org.apache.commons.io.IOUtils;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.archive.api.impl.ArchiveDAO;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_Archive;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class DownloadFileProxyServiceTest
{
	private static final UserId USER = UserId.ofRepoId(100);
	private static final UserId OTHER_USER = UserId.ofRepoId(101);
	private static final byte[] BYTES = "pdf-bytes".getBytes();

	private long nowNanos;
	private DownloadFileProxyService service;
	private File tempFile;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		// The in-memory lookup throws a plain RuntimeException for a missing id; production's loadOutOfTrx returns null,
		// which ArchiveDAO.retrieveArchive turns into an AdempiereException "@NotFound@". Emulate the latter;
		// what the tests pin is the service's handling of that AdempiereException.
		Services.registerService(IArchiveDAO.class, new ArchiveDAO()
		{
			@Override
			public <T extends I_AD_Archive> T retrieveArchive(@NonNull final ArchiveId archiveId, @NonNull final Class<T> modelClass)
			{
				try
				{
					return super.retrieveArchive(archiveId, modelClass);
				}
				catch (final AdempiereException e)
				{
					throw e;
				}
				catch (final RuntimeException e)
				{
					throw new AdempiereException("@NotFound@ @AD_Archive_ID@: " + archiveId, e);
				}
			}
		});
		nowNanos = 0;
		service = new DownloadFileProxyService(new Ticker()
		{
			@Override
			public long read()
			{
				return nowNanos;
			}
		});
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

	private ArchiveId createArchive(final byte[] data, final boolean active)
	{
		final I_AD_Archive archive = InterfaceWrapperHelper.newInstance(I_AD_Archive.class);
		archive.setIsActive(active);
		InterfaceWrapperHelper.save(archive);
		if (data != null)
		{
			Services.get(IArchiveBL.class).setBinaryData(archive, data);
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
		assertThat(service.getFile("0123456789abcdef0123456789abcdef", USER)).isEmpty();
	}

	@Test
	void otherUser_isEmpty()
	{
		final String token = service.register(archiveFile(createArchive(BYTES, true)), USER);
		assertThat(service.getFile(token, OTHER_USER)).isEmpty();
		assertThat(service.getFile(token, USER)).isPresent();
	}

	@Test
	void after61MinutesWithoutAccess_isEmpty()
	{
		final String token = service.register(archiveFile(createArchive(BYTES, true)), USER);
		advanceMinutes(61);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void archiveSource_returnsBytesNameAndContentType() throws IOException
	{
		final String token = service.register(archiveFile(createArchive(BYTES, true)), USER);
		final Optional<DownloadFileProxyService.DownloadFile> file = service.getFile(token, USER);
		assertThat(file).isPresent();
		assertThat(file.get().getFilename()).isEqualTo("a.pdf");
		assertThat(file.get().getContentType()).isEqualTo("application/pdf");
		assertThat(bytesOf(file.get())).isEqualTo(BYTES);
	}

	@Test
	void inactiveArchive_isEmpty()
	{
		final String token = service.register(archiveFile(createArchive(BYTES, false)), USER);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void unknownArchiveId_isEmpty()
	{
		final String token = service.register(archiveFile(ArchiveId.ofRepoId(999999)), USER);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void archiveWithNullBinaryData_isEmpty()
	{
		final String token = service.register(archiveFile(createArchive(null, true)), USER);
		assertThat(service.getFile(token, USER)).isEmpty();
	}

	@Test
	void tempFileSource_sameBytesOnTwoGets() throws IOException
	{
		final String token = service.register(tempFileResult(), USER);
		assertThat(bytesOf(service.getFile(token, USER).get())).isEqualTo(BYTES);
		assertThat(bytesOf(service.getFile(token, USER).get())).isEqualTo(BYTES);
	}

	@Test
	void missingTempFile_isEmpty() throws IOException
	{
		final String token = service.register(tempFileResult(), USER);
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

	@Test
	void tokens_areUnique_and32HexChars()
	{
		final ProcessResultFile file = archiveFile(ArchiveId.ofRepoId(1));
		final Set<String> tokens = new HashSet<>();
		for (int i = 0; i < 1000; i++)
		{
			final String token = service.register(file, USER);
			assertThat(token).matches("[0-9a-f]{32}");
			tokens.add(token);
		}
		assertThat(tokens).hasSize(1000);
	}
}
