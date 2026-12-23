package de.metas.connecttransport;

import de.metas.connecttransport.send.CTTourType;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import lombok.experimental.UtilityClass;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.util.TimeUtil;

import javax.annotation.Nullable;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

/**
 * Tour master data for tests: the customer tours ({@code M_Tour} with {@code TourType}), their versions ({@code M_TourVersion} with the
 * weekdays) and the delivery addresses on them ({@code M_TourVersionLine}).
 */
@UtilityClass
public class CTTourMasterTestHelper
{
	public static final LocalDate VALID_SINCE_EVER = LocalDate.of(2000, 1, 1);

	public static I_M_Tour tour(@NonNull final CTTourType tourType)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName("Tour " + tourType.getCode());
		tour.setTourType(tourType.getCode());
		saveRecord(tour);
		return tour;
	}

	/** A weekly version (every week) of the tour, on the given weekdays. */
	public static I_M_TourVersion weeklyVersion(@NonNull final I_M_Tour tour, @NonNull final LocalDate validFrom, @NonNull final DayOfWeek... weekDays)
	{
		final I_M_TourVersion version = newInstance(I_M_TourVersion.class);
		version.setM_Tour_ID(tour.getM_Tour_ID());
		version.setName(tour.getName() + " " + validFrom);
		version.setValidFrom(TimeUtil.asTimestamp(validFrom));
		version.setIsWeekly(true);
		setWeekDays(version, weekDays.length == 0 ? EnumSet.noneOf(DayOfWeek.class) : EnumSet.copyOf(Arrays.asList(weekDays)));
		saveRecord(version);
		return version;
	}

	public static I_M_TourVersionLine line(@NonNull final I_M_TourVersion version, @NonNull final I_C_BPartner_Location location)
	{
		final I_M_TourVersionLine line = newInstance(I_M_TourVersionLine.class);
		line.setM_TourVersion_ID(version.getM_TourVersion_ID());
		line.setC_BPartner_ID(location.getC_BPartner_ID());
		line.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		line.setSeqNo(10);
		saveRecord(line);
		return line;
	}

	/** Puts the address on a new tour of the type that runs every day. */
	public static I_M_TourVersionLine onEveryDayTour(@NonNull final I_C_BPartner_Location location, @NonNull final CTTourType tourType)
	{
		return line(weeklyVersion(tour(tourType), VALID_SINCE_EVER, DayOfWeek.values()), location);
	}

	/**
	 * For test builders that save their records again on every change: deletes the given tour lines of an earlier save, then puts the address
	 * on a new every-day tour of the given type.
	 *
	 * @param tourTypeCode {@code null}: the address is on no tour
	 */
	public static void replaceEveryDayTour(@NonNull final List<I_M_TourVersionLine> tourLines, @NonNull final I_C_BPartner_Location location, @Nullable final String tourTypeCode)
	{
		tourLines.forEach(InterfaceWrapperHelper::delete);
		tourLines.clear();
		if (tourTypeCode != null)
		{
			tourLines.add(onEveryDayTour(location, CTTourType.ofCode(tourTypeCode)));
		}
	}

	private static void setWeekDays(final I_M_TourVersion version, final Set<DayOfWeek> weekDays)
	{
		version.setOnMonday(weekDays.contains(DayOfWeek.MONDAY));
		version.setOnTuesday(weekDays.contains(DayOfWeek.TUESDAY));
		version.setOnWednesday(weekDays.contains(DayOfWeek.WEDNESDAY));
		version.setOnThursday(weekDays.contains(DayOfWeek.THURSDAY));
		version.setOnFriday(weekDays.contains(DayOfWeek.FRIDAY));
		version.setOnSaturday(weekDays.contains(DayOfWeek.SATURDAY));
		version.setOnSunday(weekDays.contains(DayOfWeek.SUNDAY));
	}
}
