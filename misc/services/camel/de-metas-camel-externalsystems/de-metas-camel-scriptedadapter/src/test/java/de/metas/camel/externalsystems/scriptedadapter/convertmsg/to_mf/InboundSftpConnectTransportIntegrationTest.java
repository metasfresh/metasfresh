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
import com.jcraft.jsch.SftpException;
import de.metas.camel.externalsystems.common.CamelRoutesGroup;
import de.metas.camel.externalsystems.common.ExternalSystemCamelConstants;
import de.metas.camel.externalsystems.scriptedadapter.sftp.EmbeddedSftpServer;
import de.metas.common.externalsystem.ExternalSystemConstants;
import org.apache.camel.Exchange;
import org.apache.camel.RuntimeCamelException;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.component.mock.MockEndpoint;
import org.apache.camel.test.junit5.CamelTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.direct;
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

	/** DOS time resolution is 2 s; a fixed entry time keeps the fixture bytes identical however often it is built. */
	private static final long ZIP_ENTRY_TIME = LocalDateTime.of(2026, 12, 1, 10, 0, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();

	private static final Instant CUT_OVER = Instant.parse("2027-01-18T14:40:00Z");

	@TempDir
	Path sftpRoot;

	@TempDir
	Path archiveDir;

	private EmbeddedSftpServer sftpServer;
	private MutableClock clock;
	private FakeBackend backend;
	private RecordingSink sink;

	/** Stands in for the camel core's error route, which the feedback route sends its failures to. */
	@Override
	protected RouteBuilder createRouteBuilder()
	{
		return new RouteBuilder()
		{
			@Override
			public void configure()
			{
				from(direct(ExternalSystemCamelConstants.MF_ERROR_ROUTE_ID)).to("mock:errorRoute");
			}
		};
	}

	@BeforeEach
	void startSftp() throws Exception
	{
		clock = new MutableClock(CUT_OVER.plus(Duration.ofHours(1)));
		backend = new FakeBackend(CUT_OVER);
		sink = new RecordingSink();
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
		assertThat(archivedNames("CSV")).containsExactlyInAnyOrder(
				archivedName(CSV_ORDER_FINISHED_OWN), archivedName(CSV_ORDER_CANCELLED_OWN));
	}

	@Test
	void foreignFilesAreNeverArchived() throws Exception
	{
		placeFixture("CSV", CSV_LASTMILEINFO_FOREIGN, Duration.ofSeconds(5));
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(5));

		poller().poll();

		assertThat(backend.verdictRequests).hasSize(2);
		assertThat(archivedNames("CSV")).isEmpty();
		try (Stream<Path> all = Files.walk(archiveDir))
		{
			assertThat(all.filter(Files::isRegularFile).map(p -> p.getFileName().toString()))
					.noneMatch(n -> n.contains("lastmileinfo") || n.contains("351-70001"));
		}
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
		for (int i = 1; i <= 10; i++)
		{
			// work in every folder, so a poll that opened a session per folder or per file would show
			if (i == 2) { placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5)); }
			if (i == 3) { placeFixture("PDF", PDF_OWN, Duration.ofSeconds(5)); }
			if (i == 4) { placeBytes("ZIP", ZIP_NAME, zipBytes(), Duration.ofMinutes(5)); backend.ownNames.add(ZIP_NAME); }
			if (i == 5) { placeFixture("CSV", CSV_LASTMILEINFO_FOREIGN, Duration.ofSeconds(5)); placeFixture("CSV", CSV_ORDER_CANCELLED_OWN, Duration.ofSeconds(5)); }

			poller.poll();

			assertThat(sftpServer.getSessionCount()).as("sessions after poll %s", i).isEqualTo(i);
			clock.advance(Duration.ofMinutes(1));
		}

		assertThat(sftpServer.getSessionCount()).isLessThanOrEqualTo(10);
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
		assertArchivedByteIdentical("CSV", CSV_ORDER_FINISHED_OWN, fixture("CSV", CSV_ORDER_FINISHED_OWN)); // archived once, not once per attempt
	}

	@Test
	void ownFileThatKeepsFailingIsRetriedWithABackoff_notAtEveryPoll() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sink.failAlways = true;
		final CTFeedbackPoller poller = poller();

		for (int minute = 0; minute < 10; minute++)
		{
			poller.poll();
			clock.advance(Duration.ofMinutes(1));
		}

		// attempts at minute 0, 1, 3, 7 (the wait doubles); nothing is downloaded or asked for a verdict in between
		assertThat(sink.attempts).isEqualTo(4);
		assertThat(backend.verdictRequests).hasSize(4);
		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();

		// once the sink works again the file is processed at the next due attempt
		sink.failAlways = false;
		clock.advance(Duration.ofMinutes(10));
		poller.poll();
		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
	}

	@Test
	void failedDownloadOfOneFileDoesNotStopTheRestOfThePoll() throws Exception
	{
		// listed, but cannot be read: a dangling link
		Files.createSymbolicLink(remote("CSV", "0000_unreadable.csv"), sftpRoot.resolve("does-not-exist"));
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		placeFixture("PDF", PDF_OWN, Duration.ofSeconds(5));

		poller().poll();

		assertThat(sink.accepted).containsExactlyInAnyOrder("CSV/" + CSV_ORDER_FINISHED_OWN, "PDF/" + PDF_OWN);
	}

	@Test
	void archiveFailureKeepsTheOwnFileOnTheServerAndItIsRetried() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		Files.write(archiveDir.resolve("CSV"), new byte[] { 0 }); // a file where the archive folder must be
		final CTFeedbackPoller poller = poller();

		poller.poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();
		assertThat(sink.accepted).isEmpty();

		Files.delete(archiveDir.resolve("CSV"));
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
	}

	@Test
	void failedDeleteIsRetriedWithoutDownloadingOrProcessingAgain() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sftpServer.setFailingRemovals(true);
		final CTFeedbackPoller poller = poller();

		poller.poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();
		assertThat(sink.accepted).hasSize(1);
		sftpServer.getOpenedFiles().clear();

		sftpServer.setFailingRemovals(false);
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
		assertThat(sink.accepted).hasSize(1);
		assertThat(backend.verdictRequests).hasSize(1);
		assertThat(sftpServer.getOpenedFiles()).isEmpty();
	}

	@Test
	void pendingDeleteSurvivesANewPollerInstance() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sftpServer.setFailingRemovals(true);
		poller().poll();
		sftpServer.setFailingRemovals(false);

		poller().poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
		assertThat(sink.accepted).hasSize(1);
	}

	@Test
	void seenListForgetsFilesThatLeftTheServer() throws Exception
	{
		placeFixture("CSV", CSV_OLD_ERP_KEY_FOREIGN, Duration.ofSeconds(5));
		final CTFeedbackPoller poller = poller();
		poller.poll();
		assertThat(Files.readString(archiveDir.resolve("seen.txt"))).contains(CSV_OLD_ERP_KEY_FOREIGN);

		Files.delete(remote("CSV", CSV_OLD_ERP_KEY_FOREIGN));
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(Files.readString(archiveDir.resolve("seen.txt"))).doesNotContain(CSV_OLD_ERP_KEY_FOREIGN);
	}

	@Test
	void failedPollIsReportedToMetasfresh_oncePerHourWhileTheFailureLasts() throws Exception
	{
		final CTFeedbackPoller poller = unreachablePoller();

		Assertions.assertThrows(IllegalStateException.class, poller::poll);
		clock.advance(Duration.ofMinutes(1));
		Assertions.assertThrows(IllegalStateException.class, poller::poll);

		assertThat(backend.reportedFailures).hasSize(1);
		assertThat(backend.reportedFailures.get(0)).startsWith("-: ").contains("Feedback poll failed");

		clock.advance(CTFeedbackPoller.POLL_FAILURE_REPORT_INTERVAL);
		Assertions.assertThrows(IllegalStateException.class, poller::poll);

		assertThat(backend.reportedFailures).hasSize(2);
	}

	@Test
	void afterASuccessfulPollTheNextFailedPollIsReportedAtOnce()
	{
		final CTFeedbackPoller poller = poller();
		backend.failingFetchConfig = true;
		Assertions.assertThrows(IllegalStateException.class, poller::poll);
		backend.failingFetchConfig = false;
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		backend.failingFetchConfig = true;
		clock.advance(Duration.ofMinutes(1));
		Assertions.assertThrows(IllegalStateException.class, poller::poll);

		assertThat(backend.reportedFailures).hasSize(2);
	}

	/** metasfresh restarts: the poll fails and so does its report. The next failed poll is reported, not only after {@link CTFeedbackPoller#POLL_FAILURE_REPORT_INTERVAL}. */
	@Test
	void failedPollWhoseReportFailedIsReportedAtTheNextPoll()
	{
		final CTFeedbackPoller poller = poller();
		backend.failingFetchConfig = true;
		backend.failingReports = 1;

		Assertions.assertThrows(IllegalStateException.class, poller::poll);
		clock.advance(Duration.ofMinutes(1));
		Assertions.assertThrows(IllegalStateException.class, poller::poll);

		assertThat(backend.reportedFailures).hasSize(1);
		assertThat(backend.reportedFailures.get(0)).startsWith("-: ");
	}

	@Test
	void fileThatCannotBeProcessedIsReportedToMetasfreshOnce() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		Files.write(archiveDir.resolve("CSV"), new byte[] { 0 }); // a file where the archive folder must be
		final CTFeedbackPoller poller = poller();

		poller.poll();
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(backend.reportedFailures).hasSize(1);
		assertThat(backend.reportedFailures.get(0)).startsWith("CSV/" + CSV_ORDER_FINISHED_OWN + "@").contains("archive");
	}

	@Test
	void fileWhoseFailureCouldNotBeReportedIsReportedAtTheNextPoll() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		Files.write(archiveDir.resolve("CSV"), new byte[] { 0 }); // a file where the archive folder must be
		backend.failingReports = 1;
		final CTFeedbackPoller poller = poller();

		poller.poll();
		clock.advance(Duration.ofMinutes(1));
		poller.poll();
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(backend.reportedFailures).hasSize(1);
		assertThat(backend.reportedFailures.get(0)).startsWith("CSV/" + CSV_ORDER_FINISHED_OWN + "@").contains("archive");
	}

	@Test
	void importErrorTheSinkReportedAlreadyIsNotReportedAgain() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sink.failWithReportedImportError = true;

		poller().poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();
		assertThat(backend.reportedFailures).isEmpty();
	}

	@Test
	void stalledServerDoesNotBlockThePollerForGood() throws Exception
	{
		try (ServerSocket silent = new ServerSocket(0))
		{
			final CTFeedbackPoller poller = new CTFeedbackPoller(
					CTFeedbackPollerConfig.builder()
							.host("localhost").port(silent.getLocalPort()).username(USER).password(PASSWORD)
							.remoteBaseDir(REMOTE_BASE).archiveDir(archiveDir).timeoutMs(500).build(),
					backend, sink, clock);

			Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10),
					() -> Assertions.assertThrows(IllegalStateException.class, poller::poll));
		}
	}

	@Test
	void stalledDownloadDoesNotBlockThePollerForGood() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sftpServer.setStallingReads(true);
		final CTFeedbackPoller poller = new CTFeedbackPoller(
				CTFeedbackPollerConfig.builder()
						.host("localhost").port(sftpServer.getPort()).username(USER).password(PASSWORD)
						.remoteBaseDir(REMOTE_BASE).archiveDir(archiveDir).timeoutMs(1000).pollTimeoutMs(2000).build(),
				backend, sink, clock);

		// returning or throwing is fine; hanging is not
		Assertions.assertTimeoutPreemptively(Duration.ofSeconds(15), () -> {
			try
			{
				poller.poll();
			}
			catch (final IllegalStateException expected)
			{
				// the stalled session is given up
			}
		});

		assertThat(sink.accepted).isEmpty();
		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();

		// the same poller instance keeps running in production: no stuck state, no leaked session
		sftpServer.setStallingReads(false);
		clock.advance(Duration.ofMinutes(1));
		poller.poll();

		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
	}

	@Test
	void routeTimerPollsAgainAfterAStalledPoll() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		sftpServer.setStallingReads(true);
		final CTFeedbackPoller poller = new CTFeedbackPoller(
				CTFeedbackPollerConfig.builder()
						.host("localhost").port(sftpServer.getPort()).username(USER).password(PASSWORD)
						.remoteBaseDir(REMOTE_BASE).archiveDir(archiveDir).timeoutMs(1000).pollTimeoutMs(1500).build(),
				backend, sink, clock);
		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackStall", poller, Duration.ofSeconds(1), Duration.ofMillis(100)));
		context.start();

		awaitUntil(() -> !sftpServer.getOpenedFiles().isEmpty(), Duration.ofSeconds(8)); // the first poll is stuck in the download
		assertThat(sftpServer.getOpenedFiles()).isNotEmpty();
		Thread.sleep(2000); // longer than the poll deadline: the stalled poll was dropped
		sftpServer.setStallingReads(false);

		awaitUntil(() -> !sink.accepted.isEmpty(), Duration.ofSeconds(15));

		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).doesNotExist();
	}

	@Test
	void shortReadIsNeitherArchivedNorDeletedAndRetried() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));
		final CTFeedbackPoller shortReadingPoller = new CTFeedbackPoller(
				CTFeedbackPollerConfig.builder().host("localhost").port(sftpServer.getPort()).username(USER).password(PASSWORD)
						.remoteBaseDir(REMOTE_BASE).archiveDir(archiveDir).build(),
				backend, sink, clock)
		{
			@Override
			byte[] download(final ChannelSftp channel, final String remotePath) throws SftpException
			{
				final byte[] full = super.download(channel, remotePath);
				return Arrays.copyOf(full, full.length - 1);
			}
		};

		shortReadingPoller.poll();

		assertThat(remote("CSV", CSV_ORDER_FINISHED_OWN)).exists();
		assertThat(backend.verdictRequests).isEmpty();
		assertThat(sink.accepted).isEmpty();
		assertThat(archivedNames("CSV")).isEmpty();

		clock.advance(Duration.ofMinutes(1));
		poller().poll();

		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertArchivedByteIdentical("CSV", CSV_ORDER_FINISHED_OWN, fixture("CSV", CSV_ORDER_FINISHED_OWN));
	}

	@Test
	void routeDoesNotCatchUpAfterASlowPollWithABurstOfPolls() throws Exception
	{
		final long periodMs = 1000;
		final List<Long> starts = new CopyOnWriteArrayList<>();
		final CTFeedbackPoller poller = new CTFeedbackPoller(
				CTFeedbackPollerConfig.builder().host("localhost").port(1).username(USER).remoteBaseDir(REMOTE_BASE).archiveDir(archiveDir).build(),
				backend, sink, clock)
		{
			@Override
			public synchronized void poll()
			{
				starts.add(System.nanoTime());
				if (starts.size() == 1)
				{
					try
					{
						Thread.sleep(4 * periodMs); // one slow poll that outlasts several periods
					}
					catch (final InterruptedException e)
					{
						Thread.currentThread().interrupt();
					}
				}
			}
		};
		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackRate", poller, Duration.ofMillis(periodMs), Duration.ofMillis(100)));
		context.start();

		awaitUntil(() -> starts.size() >= 3, Duration.ofMillis(15 * periodMs)); // the timer's first run is delayed by its default 1 s, then one slow poll of 4 periods

		assertThat(starts.size()).isGreaterThanOrEqualTo(3);
		for (int i = 1; i < starts.size(); i++)
		{
			assertThat(starts.get(i) - starts.get(i - 1)).as("time between poll %s and %s", i - 1, i)
					.isGreaterThanOrEqualTo(Duration.ofMillis(periodMs / 10).toNanos()); // catch-up polls start ~0 ms apart; far below the period, so dispatch jitter cannot flip this
		}
	}

	@Test
	void routeUsesFixedDelayNotFixedRate() throws Exception
	{
		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackUri", poller(), Duration.ofMinutes(1)));

		final String uri = context.getRouteDefinition("ctFeedbackUri").getInput().getEndpointUri();

		assertThat(uri).startsWith("timer:ctFeedbackUri?period=60000").doesNotContain("fixedRate=true");
	}

	@Test
	void archiveFolderDefaultsToAFeedbackSpecificFolderPerConfig()
	{
		final Map<String, String> a = new HashMap<>();
		a.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST, "h");
		a.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME, USER);
		a.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE, ExternalSystemConstants.SFTP_AUTH_TYPE_PASSWORD);
		a.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD, PASSWORD);
		final Map<String, String> b = new HashMap<>(a);
		a.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY, "route-1");
		b.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY, "route-2");

		final Path dirA = CTFeedbackPollerConfig.ofParameters(a).getArchiveDir();
		final Path dirB = CTFeedbackPollerConfig.ofParameters(b).getArchiveDir();

		assertThat(dirA).isNotEqualTo(dirB);
		assertThat(dirA.toString()).contains("connecttransport").contains("route-1");
	}

	@Test
	void routePollsOnStart() throws Exception
	{
		placeFixture("CSV", CSV_ORDER_FINISHED_OWN, Duration.ofSeconds(5));

		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackTest", poller(), Duration.ofMinutes(1)));
		context.start();

		awaitUntil(() -> !sink.accepted.isEmpty(), Duration.ofSeconds(10));
		assertThat(sink.accepted).containsExactly("CSV/" + CSV_ORDER_FINISHED_OWN);
		assertThat(sftpServer.getSessionCount()).isEqualTo(1);
	}

	@Test
	void routeIsStartedOnDemandOnly() throws Exception
	{
		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackGroup", poller(), Duration.ofMinutes(1)));

		assertThat(context.getRouteDefinition("ctFeedbackGroup").getGroup()).isEqualTo(CamelRoutesGroup.START_ON_DEMAND.getCode());
	}

	@Test
	void failedPollGoesToTheErrorRoute_andTheRouteKeepsPolling() throws Exception
	{
		final MockEndpoint errorRoute = getMockEndpoint("mock:errorRoute");
		errorRoute.expectedMinimumMessageCount(2);
		context.addRoutes(new ConnectTransportFeedbackRouteBuilder("ctFeedbackFailing", unreachablePoller(), Duration.ofMillis(200), Duration.ofMillis(100)));
		context.start();

		errorRoute.assertIsSatisfied(10_000);
		assertThat(errorRoute.getExchanges().get(0).getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class)).hasMessageContaining("Feedback poll failed");
		assertThat(backend.reportedFailures).hasSize(1); // the poller reports the streak once; the error route logs every failure
	}

	@Test
	void routeRejectsPeriodBelowOneMinute()
	{
		Assertions.assertThrows(IllegalArgumentException.class,
				() -> new ConnectTransportFeedbackRouteBuilder("ctFeedbackTest", poller(), Duration.ofSeconds(59)));
	}

	@Test
	void configIsReadFromTheSftpEndpointParameters()
	{
		final Map<String, String> params = new HashMap<>();
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST, "sftp.example.com");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PORT, "2222");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME, USER);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD, PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE, ExternalSystemConstants.SFTP_AUTH_TYPE_PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_REMOTE_PATH, "feedback_dir");
		params.put(ExternalSystemConstants.PARAM_PROCESSED_DIR, archiveDir.toString());

		final CTFeedbackPollerConfig config = CTFeedbackPollerConfig.ofParameters(params);

		assertThat(config.getHost()).isEqualTo("sftp.example.com");
		assertThat(config.getPort()).isEqualTo(2222);
		assertThat(config.getUsername()).isEqualTo(USER);
		assertThat(config.getPassword()).isEqualTo(PASSWORD);
		assertThat(config.getRemoteBaseDir()).isEqualTo("/feedback_dir");
		assertThat(config.getArchiveDir().startsWith(archiveDir)).isTrue();
	}

	@Test
	void passwordAuth_usesThePasswordOnly_aLeftOverKeyIsNotOffered()
	{
		final Map<String, String> params = authParams(ExternalSystemConstants.SFTP_AUTH_TYPE_PASSWORD);

		final CTFeedbackPollerConfig config = CTFeedbackPollerConfig.ofParameters(params);

		assertThat(config.getPassword()).isEqualTo(PASSWORD);
		assertThat(config.getPrivateKey()).isNull();
	}

	@Test
	void sshKeyAuth_usesTheKeyOnly()
	{
		final Map<String, String> params = authParams(ExternalSystemConstants.SFTP_AUTH_TYPE_SSH_KEY);

		final CTFeedbackPollerConfig config = CTFeedbackPollerConfig.ofParameters(params);

		assertThat(config.getPrivateKey()).isEqualTo("-----BEGIN KEY-----");
		assertThat(config.getPassword()).isNull();
	}

	@Test
	void missingAuthTypeOrCredential_isRefused()
	{
		final Map<String, String> withoutType = authParams(ExternalSystemConstants.SFTP_AUTH_TYPE_PASSWORD);
		withoutType.remove(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE);
		final Map<String, String> keyAuthWithoutKey = authParams(ExternalSystemConstants.SFTP_AUTH_TYPE_SSH_KEY);
		keyAuthWithoutKey.remove(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PRIVATE_KEY);

		Assertions.assertThrows(RuntimeCamelException.class, () -> CTFeedbackPollerConfig.ofParameters(withoutType));
		Assertions.assertThrows(RuntimeCamelException.class, () -> CTFeedbackPollerConfig.ofParameters(keyAuthWithoutKey));
	}

	private static Map<String, String> authParams(final String authType)
	{
		final Map<String, String> params = new HashMap<>();
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST, "h");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME, USER);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD, PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PRIVATE_KEY, "-----BEGIN KEY-----");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE, authType);
		return params;
	}

	@Test
	void anExplicitProcessedFolderIsNotSharedWithOtherRoutes()
	{
		final Map<String, String> params = new HashMap<>();
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST, "h");
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME, USER);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE, ExternalSystemConstants.SFTP_AUTH_TYPE_PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD, PASSWORD);
		params.put(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY, "route-1");
		params.put(ExternalSystemConstants.PARAM_PROCESSED_DIR, archiveDir.toString());

		final Path dir = CTFeedbackPollerConfig.ofParameters(params).getArchiveDir();

		assertThat(dir).isNotEqualTo(archiveDir);
		assertThat(dir).isEqualTo(archiveDir.resolve("connecttransport").resolve("route-1"));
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

	private static void awaitUntil(final BooleanSupplier condition, final Duration timeout) throws InterruptedException
	{
		final long deadline = System.nanoTime() + timeout.toNanos();
		while (!condition.getAsBoolean() && System.nanoTime() < deadline)
		{
			Thread.sleep(50);
		}
	}

	/** Nothing listens on the port: every poll fails at the login. */
	private CTFeedbackPoller unreachablePoller() throws IOException
	{
		final int port;
		try (ServerSocket socket = new ServerSocket(0))
		{
			port = socket.getLocalPort();
		}
		return new CTFeedbackPoller(
				CTFeedbackPollerConfig.builder().host("localhost").port(port).username(USER).password(PASSWORD)
						.remoteBaseDir(REMOTE_BASE).archiveDir(archiveDir).timeoutMs(1000).build(),
				backend, sink, clock);
	}

	private static String archivedName(final String name)
	{
		return name + "@";
	}

	private List<String> archivedNames(final String folder) throws IOException
	{
		final Path dir = archiveDir.resolve(folder);
		if (!Files.isDirectory(dir))
		{
			return new ArrayList<>();
		}
		try (Stream<Path> files = Files.list(dir))
		{
			return files.map(p -> p.getFileName().toString().replaceAll("@.*$", "@")).collect(Collectors.toList());
		}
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
		Files.setLastModifiedTime(file, FileTime.from(clock.instant().minus(age).truncatedTo(ChronoUnit.SECONDS)));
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
			final ZipEntry entry = new ZipEntry("tour.csv");
			entry.setTime(ZIP_ENTRY_TIME);
			zip.putNextEntry(entry);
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
		public ZoneId getZone()
		{
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(final ZoneId zone)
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
		/** {@code <file or ->: <error text>} per reported failure */
		final List<String> reportedFailures = new ArrayList<>();
		boolean failingFetchConfig;
		/** the number of the next reports that fail */
		int failingReports;

		FakeBackend(final Instant fetchFrom)
		{
			this.fetchFrom = fetchFrom;
		}

		@Override
		public Instant getFetchFrom()
		{
			if (failingFetchConfig)
			{
				throw new IllegalStateException("Call to metasfresh GET /connecttransport/fetchConfig failed: 503");
			}
			return fetchFrom;
		}

		@Override
		public void reportFetchFailure(final String fileName, final String errorText)
		{
			if (failingReports > 0)
			{
				failingReports--;
				throw new IllegalStateException("Call to metasfresh POST /connecttransport/importError failed: 503");
			}
			reportedFailures.add((fileName != null ? fileName : "-") + ": " + errorText);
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
		boolean failAlways;
		boolean failWithReportedImportError;
		int attempts;

		@Override
		public void accept(final CTFeedbackFile file)
		{
			attempts++;
			if (failAlways)
			{
				throw new IllegalStateException("cannot import");
			}
			if (failWithReportedImportError)
			{
				throw new CTFeedbackImportFailedException("the import script failed", new IllegalStateException("script error"));
			}
			if (failNext)
			{
				failNext = false;
				throw new IllegalStateException("backend not reachable");
			}
			accepted.add(file.getFolder() + "/" + file.getName());
		}
	}
}
