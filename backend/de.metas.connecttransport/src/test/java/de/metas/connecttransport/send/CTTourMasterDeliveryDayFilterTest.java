package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerLocationId;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;

import static de.metas.connecttransport.CTTourMasterTestHelper.VALID_SINCE_EVER;
import static de.metas.connecttransport.CTTourMasterTestHelper.line;
import static de.metas.connecttransport.CTTourMasterTestHelper.tour;
import static de.metas.connecttransport.CTTourMasterTestHelper.weeklyVersion;
import static de.metas.connecttransport.send.CTTourType.DAY;
import static de.metas.connecttransport.send.CTTourType.NIGHT;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Delivery weekdays from the tour master: a delivery address is sent in a run of a tour type on the weekdays of the tours of that type it is
 * on ({@code M_Tour.TourType}, {@code M_TourVersion} valid on the tour day, {@code M_TourVersionLine}).
 */
public class CTTourMasterDeliveryDayFilterTest
{
	private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);

	private CTTourMasterDeliveryDayFilter filter;
	private I_C_BPartner_Location location;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		filter = new CTTourMasterDeliveryDayFilter(CTMasterDataLoader.newInstanceForUnitTesting(), new CTTourInstanceRepository());
		location = location();
		assertThat(MONDAY.getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
	}

	@Test
	public void weekdayFlagSet_scheduled_otherwiseNotToday()
	{
		line(weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.SCHEDULED);
		assertThat(decide(NIGHT, MONDAY.plusDays(1))).isEqualTo(CTTourDayDecision.NOT_TODAY);
		assertThat(decide(DAY, MONDAY)).isEqualTo(CTTourDayDecision.NO_TOUR_OF_TYPE);
	}

	@Test
	public void weeklyVersionWithoutWeekdays_heldBackWithoutNotice()
	{
		line(weeklyVersion(tour(NIGHT), VALID_SINCE_EVER), location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.NOT_TODAY);
		assertThat(tourTypes(MONDAY)).containsExactly(NIGHT);
	}

	@Test
	public void newerVersionValidOnTheTourDay_wins_futureVersionIgnored()
	{
		final I_M_Tour tour = tour(NIGHT);
		line(weeklyVersion(tour, VALID_SINCE_EVER, DayOfWeek.TUESDAY), location);
		line(weeklyVersion(tour, MONDAY.minusDays(7), DayOfWeek.MONDAY), location);
		line(weeklyVersion(tour, MONDAY.plusDays(1), DayOfWeek.TUESDAY), location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.SCHEDULED);
		assertThat(decide(NIGHT, MONDAY.plusDays(8))).as("from Tuesday on the newest version applies").isEqualTo(CTTourDayDecision.SCHEDULED);
		assertThat(decide(NIGHT, MONDAY.plusDays(7))).as("Monday of the next week: newest version has Tuesday only").isEqualTo(CTTourDayDecision.NOT_TODAY);
	}

	@Test
	public void addressNotOnTheValidVersion_isOnNoTour()
	{
		final I_M_Tour tour = tour(NIGHT);
		line(weeklyVersion(tour, VALID_SINCE_EVER, DayOfWeek.MONDAY), location);
		weeklyVersion(tour, MONDAY.minusDays(7), DayOfWeek.MONDAY); // the address is not on the newer version

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.NO_TOUR_OF_TYPE);
		assertThat(tourTypes(MONDAY)).isEmpty();
	}

	@Test
	public void inactiveTourOrLine_ignored()
	{
		final I_M_Tour inactiveTour = tour(NIGHT);
		line(weeklyVersion(inactiveTour, VALID_SINCE_EVER, DayOfWeek.MONDAY), location);
		inactiveTour.setIsActive(false);
		saveRecord(inactiveTour);

		final I_M_TourVersionLine inactiveLine = line(weeklyVersion(tour(DAY), VALID_SINCE_EVER, DayOfWeek.MONDAY), location);
		inactiveLine.setIsActive(false);
		saveRecord(inactiveLine);

		assertThat(tourTypes(MONDAY)).isEmpty();
	}

	@Test
	public void tourWithoutTourType_ignored()
	{
		final I_M_Tour tour = tour(NIGHT);
		tour.setTourType(null);
		saveRecord(tour);
		line(weeklyVersion(tour, VALID_SINCE_EVER, DayOfWeek.MONDAY), location);

		assertThat(tourTypes(MONDAY)).isEmpty();
	}

	@Test
	public void everyOtherWeek_heldBackAndReported()
	{
		final I_M_TourVersion version = weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY);
		version.setIsWeekly(false);
		version.setEveryWeek(2);
		saveRecord(version);
		line(version, location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.UNSUPPORTED_FREQUENCY);
	}

	@Test
	public void everyWeekWithoutWeeklyFlag_isEveryWeek()
	{
		final I_M_TourVersion version = weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY);
		version.setIsWeekly(false);
		version.setEveryWeek(1);
		saveRecord(version);
		line(version, location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.SCHEDULED);
	}

	@Test
	public void monthlyOrNoFrequency_heldBackAndReported()
	{
		final I_M_TourVersion monthly = weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY);
		monthly.setIsWeekly(false);
		monthly.setIsMonthly(true);
		monthly.setMonthDay(23);
		saveRecord(monthly);
		line(monthly, location);

		final I_C_BPartner_Location other = location();
		final I_M_TourVersion noFrequency = weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY);
		noFrequency.setIsWeekly(false);
		saveRecord(noFrequency);
		line(noFrequency, other);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.UNSUPPORTED_FREQUENCY);
		assertThat(filter.getAddressTours(ids(other), MONDAY).get(id(other)).decide(NIGHT, DayOfWeek.MONDAY)).isEqualTo(CTTourDayDecision.UNSUPPORTED_FREQUENCY);
	}

	@Test
	public void holidayFlags_ignored()
	{
		final I_M_TourVersion version = weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY);
		version.setIsCancelDeliveryDay(true);
		version.setIsMoveDeliveryDay(true);
		saveRecord(version);
		line(version, location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.SCHEDULED);
	}

	@Test
	public void addressOnTwoToursOfTheType_oneWithTheWeekday_scheduled()
	{
		line(weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.TUESDAY), location);
		line(weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY), location);

		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.SCHEDULED);
	}

	@Test
	public void addressOnToursOfBothTypes_hasBothTourTypes()
	{
		line(weeklyVersion(tour(NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY), location);
		line(weeklyVersion(tour(DAY), VALID_SINCE_EVER, DayOfWeek.TUESDAY), location);

		assertThat(tourTypes(MONDAY)).containsExactlyInAnyOrder(NIGHT, DAY);
		assertThat(decide(DAY, MONDAY)).isEqualTo(CTTourDayDecision.NOT_TODAY);
	}

	/** A run tour (sysconfig RunTourId) is not a customer tour, even with a TourType and a version line for the address. */
	@Test
	public void runTour_isNoCandidateTour()
	{
		final I_M_Tour runTour = tour(NIGHT);
		line(weeklyVersion(runTour, VALID_SINCE_EVER, DayOfWeek.MONDAY), location);
		CTRunTourTestHelper.configureRunTour(NIGHT, runTour);

		assertThat(tourTypes(MONDAY)).isEmpty();
		assertThat(decide(NIGHT, MONDAY)).isEqualTo(CTTourDayDecision.NO_TOUR_OF_TYPE);
	}

	@Test
	public void addressOnNoTour_isMissingFromTheResult()
	{
		assertThat(filter.getAddressTours(ids(location), MONDAY)).doesNotContainKey(id(location));
	}

	// ------------------------------------------------------------------------------------------------------------------------------------

	private CTTourDayDecision decide(final CTTourType tourType, final LocalDate tourDay)
	{
		return filter.getAddressTours(ids(location), tourDay).getOrDefault(id(location), CTAddressTours.NONE).decide(tourType, tourDay.getDayOfWeek());
	}

	private java.util.Set<CTTourType> tourTypes(final LocalDate tourDay)
	{
		return filter.getAddressTours(ids(location), tourDay).getOrDefault(id(location), CTAddressTours.NONE).getTourTypes();
	}

	private static java.util.List<BPartnerLocationId> ids(final I_C_BPartner_Location location)
	{
		return java.util.Collections.singletonList(id(location));
	}

	private static BPartnerLocationId id(final I_C_BPartner_Location location)
	{
		return BPartnerLocationId.ofRepoId(location.getC_BPartner_ID(), location.getC_BPartner_Location_ID());
	}

	private static I_C_BPartner_Location location()
	{
		final I_C_BPartner bpartner = newInstance(I_C_BPartner.class);
		saveRecord(bpartner);
		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		saveRecord(location);
		return location;
	}
}
