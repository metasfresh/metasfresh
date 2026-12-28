package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Iterables;
import com.google.common.collect.Maps;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.InOutId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ICompositeQueryFilter;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.dao.impl.EqualsQueryFilter;
import org.adempiere.ad.dao.impl.UpperCaseQueryFilterModifier;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.IQuery;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The Connect-Transport view of the delivery plannings ({@code M_Delivery_Planning} with its {@code CT_*} columns).
 * <p>
 * Repository Tables: M_Delivery_Planning (read, update), CT_Send_Planning (sub-query filter only), M_ShipmentSchedule (sub-query filter only)
 * Repository Cluster: CTDeliveryPlanningRepository, DeliveryPlanningRepository, CTSendRepository, ShipmentScheduleRepository, CTPickingGateRepository
 * (writes only the Connect-Transport columns of M_Delivery_Planning; core does not name this downstream class by design)
 */
@Repository
public class CTDeliveryPlanningRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	public void save(@NonNull final I_M_Delivery_Planning planning)
	{
		InterfaceWrapperHelper.saveRecord(planning);
	}

	/** @return the plannings in the order of the given ids, loaded with one query */
	@NonNull
	public ImmutableList<I_M_Delivery_Planning> getByIds(@NonNull final Collection<DeliveryPlanningId> deliveryPlanningIds)
	{
		final CTRecordsById<DeliveryPlanningId, I_M_Delivery_Planning> plannings = new CTRecordsById<>(
				Maps.uniqueIndex(
						InterfaceWrapperHelper.loadByRepoIdAwares(ImmutableSet.copyOf(deliveryPlanningIds), I_M_Delivery_Planning.class),
						I_M_Delivery_Planning::getM_Delivery_Planning_ID),
				I_M_Delivery_Planning.class);
		return deliveryPlanningIds.stream()
				.map(plannings::get)
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * @return the active plannings of the stop: they carry the key (case-insensitive) and the run date; one per shipment schedule of the stop's orders.
	 * A planning that left its run (stop key cleared) is not among them.
	 */
	@NonNull
	public List<I_M_Delivery_Planning> getByStopKey(@NonNull final LocalDate runDate, @NonNull final String stopKey)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/**
	 * @return the active plannings with one of the run dates and one of the stop keys (case-insensitive, like {@link #getByStopKey}), by planning:
	 * one query for the stops of several plannings; the caller keeps the run date / stop key pairs it asked for
	 */
	@NonNull
	public List<I_M_Delivery_Planning> getByRunDatesAndStopKeys(@NonNull final Collection<LocalDate> runDates, @NonNull final Collection<String> stopKeys)
	{
		if (runDates.isEmpty() || stopKeys.isEmpty())
		{
			return ImmutableList.of();
		}
		final ICompositeQueryFilter<I_M_Delivery_Planning> oneOfTheStopKeys = queryBL.createCompositeQueryFilter(I_M_Delivery_Planning.class)
				.setJoinOr()
				.addFilters(stopKeys.stream()
						.map(String::toUpperCase)
						.distinct()
						.<IQueryFilter<I_M_Delivery_Planning>>map(stopKey -> new EqualsQueryFilter<>(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance))
						.collect(ImmutableList.toImmutableList()));
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, runDates.stream().map(TimeUtil::asTimestamp).collect(ImmutableSet.toImmutableSet()))
				.filter(oneOfTheStopKeys)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/** @return the active plannings the given Connect-Transport tour carries (its stops), by planning */
	@NonNull
	public List<I_M_Delivery_Planning> getByTourId(@NonNull final CTTourId tourId)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID, tourId)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/** @return the active plannings of the order's lines, by planning */
	@NonNull
	public List<I_M_Delivery_Planning> getByOrderId(@NonNull final OrderId orderId)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_C_Order_ID, orderId)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/**
	 * @return the plannings whose last applied Connect-Transport event is the one at {@code eventAt} with {@code resultCode}. The re-entry that follows a cancel
	 * and the next send that keys the planning again leave both fields alone.
	 */
	@NonNull
	public List<I_M_Delivery_Planning> getByLastEvent(@NonNull final Timestamp eventAt, final int resultCode)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_LastEventAt, eventAt)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_ResultCode, resultCode)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/** @return those of the Connect-Transport tours that an active planning still in a run has (a planning that left its run no longer belongs to its tour) */
	@NonNull
	public ImmutableSet<CTTourId> getTourIdsInRun(@NonNull final Collection<CTTourId> ctTourIds)
	{
		if (ctTourIds.isEmpty())
		{
			return ImmutableSet.of();
		}
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID, ctTourIds)
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.create()
				.listDistinct(I_M_Delivery_Planning.COLUMNNAME_CT_Tour_ID, Integer.class)
				.stream()
				.map(CTTourId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	/** @return the active plannings that name the shipment and still carry a stop key */
	@NonNull
	public List<I_M_Delivery_Planning> getKeyedByInOutId(@NonNull final InOutId shipmentId)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_InOut_ID, shipmentId)
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/** @return the active plannings of the schedules that still carry a stop key (a planning that left its run is not among them) */
	@NonNull
	public List<I_M_Delivery_Planning> getKeyedByScheduleIds(@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds)
	{
		final ImmutableList.Builder<I_M_Delivery_Planning> result = ImmutableList.builder();
		for (final List<ShipmentScheduleId> chunk : Iterables.partition(ImmutableSet.copyOf(shipmentScheduleIds), CTMasterDataLoader.MAX_IDS_PER_QUERY))
		{
			result.addAll(queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, chunk)
					.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
					.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
					.create()
					.list(I_M_Delivery_Planning.class));
		}
		return result.build();
	}

	/**
	 * @return true if an active planning that still carries a stop key names the shipment or has one of the schedules. One query per chunk of schedules,
	 * with {@code CT_StopKey IS NOT NULL} as a literal condition: the partial indexes on {@code M_InOut_ID} and {@code M_ShipmentSchedule_ID} serve it.
	 */
	public boolean existsKeyedByInOutIdOrScheduleIds(@NonNull final InOutId shipmentId, @NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds)
	{
		final List<List<ShipmentScheduleId>> chunks = shipmentScheduleIds.isEmpty()
				? ImmutableList.of(ImmutableList.<ShipmentScheduleId>of())
				: ImmutableList.copyOf(Iterables.partition(ImmutableSet.copyOf(shipmentScheduleIds), CTMasterDataLoader.MAX_IDS_PER_QUERY));
		for (final List<ShipmentScheduleId> chunk : chunks)
		{
			final ICompositeQueryFilter<I_M_Delivery_Planning> namesTheShipmentOrHasASchedule = queryBL.createCompositeQueryFilter(I_M_Delivery_Planning.class)
					.setJoinOr()
					.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_InOut_ID, shipmentId);
			if (!chunk.isEmpty())
			{
				namesTheShipmentOrHasASchedule.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, chunk);
			}
			final boolean exists = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
					.addOnlyActiveRecordsFilter()
					.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
					.filter(namesTheShipmentOrHasASchedule)
					.create()
					.anyMatch();
			if (exists)
			{
				return true;
			}
		}
		return false;
	}

	/** @return the current planning of the schedule: its newest active one */
	@NonNull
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
	 * @param maxIdsPerQuery the schedules are queried in chunks of this size (bind parameter limit of the JDBC driver)
	 * @return the current planning of each of the given schedules; a schedule without planning is missing
	 */
	@NonNull
	public ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> getCurrentPlannings(@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds, final int maxIdsPerQuery)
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

	/** @return the shipment schedules of the run's finally sent plannings, once each, in planning order */
	@NonNull
	public ImmutableList<ShipmentScheduleId> getFinallySentScheduleIds(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, tourType.getCode())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.stream(I_M_Delivery_Planning.class)
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());
	}

	/** @return the plannings keyed for the run (they carry a stop key) that are not finally sent */
	@NonNull
	public Stream<I_M_Delivery_Planning> streamKeyedNotFinallySent(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, tourType.getCode())
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, false)
				.create()
				.stream(I_M_Delivery_Planning.class);
	}

	/** @return the finally sent plannings of unprocessed schedules, ordered by {@code M_Delivery_Planning_ID} */
	@NonNull
	public List<I_M_Delivery_Planning> getFinallySentOfUnprocessedSchedules()
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_IsCT_FinalSent, true)
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, unprocessedSchedules())
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/** @return the plannings Connect-Transport reported delivered ({@code CT_Status = D}) of unprocessed schedules, ordered by {@code M_Delivery_Planning_ID} */
	@NonNull
	public List<I_M_Delivery_Planning> getDeliveredOfUnprocessedSchedules()
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_Status, CTPlanningStatus.DELIVERED)
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, unprocessedSchedules())
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/**
	 * @return {@code true} if a planning of an active shipment schedule of the order was ever in a Connect-Transport file: it is in the snapshot
	 * ({@code CT_Send_Planning}) of a send
	 */
	public boolean existsInAnyFileByOrderId(@NonNull final OrderId orderId)
	{
		final IQuery<I_M_ShipmentSchedule> schedulesOfOrder = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.create();
		final IQuery<I_CT_Send_Planning> snapshots = queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.create();
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, schedulesOfOrder)
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, snapshots)
				.create()
				.anyMatch();
	}

	/** Bounds the scans to unprocessed schedules, so they do not grow with every completed delivery. */
	private IQuery<I_M_ShipmentSchedule> unprocessedSchedules()
	{
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.create();
	}

	/** @return the plannings of the send's file ({@link #queryPlanningsOfFile}), ordered by {@code M_Delivery_Planning_ID} */
	@NonNull
	public List<I_M_Delivery_Planning> getPlanningsOfFile(@NonNull final I_CT_Send send)
	{
		return queryPlanningsOfFile(send).list(I_M_Delivery_Planning.class);
	}

	/**
	 * @return the shipment schedules of the plannings of the send's file, once each, in shipment schedule order: the order of the file's stops and
	 * items, the same order the selection sends them in; independent of the order in which their plannings were created
	 */
	@NonNull
	public ImmutableList<ShipmentScheduleId> getScheduleIdsOfFile(@NonNull final I_CT_Send send)
	{
		return queryPlanningsOfFile(send)
				.stream(I_M_Delivery_Planning.class)
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.sorted(Comparator.comparingInt(ShipmentScheduleId::getRepoId))
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * The plannings of the send's file: its snapshot ({@code CT_Send_Planning}, written by the send under the run's lock) that are still keyed
	 * for the send's run. A planning that left the run since (released, CT cancel / failure: stop key and run date cleared, or keyed for
	 * another run) is neither in the file nor locked by a late success. An overlapping send of the same run re-keying it does not matter.
	 */
	/**
	 * @return every planning in the send's snapshot, whatever it carries now (unlike {@link #getPlanningsOfFile}, also one that left the run
	 * or was re-keyed since): what the send's file carried, ordered by {@code M_Delivery_Planning_ID}
	 */
	@NonNull
	public List<I_M_Delivery_Planning> getPlanningsOfSnapshot(@NonNull final I_CT_Send send)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, querySnapshot(send))
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	private IQuery<I_CT_Send_Planning> querySnapshot(final I_CT_Send send)
	{
		return queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
				.create();
	}

	private IQuery<I_M_Delivery_Planning> queryPlanningsOfFile(final I_CT_Send send)
	{
		final IQuery<I_CT_Send_Planning> snapshot = querySnapshot(send);

		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, snapshot)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, send.getCT_RunDate())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, send.getCT_TourType())
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create();
	}
}
