package de.metas.connecttransport.migration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The texts of the Connect-Transport messages are formatted with {@link MessageFormat}, where a single apostrophe starts a quoted section:
 * every text with parameters, in every language, must come out as written, with each of its parameters (an apostrophe in the text is
 * written twice).
 */
public class CTMessageTextsTest
{
	private static final Path MIGRATIONS_DIR = Paths.get("src/main/sql/postgresql/system/99-de.metas.connecttransport");
	private static final Pattern SQL_STRING_LITERAL = Pattern.compile("'((?:[^']|'')*)'");
	private static final Pattern PARAMETER = Pattern.compile("\\{(\\d)}");

	@Test
	public void everyMessageTextWithParameters_showsEachParameter() throws IOException
	{
		final List<String> texts = messageTextsWithParameters();
		assertThat(texts).as("message texts found in %s", MIGRATIONS_DIR.toAbsolutePath()).hasSizeGreaterThanOrEqualTo(80);

		for (final String text : texts)
		{
			final String expected = PARAMETER.matcher(text.replace("''", "'")).replaceAll("P$1");
			assertThat(MessageFormat.format(text, "P0", "P1", "P2", "P3")).as("formatted <%s>", text).isEqualTo(expected);
		}
	}

	private static List<String> messageTextsWithParameters() throws IOException
	{
		final List<String> texts = new ArrayList<>();
		try (final Stream<Path> files = Files.list(MIGRATIONS_DIR))
		{
			for (final Path file : files.filter(f -> f.toString().endsWith(".sql")).sorted().collect(Collectors.toList()))
			{
				// comment lines are left out: an apostrophe in a comment would shift the pairing of the quotes
				final String statements = Files.readAllLines(file, StandardCharsets.UTF_8).stream()
						.filter(line -> !line.trim().startsWith("--"))
						.collect(Collectors.joining("\n"));
				final Matcher literal = SQL_STRING_LITERAL.matcher(statements);
				while (literal.find())
				{
					final String text = literal.group(1).replace("''", "'");
					if (PARAMETER.matcher(text).find())
					{
						texts.add(text);
					}
				}
			}
		}
		return texts;
	}
}
