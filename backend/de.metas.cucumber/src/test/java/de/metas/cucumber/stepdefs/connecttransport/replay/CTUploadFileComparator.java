package de.metas.cucumber.stepdefs.connecttransport.replay;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.json.JsonCTStopItem;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser.CTUploadFile;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser.Item;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser.Row;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Compares the stops that a final send hands to the Connect-Transport export (the outbound JSON, which the export script turns into the
 * CT file) with a reference CT upload file, per stop (tour x depot x delivery address x direction).
 * <p>
 * The allowed differences are not compared, or are normalised before comparing:
 * <ul>
 * <li>separator, encoding, number formatting (reference decimals are parsed; integer weights equal their two-decimal form);</li>
 * <li>{@code SKILLS} (sent empty), {@code ORDER_KEY} and {@code A_/Z_ORDER_ERP_REF} / {@code ITEM_ERP_REF} (new formats, the leading tour number is gone);</li>
 * <li>the order number in {@code ITEM_DESCRIPTION} (the rebuilt orders have their own numbers);</li>
 * <li>placeholder values of the anonymised reference file (names, addresses, one-strings, {@code Kundenvermerk <n>}) and {@code Z_EMAIL};</li>
 * <li>the depot coordinates {@code A_ADDRESS_LATITUDE/LONGITUDE} (sent empty);</li>
 * <li>the depot split of one reference key: {@code ORDER_WEIGHT} / {@code ORDER_SPACE} of an old key that spans several depots are compared
 * as the sum of the new per-depot stops of the same tour and address;</li>
 * <li>the {@code ORDER_WEIGHT} cap of 1000 kg is modelled (the reference file is capped, too) and the unit weights of the file are rounded: the sum may differ by 0,005 kg per unit;</li>
 * <li>the reference file's pickup rows, when the replay data was built {@code without pickups} (the caller removes them).</li>
 * </ul>
 */
public final class CTUploadFileComparator
{
	/**
	 * the old system sums the exact unit weights, but the reference file shows each unit weight rounded to two decimals, so the weight of a rebuilt
	 * stop can differ from the file's {@code ORDER_WEIGHT} by at most this much per unit
	 */
	private static final BigDecimal UNIT_WEIGHT_ROUNDING = new BigDecimal("0.005");
	/** the stop's own weight is computed from the same (rounded) unit weights: only the scale of the sum may differ */
	private static final BigDecimal WEIGHT_TOLERANCE = new BigDecimal("0.001");
	private static final BigDecimal UNIT_WEIGHT_TOLERANCE = new BigDecimal("0.005");
	private static final BigDecimal COORDINATE_TOLERANCE = new BigDecimal("0.0000005");
	/** {@code ORDER_WEIGHT} is capped per stop at this many kg ({@code CTStopBuilder.MAX_WEIGHT_KG}); the reference file's weights are capped, too */
	private static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("1000");

	/** columns that are empty in every row of a delivery in the reference file, and that the final send does not fill either */
	private static final ImmutableSet<String> ALWAYS_EMPTY_COLUMNS = ImmutableSet.of(
			"A_ADDRESS_ADDITIONAL", "Z_ADDRESS_ADDITIONAL",
			"A_PHONE", "Z_PHONE", "A_EMAIL",
			"A_ORDER_REMARK",
			"Z_ORDER_TIME_EARLIEST", "Z_ORDER_TIME_LATEST",
			"A_ORDER_SERVICE_TIME", "Z_ORDER_SERVICE_TIME",
			"A_ADDRESS_LATITUDE", "A_ADDRESS_LONGITUDE");

	private static final ImmutableSet<String> PLACEHOLDERS = ImmutableSet.of(
			"Sendername", "Liefername",
			"Senderstraße", "Empfängerstraße",
			"Sender PLZ", "Empfänger PLZ",
			"Sender Stadt", "Empfänger Stadt",
			"Sender Adresse", "Empfänger Adresses",
			"Empfänger E-Mail");
	private static final Pattern NUMBERED_PLACEHOLDER = Pattern.compile("Kundenvermerk \\d+");

	private CTUploadFileComparator() {}

