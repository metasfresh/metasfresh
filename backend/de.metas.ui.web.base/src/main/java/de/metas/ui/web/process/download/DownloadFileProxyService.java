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

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Ticker;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import de.metas.process.ProcessResultFile;
import de.metas.user.UserId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.model.I_AD_Archive;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.File;
import java.security.SecureRandom;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Maps a random token to one file a process offers for download (an archived PDF or a temporary file).
 * An entry belongs to the user who registered it and expires 60 minutes after its last access.
 * <p>
 * Deliberately a plain Guava cache, not a {@code CCache}: the cache-reset endpoint must not clear it.
 */
@Service
public class DownloadFileProxyService
{
	private final SecureRandom secureRandom = new SecureRandom();

	private final Cache<String, Entry> cache;

	public DownloadFileProxyService()
	{
		this(Ticker.systemTicker());
	}

	@VisibleForTesting
	DownloadFileProxyService(@NonNull final Ticker ticker)
	{
		this.cache = CacheBuilder.newBuilder()
				.expireAfterAccess(60, TimeUnit.MINUTES)
				.ticker(ticker)
				.<String, Entry>removalListener(notification -> deleteTempFile(notification.getValue()))
				.build();
	}

	/**
	 * @return the token the caller can fetch the file with, as the same user
	 */
	public String register(@NonNull final ProcessResultFile file, @NonNull final UserId userId)
	{
		// A Guava cache with 4 segments clears expired entries on a write only in the written segment;
		// cleaning up first makes every registration remove all expired entries (and their temp files).
		cache.cleanUp();

		final byte[] bytes = new byte[16];
		secureRandom.nextBytes(bytes);
		final StringBuilder token = new StringBuilder(32);
		for (final byte b : bytes)
		{
			token.append(String.format("%02x", b));
		}

		final String tokenStr = token.toString();
		cache.put(tokenStr, new Entry(file, userId));
		return tokenStr;
	}

	/**
	 * @return empty for an unknown / expired token, another user's token, a missing or inactive archive or a missing temp file
	 */
	public Optional<DownloadFile> getFile(@NonNull final String token, @NonNull final UserId userId)
	{
		final Entry entry = cache.getIfPresent(token);
		if (entry == null || !entry.userId.equals(userId))
		{
			return Optional.empty();
		}

		final ProcessResultFile file = entry.file;
		final Resource data = file.getArchiveId() != null
				? archiveData(file.getArchiveId())
				: tempFileData(file.getTempFilePath());
		return data == null
				? Optional.empty()
				: Optional.of(new DownloadFile(file.getFilename(), file.getContentType(), data));
	}

	private static Resource archiveData(final ArchiveId archiveId)
	{
		final I_AD_Archive archive;
		try
		{
			archive = Services.get(IArchiveDAO.class).retrieveArchive(archiveId, I_AD_Archive.class);
		}
		catch (final AdempiereException e)
		{
			return null; // not found
		}
		if (!archive.isActive())
		{
			return null;
		}

		final byte[] bytes = Services.get(IArchiveBL.class).getBinaryData(archive);
		return bytes != null ? new ByteArrayResource(bytes) : null;
	}

	private static Resource tempFileData(final String tempFilePath)
	{
		final File file = new File(tempFilePath);
		return file.isFile() ? new FileSystemResource(file) : null;
	}

	private static void deleteTempFile(final Entry entry)
	{
		final String tempFilePath = entry != null ? entry.file.getTempFilePath() : null;
		if (tempFilePath != null)
		{
			// best effort: File.deleteOnExit() was registered when the file was created
			new File(tempFilePath).delete();
		}
	}

	@Value
	public static class DownloadFile
	{
		@NonNull String filename;
		@NonNull String contentType;
		@NonNull Resource data;
	}

	private static final class Entry
	{
		private final ProcessResultFile file;
		private final UserId userId;

		private Entry(final ProcessResultFile file, final UserId userId)
		{
			this.file = file;
			this.userId = userId;
		}
	}
}
