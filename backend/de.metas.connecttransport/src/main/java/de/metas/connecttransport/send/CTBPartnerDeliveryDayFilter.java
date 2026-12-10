package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSetMultimap;
import de.metas.bpartner.BPartnerId;
import de.metas.cache.CCache;
import de.metas.connecttransport.model.I_CT_BPartner_DeliveryDay;
import de.metas.connecttransport.model.X_CT_BPartner_DeliveryDay;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

/**
 * {@link CTDeliveryDayFilter} backed by {@code CT_BPartner_DeliveryDay}: a partner without active rows is sent every day,
 * otherwise only on the weekdays of its rows.
 * <p>
 * The active rows of all partners are loaded with a single query and cached until the table changes,
 * so a selection run does not query per schedule.
 */
@Component
@RequiredArgsConstructor
public class CTBPartnerDeliveryDayFilter implements CTDeliveryDayFilter
{
	private final IShipmentSchedulePA shipmentSchedulePA = Services.get(IShipmentSchedulePA.class);
	private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);
	@NonNull private final CTMasterDataRepository masterDataRepository;

	private static final ImmutableMap<String, DayOfWeek> DAY_OF_WEEK_BY_WEEKDAY = ImmutableMap.<String, DayOfWeek>builder()
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Monday, DayOfWeek.MONDAY)
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Tuesday, DayOfWeek.TUESDAY)
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Wednesday, DayOfWeek.WEDNESDAY)
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Thursday, DayOfWeek.THURSDAY)
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Friday, DayOfWeek.FRIDAY)
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Saturday, DayOfWeek.SATURDAY)
			.put(X_CT_BPartner_DeliveryDay.WEEKDAY_Sunday, DayOfWeek.SUNDAY)
			.build();

	private final CCache<Integer, ImmutableSetMultimap<BPartnerId, DayOfWeek>> weekDaysByBPartnerCache = CCache.<Integer, ImmutableSetMultimap<BPartnerId, DayOfWeek>>builder()
			.tableName(I_CT_BPartner_DeliveryDay.Table_Name)
			.initialCapacity(1)
			.build();

	@Override
	public boolean isScheduled(@NonNull final ShipmentScheduleId shipmentScheduleId, @NonNull final LocalDate tourDay)
	{
		return isScheduled(shipmentSchedulePA.getById(shipmentScheduleId), tourDay);
	}

	/** Needs no query for the schedule: only the (cached) delivery day rows. */
	@Override
	public boolean isScheduled(@NonNull final I_M_ShipmentSchedule schedule, @NonNull final LocalDate tourDay)
	{
		final BPartnerId bpartnerId = scheduleEffectiveBL.getBPartnerId(schedule);

		final Set<DayOfWeek> weekDays = getWeekDaysByBPartner().get(bpartnerId);
		return weekDays.isEmpty() || weekDays.contains(tourDay.getDayOfWeek());
	}

	private ImmutableSetMultimap<BPartnerId, DayOfWeek> getWeekDaysByBPartner()
	{
		return weekDaysByBPartnerCache.getOrLoad(0, this::retrieveWeekDaysByBPartner);
	}

	private ImmutableSetMultimap<BPartnerId, DayOfWeek> retrieveWeekDaysByBPartner()
	{
		final ImmutableSetMultimap.Builder<BPartnerId, DayOfWeek> result = ImmutableSetMultimap.builder();
		masterDataRepository.getActiveBPartnerDeliveryDays()
				.forEach(row -> result.put(BPartnerId.ofRepoId(row.getC_BPartner_ID()), toDayOfWeek(row.getWeekDay())));
		return result.build();
	}

	private static DayOfWeek toDayOfWeek(final String weekDay)
	{
		final DayOfWeek dayOfWeek = DAY_OF_WEEK_BY_WEEKDAY.get(weekDay);
		if (dayOfWeek == null)
		{
			throw new AdempiereException("Unknown WeekDay: " + weekDay); // the column is a WeekDay list: cannot happen
		}
		return dayOfWeek;
	}
}
