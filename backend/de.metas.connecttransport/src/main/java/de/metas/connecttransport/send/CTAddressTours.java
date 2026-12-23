package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.tourplanning.model.TourId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.time.DayOfWeek;

/**
 * The customer tours a delivery address is on, on one tour day: the tours ({@code M_Tour} with a {@code TourType}) whose version valid on
 * that day ({@code M_TourVersion}, the latest {@code ValidFrom} not after the day) has the address as a line ({@code M_TourVersionLine}).
 */
@Value
public class CTAddressTours
{
	public static final CTAddressTours NONE = new CTAddressTours(ImmutableList.of());

	@NonNull ImmutableList<Tour> tours;

	@Value
	@Builder
	public static class Tour
	{
		@NonNull TourId tourId;
		@NonNull CTTourType tourType;
		/** {@code true} if the version runs every week ({@code IsWeekly}, or {@code EveryWeek = 1}), the only frequency Connect-Transport sends */
		boolean everyWeek;
		@NonNull ImmutableSet<DayOfWeek> weekDays;
	}

	/** @return the tour types of the tours the address is on; the run type of an order without own {@code TourType} if there is exactly one */
	public ImmutableSet<CTTourType> getTourTypes()
	{
		return tours.stream().map(Tour::getTourType).collect(ImmutableSet.toImmutableSet());
	}

	/**
	 * Unlike standard tour planning, where a weekly version without weekdays runs every day, such a version runs on no day here: a tour
	 * without weekdays holds its orders back. The holiday flags ({@code IsCancelDeliveryDay}, {@code IsMoveDeliveryDay}) are not considered.
	 */
	public CTTourDayDecision decide(@NonNull final CTTourType tourType, @NonNull final DayOfWeek weekDay)
	{
		final ImmutableList<Tour> toursOfType = tours.stream()
				.filter(tour -> tour.getTourType() == tourType)
				.collect(ImmutableList.toImmutableList());
		if (toursOfType.isEmpty())
		{
			return CTTourDayDecision.NO_TOUR_OF_TYPE;
		}
		if (toursOfType.stream().anyMatch(tour -> tour.isEveryWeek() && tour.getWeekDays().contains(weekDay)))
		{
			return CTTourDayDecision.SCHEDULED;
		}
		return toursOfType.stream().anyMatch(tour -> !tour.isEveryWeek())
				? CTTourDayDecision.UNSUPPORTED_FREQUENCY
				: CTTourDayDecision.NOT_TODAY;
	}
}
