package de.metas.connecttransport.send;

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
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Optional;
import java.util.List;

/**
 * The tour instance of a Connect-Transport run (run date and tour type): an active {@code M_Tour_Instance} of an active tour of that
 * tour type, keyed by the run date ({@code DeliveryDate}), without a shipper transportation. A tour instance of a shipper transportation
 * on the same date belongs to the standard tour planning, not to the run.
 * <p>
 * Repository Tables: M_Tour_Instance (read, create, update, row lock), M_Tour (read)
 * Repository Cluster: CTTourInstanceRepository
 */
@Repository
public class CTTourInstanceRepository
{
	public static final AdMessageKey MSG_NoTourForTourType = AdMessageKey.of("de.metas.connecttransport.NoTourForTourType");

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
	public List<I_M_Tour_Instance> getByRun(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryByRun(runDate, tourType).create().list(I_M_Tour_Instance.class);
	}

	/** @return {@code true} if the run has a tour instance with {@code CT_FinalSentAt} */
	public boolean isFinallySent(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryByRun(runDate, tourType)
				.addNotNull(I_M_Tour_Instance.COLUMNNAME_CT_FinalSentAt)
				.create()
				.anyMatch();
	}

	/** @return {@code true} if the run has a tour instance without {@code CT_FinalSentAt} */
	public boolean hasInstanceWithoutFinalSend(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryByRun(runDate, tourType)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_CT_FinalSentAt, null)
				.create()
				.anyMatch();
	}

	/**
	 * @return the run's tour instance: the one of the configured run tour of the tour type ({@link #getRunTourId}); created for that tour if
	 * it has none yet
	 * @throws AdempiereException if no active run tour is configured for the tour type
	 */
	public I_M_Tour_Instance getOrCreateByRun(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		final I_M_Tour tour = getRunTourId(tourType)
				.map(this::getTourByIdOrNull)
				.filter(I_M_Tour::isActive)
				.orElseThrow(() -> new AdempiereException(MSG_NoTourForTourType, tourType.getCode(), getRunTourSysConfigName(tourType)));

		final I_M_Tour_Instance existing = queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, tour.getM_Tour_ID())
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, toRunDateTimestamp(runDate))
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_ShipperTransportation_ID, null)
				.orderBy(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID)
				.create()
				.first(I_M_Tour_Instance.class);
		if (existing != null)
		{
			return existing;
		}

		final I_M_Tour_Instance created = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		created.setAD_Org_ID(tour.getAD_Org_ID());
		created.setM_Tour_ID(tour.getM_Tour_ID());
		created.setDeliveryDate(toRunDateTimestamp(runDate));
		InterfaceWrapperHelper.saveRecord(created);
		return created;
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

	/** the instances of the run tour of the tour type on the run date; none if no run tour is configured */
	private IQueryBuilder<I_M_Tour_Instance> queryByRun(final LocalDate runDate, final CTTourType tourType)
	{
		// -1 matches no tour: without a configured run tour the run has no instance
		final int runTourRepoId = getRunTourId(tourType).map(TourId::getRepoId).orElse(-1);
		return queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, toRunDateTimestamp(runDate))
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_ShipperTransportation_ID, null)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, runTourRepoId)
				.orderBy(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID);
	}

	/** The tour instance of a run is keyed by the run date. */
	private static Timestamp toRunDateTimestamp(final LocalDate runDate)
	{
		return TimeUtil.asTimestamp(runDate);
	}
}
