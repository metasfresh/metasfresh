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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptExecutorException;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptExecutorService;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Connect-Transport spec 1.9 feedback: CSV file content (as decoded by the route from ISO-8859-1) to {@code {events:[...]}}.
 */
class ConnectTransportToMetasfreshJavaScriptTest
{
	private static final String CSV_DIR = "connecttransport/ct19/CSV/";
	private static final String TOUR_ASSIGNED = "1796136351971_tour_assigned_dispatch_example.com.csv";
	private static final String TOUR_FINISHED = "1796153130889_tour_finished_driver.one_example.com.csv";
	private static final String TOUR_CANCELLED = "1796143453134_tour_cancelled_driver.two_example.com.csv";
	private static final String ORDER_FINISHED_ONE_PACKAGE = "1796152215069_order_finished_driver.one_example.com_Z_20261201-N-1000101-D-0-12345.csv";
	private static final String ORDER_FINISHED_TWO_PACKAGES = "1797537818022_order_finished_driver.one_example.com_Z_20261217-N-1000104-D-0-12345.csv";
	private static final String ORDER_CANCELLED = "1796160947958_order_cancelled_driver.three_example.com_Z_20261201-T-1000103-D-0-12345.csv";
	private static final String LAST_MILE_INFO = "1793912631307_lastmileinfo_driver.four_example.com.csv";
	private static final String OLD_ERP_KEY = "1796200000000_order_finished_driver.one_example.com_Z_351-70001-7700001.csv";

	private static final String HEADER = "\"NR\";\"ORDER_KEY\";\"ETA_ARRIVED\";\"ETA_DONE\";\"TOUR_REF\";\"TOUR_START\";\"TOUR_DRIVER_EMAIL\";\"TOUR_DRIVER_NAME\";"
			+ "\"ORDER_RESULT_CODE\";\"ORDER_RESULT_SIGNEE\";\"ORDER_RESULT_TEXT\";\"ORDER_RESULT_PDF_FILENAME\";\"EVENT_FNC\";\"EVENT_TYPE\";\"EVENT_TIMESTAMP\"";

	private final ObjectMapper objectMapper = new ObjectMapper();
	private JavaScriptRepo javaScriptRepo;
	private JavaScriptExecutorService executor;

	@BeforeEach
	void setUp()
	{
		final Path scriptDir = Paths.get(System.getProperty("user.dir")).resolve("javascript_connecttransport");
		javaScriptRepo = new JavaScriptRepo(scriptDir.toString());
		executor = new JavaScriptExecutorService();
	}

	// ---- one test per fixture ----

	@Test
	void tourAssigned_oneEventPerStop_depotRowsDropped() throws IOException
	{
		final JsonNode events = runFixture(TOUR_ASSIGNED);

		assertThat(events).hasSize(4); // 6 rows, 2 depot rows
		assertThat(keys(events)).containsExactly(
				"A/20261201-N-1000101-D-0-12345", "A/20261201-N-1000102-D-0-12345",
				"Z/20261201-N-1000102-D-0-12345", "Z/20261201-N-1000101-D-0-12345");

		final JsonNode z = events.get(3);
		assertThat(z.get("eventType").asText()).isEqualTo("tour_assigned");
		assertThat(z.get("eventTimestamp").asLong()).isEqualTo(1796136351971L);
		assertThat(z.get("eventFnc").asText()).isEqualTo("3");
		assertThat(z.get("stopPosition").asInt()).isEqualTo(5);
		assertThat(z.get("tourRef").asText()).isEqualTo("2026_12_01_Nachttour");
		assertThat(z.get("driverName").asText()).isEqualTo("driver.one");
		assertThat(z.get("driverEMail").asText()).isEqualTo("driver.one@example.com");
		assertThat(z.get("etaArrived").asText()).isEqualTo("17:28");
		assertThat(z.get("etaDone").asText()).isEqualTo("17:33");
		assertThat(z.get("tourStart").asText()).isEmpty();
		assertThat(z.get("resultCode").asText()).isEqualTo("3050");
		assertThat(z.get("resultText").asText()).isEmpty();
		assertThat(z.get("pdfFileName").asText()).isEmpty();
		assertThat(z.get("resultSignee").asText()).isEmpty();
	}

	@Test
	void tourFinished_oneEventPerStop_depotRowsDropped() throws IOException
	{
		final JsonNode events = runFixture(TOUR_FINISHED);

		assertThat(events).hasSize(4); // 6 rows, 2 depot rows
		assertThat(events.get(0).get("eventType").asText()).isEqualTo("tour_finished");
		assertThat(events.get(0).get("tourRef").asText()).isEqualTo("2026-12-01-Tour-21");
		assertThat(events.get(0).get("tourStart").asText()).isEqualTo("2026-12-01 18:33:03");
		assertThat(events.get(0).get("resultCode").asText()).isEqualTo("3099");
		assertThat(events.get(0).get("eventTimestamp").asLong()).isEqualTo(1796153130889L);
	}