	/**
	 * @param reference the reference file; its pickup rows must already be removed (a remaining pickup row is an error: pickups are not replayed yet)
	 * @param produced  the stops of the final send(s)
	 * @return one message per difference, empty if the produced stops match the reference
	 */
	public static List<String> compare(
			@NonNull final CTUploadFile reference,
			@NonNull final List<JsonCTStop> produced,
			final int expectedStopCount)
	{
		if (reference.hasPickups())
		{
			throw new AdempiereException("pickup rows are not compared here; use the 'without pickups' variant");
		}

		final List<String> diffs = new ArrayList<>();

		final Map<String, List<Row>> referenceStops = groupReference(reference);
		final Map<String, JsonCTStop> producedStops = groupProduced(produced, diffs);

		if (producedStops.size() != expectedStopCount)
		{
			diffs.add("stop count: expected " + expectedStopCount + " but the final send has " + producedStops.size() + " stops " + producedStops.keySet());
		}
		if (referenceStops.size() != expectedStopCount)
		{
			diffs.add("stop count: expected " + expectedStopCount + " but the reference file has " + referenceStops.size() + " stops " + referenceStops.keySet());
		}

		final Set<String> allKeys = new LinkedHashSet<>(referenceStops.keySet());
		allKeys.addAll(producedStops.keySet());
		for (final String key : allKeys)
		{
			final List<Row> rows = referenceStops.get(key);
			final JsonCTStop stop = producedStops.get(key);
			if (rows == null)
			{
				diffs.add(key + ": stop is in the final send but not in the reference file");
			}
			else if (stop == null)
			{
				diffs.add(key + ": stop is in the reference file but not in the final send");
			}
			else
			{
				compareStop(key, rows, stop, diffs);
			}
		}

		compareWeightAndSpacePerAddress(referenceStops, producedStops, diffs);
		return diffs;
	}

	// ------------------------------------------------------------------------------------------------------------
	// grouping

	private static Map<String, List<Row>> groupReference(final CTUploadFile reference)
	{
		final Map<String, List<Row>> result = new LinkedHashMap<>();
		for (final Row row : reference.getRows())
		{
			final String key = stopKey(row.getTrimmed("TOUR_NAME"), row.getTrimmed("A_PLACE_ID"), row.getTrimmed("Z_PLACE_ID"));
			result.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
		}
		return result;
	}

	private static Map<String, JsonCTStop> groupProduced(final List<JsonCTStop> produced, final List<String> diffs)
	{
		final Map<String, JsonCTStop> result = new LinkedHashMap<>();
		for (final JsonCTStop stop : produced)
		{
			if (!"D".equals(stop.getDirection()))
			{
				diffs.add(stop.getStopKey().getAsString() + ": produced stop has direction " + stop.getDirection() + " but only deliveries are replayed");
			}
			final String key = stopKey(tourName(stop), stop.getDepotPlaceId(), addressPlaceId(stop));
			if (result.put(key, stop) != null)
			{
				diffs.add(key + ": the final sends have more than one stop for this tour, depot and address");
			}
		}
		return result;
	}

	private static String stopKey(final String tourName, @Nullable final String depotPlaceId, final String addressPlaceId)
	{
		return "stop[" + tourName + ", depot " + depotPlaceId + ", address " + addressPlaceId + ", D]";
	}

	/** {@code yyyy_MM_dd_Nachttour|Tagtour} of the run date, like the export script */
	private static String tourName(final JsonCTStop stop)
	{
		return stop.getRunDate().replace('-', '_') + "_" + ("N".equals(stop.getTourType()) ? "Nachttour" : "Tagtour");
	}

	/** {@code <customer no>-<postcode>}, like the export script's Z_PLACE_ID */
	private static String addressPlaceId(final JsonCTStop stop)
	{
		return stop.getCustomerNo() + "-" + stop.getPostal();
	}

	// ------------------------------------------------------------------------------------------------------------
	// per stop

