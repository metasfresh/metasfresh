package de.metas.connecttransport.send;

import com.google.common.base.Splitter;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Groups open schedule lines and return pickups into Connect-Transport stops and computes key, weight and space (pickups count no space).
 */
@Component
public class CTStopBuilder
{
	public static final String SYSCONFIG_SpaceExcludedProductCategoryNames = "de.metas.connecttransport.SpaceExcludedProductCategoryNames";
	/** Upper bound of a stop's weight (kg) in the Connect-Transport upload file; a heavier stop is capped, not split. */
	public static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("1000");
	/** Upper bound of a stop's space (pieces) in the Connect-Transport upload file; a larger stop is capped, not split. */
	public static final BigDecimal MAX_SPACE = new BigDecimal("120");
	private static final Splitter COMMA_SPLITTER = Splitter.on(',').trimResults().omitEmptyStrings();

	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	public List<CTStop> build(@NonNull final List<CTScheduleLine> lines)
	{
		final ImmutableSet<String> excludedCategoryNames = getSpaceExcludedCategoryNames();

		final Map<GroupKey, List<CTScheduleLine>> groups = new LinkedHashMap<>();
		for (final CTScheduleLine line : lines)
		{
			groups.computeIfAbsent(GroupKey.of(line), k -> new ArrayList<>()).add(line);
		}

		final ImmutableList.Builder<CTStop> stops = ImmutableList.builder();
		for (final List<CTScheduleLine> groupLines : groups.values())
		{
			stops.add(toStop(groupLines, excludedCategoryNames));
		}
		return stops.build();
	}

	private static CTStop toStop(final List<CTScheduleLine> groupLines, final ImmutableSet<String> excludedCategoryNames)
	{
		final CTScheduleLine first = groupLines.get(0);

		BigDecimal weight = BigDecimal.ZERO;
		BigDecimal space = BigDecimal.ZERO;
		final ImmutableList.Builder<CTStopItem> items = ImmutableList.builder();
		for (final CTScheduleLine line : groupLines)
		{
			weight = weight.add(line.getQtyToDeliver().multiply(line.getUnitGrossWeightKg()));

			BigDecimal lineSpace = BigDecimal.ZERO;
			if (line.getDirection() == CTDirection.DELIVERY && !isExcluded(line, excludedCategoryNames))
			{
				lineSpace = line.getQtyToDeliver();
				space = space.add(lineSpace);
			}

			items.add(new CTStopItem(
					line.getItemRef(),
					line.getProductId(),
					line.getOrderNo(),
					line.getOrderReference(),
					line.getProductNo(),
					line.getProductName(),
					line.getQtyToDeliver(),
					line.getUnitGrossWeightKg(),
					lineSpace));
		}

		return new CTStop(
				keyOf(first),
				first.getRunDate(),
				first.getDeliveryDate(),
				first.getTourType(),
				first.getDirection(),
				first.getBpartnerLocationId(),
				first.getWarehouseId(),
				items.build(),
				weight.min(MAX_WEIGHT_KG),
				space.min(MAX_SPACE));
	}

	/** @return the key of the stop the line goes into: the lines of one stop share it */
	public static CTStopKey keyOf(@NonNull final CTScheduleLine line)
	{
		return CTStopKey.of(line.getRunDate(), line.getTourType(), line.getBpartnerLocationId(), line.getDirection(), line.getCtPlaceId());
	}

	private static boolean isExcluded(final CTScheduleLine line, final ImmutableSet<String> excludedCategoryNames)
	{
		final String categoryName = line.getProductCategoryName();
		return categoryName != null && excludedCategoryNames.contains(normalize(categoryName));
	}

	private ImmutableSet<String> getSpaceExcludedCategoryNames()
	{
		final String value = sysConfigBL.getValue(SYSCONFIG_SpaceExcludedProductCategoryNames, "");
		return COMMA_SPLITTER.splitToList(value).stream()
				.map(CTStopBuilder::normalize)
				.collect(ImmutableSet.toImmutableSet());
	}

	private static String normalize(final String name)
	{
		return name.trim().toLowerCase(Locale.ROOT);
	}

	@Value
	private static class GroupKey
	{
		String customerNo;
		BPartnerLocationId bpartnerLocationId;
		CTDirection direction;
		String ctPlaceId;
		CTTourType tourType;
		LocalDate runDate;

		static GroupKey of(final CTScheduleLine line)
		{
			return new GroupKey(line.getCustomerNo(), line.getBpartnerLocationId(), line.getDirection(), line.getCtPlaceId(), line.getTourType(), line.getRunDate());
		}
	}
}
