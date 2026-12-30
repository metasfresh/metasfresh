/*
 * #%L
 * de-metas-camel-scriptedadapter
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.camel.externalsystems.scriptedadapter.sftp;

import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;

import org.apache.sshd.common.session.Session;
import org.apache.sshd.common.session.SessionListener;
import org.apache.sshd.server.session.ServerSession;
import org.apache.sshd.sftp.server.DirectoryHandle;
import org.apache.sshd.sftp.server.FileHandle;
import org.apache.sshd.sftp.server.Handle;
import org.apache.sshd.sftp.server.SftpEventListener;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Embedded SFTP server backed by Apache MINA SSHD, for use in unit/integration tests.
 * <p>
 * Binds to a random available port (use {@link #getPort()} after construction).
 * All files are written under the provided {@code rootDir} via a virtual filesystem.
 * <p>
 * Usage:
 * <pre>{@code
 * Path tempDir = Files.createTempDirectory("sftp-test");
 * try (EmbeddedSftpServer server = new EmbeddedSftpServer(tempDir, "user", "pass")) {
 *     // connect to localhost:server.getPort() with provided credentials
 * }
 * }</pre>
 */
public class EmbeddedSftpServer implements Closeable
{
	private final SshServer sshd;
	private final Path rootDir;
	private final int port;
	private final AtomicInteger sessionCount = new AtomicInteger();
	private final List<Path> openedDirectories = new CopyOnWriteArrayList<>();
	private final List<Path> openedFiles = new CopyOnWriteArrayList<>();
	private volatile boolean failingRemovals;
	private final CountDownLatch releaseReads = new CountDownLatch(1);
	private volatile boolean stallingReads;

	public EmbeddedSftpServer(final Path rootDir, final String username, final String password) throws IOException
	{
		this.rootDir = rootDir;
		this.sshd = SshServer.setUpDefaultServer();
		this.sshd.setPort(0); // bind to a random available port
		this.sshd.setKeyPairProvider(new SimpleGeneratorHostKeyProvider());
		this.sshd.setPasswordAuthenticator((u, p, session) -> username.equals(u) && password.equals(String.valueOf(p)));
		final SftpSubsystemFactory sftpSubsystemFactory = new SftpSubsystemFactory();
		sftpSubsystemFactory.addSftpEventListener(new SftpEventListener()
		{
			@Override
			public void removing(final ServerSession session, final Path path, final boolean isDirectory) throws IOException
			{
				if (failingRemovals)
				{
					throw new IOException("removal refused by the test server");
				}
			}

			@Override
			public void reading(final ServerSession session, final String remoteHandle, final FileHandle localHandle, final long offset, final byte[] data, final int dataOffset, final int dataLen) throws IOException
			{
				if (stallingReads)
				{
					try
					{
						releaseReads.await();
					}
					catch (final InterruptedException e)
					{
						Thread.currentThread().interrupt();
					}
				}
			}

			@Override
			public void open(final ServerSession session, final String remoteHandle, final Handle localHandle)
			{
				if (localHandle instanceof DirectoryHandle)
				{
					openedDirectories.add(localHandle.getFile());
				}
				else if (localHandle instanceof FileHandle)
				{
					openedFiles.add(localHandle.getFile());
				}
			}
		});
		this.sshd.addSessionListener(new SessionListener()
		{
			@Override
			public void sessionCreated(final Session session)
			{
				sessionCount.incrementAndGet();
			}
		});
		this.sshd.setSubsystemFactories(Collections.singletonList(sftpSubsystemFactory));
		this.sshd.setFileSystemFactory(new VirtualFileSystemFactory(rootDir));
		this.sshd.start();
		this.port = sshd.getPort();
	}

	/** @return the port the server is listening on (assigned randomly at startup) */
	public int getPort()
	{
		return port;
	}

	/** @return the filesystem root directory backing this SFTP server */
	public Path getRootDir()
	{
		return rootDir;
	}

	/** While set, file reads block until the server is closed. */
	public void setStallingReads(final boolean stallingReads)
	{
		this.stallingReads = stallingReads;
	}

	/** While {@code true}, the server refuses to delete files. */
	public void setFailingRemovals(final boolean failingRemovals)
	{
		this.failingRemovals = failingRemovals;
	}

	/** @return number of SSH sessions (logins) the server has accepted so far */
	public int getSessionCount()
	{
		return sessionCount.get();
	}

	/** @return the directories a client has opened for listing, in order */
	public List<Path> getOpenedDirectories()
	{
		return openedDirectories;
	}

	/** @return the files a client has opened (read or write), in order */
	public List<Path> getOpenedFiles()
	{
		return openedFiles;
	}

	@Override
	public void close() throws IOException
	{
		releaseReads.countDown();
		sshd.stop(true);
	}
}