	private static void compareStop(final String key, final List<Row> rows, final JsonCTStop stop, final List<String> diffs)
	{
		final Row first = rows.get(0);

		// return codes: deliveries have A 300, Z empty
		for (final Row row : rows)
		{
			if (!"300".equals(row.getTrimmed("A_ITEM_RETURNCODE")) || !row.getTrimmed("Z_ITEM_RETURNCODE").isEmpty())
			{
				diffs.add(key + ": reference row " + row.getLineNo() + " is not a delivery (A_ITEM_RETURNCODE " + row.getTrimmed("A_ITEM_RETURNCODE") + ", Z_ITEM_RETURNCODE " + row.getTrimmed("Z_ITEM_RETURNCODE") + ")");
			}
		}

		// the always-empty columns: empty in the reference (so the final send, which has no field for them, matches)
		for (final Row row : rows)
		{
			for (final String column : ALWAYS_EMPTY_COLUMNS)
			{
				// the depot coordinates of the one key that has them are an allowed difference
				if (!column.startsWith("A_ADDRESS_L") && !row.getTrimmed(column).isEmpty())
				{
					diffs.add(key + ": reference row " + row.getLineNo() + " has " + column + " '" + row.getTrimmed(column) + "' but the final send sends it empty");
				}
			}
		}

		// names and second address lines (the reference's placeholders are not compared); the address additions are empty in the reference
		compareText(key, "A_NAME", first.getTrimmed("A_NAME"), stop.getDepotName(), diffs);
		compareText(key, "Z_NAME", first.getTrimmed("Z_NAME"), stop.getCustomerName(), diffs);
		compareText(key, "A_ADDRESS_ADDITIONAL", first.getTrimmed("A_ADDRESS_ADDITIONAL"), stop.getDepotAddress2(), diffs);
		compareText(key, "Z_ADDRESS_ADDITIONAL", first.getTrimmed("Z_ADDRESS_ADDITIONAL"), stop.getAddress2(), diffs);

		// ORDER_WEIGHT of the stop: the capped sum of its lines' weights
		BigDecimal linesWeight = BigDecimal.ZERO;
		for (final JsonCTStopItem item : stop.getItems())
		{
			linesWeight = linesWeight.add(item.getQty().multiply(item.getUnitGrossWeightKg()));
		}
		compareNumber(key, "ORDER_WEIGHT (capped sum of the lines)", linesWeight.min(MAX_WEIGHT_KG), stop.getWeightKg(), WEIGHT_TOLERANCE, diffs);

		// depot (A) and delivery address (Z)
		compareText(key, "A_ADDRESS_STREET", first.getTrimmed("A_ADDRESS_STREET"), stop.getDepotAddress1(), diffs);
		compareText(key, "A_ADDRESS_POSTCODE", first.getTrimmed("A_ADDRESS_POSTCODE"), stop.getDepotPostal(), diffs);
		compareText(key, "A_ADDRESS_CITY", first.getTrimmed("A_ADDRESS_CITY"), stop.getDepotCity(), diffs);
		compareText(key, "A_ADDRESS_COUNTRYCODE", first.getTrimmed("A_ADDRESS_COUNTRYCODE"), stop.getDepotCountryCode(), diffs);
		compareText(key, "Z_ADDRESS_STREET", first.getTrimmed("Z_ADDRESS_STREET"), stop.getAddress1(), diffs);
		compareText(key, "Z_ADDRESS_POSTCODE", first.getTrimmed("Z_ADDRESS_POSTCODE"), stop.getPostal(), diffs);
		compareText(key, "Z_ADDRESS_CITY", first.getTrimmed("Z_ADDRESS_CITY"), stop.getCity(), diffs);
		compareText(key, "Z_ADDRESS_COUNTRYCODE", first.getTrimmed("Z_ADDRESS_COUNTRYCODE"), stop.getCountryCode(), diffs);
		compareText(key, "Z_ORDER_REMARK", first.getTrimmed("Z_ORDER_REMARK"), stop.getDeliveryInfo(), diffs);
		compareText(key, "Z_ASG", first.getTrimmed("Z_ASG"), stop.getDropOffPermission(), diffs);

		// coordinates of the delivery address; the depot coordinates are an allowed difference
		compareCoordinate(key, "Z_ADDRESS_LATITUDE", first.getDecimal("Z_ADDRESS_LATITUDE"), stop.getLatitude(), diffs);
		compareCoordinate(key, "Z_ADDRESS_LONGITUDE", first.getDecimal("Z_ADDRESS_LONGITUDE"), stop.getLongitude(), diffs);

		// depot time window
		compareText(key, "A_ORDER_TIME_EARLIEST", first.getTrimmed("A_ORDER_TIME_EARLIEST"), stop.getDepotTimeEarliest(), diffs);
		compareText(key, "A_ORDER_TIME_LATEST", first.getTrimmed("A_ORDER_TIME_LATEST"), stop.getDepotTimeLatest(), diffs);

		compareItems(key, rows, stop, diffs);
	}

