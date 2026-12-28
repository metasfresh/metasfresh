package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.i18n.AdMessageKey;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ISysConfigBL;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The tour instance of a Connect-Transport run ({@link CTRun}): an active {@code M_Tour_Instance} of the run tour of the run's tour type,
 * keyed by the run's delivery date ({@code DeliveryDate}), without a shipper transportation. A tour instance of a shipper transportation on
 * the same date belongs to the standard tour planning, not to the run.
 * <p>
 * Keying by the delivery date assumes that each run (run date and tour type) has its own delivery date: a night run delivers the next
 * calendar day, a day run the next working day. The run's first send freezes that date ({@link CTRunCalendar#getRun}).
 * <p>
 * A non-business day removed after a day run's first send breaks that assumption: two day runs then compute the same delivery date. An
 * instance whose earliest send belongs to another run is never this run's, and {@link #getOrCreateByRun} refuses such a run
 * ({@link CTRunDeliveryDateTakenException}) instead of merging it into the other run's instance.
 * <p>
 * The core tour planning does not share these instances: the run tours have no tour versions, so they have no delivery days
 * ({@code CTTourInstanceIsolationTest}).
 * <p>
 * Repository Tables: M_Tour_Instance (read, create, update, row lock), M_Tour (read, row lock), CT_Send (read: the run of an instance)
 * Repository Cluster: CTTourInstanceRepository, CTSendRepository, CTPortalRepository (reads CT_Send: the run of a send), TourDAO, TourInstanceDAO
 */
@Repository
public class CTTourInstanceRepository
{
	public static final AdMessageKey MSG_NoTourForTourType = AdMessageKey.of("de.metas.connecttransport.NoTourForTourType");

	/** {0} = run (run date and tour type), {1} = its delivery date, {2} = run date of the run the delivery date belongs to */
	public static final AdMessageKey MSG_RunDeliveryDateTaken = AdMessageKey.of("de.metas.connecttransport.RunDeliveryDateTaken");

	/** {@code M_Tour_ID} of the Connect-Transport run tour of the night tours; a tour is a run tour only if it is named here (not by its {@code TourType}) */
	public static final String SYSCONFIG_RunTourId_Night = "de.metas.connecttransport.RunTourId.Night";
	/** {@code M_Tour_ID} of the Connect-Transport run tour of the day tours */
	public static final String SYSCONFIG_RunTourId_Day = "de.metas.connecttransport.RunTourId.Day";

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	public static String getRunTourSysConfigName(@NonNull final CTTourType tourType)
	{
		return tourType.isNight() ? SYSCONFIG_RunTourId_Night : SYSCONFIG_RunTourId_Day;
	}

	/** @return the configured run tour of the tour type, if any ({@link #getRunTourSysConfigName}) */
	public Optional<TourId> getRunTourId(@NonNull final CTTourType tourType)
	{
		return Optional.ofNullable(TourId.ofRepoIdOrNull(sysConfigBL.getIntValue(getRunTourSysConfigName(tourType), -1)));
	}

	/** @return {@code true} if an active run tour is configured for the tour type: a run of that type can be sent */
	public boolean isRunTourConfigured(@NonNull final CTTourType tourType)
	{
		return getRunTourId(tourType)
				.map(this::getTourByIdOrNull)
				.filter(I_M_Tour::isActive)
				.isPresent();
	}

	/** @return the tour type whose run tour the given tour is; empty for every other tour, whatever its {@code TourType} */
	public Optional<CTTourType> getRunTourType(@NonNull final TourId tourId)
	{
		for (final CTTourType tourType : CTTourType.values())
		{
			if (getRunTourId(tourType).filter(tourId::equals).isPresent())
			{
				return Optional.of(tourType);
			}
		}
		return Optional.empty();
	}

	@NonNull
	public I_M_Tour_Instance getById(@NonNull final TourInstanceId tourInstanceId)
	{
		return InterfaceWrapperHelper.loadNotNull(tourInstanceId, I_M_Tour_Instance.class);
	}

	/** Re-reads the record (it may have been changed by the transaction that held a lock the caller waited for). */
	public void refresh(@NonNull final I_M_Tour_Instance tourInstance)
	{
		InterfaceWrapperHelper.refresh(tourInstance);
	}

	public void save(@NonNull final I_M_Tour_Instance tourInstance)
	{
		InterfaceWrapperHelper.saveRecord(tourInstance);
	}

