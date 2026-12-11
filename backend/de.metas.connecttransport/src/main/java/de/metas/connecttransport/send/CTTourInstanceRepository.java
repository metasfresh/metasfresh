package de.metas.connecttransport.send;

import de.metas.i18n.AdMessageKey;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.IQuery;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.LocalDate;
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

	private final IQueryBL queryBL = Services.get(IQueryBL.class);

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
	 * @return the run's tour instance: the one of the first active tour of the tour type (lowest {@code M_Tour_ID}); created for that tour if
	 * it has none yet
	 * @throws AdempiereException if no active tour has the tour type
	 */
	public I_M_Tour_Instance getOrCreateByRun(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		final I_M_Tour tour = toursOfType(tourType)
				.orderBy(I_M_Tour.COLUMNNAME_M_Tour_ID)
				.create()
				.first(I_M_Tour.class);
		if (tour == null)
		{
			throw new AdempiereException(MSG_NoTourForTourType, tourType.getCode());
		}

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

	private IQueryBuilder<I_M_Tour_Instance> queryByRun(final LocalDate runDate, final CTTourType tourType)
	{
		final IQuery<I_M_Tour> toursOfType = toursOfType(tourType).create();
		return queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, toRunDateTimestamp(runDate))
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_ShipperTransportation_ID, null)
				.addInSubQueryFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, I_M_Tour.COLUMNNAME_M_Tour_ID, toursOfType)
				.orderBy(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID);
	}

	private IQueryBuilder<I_M_Tour> toursOfType(final CTTourType tourType)
	{
		return queryBL.createQueryBuilder(I_M_Tour.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Tour.COLUMNNAME_CT_TourType, tourType.getCode());
	}

	/** The tour instance of a run is keyed by the run date. */
	private static Timestamp toRunDateTimestamp(final LocalDate runDate)
	{
		return TimeUtil.asTimestamp(runDate);
	}
}