	private static void compareItems(final String key, final List<Row> rows, final JsonCTStop stop, final List<String> diffs)
	{
		final List<Row> referenceRows = new ArrayList<>(rows);
		referenceRows.sort(Comparator.comparing((Row row) -> row.getItem().getProductNo()).thenComparing(row -> row.getItem().getQty()));
		final List<JsonCTStopItem> producedItems = new ArrayList<>(stop.getItems());
		producedItems.sort(Comparator.comparing(JsonCTStopItem::getProductNo).thenComparing(JsonCTStopItem::getQty));

		if (referenceRows.size() != producedItems.size())
		{
			diffs.add(key + ": item rows: reference has " + referenceRows.size() + " " + describeReferenceItems(referenceRows)
					+ " but the final send has " + producedItems.size() + " " + describeProducedItems(producedItems));
			return;
		}

		for (int i = 0; i < referenceRows.size(); i++)
		{
			final Row row = referenceRows.get(i);
			final Item item = row.getItem();
			final JsonCTStopItem producedItem = producedItems.get(i);
			final String what = key + " item " + item.getProductNo();

			compareText(what, "product no", item.getProductNo(), producedItem.getProductNo(), diffs);
			compareNumber(what, "qty (ITEM_DESCRIPTION)", item.getQty(), producedItem.getQty(), BigDecimal.ZERO, diffs);
			compareText(what, "product name (ITEM_DESCRIPTION)", item.getName(), producedItem.getProductName(), diffs);
			compareText(what, "brand (ITEM_DESCRIPTION)", item.getBrand(), producedItem.getBrand(), diffs);
			compareText(what, "ITEM_BARCODE", row.getTrimmed("ITEM_BARCODE"), producedItem.getGtin(), diffs);
			compareNumber(what, "ITEM_WEIGHT", row.getDecimal("ITEM_WEIGHT"), producedItem.getUnitGrossWeightKg(), UNIT_WEIGHT_TOLERANCE, diffs);
			compareNumber(what, "ITEM_SPACE", row.getDecimal("ITEM_SPACE"), producedItem.getSpaceQty(), BigDecimal.ZERO, diffs);
			compareText(what, "Kommission (ITEM_DESCRIPTION)", item.getCommissionText(), producedItem.getEndCustomerReference(), diffs);

			// the price is printed only for price customers: reference with price <=> flag set and same net price
			if (item.getPrice() != null)
			{
				if (!stop.isShipmentPricePrinted())
				{
					diffs.add(what + ": ITEM_DESCRIPTION of the reference has the price " + item.getPrice() + " but the customer is not flagged to print it");
				}
				else
				{
					compareNumber(what, "price (ITEM_DESCRIPTION)", item.getPrice(), producedItem.getPriceActual(), BigDecimal.ZERO, diffs);
				}
			}
			else if (stop.isShipmentPricePrinted())
			{
				diffs.add(what + ": ITEM_DESCRIPTION of the reference has no price but the customer is flagged to print it");
			}
		}
	}

	private static String describeReferenceItems(final List<Row> rows)
	{
		final List<String> parts = new ArrayList<>();
		for (final Row row : rows)
		{
			parts.add(row.getItem().getQty().stripTrailingZeros().toPlainString() + "x " + row.getItem().getProductNo());
		}
		return parts.toString();
	}

	private static String describeProducedItems(final List<JsonCTStopItem> items)
	{
		final List<String> parts = new ArrayList<>();
		for (final JsonCTStopItem item : items)
		{
			parts.add(item.getQty().stripTrailingZeros().toPlainString() + "x " + item.getProductNo());
		}
		return parts.toString();
	}

	// ------------------------------------------------------------------------------------------------------------
	// ORDER_WEIGHT / ORDER_SPACE: per tour and address, summed over the depots