	@Test
	void tourCancelled_packageRowsOfOneStopGiveOneEvent() throws IOException
	{
		final JsonNode events = runFixture(TOUR_CANCELLED);

		// 10 rows: 1 depot; A_..106 and Z_..106 have two package rows each -> 6 stops
		assertThat(keys(events)).containsExactly(
				"A/20261201-N-1000105-D-0-12345", "A/20261201-N-1000106-D-0-12345", "A/20261201-T-1000107-D-0-12345",
				"Z/20261201-N-1000105-D-0-12345", "Z/20261201-N-1000106-D-0-12345", "Z/20261201-T-1000107-D-0-12345");
		assertThat(events.get(1).get("stopPosition").asInt()).isEqualTo(3);

		final JsonNode redStop = events.get(5);
		assertThat(redStop.get("eventType").asText()).isEqualTo("tour_cancelled");
		assertThat(redStop.get("resultCode").asText()).isEqualTo("1098");
		assertThat(redStop.get("resultText").asText()).isEqualTo("Zustellung entfallen");
		assertThat(redStop.get("tourRef").asText()).isEqualTo("2026-12-01-Tour-23");
	}

	@Test
	void orderFinished_onePackage_decodesNewlineAndUnicodeEscape() throws IOException
	{
		final JsonNode events = runFixture(ORDER_FINISHED_ONE_PACKAGE);

		assertThat(events).hasSize(1);
		final JsonNode e = events.get(0);
		assertThat(e.get("eventType").asText()).isEqualTo("order_finished");
		assertThat(e.get("orderKey").asText()).isEqualTo("20261201-N-1000101-D-0-12345");
		assertThat(e.get("side").asText()).isEqualTo("Z");
		assertThat(e.get("resultCode").asText()).isEqualTo("29999");
		assertThat(e.get("resultText").asText()).isEqualTo("Ware am Nebeneingang abgestellt.\nBeleg liegt bei, Betrag 12,50 \u20AC");
		assertThat(e.get("pdfFileName").asText()).isEqualTo("Z_20261201-N-1000101-D-0-12345.pdf");
		assertThat(e.get("resultSignee").asText()).isEmpty();
		assertThat(e.get("eventTimestamp").asLong()).isEqualTo(1796152215069L);
	}

	@Test
	void orderFinished_twoPackages_oneEventWithSigneeAndIso88591Umlauts() throws IOException
	{
		final JsonNode events = runFixture(ORDER_FINISHED_TWO_PACKAGES);

		assertThat(events).hasSize(1);
		final JsonNode e = events.get(0);
		assertThat(e.get("resultCode").asText()).isEqualTo("202");
		assertThat(e.get("resultSignee").asText()).isEqualTo("Mustermann");
		assertThat(e.get("resultText").asText()).isEqualTo("Lieferung f\u00FCr das B\u00FCro, Unterschrift vorhanden");
		assertThat(e.get("pdfFileName").asText()).isEqualTo("Z_20261217-N-1000104-D-0-12345.pdf");
	}

	@Test
	void orderCancelled_redStopWithCodeAndText() throws IOException
	{
		final JsonNode events = runFixture(ORDER_CANCELLED);

		assertThat(events).hasSize(1);
		final JsonNode e = events.get(0);
		assertThat(e.get("eventType").asText()).isEqualTo("order_cancelled");
		assertThat(e.get("orderKey").asText()).isEqualTo("20261201-T-1000103-D-0-12345");
		assertThat(e.get("resultCode").asText()).isEqualTo("1210");
		assertThat(e.get("resultText").asText()).isEqualTo("Kunde nicht angetroffen");
		assertThat(e.get("pdfFileName").asText()).isEmpty();
	}

	@Test
	void lastMileInfo_noEvent() throws IOException
	{
		assertThat(runFixture(LAST_MILE_INFO)).isEmpty();
	}

	@Test
	void oldErpKey_stillMappedBecauseOwnershipIsTheVerdictsJob() throws IOException
	{
		final JsonNode events = runFixture(OLD_ERP_KEY);

		assertThat(events).hasSize(1);
		assertThat(events.get(0).get("orderKey").asText()).isEqualTo("351-70001-7700001");
	}

