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

import de.metas.camel.externalsystems.scriptedadapter.sftp.EmbeddedSftpServer;
import org.apache.camel.component.mock.MockEndpoint;
import org.apache.camel.test.junit5.CamelTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test of {@link CTFeedbackPoller} / {@link ConnectTransportFeedbackRouteBuilder} against an
 * embedded SFTP server, fed with the neutral spec 1.9 fixtures. Time is a controlled {@link Clock}; the
 * backend verdict / fetch-config contract is a fake.
 */
public class InboundSftpConnectTransportIntegrationTest extends CamelTestSupport
{
	private static final String USER = "feedbackuser";
	private static final String PASSWORD = "feedbackpass";
	private static final String REMOTE_BASE = "/feedback";

	private static final String CSV_ORDER_FINISHED_OWN = "1797537818022_order_finished_driver.one_example.com_Z_20261217-N-1000104-D-0-12345.csv";
	private static final String CSV_ORDER_CANCELLED_OWN = "1796160947958_order_cancelled_driver.three_example.com_Z_20261201-T-1000103-D-0-12345.csv";
	private static final String CSV_TOUR_ASSIGNED_OWN = "1796136351971_tour_assigned_dispatch_example.com.csv";
	private static final String CSV_LASTMILEINFO_FOREIGN = "1793912631307_lastmileinfo_driver.four_example.com.csv";
	private static final String CSV_OLD_ERP_KEY_FOREIGN = "1796200000000_order_finished_driver.one_example.com_Z_351-70001-7700001.csv";
	private static final String PDF_OWN = "Z_20261217-N-1000104-D-0-12345.pdf";
	private static final String ZIP_NAME = "tour_export_neutral.zip";

	private static final Pattern OWN_KEY = Pattern.compile("[AZ]_\\d{8}-[NT]-\\d+-[DP]-[^\";.]+", Pattern.CASE_INSENSITIVE);

	private static final Instant CUT_OVER = Instant.parse("2027-01-18T14:40:00Z");

	@TempDir
	Path sftpRoot;

	@TempDir
	Path archiveDir;

	private EmbeddedSftpServer sftpServer;
	private final MutableClock clock = new MutableClock(CUT_OVER.plus(Duration.ofHours(1)));
	private final FakeBackend backend = new FakeBackend(CUT_OVER);
	private final RecordingSink sink = new RecordingSink();

	@BeforeEach
	void startSftp() throws Exception
	{
		for (final String folder : new String[] { "CSV", "PDF", "ZIP", "JPG", "PNG" })
		{
			Files.createDirectories(sftpRoot.resolve("feedback").resolve(folder));
		}
		sftpServer = new EmbeddedSftpServer(sftpRoot, USER, PASSWORD);
	}

	@AfterEach
	void stopSftp() throws Exception
	{
		sftpServer.close();
	}