	private static void compareWeightAndSpacePerAddress(
			final Map<String, List<Row>> referenceStops,
			final Map<String, JsonCTStop> producedStops,
			final List<String> diffs)
	{
		final Map<String, BigDecimal> referenceWeight = new LinkedHashMap<>();
		final Map<String, BigDecimal> referenceSpace = new LinkedHashMap<>();
		final Map<String, BigDecimal> referenceQty = new LinkedHashMap<>();
		final Map<String, Set<String>> seenOldKeys = new LinkedHashMap<>();
		for (final List<Row> rows : referenceStops.values())
		{
			for (final Row row : rows)
			{
				final String addressKey = addressKey(row.getTrimmed("TOUR_NAME"), row.getTrimmed("Z_PLACE_ID"));
				referenceQty.merge(addressKey, row.getItem().getQty(), BigDecimal::add);
				// ORDER_WEIGHT / ORDER_SPACE repeat on every row of the old key: count each old key once
				if (seenOldKeys.computeIfAbsent(addressKey, k -> new LinkedHashSet<>()).add(row.getTrimmed("ORDER_KEY")))
				{
					referenceWeight.merge(addressKey, orZero(row.getDecimal("ORDER_WEIGHT")), BigDecimal::add);
					referenceSpace.merge(addressKey, orZero(row.getDecimal("ORDER_SPACE")), BigDecimal::add);
				}
			}
		}

		final Map<String, BigDecimal> producedWeight = new LinkedHashMap<>();
		final Map<String, BigDecimal> producedSpace = new LinkedHashMap<>();
		final Map<String, List<String>> producedStopsOfAddress = new LinkedHashMap<>();
		for (final Map.Entry<String, JsonCTStop> entry : producedStops.entrySet())
		{
			final JsonCTStop stop = entry.getValue();
			final String addressKey = addressKey(tourName(stop), addressPlaceId(stop));
			producedWeight.merge(addressKey, stop.getWeightKg(), BigDecimal::add);
			producedSpace.merge(addressKey, stop.getSpace(), BigDecimal::add);
			producedStopsOfAddress.computeIfAbsent(addressKey, k -> new ArrayList<>()).add(entry.getKey());
		}

		for (final String addressKey : referenceWeight.keySet())
		{
			if (!producedWeight.containsKey(addressKey))
			{
				continue; // reported as a missing stop
			}
			final String what = addressKey + " " + producedStopsOfAddress.get(addressKey);
			// the old key spans all depots and is capped once; the per-depot stops are capped each
			compareNumber(what, "ORDER_WEIGHT", referenceWeight.get(addressKey), producedWeight.get(addressKey).min(MAX_WEIGHT_KG),
					referenceQty.get(addressKey).multiply(UNIT_WEIGHT_ROUNDING), diffs);
			compareNumber(what, "ORDER_SPACE", referenceSpace.get(addressKey), producedSpace.get(addressKey), BigDecimal.ZERO, diffs);
		}
	}

	private static String addressKey(final String tourName, final String addressPlaceId)
	{
		return "address[" + tourName + ", " + addressPlaceId + "]";
	}

	private static BigDecimal orZero(@Nullable final BigDecimal value)
	{
		return value != null ? value : BigDecimal.ZERO;
	}

	// ------------------------------------------------------------------------------------------------------------
	// value comparison

	public static boolean isPlaceholder(final String referenceValue)
	{
		return PLACEHOLDERS.contains(referenceValue) || NUMBERED_PLACEHOLDER.matcher(referenceValue).matches();
	}

	private static void compareText(final String what, final String column, @Nullable final String referenceValue, @Nullable final String producedValue, final List<String> diffs)
	{
		final String expected = referenceValue != null ? referenceValue.trim() : "";
		if (isPlaceholder(expected))
		{
			return;
		}
		final String actual = producedValue != null ? producedValue.trim() : "";
		if (!expected.equals(actual))
		{
			diffs.add(what + ": " + column + " reference '" + expected + "' but final send '" + actual + "'");
		}
	}

	private static void compareNumber(final String what, final String column, @Nullable final BigDecimal expected, @Nullable final BigDecimal actual, final BigDecimal tolerance, final List<String> diffs)
	{
		if (expected == null || actual == null)
		{
			if (expected != actual)
			{
				diffs.add(what + ": " + column + " reference " + expected + " but final send " + actual);
			}
			return;
		}
		if (expected.subtract(actual).abs().compareTo(tolerance) > 0)
		{
			diffs.add(what + ": " + column + " reference " + expected.toPlainString() + " but final send " + actual.toPlainString());
		}
	}

	private static void compareCoordinate(final String what, final String column, @Nullable final BigDecimal expected, @Nullable final BigDecimal actual, final List<String> diffs)
	{
		compareNumber(what, column, expected, actual, COORDINATE_TOLERANCE, diffs);
	}
}
