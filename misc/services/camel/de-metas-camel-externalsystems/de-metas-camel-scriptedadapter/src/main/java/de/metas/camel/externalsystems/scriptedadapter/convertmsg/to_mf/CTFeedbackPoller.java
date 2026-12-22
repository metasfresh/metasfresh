/*
 * #%L
 * de-metas-camel-scriptedadapter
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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.to_mf;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Polls the carrier's feedback folder with ONE SFTP session per poll covering all subfolders.
 * <p>
 * Only {@link #FOLDERS} are listed. A file is looked at once per {@code <folder>/<name>@<mtime>-<size>}
 * key: OWN files are handed to the sink, archived and deleted on the server; FOREIGN files stay on the
 * server and are never downloaded again. A ZIP younger than {@link #ZIP_MIN_AGE} may still be written and is
 * left for a later poll.
 */
@Slf4j
public class CTFeedbackPoller
{
	static final List<String> FOLDERS = List.of("CSV", "PDF", "ZIP");
	static final Duration ZIP_MIN_AGE = Duration.ofSeconds(60);
	private static final int CONNECT_TIMEOUT_MS = 30_000;
	private static final String SEEN_FILE_NAME = "seen.txt";

	private final CTFeedbackPollerConfig config;
	private final CTFeedbackBackend backend;
	private final CTFeedbackFileSink sink;
	private final Clock clock;
	private final Set<String> seenKeys = new HashSet<>();

	public CTFeedbackPoller(
			@NonNull final CTFeedbackPollerConfig config,
			@NonNull final CTFeedbackBackend backend,
			@NonNull final CTFeedbackFileSink sink,
			@NonNull final Clock clock)
	{
		this.config = config;
		this.backend = backend;
		this.sink = sink;
		this.clock = clock;
		loadSeenKeys();
	}

	public synchronized void poll()
	{
		if (clock.instant().isBefore(backend.getFetchFrom()))
		{
			log.debug("Before the fetch-from instant; not connecting");
			return;
		}

		Session session = null;
		ChannelSftp channel = null;
		try
		{
			session = openSession();
			channel = (ChannelSftp)session.openChannel("sftp");
			channel.connect(CONNECT_TIMEOUT_MS);

			for (final String folder : FOLDERS)
			{
				pollFolder(channel, folder);
			}
		}
		catch (final JSchException | SftpException e)
		{
			throw new IllegalStateException("Feedback poll failed: " + e.getMessage(), e);
		}
		finally
		{
			if (channel != null)
			{
				channel.disconnect();
			}
			if (session != null)
			{
				session.disconnect();
			}
		}
	}

	private Session openSession() throws JSchException
	{
		final JSch jsch = new JSch();
		if (config.getPrivateKey() != null && !config.getPrivateKey().isBlank())
		{
			jsch.addIdentity("ctFeedback", config.getPrivateKey().getBytes(StandardCharsets.UTF_8), null, null);
		}
		final Session session = jsch.getSession(config.getUsername(), config.getHost(), config.getPort());
		if (config.getPassword() != null && !config.getPassword().isEmpty())
		{
			session.setPassword(config.getPassword());
		}
		// same host-key policy as the other SFTP routes of this adapter
		session.setConfig("StrictHostKeyChecking", "no");
		session.connect(CONNECT_TIMEOUT_MS);
		return session;
	}

	@SuppressWarnings("unchecked")
	private void pollFolder(final ChannelSftp channel, final String folder) throws SftpException
	{
		final String remoteDir = config.getRemoteBaseDir().replaceAll("/+$", "") + "/" + folder;
		final List<ChannelSftp.LsEntry> entries;
		try
		{
			entries = new ArrayList<>(channel.ls(remoteDir));
		}
		catch (final SftpException e)
		{
			if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE)
			{
				return;
			}
			throw e;
		}

		for (final ChannelSftp.LsEntry entry : entries)
		{
			if (entry.getAttrs().isDir())
			{
				continue;
			}
			final Instant modified = Instant.ofEpochSecond(entry.getAttrs().getMTime());
			final String key = folder + "/" + entry.getFilename() + "@" + modified.getEpochSecond() + "-" + entry.getAttrs().getSize();
			if (seenKeys.contains(key))
			{
				continue;
			}
			if ("ZIP".equals(folder) && Duration.between(modified, clock.instant()).compareTo(ZIP_MIN_AGE) < 0)
			{
				continue;
			}

			try
			{
				handleFile(channel, remoteDir, folder, entry.getFilename(), modified, key);
			}
			catch (final RuntimeException e)
			{
				log.warn("Could not process {}; it stays on the server and is retried at the next poll", key, e);
			}
		}
	}

	private void handleFile(final ChannelSftp channel, final String remoteDir, final String folder, final String name, final Instant modified, final String key)
			throws SftpException
	{
		final CTFeedbackFile file = new CTFeedbackFile(folder, name, download(channel, remoteDir + "/" + name), modified);
		archive(file, key);

		if (backend.getVerdict(file) == CTFeedbackVerdict.OWN)
		{
			sink.accept(file);
			try
			{
				channel.rm(remoteDir + "/" + name);
			}
			catch (final SftpException e)
			{
				log.warn("Processed {} but could not delete it on the server", key, e);
			}
		}
		markSeen(key);
	}

	private static byte[] download(final ChannelSftp channel, final String remotePath) throws SftpException
	{
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		channel.get(remotePath, out);
		return out.toByteArray();
	}

	private void archive(final CTFeedbackFile file, final String key)
	{
		try
		{
			final Path target = config.getArchiveDir().resolve(file.getFolder());
			Files.createDirectories(target);
			Files.write(target.resolve(key.substring(file.getFolder().length() + 1)), file.getContent());
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException("Cannot archive " + key, e);
		}
	}

	private void loadSeenKeys()
	{
		final Path seenFile = config.getArchiveDir().resolve(SEEN_FILE_NAME);
		if (Files.exists(seenFile))
		{
			try
			{
				seenKeys.addAll(Files.readAllLines(seenFile, StandardCharsets.UTF_8));
			}
			catch (final IOException e)
			{
				throw new UncheckedIOException("Cannot read " + seenFile, e);
			}
		}
	}

	private void markSeen(final String key)
	{
		seenKeys.add(key);
		try
		{
			Files.createDirectories(config.getArchiveDir());
			Files.write(config.getArchiveDir().resolve(SEEN_FILE_NAME), List.of(key), StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException("Cannot record " + key, e);
		}
	}
}
