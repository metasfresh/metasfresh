package de.metas.calendar.impl;

import de.metas.calendar.CalendarId;
import de.metas.calendar.ICalendarDAO;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_NonBusinessDay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CalendarDAOCalendarsWithNonBusinessDaysTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void getCalendarIdsWithActiveNonBusinessDays_distinctCalendarsOfActiveDaysOnly()
	{
		nonBusinessDay(10, true);
		nonBusinessDay(10, true);
		nonBusinessDay(11, false);
		nonBusinessDay(12, true);

		assertThat(Services.get(ICalendarDAO.class).getCalendarIdsWithActiveNonBusinessDays())
				.containsExactlyInAnyOrder(CalendarId.ofRepoId(10), CalendarId.ofRepoId(12));
	}

	private static void nonBusinessDay(final int calendarRepoId, final boolean active)
	{
		final I_C_NonBusinessDay record = newInstance(I_C_NonBusinessDay.class);
		record.setC_Calendar_ID(calendarRepoId);
		record.setIsActive(active);
		saveRecord(record);
	}
}
