package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.i18n.AdMessageKey;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import org.adempiere.service.ISysConfigBL;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.List;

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
 * Repository Cluster: CTTourInstanceRepository, CTSendRepository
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
		return findOwnInstances(run);
	}

	/** @return {@code true} if the run has a tour instance with {@code CT_FinalSentAt} */
	public boolean isFinallySent(@NonNull final CTRun run)
	{
		return findOwnInstances(run).stream().anyMatch(tourInstance -> tourInstance.getCT_FinalSentAt() != null);
	}

	/** @return {@code true} if the run has a tour instance without {@code CT_FinalSentAt} */
	public boolean hasInstanceWithoutFinalSend(@NonNull final CTRun run)
	{
		return findOwnInstances(run).stream().anyMatch(tourInstance -> tourInstance.getCT_FinalSentAt() == null);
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

		final CTRun takingRun = findTakingRun(run).orElse(null);
		if (takingRun != null)
		{
			throw new CTRunDeliveryDateTakenException(run, takingRun);
		}
		final List<I_M_Tour_Instance> ownInstances = findOwnInstances(run);
		if (!ownInstances.isEmpty())
		{
			return ownInstances.get(0);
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
		return Optional.ofNullable(queryBL.createQueryBuilder(I_CT_Send.class)
						.addEqualsFilter(I_CT_Send.COLUMNNAME_M_Tour_Instance_ID, tourInstanceId)
						.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
						.create()
						.first(I_CT_Send.class))
				.map(CTRun::ofSend);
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
	 * @return the run's instances: those {@link #findInstancesAtKey at the run's key} that have no send yet (created in this transaction, before
	 * its first {@code CT_Send}) or whose earliest send is of this run
	 */
	List<I_M_Tour_Instance> findOwnInstances(final CTRun run)
	{
		return findInstancesAtKey(run).stream()
				.filter(tourInstance -> getRunOfInstance(tourInstance).map(run::isSameRun).orElse(true))
				.collect(ImmutableList.toImmutableList());
	}

	/** @return the other run an instance {@link #findInstancesAtKey at the run's key} belongs to, if any */
	Optional<CTRun> findTakingRun(final CTRun run)
	{
		return findInstancesAtKey(run).stream()
				.map(tourInstance -> getRunOfInstance(tourInstance).orElse(null))
				.filter(otherRun -> otherRun != null && !run.isSameRun(otherRun))
				.findFirst();
	}

	private Optional<CTRun> getRunOfInstance(final I_M_Tour_Instance tourInstance)
	{
		return getRunOfTourInstance(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()));
	}

	/**
	 * @return the instances of the run tour of the run's tour type on the run's delivery date, without a shipper transportation, ordered by
	 * {@code M_Tour_Instance_ID}; none if no run tour is configured
	 */
	private List<I_M_Tour_Instance> findInstancesAtKey(final CTRun run)
	{
		// -1 matches no tour: without a configured run tour the run has no instance
		final int runTourRepoId = getRunTourId(run.getTourType()).map(TourId::getRepoId).orElse(-1);
		return queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, TimeUtil.asTimestamp(run.getDeliveryDate()))
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_ShipperTransportation_ID, null)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, runTourRepoId)
				.orderBy(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID)
				.create()
				.list(I_M_Tour_Instance.class);
	}
}
