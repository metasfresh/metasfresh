package de.metas.connecttransport.pickup;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.connecttransport.send.CTTourType;
import de.metas.inout.InOutId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.UpperCaseQueryFilterModifier;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.sql.Timestamp;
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
	 * @return the stored status, read under the row lock ({@link #getForUpdate}): after a concurrent send has committed, not the status of a
	 * record read before
	 */
	@NonNull
	public ReturnPickupStatus getStoredStatusForUpdate(@NonNull final ReturnPickupId id)
	{
		return ReturnPickupStatus.ofCode(getForUpdate(id).getReturnPickupStatus());
	}

	/**
	 * {@code SELECT … FOR NO KEY UPDATE} of the stored row: blocks until a concurrent writer of the pickup has committed and returns the row as
	 * it is stored then. The lock is held until the end of the current transaction.
	 */
	@NonNull
	private I_M_ReturnPickup getForUpdate(@NonNull final ReturnPickupId id)
	{
		final I_M_ReturnPickup stored = queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID, id)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.firstOnly(I_M_ReturnPickup.class);
		return stored != null ? stored : throwNotFound(id);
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

	/**
	 * {@link #getByStopKey} under the row locks ({@code SELECT … FOR NO KEY UPDATE}): blocks until a concurrent writer of those pickups has committed,
	 * and a pickup re-keyed by it meanwhile is not returned.
	 */
	@NonNull
	public List<I_M_ReturnPickup> getByStopKeyForUpdate(@NonNull final LocalDate runDate, @NonNull final String stopKey)
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.list(I_M_ReturnPickup.class);
	}

	/**
	 * @return the pickups, active or not, that went with the final send of the run and are still sent ({@code S}): an inactive one is in no
	 * file any more, so the re-upload releases it
	 */
	@NonNull
	public List<I_M_ReturnPickup> getFinallySentOfRun(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_ReturnPickupStatus, ReturnPickupStatus.SENT.getCode())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_TourType, tourType.getCode())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent, true)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.list(I_M_ReturnPickup.class);
	}

	/** @return the sent pickups keyed for the run (run date and tour type) whose run was not finally sent, active or not */
	@NonNull
	public Stream<I_M_ReturnPickup> streamSentNotFinallySent(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		// also an inactive one: it is in no file any more, so it must leave the run as well
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_ReturnPickupStatus, ReturnPickupStatus.SENT.getCode())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_TourType, tourType.getCode())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_IsCT_FinalSent, false)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.iterateAndStream();
	}

	/**
	 * @return the pickups of the send's snapshot that are still keyed for the send's run, in pickup id order: one that left the run since
	 * (cancelled, CT cancel, left out of a later send) is not in the send's file
	 */
	@NonNull
	public List<I_M_ReturnPickup> getPickupsOfFile(@NonNull final I_CT_Send send)
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID, I_CT_Send_Planning.COLUMNNAME_M_ReturnPickup_ID,
						queryBL.createQueryBuilder(I_CT_Send_Planning.class)
								.addOnlyActiveRecordsFilter()
								.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
								.create())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_RunDate, send.getCT_RunDate())
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_TourType, send.getCT_TourType())
				.addNotNull(I_M_ReturnPickup.COLUMNNAME_CT_StopKey)
				.orderBy(I_M_ReturnPickup.COLUMNNAME_M_ReturnPickup_ID)
				.create()
				.list(I_M_ReturnPickup.class);
	}

	/**
	 * Remembers the send that keyed the pickup ({@link #markSent} ran before the send existed): on the stored row, not on a record read before
	 * {@code markSent} wrote it.
	 */
	public void setSendId(@NonNull final ReturnPickupId id, @NonNull final CTSendId sendId)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		stored.setCT_Send_ID(sendId.getRepoId());
		save(stored);
	}

	/**
	 * The pickup leaves its run, compare-and-set on the stored row under its row lock: only if it is still sent with the given run, not finally
	 * sent and - if given - keyed by the given send (a send of a later-delivering run may have re-keyed it since the caller read it). It goes
	 * back to open, without key, run date, delivery date, tour type and send, so a later delivery to its address takes it.
	 *
	 * @return {@code false} if the pickup was left as it is
	 */
	public boolean leaveRun(@NonNull final ReturnPickupId id, @NonNull final CTRun run, @Nullable final CTSendId keyedBySend)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		if (!isSentWith(stored, run)
				|| stored.isCT_FinalSent()
				|| (keyedBySend != null && stored.getCT_Send_ID() != keyedBySend.getRepoId()))
		{
			return false;
		}
		clearRun(stored);
		return true;
	}

	/**
	 * The upload of the run's final send (or re-upload) succeeded: the pickup is finally sent, compare-and-set on the stored row: only if it is
	 * still sent with that run (not cancelled or reported by CT meanwhile).
	 *
	 * @return {@code false} if the pickup was left as it is
	 */
	public boolean markFinallySent(@NonNull final ReturnPickupId id, @NonNull final CTRun run)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		if (!isSentWith(stored, run))
		{
			return false;
		}
		if (!stored.isCT_FinalSent())
		{
			stored.setIsCT_FinalSent(true);
			save(stored);
		}
		return true;
	}

	/**
	 * The re-upload of the run leaves out a finally sent pickup (its address has no delivery in the file any more): compare-and-set, only if it is
	 * still sent with that run, finally sent and - if given - keyed by the given send. It goes back to open, without key, run date, delivery date, tour type, send and final flag, so a
	 * later delivery to its address takes it.
	 *
	 * @return {@code false} if the pickup was left as it is
	 */
	public boolean leaveFinallySentRun(@NonNull final ReturnPickupId id, @NonNull final CTRun run, @Nullable final CTSendId keyedBySend)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		if (!isSentWith(stored, run)
				|| !stored.isCT_FinalSent()
				|| (keyedBySend != null && stored.getCT_Send_ID() != keyedBySend.getRepoId()))
		{
			return false;
		}
		stored.setIsCT_FinalSent(false);
		clearRun(stored);
		return true;
	}

	/**
	 * The re-upload carries a finally sent pickup with the depot now delivering its address: compare-and-set, only if it is still sent with that
	 * run and finally sent; the final flag stays.
	 *
	 * @return {@code false} if the pickup was left as it is
	 */
	public boolean reKeyFinallySent(@NonNull final ReturnPickupId id, @NonNull final CTRun run, @NonNull final CTStopKey stopKey)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		if (!isSentWith(stored, run) || !stored.isCT_FinalSent())
		{
			return false;
		}
		stored.setCT_StopKey(stopKey.getAsString());
		save(stored);
		return true;
	}

	private static boolean isSentWith(@NonNull final I_M_ReturnPickup stored, @NonNull final CTRun run)
	{
		final CTRun storedRun = CTRun.ofReturnPickupOrNull(stored);
		return ReturnPickupStatus.SENT.getCode().equals(stored.getReturnPickupStatus())
				&& storedRun != null
				&& storedRun.isSameRun(run);
	}

	private void clearRun(@NonNull final I_M_ReturnPickup stored)
	{
		stored.setReturnPickupStatus(ReturnPickupStatus.OPEN.getCode());
		stored.setCT_StopKey(null);
		stored.setCT_RunDate(null);
		stored.setCT_DeliveryDate(null);
		stored.setCT_TourType(null);
		stored.setCT_Send_ID(CTSendId.toRepoId(null));
		save(stored);
	}

	/** @return {@code true} if a send's snapshot ({@code CT_Send_Planning}) names the pickup, i.e. it was sent at least once */
	public boolean existsInSnapshot(@NonNull final ReturnPickupId id)
	{
		return queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_ReturnPickup_ID, id)
				.create()
				.anyMatch();
	}

	/**
	 * Keys the pickup into the run's send, compare-and-set on the stored row under its row lock: only if the row was not changed
	 * since it was selected ({@code Updated}) and its stored status is open, sent with the same run, or sent with a run that delivers earlier
	 * ({@link CTRun#deliversBefore}) and was not finally sent. Sets the status, key, run and delivery date and tour type; clears the re-entry run date and the final flag.
	 *
	 * @return {@code false} if the pickup was left as it is (the caller leaves it out of the file)
	 */
	public boolean markSent(
			@NonNull final ReturnPickupId id,
			@NonNull final Timestamp updatedAsRead,
			@NonNull final CTStopKey stopKey,
			@NonNull final CTRun run)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		if (!updatedAsRead.equals(stored.getUpdated()) || !isSendable(stored, run))
		{
			return false;
		}

		stored.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		stored.setCT_StopKey(stopKey.getAsString());
		stored.setCT_RunDate(TimeUtil.asTimestamp(run.getRunDate()));
		stored.setCT_DeliveryDate(TimeUtil.asTimestamp(run.getDeliveryDate()));
		stored.setCT_TourType(run.getTourType().getCode());
		stored.setCT_ReEntryFromRunDate(null);
		stored.setIsCT_FinalSent(false);
		save(stored);
		return true;
	}

	private static boolean isSendable(@NonNull final I_M_ReturnPickup stored, @NonNull final CTRun run)
	{
		final ReturnPickupStatus status = ReturnPickupStatus.ofCode(stored.getReturnPickupStatus());
		if (status == ReturnPickupStatus.OPEN)
		{
			return true;
		}
		if (status != ReturnPickupStatus.SENT)
		{
			return false;
		}
		final CTRun storedRun = CTRun.ofReturnPickupOrNull(stored);
		if (storedRun == null)
		{
			return false;
		}
		return storedRun.isSameRun(run)
				|| (storedRun.deliversBefore(run) && !stored.isCT_FinalSent());
	}

	/**
	 * Cancels the pickup if its stored status is the expected one and - if given - it is still keyed to the expected run (a send of a
	 * later-delivering run may have re-keyed it since it was read): status cancelled, key cleared.
	 */
	public boolean markCancelled(@NonNull final ReturnPickupId id, @NonNull final ReturnPickupStatus expectedStatus, @Nullable final CTRun expectedRun)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		final CTRun storedRun = CTRun.ofReturnPickupOrNull(stored);
		if (!expectedStatus.getCode().equals(stored.getReturnPickupStatus())
				|| (expectedRun != null && (storedRun == null || !storedRun.isSameRun(expectedRun))))
		{
			return false;
		}
		stored.setReturnPickupStatus(ReturnPickupStatus.CANCELLED.getCode());
		stored.setCT_StopKey(null);
		save(stored);
		return true;
	}

	/**
	 * Marks the pickup received with the created customer return if its stored status is the expected one and - if given - it is still keyed to the
	 * expected run (a send of a later-delivering run may have re-keyed it since it was read).
	 */
	public boolean markReceived(
			@NonNull final ReturnPickupId id,
			@NonNull final ReturnPickupStatus expectedStatus,
			@Nullable final CTRun expectedRun,
			@NonNull final InOutId customerReturnId)
	{
		final I_M_ReturnPickup stored = getForUpdate(id);
		final CTRun storedRun = CTRun.ofReturnPickupOrNull(stored);
		if (!expectedStatus.getCode().equals(stored.getReturnPickupStatus())
				|| (expectedRun != null && (storedRun == null || !storedRun.isSameRun(expectedRun))))
		{
			return false;
		}
		stored.setReturnPickupStatus(ReturnPickupStatus.RECEIVED.getCode());
		stored.setReturn_InOut_ID(customerReturnId.getRepoId());
		save(stored);
		return true;
	}

	/**
	 * CT reported the pickup done (customer side, the caller holds the run's lock): picked up, with the code, the time of the result and the last
	 * event. The same event again changes nothing.
	 */
	public void markPickedUp(@NonNull final I_M_ReturnPickup pickup, @NonNull final Timestamp eventAt, final int resultCode)
	{
		if (ReturnPickupStatus.PICKED_UP.getCode().equals(pickup.getReturnPickupStatus())
				&& pickup.getCT_ResultCode() == resultCode
				&& eventAt.equals(pickup.getCT_ResultAt())
				&& eventAt.equals(pickup.getCT_LastEventAt()))
		{
			return;
		}
		pickup.setReturnPickupStatus(ReturnPickupStatus.PICKED_UP.getCode());
		pickup.setCT_ResultCode(resultCode);
		pickup.setCT_ResultAt(eventAt);
		pickup.setCT_LastEventAt(eventAt);
		save(pickup);
	}

	/**
	 * CT reported the sent pickup not done (the caller holds the run's lock): open again, it leaves the run (key, run date, delivery date, tour type,
	 * send and final flag cleared) and goes with a later delivery to its address, not with a later send of this run ({@code CT_ReEntryFromRunDate}).
	 * The code, the time of the result and the last event are kept.
	 */
	public void reopenAfterCTCancel(@NonNull final I_M_ReturnPickup pickup, @NonNull final LocalDate runDate, @NonNull final Timestamp eventAt, final int resultCode)
	{
		pickup.setCT_ResultCode(resultCode);
		pickup.setCT_ResultAt(eventAt);
		pickup.setCT_LastEventAt(eventAt);
		pickup.setCT_ReEntryFromRunDate(TimeUtil.asTimestamp(runDate));
		pickup.setIsCT_FinalSent(false);
		clearRun(pickup);
	}

	/** @return {@code true} if a pickup at the address carries this last event and code: a cancel of CT that was applied already */
	public boolean existsWithLastEvent(final int bpartnerLocationRepoId, @NonNull final Timestamp eventAt, final int resultCode)
	{
		return queryBL.createQueryBuilder(I_M_ReturnPickup.class)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_C_BPartner_Location_ID, bpartnerLocationRepoId)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_LastEventAt, eventAt)
				.addEqualsFilter(I_M_ReturnPickup.COLUMNNAME_CT_ResultCode, resultCode)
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
