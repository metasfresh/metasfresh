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
import lombok.Value;
import lombok.extern.slf4j.Slf4j;

import javax.annotation.Nullable;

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
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Polls the carrier's feedback folder with ONE SFTP session per poll covering all subfolders.
 * <p>
 * Only {@link #FOLDERS} are listed. A file is looked at once per {@code <folder>/<name>@<mtime>-<size>}
 * key: OWN files are archived, handed to the sink and deleted on the server; FOREIGN files stay on the
 * server and are never downloaded again. A ZIP younger than {@link #ZIP_MIN_AGE} may still be written and is
 * left for a later poll.
 */
@Slf4j
public class CTFeedbackPoller
{
	static final Duration ZIP_MIN_AGE = Duration.ofSeconds(60);
	/** The wait after the first failed attempt; it doubles with every further one up to {@link #MAX_RETRY_WAIT}. */
	static final Duration FIRST_RETRY_WAIT = Duration.ofMinutes(1);
	static final Duration MAX_RETRY_WAIT = Duration.ofMinutes(60);
	/** While polls keep failing, metasfresh is told again after this time. */
	static final Duration POLL_FAILURE_REPORT_INTERVAL = Duration.ofMinutes(60);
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
	/** Files whose processing failed: how often in a row, and when the next attempt is due (in memory: a restart tries once at once). */
	private final Map<String, Retry> retries = new HashMap<>();
	/** Files whose failure was reported to metasfresh already (in memory: after a restart a file that still fails is reported once more). */
	private final Set<String> reportedFileKeys = new HashSet<>();
	/** When the current streak of failed polls was last reported to metasfresh; {@code null} while polls succeed and until a report got through. */
	@Nullable private Instant pollFailureReportedAt;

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

	/**
	 * One poll. A failed poll is reported to metasfresh at its first occurrence and then once per {@link #POLL_FAILURE_REPORT_INTERVAL} while
	 * the failure lasts, and thrown on. A report that does not reach metasfresh is made again at the next failed poll.
	 */
	public synchronized void poll()
	{
		try
		{
			pollOnce();
			pollFailureReportedAt = null;
		}
		catch (final RuntimeException e)
		{
			final Instant now = clock.instant();
			// a report that fails counts as not made: the next failed poll is reported again
			if ((pollFailureReportedAt == null || !now.isBefore(pollFailureReportedAt.plus(POLL_FAILURE_REPORT_INTERVAL)))
					&& reportToMetasfresh(null, e))
			{
				pollFailureReportedAt = now;
			}
			throw e;
		}
	}

	private void pollOnce()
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
			for (final CTFeedbackFolder folder : CTFeedbackFolder.values())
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
	private void pollFolder(final ChannelSftp channel, final CTFeedbackFolder folder, final Set<String> listedKeys) throws SftpException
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
			final CTFeedbackFileKey fileKey = new CTFeedbackFileKey(folder, entry.getFilename(), Instant.ofEpochSecond(entry.getAttrs().getMTime()), entry.getAttrs().getSize());
			final String key = fileKey.getAsString();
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
			final Retry retry = retries.get(key);
			if (retry != null && clock.instant().isBefore(retry.getDueAt()))
			{
				continue;
			}
			if (folder == CTFeedbackFolder.ZIP && Duration.between(fileKey.getModified(), clock.instant()).compareTo(ZIP_MIN_AGE) < 0)
			{
				continue;
			}

			try
			{
				handleFile(channel, remoteDir, fileKey);
				reportedFileKeys.remove(key);
			}
			catch (final RuntimeException | SftpException e)
			{
				reportFileFailureOnce(key, e);
				final Retry failedRetry = retries.get(key);
				if (failedRetry == null)
				{
					log.warn("Could not process {}; it stays on the server and is retried at the next poll", key, e);
				}
				else if (failedRetry.getFailures() == 1)
				{
					log.warn("Could not process {}; it stays on the server and is retried at {}", key, failedRetry.getDueAt(), e);
				}
				else
				{
					// the same file fails again and again: no stack trace each time
					log.warn("Could not process {} ({} failures in a row); it stays on the server and is retried at {}: {}", key, failedRetry.getFailures(), failedRetry.getDueAt(), e.toString());
				}
			}
		}
	}

	private void handleFile(final ChannelSftp channel, final String remoteDir, final CTFeedbackFileKey fileKey) throws SftpException
	{
		final String remotePath = remoteDir + "/" + fileKey.getName();
		// the server copy may be the only one: a short read fails here, before anything is archived or deleted
		final CTFeedbackFile file = new CTFeedbackFile(fileKey, download(channel, remotePath));
		final String key = fileKey.getAsString();

		if (backend.getVerdict(file) == CTFeedbackVerdict.OWN)
		{
			archive(file);
			acceptBySink(file, key);
			markPendingDelete(key);
			deleteOnServer(channel, remotePath, key);
		}
		else
		{
			// foreign: no content is kept, only the key
			markSeen(key);
		}
	}

	/**
	 * A file the sink cannot handle is a failure that tends to stay (a script error, a backend that rejects it): its next attempt waits longer each time.
	 * This also holds back a file after a transient backend error (a 5xx on a call of the sink): a short outage delays it by up to {@link #MAX_RETRY_WAIT}.
	 * Transfer failures are not backed off: they are transient and a stalled one ends the poll anyway.
	 */
	private void acceptBySink(final CTFeedbackFile file, final String key)
	{
		try
		{
			sink.accept(file);
			retries.remove(key);
		}
		catch (final RuntimeException e)
		{
			retries.compute(key, (k, previous) -> Retry.after(previous, clock.instant()));
			throw e;
		}
	}

	/**
	 * The sink reports an import error itself ({@link CTFeedbackImportFailedException}); any other failure of a file is reported here, once.
	 * A report that fails counts as not made: the next failure of the file is reported again.
	 */
	private void reportFileFailureOnce(final String key, final Exception e)
	{
		if (!(e instanceof CTFeedbackImportFailedException) && !reportedFileKeys.contains(key) && reportToMetasfresh(key, e))
		{
			reportedFileKeys.add(key);
		}
	}

	/**
	 * A failing report must not hide the failure it reports: it is logged, and the caller goes on as before.
	 *
	 * @return {@code true} if metasfresh got the report
	 */
	private boolean reportToMetasfresh(@Nullable final String fileKey, final Exception failure)
	{
		try
		{
			backend.reportFetchFailure(fileKey, CTFeedbackErrorText.of(failure));
			return true;
		}
		catch (final RuntimeException e)
		{
			log.warn("Could not report the feedback fetch failure of {} to metasfresh", fileKey != null ? fileKey : "the poll", e);
			return false;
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

	/**
	 * Keeps a byte-identical copy of an own file, named by its key. A retried file (the sink failed before) finds its copy already there and
	 * is not archived a second time.
	 */
	private void archive(final CTFeedbackFile file)
	{
		final Path directory = config.getArchiveDir().resolve(file.getFolder().name());
		final String fileName = file.getKey().getArchiveFileName();
		if (isArchivedAlready(directory.resolve(fileName), file.getContent()))
		{
			return;
		}
		ScriptedImportConversionLocalArchiver.archive(directory.toString(), fileName, file.getContent());
	}

	private static boolean isArchivedAlready(final Path archived, final byte[] content)
	{
		try
		{
			return Files.isRegularFile(archived) && Arrays.equals(Files.readAllBytes(archived), content);
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException("Cannot read the archived copy " + archived, e);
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
		retries.keySet().retainAll(listedKeys);
		reportedFileKeys.retainAll(listedKeys);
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

	@Value
	private static class Retry
	{
		int failures;
		@NonNull Instant dueAt;

		static Retry after(@Nullable final Retry previous, @NonNull final Instant now)
		{
			final int failures = previous == null ? 1 : previous.failures + 1;
			Duration wait = FIRST_RETRY_WAIT;
			for (int i = 1; i < failures && wait.compareTo(MAX_RETRY_WAIT) < 0; i++)
			{
				wait = wait.multipliedBy(2);
			}
			if (wait.compareTo(MAX_RETRY_WAIT) > 0)
			{
				wait = MAX_RETRY_WAIT;
			}
			return new Retry(failures, now.plus(wait));
		}
	}
}
