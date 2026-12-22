package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.lock.api.ILock;
import de.metas.lock.api.ILockManager;
import de.metas.lock.api.LockOwner;
import de.metas.lock.exceptions.LockFailedException;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.NonNull;
import com.google.common.collect.ImmutableList;
import org.adempiere.ad.dao.impl.UpperCaseQueryFilterModifier;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.impl.CompareQueryFilter;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * A Connect-Transport send ({@code CT_Send}) and its snapshot ({@code CT_Send_Planning}): the delivery plannings of its file
 * (read through {@link CTDeliveryPlanningRepository#getPlanningsOfFile}). The sends of one upload file are linked by {@code CT_FileSend_ID}.
 * <p>
 * Repository Tables: CT_Send (read, create, update), CT_Send_Planning (read, create, delete)
 * Repository Cluster: CTSendRepository, CTDeliveryPlanningRepository (reads CT_Send_Planning to find the plannings of a send's file),
 * CTTourInstanceRepository (reads CT_Send to find the run of a tour instance)
 */
@Repository
public class CTSendRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final ILockManager lockManager = Services.get(ILockManager.class);

	@NonNull
	public I_CT_Send getById(@NonNull final CTSendId ctSendId)
	{
		return InterfaceWrapperHelper.loadNotNull(ctSendId, I_CT_Send.class);
	}

	/** Re-reads the record (it may have been changed by the transaction that held a lock the caller waited for). */
	public void refresh(@NonNull final I_CT_Send send)
	{
		InterfaceWrapperHelper.refresh(send);
	}

	public void save(@NonNull final I_CT_Send send)
	{
		InterfaceWrapperHelper.saveRecord(send);
	}

	/**
	 * @param fileSendId the send of the upload file the new send goes into; {@code null}: the new send starts a file of its own (it links to itself)
	 * @return a new pending ({@code P}) send of the run of the given tour instance; its {@code DocumentNo} is assigned from the document sequence on save
	 */
	@NonNull
	public I_CT_Send createPending(
			@NonNull final I_M_Tour_Instance tourInstance,
			@NonNull final CTDueSend dueSend,
			final int stopCount,
			@Nullable final CTSendId fileSendId)
	{
		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setAD_Org_ID(tourInstance.getAD_Org_ID());
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(dueSend.getRunDate()));
		send.setDeliveryDate(TimeUtil.asTimestamp(dueSend.getDeliveryDate()));
		send.setCT_TourType(dueSend.getTourType().getCode());
		send.setIsCT_Final(dueSend.isFinal());
		send.setCT_SlotStart(Timestamp.from(dueSend.getSlotStart()));
		send.setCT_SendStatus(CTSendStatus.PENDING.getCode());
		send.setCT_StopCount(stopCount);
		send.setCT_FileSend_ID(CTSendId.toRepoId(fileSendId));
		InterfaceWrapperHelper.saveRecord(send);
		if (fileSendId == null)
		{
			send.setCT_FileSend_ID(send.getCT_Send_ID());
			InterfaceWrapperHelper.saveRecord(send);
		}
		return send;
	}

	/**
	 * @return the sends of the upload file the given send is part of, in send order; just the given send if it has no file link (a send made
	 * before sends were grouped into files)
	 */
	@NonNull
	public ImmutableList<CTSendId> getSendIdsOfFile(@NonNull final I_CT_Send send)
	{
		final CTSendId fileSendId = CTSendId.ofRepoIdOrNull(send.getCT_FileSend_ID());
		if (fileSendId == null)
		{
			return ImmutableList.of(CTSendId.ofRepoId(send.getCT_Send_ID()));
		}

		return queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_FileSend_ID, fileSendId)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.listIds(CTSendId::ofRepoId);
	}

	/**
	 * Did metasfresh issue the stop key? Yes if the snapshot of a send holds it, case-insensitive like the lookup of the planning by its key.
	 * The snapshot keeps the key as issued after a re-entry or a re-keying cleared it from the planning, and whatever happened to the address since.
	 */
	public boolean existsInSnapshotByStopKey(@NonNull final String stopKey)
	{
		return queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance)
				.create()
				.anyMatch();
	}

	/** Writes the snapshot of the send: one {@code CT_Send_Planning} per given planning. */
	public void saveSnapshot(@NonNull final I_CT_Send send, @NonNull final Map<DeliveryPlanningId, CTStopKey> stopKeysByPlanningId)
	{
		for (final Map.Entry<DeliveryPlanningId, CTStopKey> entry : stopKeysByPlanningId.entrySet())
		{
			final DeliveryPlanningId planningId = entry.getKey();
			final I_CT_Send_Planning snapshotLine = InterfaceWrapperHelper.newInstance(I_CT_Send_Planning.class);
			snapshotLine.setAD_Org_ID(send.getAD_Org_ID());
			snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
			snapshotLine.setM_Delivery_Planning_ID(planningId.getRepoId());
			snapshotLine.setCT_StopKey(entry.getValue().getAsString());
			InterfaceWrapperHelper.saveRecord(snapshotLine);
		}
	}

	/** Deletes the snapshot rows of the given plannings in the given send. */
	public void deleteSnapshotLines(@NonNull final I_CT_Send send, @NonNull final Collection<DeliveryPlanningId> planningIds)
	{
		if (planningIds.isEmpty())
		{
			return;
		}
		queryBL.createQueryBuilder(I_CT_Send_Planning.class, send)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
				.addInArrayFilter(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, planningIds)
				.create()
				.deleteDirectly();
	}

	/** Deletes the snapshot rows of the given send, in the send's transaction. */
	public void deleteSnapshotOf(@NonNull final I_CT_Send send)
	{
		queryBL.createQueryBuilder(I_CT_Send_Planning.class, send)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
				.create()
				.deleteDirectly();
	}

	/** Deletes the snapshot rows of the given planning (in every send), in the planning's transaction. */
	public void deleteSnapshotOf(@NonNull final I_M_Delivery_Planning planning)
	{
		queryBL.createQueryBuilder(I_CT_Send_Planning.class, planning)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, planning.getM_Delivery_Planning_ID())
				.create()
				.deleteDirectly();
	}

	/**
	 * @return the latest succeeded send of the same run (tour instance) before the given send: the last file of the run Connect-Transport
	 * received
	 */
	@NonNull
	public Optional<I_CT_Send> getLatestSucceededBefore(@NonNull final I_CT_Send send)
	{
		return Optional.ofNullable(queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_M_Tour_Instance_ID, send.getM_Tour_Instance_ID())
				// U: the file was sent completely, Connect-Transport most probably has it
				.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.SENT, CTSendStatus.RESULT_UNKNOWN)
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, CompareQueryFilter.Operator.LESS, send.getCT_Send_ID())
				.orderByDescending(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.first(I_CT_Send.class));
	}

	/** @return {@code true} if the run (tour instance) has a send without stops after {@code from} and before {@code to}, of any status */
	public boolean hasEmptySendBetween(@NonNull final I_CT_Send from, @NonNull final I_CT_Send to)
	{
		return queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_M_Tour_Instance_ID, to.getM_Tour_Instance_ID())
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, CompareQueryFilter.Operator.GREATER, from.getCT_Send_ID())
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, CompareQueryFilter.Operator.LESS, to.getCT_Send_ID())
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_StopCount, 0)
				.create()
				.anyMatch();
	}

	/**
	 * @return the run as its earliest {@code CT_Send} (lowest {@code CT_Send_ID}) froze it, with the delivery date of that send; empty if the
	 * run has no send yet
	 */
	public Optional<CTRun> getRunIfSent(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return Optional.ofNullable(queryBL.createQueryBuilder(I_CT_Send.class)
						.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
						.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
						.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
						.create()
						.first(I_CT_Send.class))
				.map(CTRun::ofSend);
	}

	/** Reads committed data (out of transaction). @return {@code true} if the run has a final send that is pending or succeeded */
	public boolean hasFinalSendPendingOrSucceeded(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.SENT, CTSendStatus.RESULT_UNKNOWN, CTSendStatus.PENDING)
				.create()
				.anyMatch();
	}

	/**
	 * Reads committed data (out of transaction). @return {@code true} if the run has a failed final send that Connect-Transport rejected in a way a
	 * retry cannot change (status {@code R}, HTTP 4xx); the final send is not retried automatically
	 */
	public boolean hasFinalSendRejectedWithoutRetry(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.REJECTED)
				.create()
				.anyMatch();
	}

	/**
	 * Reads committed data (out of transaction). @return {@code true} if an earlier send of the same run (tour instance) already failed ({@code E}) with
	 * exactly the given message: a failure that repeats at every retry
	 */
	public boolean hasEarlierFailedSendWithMessage(@NonNull final I_CT_Send send, @NonNull final String errorMsg)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_M_Tour_Instance_ID, send.getM_Tour_Instance_ID())
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, CompareQueryFilter.Operator.LESS, send.getCT_Send_ID())
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.ERROR)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_ErrorMsg, errorMsg)
				.create()
				.anyMatch();
	}

	/**
	 * Reads committed data (out of transaction). @return the sends whose upload awaited its answer (see {@link #hasUploadAwaitingResponse}) but was
	 * exported before {@code exportedBefore}: no answer is to be expected any more
	 */
	@NonNull
	public ImmutableList<I_CT_Send> getUploadsWithoutResponseSince(@NonNull final Instant exportedBefore)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.PENDING)
				.addNotNull(I_CT_Send.COLUMNNAME_CT_ExportedAt)
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_ExportedAt, CompareQueryFilter.Operator.LESS, Timestamp.from(exportedBefore))
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.listImmutable(I_CT_Send.class);
	}

	/** Reads committed data (out of transaction). @return {@code true} if the run has a send (of any status) of the given slot and kind */
	public boolean hasSend(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType, @NonNull final Instant slotStart, final boolean isFinal)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SlotStart, Timestamp.from(slotStart))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, isFinal)
				.create()
				.anyMatch();
	}

	/**
	 * Takes the lock that makes "no upload awaits its response" and "create and export the next send" one step across all callers (scheduler
	 * ticks, manual actions, application instances): the caller holds it from its check until the outcome of its export is stored and then
	 * {@link ILock#unlockAll() releases} it. A lock left behind by a crashed instance is cleaned up automatically.
	 *
	 * @return the lock; empty if another caller holds it, i.e. an upload is being sent right now
	 */
	@NonNull
	public Optional<ILock> tryLockUploads()
	{
		try
		{
			return Optional.of(lockManager
					.lock()
					.setOwner(LockOwner.newOwner("CTUpload"))
					.setFailIfAlreadyLocked(true)
					.setAutoCleanup(true)
					.addRecord(TableRecordReference.of(I_CT_Send.Table_Name, 0))
					.acquire());
		}
		catch (final LockFailedException e)
		{
			return Optional.empty();
		}
	}

	/**
	 * Reads committed data (out of transaction). The upload of a send is awaiting its answer while the send is pending ({@code P}) and its export was
	 * invoked at {@code exportedAfter} or later ({@code CT_ExportedAt}, set with the outcome of the invocation).
	 *
	 * @return {@code true} if a send's upload awaits its answer
	 */
	public boolean hasUploadAwaitingResponse(@NonNull final Instant exportedAfter)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.PENDING)
				.addNotNull(I_CT_Send.COLUMNNAME_CT_ExportedAt)
				.addCompareFilter(I_CT_Send.COLUMNNAME_CT_ExportedAt, CompareQueryFilter.Operator.GREATER_OR_EQUAL, Timestamp.from(exportedAfter))
				.create()
				.anyMatch();
	}

	/** @return the send whose {@code AD_PInstance_ID} is the given one (the lowest {@code CT_Send_ID} if several) */
	@NonNull
	public Optional<I_CT_Send> findByPInstanceId(@NonNull final PInstanceId pInstanceId)
	{
		return Optional.ofNullable(queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_AD_PInstance_ID, pInstanceId)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.first(I_CT_Send.class));
	}

	@Nullable
	public I_CT_Send getByIdOrNull(@NonNull final CTSendId ctSendId)
	{
		return queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, ctSendId)
				.create()
				.first(I_CT_Send.class);
	}
}
