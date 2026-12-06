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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf;

import de.metas.camel.externalsystems.scriptedadapter.convertmsg.JavaScriptTestHelper;
import de.metas.camel.externalsystems.scriptedadapter.filename.FilenamePatternResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Connect-Transport CSV v2.0 export: JSON of {@code CT_Send_OutboundJSON} (one object per stop) to the pipe-separated CSV.
 */
class MetasfreshToConnectTransportJavaScriptTest
{
	private static final String REQUEST = "connecttransport/ct_export_request.json";
	private static final String EXPECTED = "connecttransport/ct_export_expected.csv";

	private JavaScriptTestHelper helper;

	@BeforeEach
	void setUp()
	{
		helper = JavaScriptTestHelper.builder()
				.scriptIdentifier("m2ct_orders")
				.scriptDirName("javascript_connecttransport")
				.build();
	}

	@Test
	void givenStops_whenExecuteScript_thenCsvMatchesSpec() throws IOException
	{
		final String csv = helper.executeScript(REQUEST);

		// compare line by line; trailing spaces of ITEM_DESCRIPTION are significant, line endings are not (git normalizes the fixture)
		assertThat(normalizeEol(csv)).isEqualTo(normalizeEol(helper.getResourceAsString(EXPECTED)));
	}

	@Test
	void givenStops_whenExecuteScript_thenEveryRowHasAsManyFieldsAsTheHeader() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript(REQUEST)).split("\n");
		assertThat(lines).hasSize(8); // header + 4 + 1 + 1 + 1
		assertThat(lines[0].split("\\|", -1)).hasSize(48);
	}

	@Test
	void givenPriceFlagAndNoKommission_thenItemDescriptionFollowsPriceAndKommissionRules() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript(REQUEST)).split("\n");
		assertThat(lines[2]).contains("| - 49,00 €  |".substring(1)); // price row without text
		assertThat(lines[1]).contains(" - 56,38 €   (Kommission: Muster)|"); // price + text
		assertThat(lines[5]).contains(" - 215/60R16 95V TOUR   (Kommission: Muster)|"); // text without price, no price flag
	}

	@Test
	void filenamePattern_resolvesToDifferentNamesForDifferentRecordsAtTheSameTimestamp()
	{
		final String pattern = "CT_{timestamp}_{recordid}.csv";
		final String name1 = FilenamePatternResolver.resolve(pattern, Map.of("recordid", "1"));
		final String name2 = FilenamePatternResolver.resolve(pattern, Map.of("recordid", "2"));

		assertThat(name1).matches("CT_\\d{8}_\\d{6}_1\\.csv");
		assertThat(name2).matches("CT_\\d{8}_\\d{6}_2\\.csv");
		assertThat(name1).isNotEqualTo(name2);
	}

	private static String normalizeEol(final String s)
	{
		return s.replace("\r\n", "\n");
	}
}
