package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSetMultimap;
import de.metas.bpartner.BPartnerId;
import de.metas.cache.CCache;
import de.metas.connecttransport.model.I_CT_BPartner_DeliveryDay;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

/**
 * {@link CTDeliveryDayFilter} backed by {@code CT_BPartner_DeliveryDay}: a partner without active rows is sent every day,
 * otherwise only on the weekdays of its rows (ISO numbering, 1 = Monday ... 7 = Sunday, same as the {@code WeekDay} list).
 * <p>
 * The active rows of all partners are loaded with a single query and cached until the table changes,
 * so a selection run does not query per schedule.
 */
@Component
public class CTBPartnerDeliveryDayFilter implements CTDeliveryDayFilter
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);

	private final CCache<Integer, ImmutableSetMultimap<BPartnerId, Integer>> weekDaysByBPartnerCache = CCache.<Integer, ImmutableSetMultimap<BPartnerId, Integer>>builder()
			.tableName(I_CT_BPartner_DeliveryDay.Table_Name)
			.initialCapacity(1)
			.build();

	@Override
	public boolean isScheduled(@NonNull final ShipmentScheduleId shipmentScheduleId, @NonNull final LocalDate tourDay)
	{
		return isScheduled(InterfaceWrapperHelper.load(shipmentScheduleId, I_M_ShipmentSchedule.class), tourDay);
	}

	/** Needs no query for the schedule: only the (cached) delivery day rows. */
	@Override
	public boolean isScheduled(@NonNull final I_M_ShipmentSchedule schedule, @NonNull final LocalDate tourDay)
	{
		final BPartnerId bpartnerId = scheduleEffectiveBL.getBPartnerId(schedule);

		final Set<Integer> weekDays = getWeekDaysByBPartner().get(bpartnerId);
		return weekDays.isEmpty() || weekDays.contains(tourDay.getDayOfWeek().getValue());
	}

	private ImmutableSetMultimap<BPartnerId, Integer> getWeekDaysByBPartner()
	{
		return weekDaysByBPartnerCache.getOrLoad(0, this::retrieveWeekDaysByBPartner);
	}

	private ImmutableSetMultimap<BPartnerId, Integer> retrieveWeekDaysByBPartner()
	{
		final ImmutableSetMultimap.Builder<BPartnerId, Integer> result = ImmutableSetMultimap.builder();
		queryBL.createQueryBuilder(I_CT_BPartner_DeliveryDay.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.stream()
				.forEach(row -> result.put(BPartnerId.ofRepoId(row.getC_BPartner_ID()), Integer.parseInt(row.getWeekDay())));
		return result.build();
	}
}
