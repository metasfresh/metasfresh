package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTTourType;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.UpperCaseQueryFilterModifier;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * The return pickups ({@code M_ReturnPickup}) with their Connect-Transport stop state.
 * <p>
 * Repository Tables: M_ReturnPickup (read, insert, update), CT_Send_Planning (read only)
 * Repository Cluster: ReturnPickupRepository, CTSendRepository (writes CT_Send_Planning, the snapshot of a send)
 */
@Repository
public class ReturnPickupRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull
	public I_M_ReturnPickup getById(@NonNull final ReturnPickupId id)
	{
		return InterfaceWrapperHelper.loadNotNull(id, I_M_ReturnPickup.class);
	}

	/** @return the pickups in the order of the given ids, loaded with one query */
	@NonNull
	public ImmutableList<I_M_ReturnPickup> getByIds(@NonNull final Collection<ReturnPickupId> ids)
	{
		final ImmutableMap<Integer, I_M_ReturnPickup> pickupsById = Maps.uniqueIndex(
				InterfaceWrapperHelper.loadByRepoIdAwares(ImmutableSet.copyOf(ids), I_M_ReturnPickup.class),
				I_M_ReturnPickup::getM_ReturnPickup_ID);
		return ids.stream()
				.map(id -> {
					final I_M_ReturnPickup pickup = pickupsById.get(id.getRepoId());
					return pickup != null ? pickup : throwNotFound(id);
				})
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * {@code SELECT … FOR NO KEY UPDATE} of the stored row: blocks until a concurrent writer of the pickup (e.g. a send) has committed and
	 * returns its stored status, not the one of a record read before. The lock is held until the end of the current transaction.
	 */
	@NonNull
	public ReturnPickupStatus getStoredStatusForUpdate(@NonNull final ReturnPickupId id)
	{
		final I_M_ReturnPickup stored = queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID, id)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.firstOnly(I_M_ReturnPickup.class);
		if (stored == null)
		{
			throwNotFound(id);
		}
		return ReturnPickupStatus.ofCode(stored.getReturnPickupStatus());
	}

	/** @return the active pickups a send may take: open ones, and sent ones whose run was not finally sent */
	@NonNull
	public Stream<I_M_ReturnPickup> streamSelectable()
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_ReturnPickup.COLUMNNAME_ReturnPickupStatus, ReturnPickupStatus.OPEN.getCode(), ReturnPickupStatus.SENT.getCode())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent, false)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.iterateAndStream();
	}

	/** @return the active pickups of the stop: they carry the key (case-insensitive) and the run date */
	@NonNull
	public List<I_M_ReturnPickup> getByStopKey(@NonNull final LocalDate runDate, @NonNull final String stopKey)
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.list(I_M_ReturnPickup.class);
	}

	/** @return the active pickups that went with the final send of the run */
	@NonNull
	public List<I_M_ReturnPickup> getFinallySentOfRun(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_TourType, tourType.getCode())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent, true)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.list(I_M_ReturnPickup.class);
	}

	/** @return {@code true} if a send's snapshot ({@code CT_Send_Planning}) names the pickup, i.e. it was sent at least once */
	public boolean existsInSnapshot(@NonNull final ReturnPickupId id)
	{
		return queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_ReturnPickup_ID, id)
				.create()
				.anyMatch();
	}

	public void save(@NonNull final I_M_ReturnPickup pickup)
	{
		InterfaceWrapperHelper.saveRecord(pickup);
	}

	private static I_M_ReturnPickup throwNotFound(@NonNull final ReturnPickupId id)
	{
		throw new AdempiereException("No return pickup found for " + id);
	}
}