	@Test
	void everyEventCarriesExactlyTheSpecifiedFields() throws IOException
	{
		final JsonNode root = objectMapper.readTree(execute(readFixture(ORDER_FINISHED_ONE_PACKAGE)));

		final List<String> rootFields = new ArrayList<>();
		root.fieldNames().forEachRemaining(rootFields::add);
		assertThat(rootFields).containsExactly("events");

		final List<String> fields = new ArrayList<>();
		root.get("events").get(0).fieldNames().forEachRemaining(fields::add);
		assertThat(fields).containsExactlyInAnyOrder(
				"eventType", "eventTimestamp", "eventFnc", "orderKey", "side", "stopPosition", "tourRef", "driverName", "driverEMail",
				"tourStart", "etaArrived", "etaDone", "resultCode", "resultText", "pdfFileName", "resultSignee");
	}

	// ---- edge cases ----

	@Test
	void emptyFieldsAreEmptyStrings_andEventWithoutTourRefIsStillProduced() throws IOException
	{
		final String csv = HEADER + "\r\n"
				+ "\"2\";\"A_20261201-N-1000101-D-0-12345\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"3\";\"tour_assigned\";\"1796136351971\"";

		final JsonNode events = objectMapper.readTree(execute(csv)).get("events");

		assertThat(events).hasSize(1);
		assertThat(events.get(0).get("tourRef").isTextual()).isTrue();
		assertThat(events.get(0).get("tourRef").asText()).isEmpty();
		assertThat(events.get(0).get("etaArrived").asText()).isEmpty();
		assertThat(events.get(0).get("stopPosition").asInt()).isEqualTo(2);
	}

	@Test
	void newlineMarkerAndUnicodeEscapesAreDecodedInEveryTextField() throws IOException
	{
		final String csv = HEADER + "\r\n"
				+ "\"1\";\"Z_K1\";\"\";\"\";\"\";\"\";\"\";\"\";\"1210\";\"A%NEWLINE%B\";\"x%u20ac%u00DC%NEWLINE%%NEWLINE%y %u12 %uZZZZ\";\"\";\"3\";\"order_cancelled\";\"5\"";

		final JsonNode e = objectMapper.readTree(execute(csv)).get("events").get(0);

		assertThat(e.get("resultSignee").asText()).isEqualTo("A\nB");
		assertThat(e.get("resultText").asText()).isEqualTo("x\u20AC\u00DC\n\ny %u12 %uZZZZ"); // malformed escapes stay as they are
	}

	@Test
	void quotedSeparatorAndDoubledQuoteInsideField() throws IOException
	{
		final String csv = HEADER + "\r\n"
				+ "\"1\";\"Z_K1\";\"\";\"\";\"\";\"\";\"\";\"\";\"1210\";\"\";\"a;b \"\"q\"\"\";\"\";\"3\";\"order_cancelled\";\"5\"";

		assertThat(objectMapper.readTree(execute(csv)).get("events").get(0).get("resultText").asText()).isEqualTo("a;b \"q\"");
	}

	@Test
	void packageRowsOfOneStopMergeButADifferentEventTimestampIsAnotherEvent() throws IOException
	{
		final String row = "\"1\";\"Z_K1\";\"\";\"\";\"T\";\"\";\"\";\"\";\"202\";\"\";\"\";\"\";\"3\";\"order_finished\";\"%s\"";
		final String csv = HEADER + "\r\n" + String.format(row, "10") + "\r\n" + String.format(row, "10") + "\r\n" + String.format(row, "20");

		final JsonNode events = objectMapper.readTree(execute(csv)).get("events");

		assertThat(events).hasSize(2);
		assertThat(events.get(0).get("eventTimestamp").asLong()).isEqualTo(10);
		assertThat(events.get(1).get("eventTimestamp").asLong()).isEqualTo(20);
	}

	@Test
	void packageRowsOfOneStopMergeEvenIfTheKeyDiffersInCase() throws IOException
	{
		final String row = "\"1\";\"%s\";\"\";\"\";\"T\";\"\";\"\";\"\";\"202\";\"\";\"\";\"\";\"3\";\"order_finished\";\"10\"";
		final String csv = HEADER + "\r\n" + String.format(row, "Z_K1") + "\r\n" + String.format(row, "z_k1");

		assertThat(objectMapper.readTree(execute(csv)).get("events")).hasSize(1);
	}

	@Test
	void byteOrderMarkBeforeTheHeaderIsIgnored() throws IOException
	{
		final String csv = "\uFEFF" + HEADER + "\r\n"
				+ "\"1\";\"Z_K1\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"3\";\"order_finished\";\"10\"";

		final JsonNode events = objectMapper.readTree(execute(csv)).get("events");

		assertThat(events).hasSize(1);
		assertThat(events.get(0).get("stopPosition").asInt()).isEqualTo(1); // NR is found only when the BOM is not part of the first header name
	}