	@Test
	void ownFilesAreArchivedByteIdenticalAndDeleted_foreignFilesStay() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		placeFixture("CSV", CSV_ORDER_CANCELLED_OWN, Duration.ofSeconds(5));
		placeFixture("PDF", PDF_OWN, Duration.ofSeconds(5));
		placeFixture("CSV", CSV_LASTMILEINFO_FOREIGN, Duration.ofSeconds(5));
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(5));

		poller().poll();

		for (final String name : new String[] { CSV_ORDER_FINISHED_OWN, CSV_ORDER_CANCELLED_OWN })
		{
			assertThat(remote("CSV", name)).doesNotExist();
			assertArchivedByteIdentical("CSV", name, fixture("CSV", name));
		}
		assertThat(remote("PDF", PDF_OWN)).doesNotExist();
		assertArchivedByteIdentical("PDF", PDF_OWN, fixture("PDF", PDF_OWN));
		assertThat(sink.accepted).containsExactlyInAnyOrder(
				"CSV/" + CSV_ORDER_FINISHED_OWN, "CSV/" + CSV_ORDER_CANCELLED_OWN, "PDF/" + PDF_OWN);

		assertThat(remote("CSV", CSV_LASTMILEINFO_FOREIGN)).exists();
		assertThat(remote("CSV", CSV_OLD_ERP_KEY_FOREIGN)).exists();
		assertArchivedByteIdentical("CSV", CSV_LASTMILEINFO_FOREIGN, fixture("CSV", CSV_LASTMILEINFO_FOREIGN));
	}

	@Test
	void onePollUsesOneSessionForAllSubfolders() throws Exception
	{
		placeFixture("CSV", CSV_TOUR_ASSIGNED_OWN, Duration.ofSeconds(5));
		placeFixture("PDF", PDF_OWN, Duration.ofSeconds(5));
		placeBytes("ZIP", ZIP_NAME, zipBytes(), Duration.ofMinutes(5));
		backend.ownNames.add(ZIP_NAME);

		poller().poll();

		assertThat(sftpServer.getSessionCount()).isEqualTo(1);
		assertThat(listedFolderNames()).containsExactlyInAnyOrder("CSV", "PDF", "ZIP");
	}

	@Test
	void atMostTenSessionsInTenSimulatedMinutes() throws Exception
	{
		final CTFeedbackPoller poller = poller();
		for (int i = 0; i < 10; i++)
		{
			poller.poll();
			clock.advance(Duration.ofMinutes(1));
		}

		assertThat(sftpServer.getSessionCount()).isLessThanOrEqualTo(10).isEqualTo(10);
	}

	@Test
	void youngZipIsSkippedAndFetchedAtTheNextPoll() throws Exception
	{
		placeBytes("ZIP", ZIP_NAME, zipBytes(), Duration.ofSeconds(30));
		backend.ownNames.add(ZIP_NAME);
		final CTFeedbackPoller poller = poller();

		poller.poll();

		assertThat(remote("ZIP", ZIP_NAME)).exists();
		assertThat(sink.accepted).isEmpty();
		assertThat(sftpServer.getOpenedFiles()).isEmpty();

		clock.advance(Duration.ofSeconds(60));
		poller.poll();

		assertThat(sink.accepted).containsExactly("ZIP/" + ZIP_NAME);
		assertArchivedByteIdentical("ZIP", ZIP_NAME, zipBytes());
		assertThat(remote("ZIP", ZIP_NAME)).doesNotExist();
	}

	@Test
	void csvAndPdfAreFetchedAsSoonAsTheyAppear() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ZERO);
		placeFixture("PDF", PDF_OWN, Duration.ZERO);

		poller().poll();

		assertThat(sink.accepted).containsExactlyInAnyOrder("CSV/" + CSV_ORDER_FINISHED_OWN, "PDF/" + PDF_OWN);
	}

	@Test
	void foreignFilesStayAndAreNotRedownloaded() throws Exception
	{
		placeFixture("CSV", CSV_LASTMILEINFO_FOREIGN, Duration.ofSeconds(5));
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(5));
		final CTFeedbackPoller poller = poller();

		poller.poll();
		assertThat(sftpServer.getOpenedFiles()).hasSize(2);
		assertThat(backend.verdictRequests).hasSize(2);

		sftpServer.getOpenedFiles().clear();
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(sftpServer.getOpenedFiles()).isEmpty();
		assertThat(backend.verdictRequests).hasSize(2);
		assertThat(remote("CSV", CSV_LASTMILEINFO_FOREIGN)).exists();
		assertThat(remote("CSV", CSV_OLD_ERP_KEY_FOREIGN)).exists();
		assertThat(sink.accepted).isEmpty();
	}

	@Test
	void foreignFilesAreNotRedownloadedByANewPollerInstance() throws Exception
	{
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(5));
		poller().poll();
		assertThat(backend.verdictRequests).hasSize(1);
		sftpServer.getOpenedFiles().clear();

		poller().poll();

		assertThat(sftpServer.getOpenedFiles()).isEmpty();
		assertThat(backend.verdictRequests).hasSize(1);
	}

	@Test
	void photoFoldersNotListed() throws Exception
	{
		placeBytes("JPG", "00000000-0000-4000-8000-0000000000b1.jpg", fixture("JPG", "00000000-0000-4000-8000-0000000000b1.jpg"), Duration.ofSeconds(5));
		placeBytes("PNG", "00000000-0000-4000-8000-0000000000b2.png", new byte[] { 1, 2, 3 }, Duration.ofSeconds(5));
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));

		poller().poll();

		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertThat(listedFolderNames()).doesNotContain("JPG", "PNG");
		assertThat(sftpServer.getOpenedFiles().stream().map(p -> p.getParent().getFileName().toString()))
				.doesNotContain("JPG", "PNG");
	}

	@Test
	void beforeCutOverNothingFetched() throws Exception
	{
		clock.set(CUT_OVER.minusSeconds(1));
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		final CTFeedbackPoller poller = poller();

		poller.poll();

		assertThat(sftpServer.getSessionCount()).isZero();
		assertThat(sftpServer.getOpenedFiles()).isEmpty();
		assertThat(sink.accepted).isEmpty();

		clock.set(CUT_OVER);
		poller.poll();

		assertThat(sftpServer.getSessionCount()).isEqualTo(1);
		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
	}

	@Test
	void sameNameWithNewModifiedTimeOrSizeIsFetchedAgain() throws Exception
	{
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(5));
		final CTFeedbackPoller poller = poller();
		poller.poll();
		assertThat(backend.verdictRequests).hasSize(1);

		clock.advance(Duration.ofMinutes(1));
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(10)); // new mtime
		poller.poll();
		assertThat(backend.verdictRequests).hasSize(2);

		clock.advance(Duration.ofMinutes(1));
		final byte[] longer = (new String(fixture("CSV", CSV_OLD_ERP_KEY_FOREIGN), StandardCharsets.ISO_8859_1) + "\r\n").getBytes(StandardCharsets.ISO_8859_1);
		placeBytes("CSV", CSV_OLD_ERP_KEY_FOREIGN, longer, Duration.ofSeconds(10)); // same mtime as before, new size
		poller.poll();
		assertThat(backend.verdictRequests).hasSize(3);
	}

	@Test
	void ownFileWhoseProcessingFailedIsKeptAndRetried() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sink.failNext = true;
		final CTFeedbackPoller poller = poller();

		poller.poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();
		clock.advance(Duration.ofMinutes(1));
		poller.poll();
		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
	}

	@Test
	void routePollsOnStart() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		final MockEndpoint polled = getMockEndpoint("mock:polled");
		polled.expectedMessageCount(1);

		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackTest", poller(), Duration.ofMinutes(1), "mock:polled"));
		context.start();

		polled.assertIsSatisfied(10_000);
		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertThat(sftpServer.getSessionCount()).isEqualTo(1);
	}

	@Test
	void routeRejectsPeriodBelowOneMinute()
	{
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> new ConnectTransportFeedbackRouteBuilder("ctFeedbackTest", poller(), Duration.ofSeconds(59), "mock:polled"));
	}

	@Test
	void configIsReadFromTheSftpEndpointParameters()
	{
		final java.util.Map<String, String> params = new java.util.HashMap<>();
		params.put(de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST, "sftp.example.com");
		params.put(de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PORT, "2222");
		params.put(de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME, USER);
		params.put(de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD, PASSWORD);
		params.put(de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_REMOTE_PATH, "feedback_dir");
		params.put(de.metas.common.externalsystem.ExternalSystemConstants.PARAM_PROCESSED_DIR, archiveDir.toString());

		final CTFeedbackPollerConfig config = CTFeedbackPollerConfig.ofParameters(params);

		assertThat(config.getHost()).isEqualTo("sftp.example.com");
		assertThat(config.getPort()).isEqualTo(2222);
		assertThat(config.getUsername()).isEqualTo(USER);
		assertThat(config.getPassword()).isEqualTo(PASSWORD);
		assertThat(config.getRemoteBaseDir()).isEqualTo("/feedback_dir");
		assertThat(config.getArchiveDir()).isEqualTo(archiveDir);
	}

	// ---------------------------------------------------------------- helpers

	private CTFeedbackPoller poller()
	{
		return new CTFeedbackPoller(
				CTFeedbackPollerConfig.builder()
						.host("localhost")
						.port(sftpServer.getPort())
						.username(USER)
						.password(PASSWORD)
						.remoteBaseDir(REMOTE_BASE)
						.archiveDir(archiveDir)
						.build(),
				backend, sink, clock);
	}

	private Path remote(final String folder, final String name)
	{
		return sftpRoot.resolve("feedback").resolve(folder).resolve(name);
	}

	private List<String> listedFolderNames()
	{
		return sftpServer.getOpenedDirectories().stream()
				.map(p -> p.getFileName().toString())
				.filter(n -> !n.equals("feedback") && !n.isEmpty())
				.collect(Collectors.toList());
	}

	private void placeFixture(final String folder, final String name, final Duration age) throws IOException
	{
		placeBytes(folder, name, fixture(folder, name), age);
	}

	private void placeBytes(final String folder, final String name, final byte[] content, final Duration age) throws IOException
	{
		final Path file = remote(folder, name);
		Files.write(file, content);
		Files.setLastModifiedTime(file, FileTime.from(clock.instant().minus(age).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)));
	}

	private byte[] fixture(final String folder, final String name)
	{
		try
		{
			final Path root = Paths.get(getClass().getResource("/connecttransport/ct19/README.md").toURI()).getParent();
			return Files.readAllBytes(root.resolve(folder).resolve(name));
		}
		catch (final IOException | URISyntaxException e)
		{
			throw new IllegalStateException("Cannot read fixture " + folder + "/" + name, e);
		}
	}

	private void assertArchivedByteIdentical(final String folder, final String name, final byte[] expected) throws IOException
	{
		try (Stream<Path> archived = Files.list(archiveDir.resolve(folder)))
		{
			final List<Path> matches = archived.filter(p -> p.getFileName().toString().startsWith(name + "@")).collect(Collectors.toList());
			assertThat(matches).hasSize(1);
			assertThat(Files.readAllBytes(matches.get(0))).isEqualTo(expected);
		}
	}

	private static byte[] zipBytes()
	{
		try (ByteArrayOutputStream out = new ByteArrayOutputStream(); ZipOutputStream zip = new ZipOutputStream(out))
		{
			zip.putNextEntry(new ZipEntry("tour.csv"));
			zip.write("\"TOUR_REF\"\r\n\"1\"".getBytes(StandardCharsets.ISO_8859_1));
			zip.closeEntry();
			zip.finish();
			return out.toByteArray();
		}
		catch (final IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	private static final class MutableClock extends Clock
	{
		private Instant now;

		MutableClock(final Instant now)
		{
			this.now = now;
		}

		void advance(final Duration d)
		{
			now = now.plus(d);
		}

		void set(final Instant i)
		{
			now = i;
		}

		@Override
		public java.time.ZoneId getZone()
		{
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(final java.time.ZoneId zone)
		{
			return this;
		}

		@Override
		public Instant instant()
		{
			return now;
		}
	}

	/** Mocks the REST contract of the backend (fetch config + file verdict). */
	private static final class FakeBackend implements CTFeedbackBackend
	{
		private final Instant fetchFrom;
		final Set<String> ownNames = new HashSet<>();
		final List<String> verdictRequests = new ArrayList<>();

		FakeBackend(final Instant fetchFrom)
		{
			this.fetchFrom = fetchFrom;
		}

		@Override
		public Instant getFetchFrom()
		{
			return fetchFrom;
		}

		@Override
		public CTFeedbackVerdict getVerdict(final CTFeedbackFile file)
		{
			verdictRequests.add(file.getFolder() + "/" + file.getName());
			final boolean own = ownNames.contains(file.getName())
					|| OWN_KEY.matcher(file.getName()).find()
					|| OWN_KEY.matcher(new String(file.getContent(), StandardCharsets.ISO_8859_1)).find();
			return own ? CTFeedbackVerdict.OWN : CTFeedbackVerdict.FOREIGN;
		}
	}

	private static final class RecordingSink implements CTFeedbackFileSink
	{
		final List<String> accepted = new ArrayList<>();
		boolean failNext;

		@Override
		public void accept(final CTFeedbackFile file)
		{
			if (failNext)
			{
				failNext = false;
				throw new IllegalStateException("backend not reachable");
			}
			accepted.add(file.getFolder() + "/" + file.getName());
		}
	}
}