	@Nullable
	public I_M_Tour getTourByIdOrNull(@NonNull final TourId tourId)
	{
		return InterfaceWrapperHelper.load(tourId, I_M_Tour.class);
	}

	/** @return the tour instances of the run, ordered by {@code M_Tour_Instance_ID} (normally one) */
	public List<I_M_Tour_Instance> getByRun(@NonNull final CTRun run)
	{
		return getByRuns(ImmutableList.of(run));
	}

	/**
	 * A run's instances are those at its key (run tour of its tour type, its delivery date) that have no send yet (created in this transaction,
	 * before its first {@code CT_Send}) or whose earliest send is of this run.
	 *
	 * @return the tour instances of the runs, ordered by {@code M_Tour_Instance_ID}
	 */
	public List<I_M_Tour_Instance> getByRuns(@NonNull final Collection<CTRun> runs)
	{
		final List<I_M_Tour_Instance> tourInstances = findInstancesAtKeys(runs);
		final ImmutableMap<TourInstanceId, CTRun> runsOfInstances = getRunsOfTourInstances(toTourInstanceIds(tourInstances));
		return tourInstances.stream()
				.filter(tourInstance -> runs.stream().anyMatch(run -> isAtKey(tourInstance, run) && isOwn(tourInstance, run, runsOfInstances)))
				.collect(ImmutableList.toImmutableList());
	}

	/** @return {@code true} if the run has a tour instance with {@code CT_FinalSentAt} */
	public boolean isFinallySent(@NonNull final CTRun run)
	{
		return getByRun(run).stream().anyMatch(tourInstance -> tourInstance.getCT_FinalSentAt() != null);
	}

	/** @return {@code true} if the run has a tour instance without {@code CT_FinalSentAt} */
	public boolean hasInstanceWithoutFinalSend(@NonNull final CTRun run)
	{
		return getByRun(run).stream().anyMatch(tourInstance -> tourInstance.getCT_FinalSentAt() == null);
	}

	/**
	 * @return the run's tour instance: the one of the configured run tour of the tour type ({@link #getRunTourId}) on the run's delivery date;
	 * created for that tour if it has none yet.
	 * <p>
	 * Locks the run tour row first, so two concurrent sends of the run cannot both create an instance; no unique index on the core table.
	 * Lock order: {@code M_Tour} before {@code M_Tour_Instance}, never {@code M_Tour} while holding a run lock ({@link CTRunLock}).
	 * @throws AdempiereException              if no active run tour is configured for the tour type
	 * @throws CTRunDeliveryDateTakenException if the run tour's instance on the run's delivery date belongs to another run
	 */
	public I_M_Tour_Instance getOrCreateByRun(@NonNull final CTRun run)
	{
		final CTTourType tourType = run.getTourType();
		final I_M_Tour tour = getRunTourId(tourType)
				.map(this::getTourByIdOrNull)
				.filter(I_M_Tour::isActive)
				.orElseThrow(() -> new AdempiereException(MSG_NoTourForTourType, tourType.getCode(), getRunTourSysConfigName(tourType)));

		// before both lookups: a concurrent send that commits between an unlocked lookup and the insert would go unseen
		lockRunTourForNoKeyUpdate(TourId.ofRepoId(tour.getM_Tour_ID()));

		final List<I_M_Tour_Instance> tourInstances = findInstancesAtKeys(ImmutableList.of(run));
		final ImmutableMap<TourInstanceId, CTRun> runsOfInstances = getRunsOfTourInstances(toTourInstanceIds(tourInstances));
		final CTRun takingRun = tourInstances.stream()
				.filter(tourInstance -> !isOwn(tourInstance, run, runsOfInstances))
				.map(tourInstance -> runsOfInstances.get(toTourInstanceId(tourInstance)))
				.findFirst()
				.orElse(null);
		if (takingRun != null)
		{
			throw new CTRunDeliveryDateTakenException(run, takingRun);
		}
		if (!tourInstances.isEmpty())
		{
			return tourInstances.get(0);
		}

		final I_M_Tour_Instance created = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		created.setAD_Org_ID(tour.getAD_Org_ID());
		created.setM_Tour_ID(tour.getM_Tour_ID());
		created.setDeliveryDate(TimeUtil.asTimestamp(run.getDeliveryDate()));
		InterfaceWrapperHelper.saveRecord(created);
		return created;
	}

