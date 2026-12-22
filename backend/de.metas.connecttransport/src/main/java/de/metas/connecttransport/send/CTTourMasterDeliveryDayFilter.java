package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ListMultimap;
import com.google.common.collect.MultimapBuilder;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourVersionId;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Delivery weekdays and run type of delivery addresses from the tour master: the customer tours ({@code M_Tour} with a {@code TourType}),
 * their versions ({@code M_TourVersion}: weekdays, frequency, {@code ValidFrom}) and the addresses on them ({@code M_TourVersionLine}).
 * Only active tours, versions and lines count, and not the two Connect-Transport run tours ({@link CTTourInstanceRepository#getRunTourId}); per tour, the version valid on the tour day (the latest {@code ValidFrom} not after it).
 * No {@code M_DeliveryDay} is needed (the process "Liefertage generieren" need not run).
 */
@Component
@RequiredArgsConstructor
public class CTTourMasterDeliveryDayFilter
{
	@NonNull private final CTMasterDataLoader masterDataLoader;
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

	/**
	 * Loads the tour master of the given addresses with one query per table.
	 *
	 * @return the tours of each address on the tour day; an address on no tour is missing
	 */
	public ImmutableMap<BPartnerLocationId, CTAddressTours> getAddressTours(@NonNull final Collection<BPartnerLocationId> locationIds, @NonNull final LocalDate tourDay)
	{
		final Map<Integer, BPartnerLocationId> locationIdsByRepoId = new HashMap<>();
		locationIds.forEach(locationId -> locationIdsByRepoId.put(locationId.getRepoId(), locationId));
		if (locationIdsByRepoId.isEmpty())
		{
			return ImmutableMap.of();
		}

		final List<I_M_TourVersionLine> lines = masterDataLoader.getActiveTourVersionLinesByLocationIds(locationIdsByRepoId.values());
		final List<I_M_TourVersion> linesVersions = masterDataLoader.getActiveTourVersionsByIds(
				lines.stream().map(line -> TourVersionId.ofRepoId(line.getM_TourVersion_ID())).collect(ImmutableSet.toImmutableSet()));
		final ImmutableSet<TourId> tourIds = linesVersions.stream().map(version -> TourId.ofRepoId(version.getM_Tour_ID())).collect(ImmutableSet.toImmutableSet());

		// the run tours (sysconfig RunTourId) carry the runs' tour instances; they are no customer tours, whatever their versions
		final ImmutableSet<TourId> runTourIds = Arrays.stream(CTTourType.values())
				.map(tourInstanceRepository::getRunTourId)
				.filter(Optional::isPresent)
				.map(Optional::get)
				.collect(ImmutableSet.toImmutableSet());

		final Map<TourId, CTTourType> tourTypes = new HashMap<>();
		for (final I_M_Tour tour : masterDataLoader.getActiveToursByIds(tourIds))
		{
			if (runTourIds.contains(TourId.ofRepoId(tour.getM_Tour_ID())))
			{
				continue;
			}
			final String tourType = StringUtils.trimBlankToNull(tour.getTourType());
			if (tourType != null)
			{
				tourTypes.put(TourId.ofRepoId(tour.getM_Tour_ID()), CTTourType.ofCode(tourType));
			}
		}

		// per tour, the version valid on the tour day
		final Map<TourId, I_M_TourVersion> validVersions = new HashMap<>();
		for (final I_M_TourVersion version : masterDataLoader.getActiveTourVersionsByTourIds(tourTypes.keySet()))
		{
			final LocalDate validFrom = TimeUtil.asLocalDate(version.getValidFrom());
			if (validFrom == null || validFrom.isAfter(tourDay))
			{
				continue;
			}
			validVersions.merge(TourId.ofRepoId(version.getM_Tour_ID()), version, CTTourMasterDeliveryDayFilter::later);
		}
		final Map<Integer, I_M_TourVersion> validVersionsById = new HashMap<>();
		validVersions.values().forEach(version -> validVersionsById.put(version.getM_TourVersion_ID(), version));

		final ListMultimap<BPartnerLocationId, CTAddressTours.Tour> toursByLocation = MultimapBuilder.linkedHashKeys().arrayListValues().build();
		lines.stream()
				.sorted(Comparator.comparing(I_M_TourVersionLine::getM_TourVersionLine_ID))
				.forEach(line -> {
					final I_M_TourVersion version = validVersionsById.get(line.getM_TourVersion_ID());
					if (version == null)
					{
						return; // not the version valid on the tour day, or a tour without tour type
					}
					final TourId tourId = TourId.ofRepoId(version.getM_Tour_ID());
					toursByLocation.put(locationIdsByRepoId.get(line.getC_BPartner_Location_ID()), CTAddressTours.Tour.builder()
							.tourId(tourId)
							.tourType(Objects.requireNonNull(tourTypes.get(tourId)))
							.everyWeek(isEveryWeek(version))
							.weekDays(extractWeekDays(version))
							.build());
				});

		final ImmutableMap.Builder<BPartnerLocationId, CTAddressTours> result = ImmutableMap.builder();
		toursByLocation.asMap().forEach((locationId, tours) -> result.put(locationId, new CTAddressTours(ImmutableList.copyOf(tours))));
		return result.build();
	}

	private static I_M_TourVersion later(final I_M_TourVersion v1, final I_M_TourVersion v2)
	{
		final int cmp = TimeUtil.asLocalDate(v1.getValidFrom()).compareTo(TimeUtil.asLocalDate(v2.getValidFrom()));
		if (cmp != 0)
		{
			return cmp > 0 ? v1 : v2;
		}
		return v1.getM_TourVersion_ID() > v2.getM_TourVersion_ID() ? v1 : v2;
	}

	/** Same reading as standard tour planning ({@code TourDAO#extractFrequency}): {@code IsWeekly} means every week, else {@code EveryWeek}. */
	private static boolean isEveryWeek(final I_M_TourVersion version)
	{
		return version.isWeekly() || version.getEveryWeek() == 1;
	}

	private static ImmutableSet<DayOfWeek> extractWeekDays(final I_M_TourVersion version)
	{
		final Set<DayOfWeek> weekDays = EnumSet.noneOf(DayOfWeek.class);
		Optional.of(version).filter(I_M_TourVersion::isOnMonday).ifPresent(v -> weekDays.add(DayOfWeek.MONDAY));
		Optional.of(version).filter(I_M_TourVersion::isOnTuesday).ifPresent(v -> weekDays.add(DayOfWeek.TUESDAY));
		Optional.of(version).filter(I_M_TourVersion::isOnWednesday).ifPresent(v -> weekDays.add(DayOfWeek.WEDNESDAY));
		Optional.of(version).filter(I_M_TourVersion::isOnThursday).ifPresent(v -> weekDays.add(DayOfWeek.THURSDAY));
		Optional.of(version).filter(I_M_TourVersion::isOnFriday).ifPresent(v -> weekDays.add(DayOfWeek.FRIDAY));
		Optional.of(version).filter(I_M_TourVersion::isOnSaturday).ifPresent(v -> weekDays.add(DayOfWeek.SATURDAY));
		Optional.of(version).filter(I_M_TourVersion::isOnSunday).ifPresent(v -> weekDays.add(DayOfWeek.SUNDAY));
		return ImmutableSet.copyOf(weekDays);
	}
}
