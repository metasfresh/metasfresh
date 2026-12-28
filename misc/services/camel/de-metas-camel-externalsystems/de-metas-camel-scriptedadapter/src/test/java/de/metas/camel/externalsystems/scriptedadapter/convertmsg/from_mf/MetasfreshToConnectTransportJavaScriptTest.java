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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Connect-Transport CSV v2.0 export: JSON of {@code CT_Send_OutboundJSON} (one object per stop) to the pipe-separated CSV.
 */
class MetasfreshToConnectTransportJavaScriptTest
{
	private static final String REQUEST = "connecttransport/ct_export_request.json";
	private static final String EXPECTED = "connecttransport/ct_export_expected.csv";
	private static final String REQUEST_BLANK_ADDRESS_PARTS = "connecttransport/ct_export_request_blank_address_parts.json";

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

		final int headerFieldCount = splitFields(lines[0]).size();
		assertThat(headerFieldCount).isEqualTo(48);
		for (int i = 1; i < lines.length; i++)
		{
			assertThat(splitFields(lines[i])).as("field count of row %d", i).hasSize(headerFieldCount);
		}
	}

	@Test
	void givenAddressParts_whenExecuteScript_thenOneStringIsStreetPostcodeCityCountryWithoutCommaAndEmptyPartIsLeftOut() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript(REQUEST)).split("\n");
		final List<String> header = splitFields(lines[0]);
		final int aOneString = header.indexOf("A_ADDRESS_ONE_STRING");
		final int zOneString = header.indexOf("Z_ADDRESS_ONE_STRING");

		// delivery row: depot side and customer side
		assertThat(splitFields(lines[1]).get(aOneString)).isEqualTo("Musterstrasse 1 12345 Musterstadt DE");
		assertThat(splitFields(lines[1]).get(zOneString)).isEqualTo("Beispielweg 5 54321 Beispieldorf DE");
		// delivery row without customer city: no double space
		assertThat(splitFields(lines[6]).get(zOneString)).isEqualTo("Bergstrasse 3 6020 AT");
		// pickup row: sides swapped
		assertThat(splitFields(lines[7]).get(aOneString)).isEqualTo("Retourweg 9 22222 Retourstadt DE");
		assertThat(splitFields(lines[7]).get(zOneString)).isEqualTo("Musterstrasse 1 12345 Musterstadt DE");
	}

	@Test
	void givenWhitespaceOnlyAndNullAddressParts_whenExecuteScript_thenOneStringHasNoDoubleSpace() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript(REQUEST_BLANK_ADDRESS_PARTS)).split("\n");
		final List<String> header = splitFields(lines[0]);

		// depot city " " and customer postcode "  " are whitespace-only, customer city is null: all left out
		assertThat(splitFields(lines[1]).get(header.indexOf("A_ADDRESS_ONE_STRING"))).isEqualTo("Musterstrasse 1 12345 DE");
		assertThat(splitFields(lines[1]).get(header.indexOf("Z_ADDRESS_ONE_STRING"))).isEqualTo("Talweg 4 AT");
	}

	@Test
	void givenRowWithQuotedSeparator_whenSplitFields_thenQuotedSeparatorIsNotCounted()
	{
		assertThat(splitFields("a|\"x \"\"q\"\" | y\"|c")).containsExactly("a", "\"x \"\"q\"\" | y\"", "c");
		assertThat(splitFields("a||")).hasSize(3);
		assertThat(splitFields("a|b")).hasSize(2); // a row with a missing field is detected
	}

	@Test
	void givenPriceFlagAndOptionalKommission_thenItemDescriptionFollowsPriceAndKommissionRules() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript(REQUEST)).split("\n");
		assertThat(lines[2]).contains("| - 49,00 €  |".substring(1)); // price row without text
		assertThat(lines[1]).contains(" - 56,38 €   (Kommission: Muster)|"); // price + text
		assertThat(lines[5]).contains(" - 215/60R16 95V TOUR   (Kommission: Muster)|"); // text without price, no price flag
	}

	@Test
	void givenItemWithoutBrand_whenExecuteScript_thenBrandSegmentIsOmitted() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_no_brand.json")).split("\n");
		assertThat(lines).hasSize(2); // header + 1 row
		assertThat(lines[1]).contains("|1x SENSOR TPMS|"); // order description: no brand, no double space
		assertThat(lines[1]).contains("|/ 7000009 / 1x 90000009 - SENSOR TPMS  |"); // item description: no brand segment
	}

	@Test
	void placeIdWithoutPostal_isCustomerNoOnly() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_no_postal.json")).split("\n");
		assertThat(lines).hasSize(2); // header + 1 row: a stop without postcode is sent
		final List<String> header = splitFields(lines[0]);

		final String zPlaceId = splitFields(lines[1]).get(header.indexOf("Z_PLACE_ID"));
		assertThat(zPlaceId).isEqualTo("10009");
		assertThat(zPlaceId).doesNotContain("undefined").doesNotContain("null");
	}

	@Test
	void placeIdWithoutPostal_pickup_isCustomerNoOnly() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_no_postal_pickup.json")).split("\n");
		assertThat(lines).hasSize(2); // header + 1 row
		final List<String> header = splitFields(lines[0]);

		final String aPlaceId = splitFields(lines[1]).get(header.indexOf("A_PLACE_ID"));
		assertThat(aPlaceId).isEqualTo("10009");
		assertThat(aPlaceId).doesNotContain("undefined").doesNotContain("null");
	}

	/** The depot side of a pickup is keyed by the customer number and the depot's postcode: a depot without postcode gives the customer number alone */
	@Test
	void placeIdOfTheDepotWithoutPostal_pickup_isCustomerNoOnly() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_no_depot_postal_pickup.json")).split("\n");
		assertThat(lines).hasSize(2); // header + 1 row
		final List<String> header = splitFields(lines[0]);

		assertThat(splitFields(lines[1]).get(header.indexOf("A_PLACE_ID"))).isEqualTo("10009-54321");
		assertThat(splitFields(lines[1]).get(header.indexOf("Z_PLACE_ID"))).isEqualTo("10009");
	}

	@Test
	void givenOrderReference_whenExecuteScript_thenItemDescriptionStartsWithIt_andOrderErpRefKeepsTheOrderNos() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_order_reference.json")).split("\n");
		assertThat(lines).hasSize(3); // header + 2 rows
		final List<String> header = splitFields(lines[0]);
		final int itemDescription = header.indexOf("ITEM_DESCRIPTION");
		final int aOrderErpRef = header.indexOf("A_ORDER_ERP_REF");

		// the customer's order reference of the order
		assertThat(splitFields(lines[1]).get(itemDescription)).isEqualTo("/ PO-4711 / 2x 90000010 - 205/55R16 91H SUMMER  ");
		// an order without one: the order number (sent as its order reference)
		assertThat(splitFields(lines[2]).get(itemDescription)).isEqualTo("/ 7000011 / 1x 90000011 - 225/45R17 94W WINTER  ");
		assertThat(splitFields(lines[1]).get(aOrderErpRef)).isEqualTo("7000010/7000011-10010-");
	}

	/** A return pickup has no shipment schedule: its item is keyed by the pickup ({@code R<id>}), the order reference by its pickup numbers */
	@Test
	void pickupItem_erpRefStartsWithR_orderRefR() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_return_pickup.json")).split("\n");
		assertThat(lines).hasSize(3); // header + 2 rows
		final List<String> header = splitFields(lines[0]);
		final List<String> first = splitFields(lines[1]);
		final List<String> second = splitFields(lines[2]);

		assertThat(first.get(header.indexOf("ITEM_ERP_REF"))).isEqualTo("R4711-10009-90000010-28.12.2026");
		assertThat(second.get(header.indexOf("ITEM_ERP_REF"))).isEqualTo("R4712-10009-90000011-28.12.2026");
		assertThat(first.get(header.indexOf("A_ORDER_ERP_REF"))).isEqualTo("R4711/R4712-10009-");
		assertThat(first.get(header.indexOf("Z_ORDER_ERP_REF"))).isEqualTo("R4711/R4712-10009-");
		assertThat(first.get(header.indexOf("ITEM_DESCRIPTION"))).startsWith("/ R4711 / 2x 90000010");
		assertThat(String.join("|", first)).doesNotContain("undefined").doesNotContain("null");
	}

	@Test
	void givenCoordinates_whenExecuteScript_thenWrittenWithDecimalCommaAndFullPrecision_emptyStaysEmpty() throws IOException
	{
		final String[] lines = normalizeEol(helper.executeScript("connecttransport/ct_export_request_coordinates.json")).split("\n");
		assertThat(lines).hasSize(4); // header + 3 rows
		final List<String> header = splitFields(lines[0]);
		final int aLat = header.indexOf("A_ADDRESS_LATITUDE");
		final int zLat = header.indexOf("Z_ADDRESS_LATITUDE");
		final int aLon = header.indexOf("A_ADDRESS_LONGITUDE");
		final int zLon = header.indexOf("Z_ADDRESS_LONGITUDE");

		// delivery: customer coordinates on the Z side, not rounded
		assertThat(splitFields(lines[1]).get(zLat)).isEqualTo("47,9659967308322");
		assertThat(splitFields(lines[1]).get(zLon)).isEqualTo("7,82119543210987");
		assertThat(splitFields(lines[1]).get(aLat)).isEmpty();
		assertThat(splitFields(lines[1]).get(aLon)).isEmpty();
		// pickup: customer coordinates on the A side
		assertThat(splitFields(lines[2]).get(aLat)).isEqualTo("48,5");
		assertThat(splitFields(lines[2]).get(aLon)).isEqualTo("-0,123456789");
		assertThat(splitFields(lines[2]).get(zLat)).isEmpty();
		// a location without coordinates stays empty (not 0)
		assertThat(splitFields(lines[3]).get(zLat)).isEmpty();
		assertThat(splitFields(lines[3]).get(zLon)).isEmpty();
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

	/** Splits one CSV row on {@code |}, ignoring separators inside double-quoted fields ({@code ""} is an escaped quote). */
	private static List<String> splitFields(final String row)
	{
		final List<String> fields = new ArrayList<>();
		final StringBuilder current = new StringBuilder();
		boolean inQuotes = false;
		for (final char c : row.toCharArray())
		{
			if (c == '"')
			{
				inQuotes = !inQuotes; // "" toggles twice, net unchanged
			}
			if (c == '|' && !inQuotes)
			{
				fields.add(current.toString());
				current.setLength(0);
			}
			else
			{
				current.append(c);
			}
		}
		fields.add(current.toString());
		return fields;
	}

	private static String normalizeEol(final String s)
	{
		return s.replace("\r\n", "\n");
	}
}
