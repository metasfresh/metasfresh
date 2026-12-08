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
import com.google.common.io.BaseEncoding;
import de.metas.process.ProcessResultFile;
import de.metas.user.UserId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.archive.api.IArchiveDAO;
import org.adempiere.service.ISysConfigBL;
import org.compiere.model.I_AD_Archive;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.io.File;
import java.security.SecureRandom;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Maps a random token to one file a process offers for download (an archived PDF or a temporary file).
 * An entry belongs to the user who registered it and expires after its last access, by default 60 minutes (AD_SysConfig {@value #SYSCONFIG_FileExpirationTimeoutInMinutes}, read once at startup).
 * <p>
 * Deliberately a plain Guava cache, not a {@code CCache}: the cache-reset endpoint must not clear it.
 */
@Service
public class DownloadFileProxyService
{
	@VisibleForTesting
	static final String SYSCONFIG_FileExpirationTimeoutInMinutes = "de.metas.ui.web.process.download.FileExpirationTimeoutInMinutes";
	private static final int DEFAULT_FileExpirationTimeoutInMinutes = 60;

	@NonNull private final IArchiveDAO archiveDAO = Services.get(IArchiveDAO.class);
	@NonNull private final IArchiveBL archiveBL = Services.get(IArchiveBL.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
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
				.expireAfterAccess(getFileExpirationTimeoutInMinutes(), TimeUnit.MINUTES)
				.ticker(ticker)
				.<String, Entry>removalListener(notification -> deleteTempFile(notification.getValue()))
				.build();
	}

	/** A value of 0 or below (Guava rejects a negative duration; 0 would expire every token at once) falls back to the default. */
	private int getFileExpirationTimeoutInMinutes()
	{
		final int minutes = sysConfigBL.getIntValue(SYSCONFIG_FileExpirationTimeoutInMinutes, DEFAULT_FileExpirationTimeoutInMinutes);
		return minutes > 0 ? minutes : DEFAULT_FileExpirationTimeoutInMinutes;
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
		final String tokenStr = BaseEncoding.base16().lowerCase().encode(bytes);
		cache.put(tokenStr, new Entry(file, userId));
		return tokenStr;
	}

	/**
	 * @return empty for an unknown / expired token, another user's token, a missing or inactive archive or a missing temp file
	 */
	public Optional<DownloadFile> getFile(@NonNull final String token, @NonNull final UserId userId)
	{
		final Entry entry = cache.getIfPresent(token);
		if (entry == null || !entry.getUserId().equals(userId))
		{
			return Optional.empty();
		}

		final ProcessResultFile file = entry.getFile();
		final Resource data = file.getArchiveId() != null
				? archiveData(file.getArchiveId())
				: tempFileData(file.getTempFilePath());
		return data == null
				? Optional.empty()
				: Optional.of(new DownloadFile(file.getFilename(), file.getContentType(), data));
	}

	@Nullable
	private Resource archiveData(final ArchiveId archiveId)
	{
		// null for a missing archive; any other failure (e.g. DB) propagates instead of turning into a 404
		final I_AD_Archive archive = archiveDAO.retrieveArchive(archiveId);
		if (archive == null)
		{
			return null;
		}
		if (!archive.isActive())
		{
			return null;
		}

		final byte[] bytes = archiveBL.getBinaryData(archive);
		return bytes != null ? new ByteArrayResource(bytes) : null;
	}

	@Nullable
	private static Resource tempFileData(final String tempFilePath)
	{
		final File file = new File(tempFilePath);
		return file.isFile() ? new FileSystemResource(file) : null;
	}

	private static void deleteTempFile(final Entry entry)
	{
		final String tempFilePath = entry.getTempFilePath();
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

	@Value
	private static class Entry
	{
		@NonNull ProcessResultFile file;
		@NonNull UserId userId;

		@Nullable
		String getTempFilePath()
		{
			return file.getTempFilePath();
		}
	}
}
