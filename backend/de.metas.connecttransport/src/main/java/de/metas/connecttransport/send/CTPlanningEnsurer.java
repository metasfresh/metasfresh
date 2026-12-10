package de.metas.connecttransport.send;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Finds the <b>current</b> delivery planning of a shipment schedule (the newest {@code M_Delivery_Planning_ID}; a remainder
 * gets a newer one) and creates it when the schedule has none.
 * <p>
 * Creation goes through {@link DeliveryPlanningService#generateOutgoingDeliveryPlanning(I_M_ShipmentSchedule)} - the same code the
 * schedule's AFTER_NEW interceptor runs - but, unlike the interceptor, it does <b>not</b> check the shipper's
 * {@code IsCreateDeliveryPlanning} gate: Connect-Transport needs a planning for its own shipper whether or not that flag is set.
 */
@Service
@RequiredArgsConstructor
public class CTPlanningEnsurer
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final DeliveryPlanningService deliveryPlanningService;

	public Optional<I_M_Delivery_Planning> getCurrentPlanning(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleId)
				.addOnlyActiveRecordsFilter()
				.orderByDescending(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.firstOptional(I_M_Delivery_Planning.class);
	}

	/**
	 * The current planning of each of the given schedules, with one query; a schedule without planning is missing from the result.
	 */
	public ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> getCurrentPlannings(@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds)
	{
		return getCurrentPlannings(shipmentScheduleIds, CTMasterDataRepository.MAX_IDS_PER_QUERY);
	}

	/** @param maxIdsPerQuery the schedules are queried in chunks of this size (bind parameter limit of the JDBC driver) */
	@VisibleForTesting
	ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> getCurrentPlannings(@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds, final int maxIdsPerQuery)
	{
		if (shipmentScheduleIds.isEmpty())
		{
			return ImmutableMap.of();
		}

		final Map<ShipmentScheduleId, I_M_Delivery_Planning> result = new LinkedHashMap<>();
		// the chunks are disjoint by schedule, so "newest first per schedule" holds across them
		for (final List<ShipmentScheduleId> chunk : Iterables.partition(ImmutableSet.copyOf(shipmentScheduleIds), maxIdsPerQuery))
		{
			queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
					.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, chunk)
					.addOnlyActiveRecordsFilter()
					.orderByDescending(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
					.create()
					.stream(I_M_Delivery_Planning.class)
					// newest first: the first one per schedule is its current planning
					.forEach(planning -> result.putIfAbsent(ShipmentScheduleId.ofRepoId(planning.getM_ShipmentSchedule_ID()), planning));
		}
		return ImmutableMap.copyOf(result);
	}

	/**
	 * Like {@link #ensureCurrentPlanning(ShipmentScheduleId)} for several schedules: one query for the existing plannings, one for those
	 * created for the schedules that had none.
	 *
	 * @return the current planning of every given schedule, as read in the current transaction
	 */
	public ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> ensureCurrentPlannings(@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds)
	{
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> existing = getCurrentPlannings(shipmentScheduleIds);
		final List<ShipmentScheduleId> withoutPlanning = shipmentScheduleIds.stream()
				.distinct()
				.filter(shipmentScheduleId -> !existing.containsKey(shipmentScheduleId))
				.collect(Collectors.toList());
		if (withoutPlanning.isEmpty())
		{
			return existing;
		}

		InterfaceWrapperHelper.loadByRepoIdAwares(ImmutableSet.copyOf(withoutPlanning), I_M_ShipmentSchedule.class)
				.forEach(deliveryPlanningService::generateOutgoingDeliveryPlanning);
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> created = getCurrentPlannings(withoutPlanning);
		for (final ShipmentScheduleId shipmentScheduleId : withoutPlanning)
		{
			if (!created.containsKey(shipmentScheduleId))
			{
				throw new AdempiereException("No delivery planning found after creating it for " + shipmentScheduleId);
			}
		}

		return ImmutableMap.<ShipmentScheduleId, I_M_Delivery_Planning>builder()
				.putAll(existing)
				.putAll(created)
				.build();
	}

	/**
	 * Call inside the send transaction, so that the planning that is created is the one the send then writes its fields to.
	 */
	public DeliveryPlanningId ensureCurrentPlanning(@NonNull final ShipmentScheduleId shipmentScheduleId)
	{
		final I_M_Delivery_Planning planning = ensureCurrentPlannings(ImmutableList.of(shipmentScheduleId)).get(shipmentScheduleId);
		return DeliveryPlanningId.ofRepoId(planning.getM_Delivery_Planning_ID());
	}
}