	/**
	 * @return the run of the tour instance: the one of its earliest {@code CT_Send} (lowest {@code CT_Send_ID}); empty if the instance has no
	 * send (every run instance is created in the transaction of its run's first send)
	 */
	public Optional<CTRun> getRunOfTourInstance(@NonNull final TourInstanceId tourInstanceId)
	{
		return Optional.ofNullable(getRunsOfTourInstances(ImmutableSet.of(tourInstanceId)).get(tourInstanceId));
	}

	/** @return the run of each of the tour instances that has a send ({@link #getRunOfTourInstance}); one query */
	private ImmutableMap<TourInstanceId, CTRun> getRunsOfTourInstances(@NonNull final Collection<TourInstanceId> tourInstanceIds)
	{
		if (tourInstanceIds.isEmpty())
		{
			return ImmutableMap.of();
		}
		final Map<TourInstanceId, CTRun> result = new HashMap<>();
		queryBL.createQueryBuilder(I_CT_Send.class)
				.addInArrayFilter(I_CT_Send.COLUMNNAME_M_Tour_Instance_ID, tourInstanceIds)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.list(I_CT_Send.class)
				.forEach(send -> result.computeIfAbsent(TourInstanceId.ofRepoId(send.getM_Tour_Instance_ID()), id -> CTRun.ofSend(send)));
		return ImmutableMap.copyOf(result);
	}

	/**
	 * {@code SELECT … FOR NO KEY UPDATE} of the tour instance: blocks until a concurrent holder of the row lock has committed; held until the
	 * end of the current transaction.
	 */
	public void lockForNoKeyUpdate(@NonNull final TourInstanceId tourInstanceId)
	{
		queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID, tourInstanceId)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.firstOnly(I_M_Tour_Instance.class);
	}

	/** {@code SELECT … FOR NO KEY UPDATE} of the run tour; held until the end of the current transaction. */
	void lockRunTourForNoKeyUpdate(@NonNull final TourId tourId)
	{
		queryBL.createQueryBuilder(I_M_Tour.class)
				.addEqualsFilter(I_M_Tour.COLUMNNAME_M_Tour_ID, tourId)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.firstOnly(I_M_Tour.class);
	}

	/**
	 * @return the instances of the run tours of the runs' tour types on the runs' delivery dates, without a shipper transportation, ordered by
	 * {@code M_Tour_Instance_ID}; none for a tour type without a configured run tour. With several runs, not every instance is at a run's key
	 * ({@link #isAtKey}).
	 */
	List<I_M_Tour_Instance> findInstancesAtKeys(@NonNull final Collection<CTRun> runs)
	{
		final ImmutableSet<TourId> runTourIds = runs.stream()
				.map(run -> getRunTourId(run.getTourType()).orElse(null))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		if (runTourIds.isEmpty())
		{
			return ImmutableList.of();
		}
		return queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, runs.stream().map(run -> TimeUtil.asTimestamp(run.getDeliveryDate())).collect(ImmutableSet.toImmutableSet()))
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_ShipperTransportation_ID, null)
				.addInArrayFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, runTourIds)
				.orderBy(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID)
				.create()
				.list(I_M_Tour_Instance.class);
	}

	private boolean isAtKey(final I_M_Tour_Instance tourInstance, final CTRun run)
	{
		return run.getDeliveryDate().equals(TimeUtil.asLocalDate(tourInstance.getDeliveryDate()))
				&& getRunTourId(run.getTourType()).filter(runTourId -> runTourId.getRepoId() == tourInstance.getM_Tour_ID()).isPresent();
	}

	private static boolean isOwn(final I_M_Tour_Instance tourInstance, final CTRun run, final Map<TourInstanceId, CTRun> runsOfInstances)
	{
		final CTRun runOfInstance = runsOfInstances.get(toTourInstanceId(tourInstance));
		return runOfInstance == null || run.isSameRun(runOfInstance);
	}

	private static TourInstanceId toTourInstanceId(final I_M_Tour_Instance tourInstance)
	{
		return TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID());
	}

	private static ImmutableSet<TourInstanceId> toTourInstanceIds(final List<I_M_Tour_Instance> tourInstances)
	{
		return tourInstances.stream().map(CTTourInstanceRepository::toTourInstanceId).collect(ImmutableSet.toImmutableSet());
	}
}
