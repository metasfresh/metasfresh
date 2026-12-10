package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_BPartner_DeliveryDay;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CTBPartnerDeliveryDayFilterTest
{
	// 2026-11-23 is a Monday
	private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
	private static final LocalDate TUESDAY = MONDAY.plusDays(1);
	private static final LocalDate THURSDAY = MONDAY.plusDays(3);
	private static final LocalDate FRIDAY = MONDAY.plusDays(4);

	private CTBPartnerDeliveryDayFilter filter;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		filter = new CTBPartnerDeliveryDayFilter(new CTMasterDataRepository());
	}

	@Test
	public void monWedFri_thursdayNotScheduled_fridayScheduled()
	{
		final I_C_BPartner bpartner = bpartner("10001");
		deliveryDay(bpartner, "1", true);
		deliveryDay(bpartner, "3", true);
		deliveryDay(bpartner, "5", true);
		final ShipmentScheduleId scheduleId = schedule(bpartner, null);

		assertThat(filter.isScheduled(scheduleId, THURSDAY)).isFalse();
		assertThat(filter.isScheduled(scheduleId, FRIDAY)).isTrue();
	}

	@Test
	public void tuesdayRow_tuesdayDeliveryDateOfMondayRun_scheduled()
	{
		final I_C_BPartner bpartner = bpartner("10002");
		deliveryDay(bpartner, "2", true);
		final ShipmentScheduleId scheduleId = schedule(bpartner, null);

		assertThat(filter.isScheduled(scheduleId, TUESDAY)).isTrue();
		assertThat(filter.isScheduled(scheduleId, MONDAY)).isFalse();
	}

	@Test
	public void noRows_everyWeekdayScheduled()
	{
		final ShipmentScheduleId scheduleId = schedule(bpartner("10003"), null);

		for (int i = 0; i < 7; i++)
		{
			assertThat(filter.isScheduled(scheduleId, MONDAY.plusDays(i))).as("day %s", i).isTrue();
		}
	}

	@Test
	public void inactiveRow_isIgnored()
	{
		final I_C_BPartner bpartner = bpartner("10004");
		deliveryDay(bpartner, "1", false);
		final ShipmentScheduleId scheduleId = schedule(bpartner, null);

		// the only row is inactive => behaves as "no rows" => every day
		assertThat(filter.isScheduled(scheduleId, THURSDAY)).isTrue();

		final I_C_BPartner bpartner2 = bpartner("10005");
		deliveryDay(bpartner2, "1", false);
		deliveryDay(bpartner2, "5", true);
		final ShipmentScheduleId scheduleId2 = schedule(bpartner2, null);

		assertThat(filter.isScheduled(scheduleId2, MONDAY)).isFalse();
		assertThat(filter.isScheduled(scheduleId2, FRIDAY)).isTrue();
	}

	@Test
	public void overridePartnerWins()
	{
		final I_C_BPartner orderPartner = bpartner("10006");
		deliveryDay(orderPartner, "1", true);
		final I_C_BPartner overridePartner = bpartner("10007");
		deliveryDay(overridePartner, "5", true);
		final ShipmentScheduleId scheduleId = schedule(orderPartner, overridePartner);

		assertThat(filter.isScheduled(scheduleId, FRIDAY)).isTrue();
		assertThat(filter.isScheduled(scheduleId, MONDAY)).isFalse();
	}

	private static I_C_BPartner bpartner(final String value)
	{
		final I_C_BPartner bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue(value);
		bpartner.setName("Partner " + value);
		saveRecord(bpartner);
		return bpartner;
	}

	private static void deliveryDay(final I_C_BPartner bpartner, final String weekDay, final boolean active)
	{
		final I_CT_BPartner_DeliveryDay row = newInstance(I_CT_BPartner_DeliveryDay.class);
		row.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		row.setWeekDay(weekDay);
		row.setIsActive(active);
		saveRecord(row);
	}

	private static ShipmentScheduleId schedule(final I_C_BPartner bpartner, final I_C_BPartner overridePartner)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		if (overridePartner != null)
		{
			schedule.setC_BPartner_Override_ID(overridePartner.getC_BPartner_ID());
		}
		saveRecord(schedule);
		return ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
	}
}