	@Test
	void emptyTimestampAndStopPositionAreNullNotZero() throws IOException
	{
		final String csv = HEADER + "\r\n"
				+ "\"\";\"Z_K1\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"3\";\"order_finished\";\"\"";

		final JsonNode e = objectMapper.readTree(execute(csv)).get("events").get(0);

		assertThat(e.get("eventTimestamp").isNull()).isTrue();
		assertThat(e.get("stopPosition").isNull()).isTrue();
	}

	@Test
	void nonNumericTimestampAndStopPositionAreNull() throws IOException
	{
		final String csv = HEADER + "\r\n"
				+ "\"x\";\"Z_K1\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"3\";\"order_finished\";\"12ab\"";

		final JsonNode e = objectMapper.readTree(execute(csv)).get("events").get(0);

		assertThat(e.get("eventTimestamp").isNull()).isTrue();
		assertThat(e.get("stopPosition").isNull()).isTrue();
	}

	@Test
	void loneCarriageReturnSeparatesRows() throws IOException
	{
		final String csv = "\"EVENT_TYPE\";\"ORDER_KEY\"\r\"order_finished\";\"Z_K1\"\r\"order_finished\";\"Z_K2\"";

		assertThat(objectMapper.readTree(execute(csv)).get("events")).hasSize(2);
	}

	@Test
	void lineBreakInsideQuotedFieldStaysInTheValue() throws IOException
	{
		final String csv = HEADER + "\r\n"
				+ "\"1\";\"Z_K1\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"\";\"a\r\nb\";\"\";\"3\";\"order_finished\";\"10\"";

		final JsonNode events = objectMapper.readTree(execute(csv)).get("events");

		assertThat(events).hasSize(1);
		assertThat(events.get(0).get("resultText").asText()).isEqualTo("a\r\nb");
	}

	@Test
	void lowerCasePrefixAndLfRowSeparatorAndColumnOrderFromHeader() throws IOException
	{
		final String csv = "\"EVENT_TYPE\";\"ORDER_KEY\";\"NR\"\n\"order_finished\";\"z_K9\";\"7\"\n\"order_finished\";\"9100001-1\";\"1\"";

		final JsonNode events = objectMapper.readTree(execute(csv)).get("events");

		assertThat(events).hasSize(1); // depot row dropped
		assertThat(events.get(0).get("orderKey").asText()).isEqualTo("K9");
		assertThat(events.get(0).get("side").asText()).isEqualTo("Z");
		assertThat(events.get(0).get("stopPosition").asInt()).isEqualTo(7);
		assertThat(events.get(0).get("resultCode").asText()).isEmpty(); // column absent
	}

	@Test
	void emptyInputOrHeaderOnly_noEvents() throws IOException
	{
		assertThat(objectMapper.readTree(execute("")).get("events")).isEmpty();
		assertThat(objectMapper.readTree(execute(HEADER)).get("events")).isEmpty();
	}

	@Test
	void fileWithoutOrderKeyOrEventTypeColumn_isRejectedNotSilentlyEmpty()
	{
		// an empty result would make the poller treat a non-spec file as processed
		assertThatThrownBy(() -> execute("\"NR\";\"TOUR_REF\"\r\n\"1\";\"T\""))
				.isInstanceOf(JavaScriptExecutorException.class);
	}

	@Test
	void truncatedFileWithOpenQuote_isRejected()
	{
		assertThatThrownBy(() -> execute(HEADER + "\r\n\"1\";\"Z_K1\";\"abc"))
				.isInstanceOf(JavaScriptExecutorException.class);
	}

	// ---- helpers ----

	private JsonNode runFixture(final String fileName) throws IOException
	{
		return objectMapper.readTree(execute(readFixture(fileName))).get("events");
	}

	private String execute(final String csvContent)
	{
		return executor.executeScript("ct2m_events", javaScriptRepo.get("ct2m_events"), csvContent);
	}

	/** The carrier writes ISO-8859-1; the import route decodes with that charset before it calls the script. */
	private String readFixture(final String fileName) throws IOException
	{
		try (final InputStream in = getClass().getClassLoader().getResourceAsStream(CSV_DIR + fileName))
		{
			assertThat(in).as(fileName).isNotNull();
			return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
		}
	}

	private static List<String> keys(final JsonNode events)
	{
		final List<String> result = new ArrayList<>();
		for (final JsonNode e : events)
		{
			result.add(e.get("side").asText() + "/" + e.get("orderKey").asText());
		}
		return result;
	}
}
