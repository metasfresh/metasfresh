package de.metas.cucumber.stepdefs.connecttransport.replay;

import com.google.common.collect.ImmutableList;
import lombok.Getter;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a Connect-Transport (CT) upload file (spec v2.0 shape: 48 columns, separator {@code ;} or {@code |}, cp1252, optional
 * double-quoting) and gives typed access to the values the replay needs.
 * <p>
 * The file is looked up first on the classpath under {@value #RESOURCE_DIR}, then as a file system path.
 */
public final class CTUploadFileParser
{
	public static final String RESOURCE_DIR = "de/metas/cucumber/features/connecttransport/";

	private static final Charset CP1252 = Charset.forName("windows-1252");
	private static final String EURO = "€";

	/** {@code / <order ref> / <qty>x <product no> - <rest>} */
	private static final Pattern ITEM_DESCRIPTION = Pattern.compile("^/ (.+?) / ([\\d,]+)x (\\S+) - (.*)$", Pattern.DOTALL);
	private static final Pattern COMMISSION_SUFFIX = Pattern.compile("^(.*?)\\s*\\(Kommission: (.*)\\)\\s*$", Pattern.DOTALL);
	private static final Pattern PRICE_SUFFIX = Pattern.compile("^(.*) - (-?[\\d.]*\\d,\\d{2}) " + EURO + "$", Pattern.DOTALL);

	private CTUploadFileParser() {}

	public static CTUploadFile parse(@NonNull final String fileName)
	{
		return parseText(new String(readBytes(fileName), CP1252), fileName);
	}

	public static CTUploadFile parseText(@NonNull final String text, @NonNull final String fileName)
	{
		final int firstLineEnd = text.indexOf('\n');
		final String headerLine = firstLineEnd >= 0 ? text.substring(0, firstLineEnd) : text;
		final char separator = count(headerLine, '|') > count(headerLine, ';') ? '|' : ';';

		final List<List<String>> records = splitRecords(text, separator);
		if (records.isEmpty())
		{
			throw new AdempiereException("CT upload file " + fileName + " is empty");
		}

		final List<String> header = records.get(0);
		final ImmutableList.Builder<Row> rows = ImmutableList.builder();
		for (int i = 1; i < records.size(); i++)
		{
			final List<String> fields = records.get(i);
			if (fields.size() == 1 && fields.get(0).isEmpty())
			{
				continue; // blank line
			}
			if (fields.size() != header.size())
			{
				throw new AdempiereException("CT upload file " + fileName + ", record " + (i + 1) + " has " + fields.size() + " fields but the header has " + header.size());
			}
			final Map<String, String> values = new LinkedHashMap<>();
			for (int c = 0; c < header.size(); c++)
			{
				values.put(header.get(c), fields.get(c));
			}
			rows.add(new Row(i + 1, values));
		}
		return new CTUploadFile(fileName, rows.build());
	}

	private static byte[] readBytes(final String fileName)
	{
		try (InputStream in = CTUploadFileParser.class.getClassLoader().getResourceAsStream(RESOURCE_DIR + fileName))
		{
			if (in != null)
			{
				final ByteArrayOutputStream out = new ByteArrayOutputStream();
				final byte[] buffer = new byte[8192];
				int read;
				while ((read = in.read(buffer)) >= 0)
				{
					out.write(buffer, 0, read);
				}
				return out.toByteArray();
			}

			final Path path = Paths.get(fileName);
			if (Files.isRegularFile(path))
			{
				return Files.readAllBytes(path);
			}
			throw new AdempiereException("CT upload file not found (neither classpath:" + RESOURCE_DIR + fileName + " nor file " + path.toAbsolutePath() + ")");
		}
		catch (final IOException e)
		{
			throw AdempiereException.wrapIfNeeded(e);
		}
	}

	private static int count(final String text, final char c)
	{
		int count = 0;
		for (int i = 0; i < text.length(); i++)
		{
			if (text.charAt(i) == c)
			{
				count++;
			}
		}
		return count;
	}

	/** Splits the text into records and fields; a field may be double-quoted (then it may contain separator and line breaks, {@code ""} is a quote). */
	private static List<List<String>> splitRecords(final String text, final char separator)
	{
		final List<List<String>> records = new ArrayList<>();
		List<String> fields = new ArrayList<>();
		final StringBuilder field = new StringBuilder();
		boolean inQuotes = false;

		for (int i = 0; i < text.length(); i++)
		{
			final char c = text.charAt(i);
			if (inQuotes)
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
						inQuotes = false;
					}
				}
				else
				{
					field.append(c);
				}
			}
			else if (c == '"' && field.length() == 0)
			{
				inQuotes = true;
			}
			else if (c == separator)
			{
				fields.add(field.toString());
				field.setLength(0);
			}
			else if (c == '\r')
			{
				// part of CR LF
			}
			else if (c == '\n')
			{
				fields.add(field.toString());
				field.setLength(0);
				records.add(fields);
				fields = new ArrayList<>();
			}
			else
			{
				field.append(c);
			}
		}

		if (field.length() > 0 || !fields.isEmpty())
		{
			fields.add(field.toString());
			records.add(fields);
		}
		return records;
	}

	/**
	 * German decimal ({@code 1.234,50} or {@code 9,99}); a value without a decimal comma is taken as is — so a bare
	 * {@code 1.234} parses to 1.234, not to thousands 1234 (the reference upload has no dot-grouped values without a comma).
	 */
	@Nullable
	public static BigDecimal parseDecimal(@Nullable final String value)
	{
		final String trimmed = value != null ? value.trim() : "";
		if (trimmed.isEmpty())
		{
			return null;
		}
		final String normalized = trimmed.indexOf(',') >= 0 ? trimmed.replace(".", "").replace(',', '.') : trimmed;
		return new BigDecimal(normalized);
	}

	// ------------------------------------------------------------------------------------------------------------

	@Value
	public static class CTUploadFile
	{
		@NonNull String fileName;
		@NonNull ImmutableList<Row> rows;

		public boolean hasPickups()
		{
			return rows.stream().anyMatch(Row::isPickup);
		}

		/** @return the same file without its pickup rows ({@code Z_ITEM_RETURNCODE} = 400) */
		public CTUploadFile withoutPickups()
		{
			return new CTUploadFile(fileName, rows.stream().filter(row -> !row.isPickup()).collect(ImmutableList.toImmutableList()));
		}
	}

	public static class Row
	{
		@Getter private final int lineNo;
		private final Map<String, String> values;

		private Row(final int lineNo, final Map<String, String> values)
		{
			this.lineNo = lineNo;
			this.values = values;
		}

		/** @return the raw value (never trimmed: the trailing blanks of ITEM_DESCRIPTION are significant), empty string if the column is absent */
		public String get(@NonNull final String column)
		{
			final String value = values.get(column);
			return value != null ? value : "";
		}

		public String getTrimmed(@NonNull final String column)
		{
			return get(column).trim();
		}

		@Nullable
		public BigDecimal getDecimal(@NonNull final String column)
		{
			return parseDecimal(get(column));
		}

		public boolean isPickup()
		{
			return "400".equals(getTrimmed("Z_ITEM_RETURNCODE"));
		}

		/** @return {@code N} (night tour) or {@code T} (day tour) */
		public String getTourType()
		{
			final String tourName = getTrimmed("TOUR_NAME");
			if (tourName.endsWith("Nachttour"))
			{
				return "N";
			}
			if (tourName.endsWith("Tagtour"))
			{
				return "T";
			}
			throw new AdempiereException("Unsupported TOUR_NAME '" + tourName + "' in record " + lineNo);
		}

		/** @return the date in {@code TOUR_NAME} ({@code yyyy_MM_dd_<tour type>}) */
		public LocalDate getTourNameDate()
		{
			final String[] parts = getTrimmed("TOUR_NAME").split("_");
			return LocalDate.of(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
		}

		/** @return the customer no: the part of {@code Z_PLACE_ID} ({@code <customer no>-<postcode>}) before the first dash */
		public String getCustomerNo()
		{
			final String placeId = getTrimmed("Z_PLACE_ID");
			final int dash = placeId.indexOf('-');
			if (dash <= 0)
			{
				throw new AdempiereException("Z_PLACE_ID '" + placeId + "' of record " + lineNo + " is not <customer no>-<postcode>");
			}
			return placeId.substring(0, dash);
		}

		public Item getItem()
		{
			return parseItemDescription(get("ITEM_DESCRIPTION"), lineNo);
		}
	}

	/** The parts of one {@code ITEM_DESCRIPTION}. */
	@Value
	public static class Item
	{
		@NonNull String orderRef;
		@NonNull BigDecimal qty;
		@NonNull String productNo;
		@Nullable String brand;
		@NonNull String name;
		@Nullable BigDecimal price;
		@Nullable String commissionText;
	}

	public static Item parseItemDescription(@NonNull final String description, final int lineNo)
	{
		final Matcher matcher = ITEM_DESCRIPTION.matcher(description);
		if (!matcher.matches())
		{
			throw new AdempiereException("ITEM_DESCRIPTION '" + description + "' of record " + lineNo + " is not '/ <ref> / <qty>x <product no> - <brand> - <name>'");
		}

		String rest = matcher.group(4);

		String commissionText = null;
		final Matcher commission = COMMISSION_SUFFIX.matcher(rest);
		if (commission.matches())
		{
			rest = commission.group(1);
			commissionText = commission.group(2);
		}
		rest = rest.trim();

		BigDecimal price = null;
		final Matcher priceMatcher = PRICE_SUFFIX.matcher(rest);
		if (priceMatcher.matches())
		{
			rest = priceMatcher.group(1);
			price = parseDecimal(priceMatcher.group(2));
		}

		final int brandEnd = rest.indexOf(" - ");
		final String brand = brandEnd >= 0 ? rest.substring(0, brandEnd).trim() : null;
		final String name = brandEnd >= 0 ? rest.substring(brandEnd + 3).trim() : rest.trim();

		return new Item(
				matcher.group(1).trim(),
				parseDecimal(matcher.group(2)),
				matcher.group(3),
				brand,
				name,
				price,
				commissionText);
	}
}
