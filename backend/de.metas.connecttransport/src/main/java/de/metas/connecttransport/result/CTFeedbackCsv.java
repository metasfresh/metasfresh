package de.metas.connecttransport.result;

import lombok.NonNull;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Minimal reader of the carrier's feedback CSV: header-driven, field delimiter {@code ;}, fields in {@code "} ({@code ""} = one quote). */
@UtilityClass
class CTFeedbackCsv
{
	/**
	 * @return the non-empty values of the named column; empty if the column is missing
	 * @throws IllegalArgumentException if a quoted field is not terminated (a truncated file)
	 */
	static List<String> columnValues(@NonNull final String text, @NonNull final String columnName)
	{
		return columnValues(text, columnName, row -> true);
	}

	/** @param rowFilter gets the values of a data row by column name; only rows it accepts are read */
	static List<String> columnValues(@NonNull final String text, @NonNull final String columnName, @NonNull final Predicate<Map<String, String>> rowFilter)
	{
		final List<List<String>> rows = parse(text);
		final List<String> result = new ArrayList<>();
		if (rows.isEmpty())
		{
			return result;
		}
		final List<String> header = rows.get(0);
		final int column = header.indexOf(columnName);
		if (column < 0)
		{
			return result;
		}
		for (int i = 1; i < rows.size(); i++)
		{
			final List<String> row = rows.get(i);
			final Map<String, String> byName = new HashMap<>();
			for (int c = 0; c < header.size() && c < row.size(); c++)
			{
				byName.put(header.get(c), row.get(c));
			}
			if (column < row.size() && !row.get(column).isEmpty() && rowFilter.test(byName))
			{
				result.add(row.get(column));
			}
		}
		return result;
	}

	private static List<List<String>> parse(final String text)
	{
		final List<List<String>> rows = new ArrayList<>();
		List<String> row = new ArrayList<>();
		final StringBuilder field = new StringBuilder();
		boolean quoted = false;
		boolean started = false;

		for (int i = 0; i < text.length(); i++)
		{
			final char c = text.charAt(i);
			if (quoted)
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
						quoted = false;
					}
				}
				else
				{
					field.append(c);
				}
			}
			else if (c == '"')
			{
				quoted = true;
				started = true;
			}
			else if (c == ';')
			{
				row.add(field.toString());
				field.setLength(0);
				started = true;
			}
			else if (c == '\r' || c == '\n')
			{
				if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n')
				{
					i++;
				}
				if (started || field.length() > 0 || !row.isEmpty())
				{
					row.add(field.toString());
					rows.add(row);
				}
				row = new ArrayList<>();
				field.setLength(0);
				started = false;
			}
			else
			{
				field.append(c);
				started = true;
			}
		}
		if (quoted)
		{
			throw new IllegalArgumentException("Unterminated quoted field");
		}
		if (started || field.length() > 0 || !row.isEmpty())
		{
			row.add(field.toString());
			rows.add(row);
		}
		return rows;
	}
}
