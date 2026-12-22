package de.metas.cucumber.stepdefs.connecttransport;

import com.google.common.collect.ImmutableList;
import com.google.common.io.ByteStreams;
import de.metas.connecttransport.rest.JsonCTEvent;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A feedback file of the carrier (spec 1.9) from the fixtures under {@value #FIXTURE_DIR}, turned into the events the feedback poller posts to the REST endpoint.
 * The conversion follows the import script {@code ct2m_events.js} of the poller (same columns, one event per stop, event type and timestamp, {@code %NEWLINE%} / {@code %uXXXX} decoded,
 * rows of depot stops and {@code lastmileinfo} give no event). The fixtures carry the keys of their own invented orders; {@link #rekey} puts the keys of the stops of the scenario into them.
 */
@UtilityClass
class CTFeedbackFile
{
	static final String FIXTURE_DIR = "/de/metas/cucumber/connecttransport/ct19/";
	private static final Pattern STOP_KEY_PREFIX = Pattern.compile("^([AZ])_(.*)$", Pattern.CASE_INSENSITIVE);
	private static final Pattern UNICODE_ESCAPE = Pattern.compile("%u([0-9a-fA-F]{4})");
	private static final Pattern NUMBER = Pattern.compile("-?\\d+");

	/** A row of the file by column name, the values as in the file (not decoded) */
	static final class Row extends LinkedHashMap<String, String>
	{
		private static final long serialVersionUID = 1L;
	}

	static List<Row> readCsv(@NonNull final String fileName)
	{
		return parse(new String(readFixture("CSV/" + fileName), StandardCharsets.ISO_8859_1));
	}

	static byte[] readPdf(@NonNull final String fileName)
	{
		return readFixture("PDF/" + fileName);
	}

	/** @return the key of the stop a row belongs to (the {@code ORDER_KEY} without its {@code A_} / {@code Z_}), or null for a row of no own-format stop (depot stop, {@code lastmileinfo}) */
	@Nullable
	static String getStopKeyOrNull(@NonNull final Row row)
	{
		final Matcher matcher = STOP_KEY_PREFIX.matcher(row.getOrDefault("ORDER_KEY", ""));
		return matcher.matches() ? matcher.group(2) : null;
	}

	/**
	 * Replaces the key of a stop of the file by the key of the stop of the scenario, in the {@code ORDER_KEY} and the PDF file name of every row of that stop.
	 * Rows of the other stops are not touched.
	 */
	static void rekey(@NonNull final List<Row> rows, @NonNull final String fileStopKey, @NonNull final String scenarioStopKey)
	{
		for (final Row row : rows)
		{
			if (fileStopKey.equals(getStopKeyOrNull(row)))
			{
				row.put("ORDER_KEY", row.get("ORDER_KEY").replace(fileStopKey, scenarioStopKey));
				row.computeIfPresent("ORDER_RESULT_PDF_FILENAME", (column, value) -> value.replace(fileStopKey, scenarioStopKey));
			}
		}
	}

	/** One event per stop, event type and timestamp, as the import script makes them */
	static List<JsonCTEvent> toEvents(@NonNull final List<Row> rows)
	{
		final ImmutableList.Builder<JsonCTEvent> events = ImmutableList.builder();
		final Set<String> seen = new HashSet<>();
		for (final Row row : rows)
		{
			final String eventType = get(row, "EVENT_TYPE");
			final Matcher key = STOP_KEY_PREFIX.matcher(get(row, "ORDER_KEY"));
			if ("lastmileinfo".equals(eventType) || !key.matches())
			{
				continue;
			}
			if (!seen.add(eventType + "|" + key.group(0).toUpperCase() + "|" + get(row, "EVENT_TIMESTAMP")))
			{
				continue;
			}
			events.add(JsonCTEvent.builder()
					.eventType(eventType)
					.eventTimestamp(toLongOrNull(get(row, "EVENT_TIMESTAMP")))
					.eventFnc(get(row, "EVENT_FNC"))
					.orderKey(key.group(2))
					.side(key.group(1).toUpperCase())
					.stopPosition(toIntOrNull(get(row, "NR")))
					.tourRef(get(row, "TOUR_REF"))
					.driverName(get(row, "TOUR_DRIVER_NAME"))
					.driverEMail(get(row, "TOUR_DRIVER_EMAIL"))
					.tourStart(get(row, "TOUR_START"))
					.etaArrived(get(row, "ETA_ARRIVED"))
					.etaDone(get(row, "ETA_DONE"))
					.resultCode(get(row, "ORDER_RESULT_CODE"))
					.resultText(get(row, "ORDER_RESULT_TEXT"))
					.pdfFileName(get(row, "ORDER_RESULT_PDF_FILENAME"))
					.resultSignee(get(row, "ORDER_RESULT_SIGNEE"))
					.build());
		}
		return events.build();
	}

	private static String get(final Row row, final String column)
	{
		final String value = row.getOrDefault(column, "");
		final Matcher matcher = UNICODE_ESCAPE.matcher(value.replace("%NEWLINE%", "\n"));
		final StringBuffer result = new StringBuffer();
		while (matcher.find())
		{
			matcher.appendReplacement(result, Matcher.quoteReplacement(String.valueOf((char)Integer.parseInt(matcher.group(1), 16))));
		}
		matcher.appendTail(result);
		return result.toString();
	}

	@Nullable
	private static Long toLongOrNull(final String value)
	{
		return NUMBER.matcher(value).matches() ? Long.valueOf(value) : null;
	}

	@Nullable
	private static Integer toIntOrNull(final String value)
	{
		return NUMBER.matcher(value).matches() ? Integer.valueOf(value) : null;
	}

	private static byte[] readFixture(final String path)
	{
		try (final InputStream in = CTFeedbackFile.class.getResourceAsStream(FIXTURE_DIR + path))
		{
			if (in == null)
			{
				throw new AdempiereException("No feedback fixture " + FIXTURE_DIR + path);
			}
			return ByteStreams.toByteArray(in);
		}
		catch (final IOException ex)
		{
			throw new AdempiereException("Failed reading the feedback fixture " + path, ex);
		}
	}

	/** Header-driven; field delimiter {@code ;}, fields in {@code "} ({@code ""} = one quote), rows end with CR LF, a lone CR or LF as well */
	private static List<Row> parse(final String text)
	{
		final List<List<String>> table = new ArrayList<>();
		List<String> row = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		boolean isQuoted = false;
		boolean hasField = false;
		for (int i = 0; i < text.length(); i++)
		{
			final char c = text.charAt(i);
			if (isQuoted)
			{
				if (c == '"')
				{
					if (i + 1 < text.length() && text.charAt(i + 1) == '"')
					{
						field.append('"');
						i++;
					}
					else
					{
						isQuoted = false;
					}
				}
				else
				{
					field.append(c);
				}
			}
			else if (c == '"')
			{
				isQuoted = true;
				hasField = true;
			}
			else if (c == ';')
			{
				row.add(field.toString());
				field = new StringBuilder();
				hasField = true;
			}
			else if (c == '\r' || c == '\n')
			{
				if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n')
				{
					i++;
				}
				if (hasField || !row.isEmpty())
				{
					row.add(field.toString());
					table.add(row);
				}
				row = new ArrayList<>();
				field = new StringBuilder();
				hasField = false;
			}
			else
			{
				field.append(c);
				hasField = true;
			}
		}
		if (isQuoted)
		{
			throw new AdempiereException("Unterminated quoted field: the fixture is truncated");
		}
		if (hasField || !row.isEmpty())
		{
			row.add(field.toString());
			table.add(row);
		}

		final List<String> header = table.get(0);
		final List<Row> result = new ArrayList<>();
		for (final List<String> values : table.subList(1, table.size()))
		{
			final Row byName = new Row();
			for (int i = 0; i < header.size(); i++)
			{
				byName.put(header.get(i), i < values.size() ? values.get(i) : "");
			}
			result.add(byName);
		}
		return result;
	}
}
