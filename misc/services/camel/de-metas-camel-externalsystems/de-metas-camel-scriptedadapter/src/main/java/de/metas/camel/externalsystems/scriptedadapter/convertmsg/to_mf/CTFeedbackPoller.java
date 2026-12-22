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
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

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
	private static final String STATE_FILE_NAME = "seen.txt";
	private static final String SEEN_PREFIX = "S\t";
	private static final String PENDING_DELETE_PREFIX = "P\t";

	@NonNull private final CTFeedbackPollerConfig config;
	@NonNull private final CTFeedbackBackend backend;
	@NonNull private final CTFeedbackFileSink sink;
	@NonNull private final Clock clock;
	/** Files that need no further look: foreign ones, and own ones already processed. */
	private final Set<String> seenKeys = new HashSet<>();
	/** Own files that were processed and archived but could not be deleted on the server yet. */
	private final Set<String> pendingDeleteKeys = new HashSet<>();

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
		loadState();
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
		final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(runnable -> {
			final Thread thread = new Thread(runnable, "ct-feedback-watchdog");
			thread.setDaemon(true);
			return thread;
		});
		try
		{
			session = openSession();
			final Session sessionToWatch = session;
			watchdog.schedule(() -> {
				log.warn("Feedback poll exceeded {} ms; dropping the session", config.getPollTimeoutMs());
				sessionToWatch.disconnect();
			}, config.getPollTimeoutMs(), TimeUnit.MILLISECONDS);
			channel = (ChannelSftp)session.openChannel("sftp");
			channel.connect(config.getTimeoutMs());

			final Set<String> listedKeys = new HashSet<>();
			for (final String folder : FOLDERS)
			{
				pollFolder(channel, folder, listedKeys);
			}
			forgetFilesNotListedAnymore(listedKeys);
		}
		catch (final JSchException | SftpException e)
		{
			throw new IllegalStateException("Feedback poll failed: " + e.getMessage(), e);
		}
		finally
		{
			watchdog.shutdownNow();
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
		// bounds connect, handshake and every later read: a stalled transfer must not block the poller for good
		session.setTimeout(config.getTimeoutMs());
		session.connect(config.getTimeoutMs());
		return session;
	}

	@SuppressWarnings("unchecked")
	private void pollFolder(final ChannelSftp channel, final String folder, final Set<String> listedKeys) throws SftpException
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
			listedKeys.add(key);
			if (pendingDeleteKeys.contains(key))
			{
				deleteOnServer(channel, remoteDir + "/" + entry.getFilename(), key);
				continue;
			}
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
				handleFile(channel, remoteDir, folder, entry.getFilename(), modified, entry.getAttrs().getSize(), key);
			}
			catch (final RuntimeException | SftpException e)
			{
				log.warn("Could not process {}; it stays on the server and is retried at the next poll", key, e);
			}
		}
	}

	private void handleFile(final ChannelSftp channel, final String remoteDir, final String folder, final String name, final Instant modified, final long listedSize, final String key)
			throws SftpException
	{
		final byte[] content = download(channel, remoteDir + "/" + name);
		if (content.length != listedSize)
		{
			// the server copy may be the only one: never archive/delete after a short read
			throw new IllegalStateException("Downloaded " + content.length + " bytes of " + key + " but the server lists " + listedSize);
		}
		final CTFeedbackFile file = new CTFeedbackFile(folder, name, content, modified);

		if (backend.getVerdict(file) == CTFeedbackVerdict.OWN)
		{
			archive(file, key);
			sink.accept(file);
			markPendingDelete(key);
			deleteOnServer(channel, remoteDir + "/" + name, key);
		}
		else
		{
			// foreign: no content is kept, only the key
			markSeen(key);
		}
	}

	private void deleteOnServer(final ChannelSftp channel, final String remotePath, final String key)
	{
		try
		{
			channel.rm(remotePath);
			clearPendingDelete(key);
		}
		catch (final SftpException e)
		{
			log.warn("Processed {} but could not delete it on the server; the delete is retried at the next poll", key, e);
		}
	}

	byte[] download(final ChannelSftp channel, final String remotePath) throws SftpException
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

	private void loadState()
	{
		final Path stateFile = config.getArchiveDir().resolve(STATE_FILE_NAME);
		if (!Files.exists(stateFile))
		{
			return;
		}
		try
		{
			for (final String line : Files.readAllLines(stateFile, StandardCharsets.UTF_8))
			{
				if (line.startsWith(PENDING_DELETE_PREFIX))
				{
					pendingDeleteKeys.add(line.substring(PENDING_DELETE_PREFIX.length()));
				}
				else if (line.startsWith(SEEN_PREFIX))
				{
					seenKeys.add(line.substring(SEEN_PREFIX.length()));
				}
			}
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException("Cannot read " + stateFile, e);
		}
	}

	/** Drops state of files that are gone from the server (the carrier purges old files), so the state does not grow forever. */
	private void forgetFilesNotListedAnymore(final Set<String> listedKeys)
	{
		final boolean changed = seenKeys.retainAll(listedKeys) | pendingDeleteKeys.retainAll(listedKeys);
		if (changed)
		{
			persistState();
		}
	}

	private void markSeen(final String key)
	{
		seenKeys.add(key);
		persistState();
	}

	private void markPendingDelete(final String key)
	{
		pendingDeleteKeys.add(key);
		persistState();
	}

	private void clearPendingDelete(final String key)
	{
		pendingDeleteKeys.remove(key);
		persistState();
	}

	private void persistState()
	{
		final List<String> lines = new ArrayList<>();
		seenKeys.forEach(key -> lines.add(SEEN_PREFIX + key));
		pendingDeleteKeys.forEach(key -> lines.add(PENDING_DELETE_PREFIX + key));
		try
		{
			Files.createDirectories(config.getArchiveDir());
			final Path stateFile = config.getArchiveDir().resolve(STATE_FILE_NAME);
			final Path tmp = config.getArchiveDir().resolve(STATE_FILE_NAME + ".tmp");
			Files.write(tmp, lines, StandardCharsets.UTF_8);
			Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING);
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException("Cannot record the poll state in " + config.getArchiveDir(), e);
		}
	}
}
