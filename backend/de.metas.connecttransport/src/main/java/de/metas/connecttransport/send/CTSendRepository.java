package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inout.ShipmentScheduleId;
import de.metas.process.PInstanceId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.IQuery;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A Connect-Transport send ({@code CT_Send}) and its snapshot ({@code CT_Send_Planning}): the delivery plannings of its file.
 * <p>
 * Repository Tables: CT_Send (read, create, update), CT_Send_Planning (read, create, delete), M_Delivery_Planning (read), M_Picking_Job_Line (read)
 * Repository Cluster: CTSendRepository
 */
@Repository
public class CTSendRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull
	public I_CT_Send getById(@NonNull final CTSendId ctSendId)
	{
		return InterfaceWrapperHelper.load(ctSendId, I_CT_Send.class);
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

	/** @return a new pending ({@code P}) send of the run of the given tour instance; its {@code DocumentNo} is assigned from the document sequence on save */
	@NonNull
	public I_CT_Send createPending(
			@NonNull final I_M_Tour_Instance tourInstance,
			@NonNull final CTDueSend dueSend,
			final boolean isReUpload,
			final int stopCount)
	{
		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setAD_Org_ID(tourInstance.getAD_Org_ID());
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(dueSend.getRunDate()));
		send.setDeliveryDate(TimeUtil.asTimestamp(dueSend.getDeliveryDate()));
		send.setCT_TourType(dueSend.getTourType().getCode());
		send.setIsCT_Final(dueSend.isFinal());
		send.setIsCT_ReUpload(isReUpload);
		send.setCT_SlotStart(Timestamp.from(dueSend.getSlotStart()));
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
		send.setCT_StopCount(stopCount);
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	/** Writes the snapshot of the send: one {@code CT_Send_Planning} per given planning. */
	public void saveSnapshot(@NonNull final I_CT_Send send, @NonNull final Collection<DeliveryPlanningId> planningIds)
	{
		for (final DeliveryPlanningId planningId : planningIds)
		{
			final I_CT_Send_Planning snapshotLine = InterfaceWrapperHelper.newInstance(I_CT_Send_Planning.class);
			snapshotLine.setAD_Org_ID(send.getAD_Org_ID());
			snapshotLine.setCT_Send_ID(send.getCT_Send_ID());
			snapshotLine.setM_Delivery_Planning_ID(planningId.getRepoId());
			InterfaceWrapperHelper.saveRecord(snapshotLine);
		}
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

	/** @return the plannings of the send's file ({@link #queryPlanningsOfFile}), ordered by {@code M_Delivery_Planning_ID} */
	@NonNull
	public List<I_M_Delivery_Planning> getPlanningsOfFile(@NonNull final I_CT_Send send)
	{
		return queryPlanningsOfFile(send).list(I_M_Delivery_Planning.class);
	}

	/** @return the shipment schedules of the plannings of the send's file, once each, in planning order */
	@NonNull
	public ImmutableList<ShipmentScheduleId> getScheduleIdsOfFile(@NonNull final I_CT_Send send)
	{
		return queryPlanningsOfFile(send)
				.stream(I_M_Delivery_Planning.class)
				.map(planning -> ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());
	}

	/** @return the shipment schedules of the send's file for which a picking job line exists, once each */
	@NonNull
	public ImmutableList<ShipmentScheduleId> getScheduleIdsInPickingOfFile(@NonNull final I_CT_Send send)
	{
		return queryBL.createQueryBuilder(I_M_Picking_Job_Line.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Picking_Job_Line.COLUMNNAME_M_ShipmentSchedule_ID, I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, queryPlanningsOfFile(send))
				.create()
				.stream(I_M_Picking_Job_Line.class)
				.map(jobLine -> ShipmentScheduleId.ofRepoIdOrNull(jobLine.getM_ShipmentSchedule_ID()))
				.filter(Objects::nonNull)
				.distinct()
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * The plannings of the send's file: its snapshot ({@code CT_Send_Planning}, written by the send under the run's lock) that are still keyed
	 * for the send's run. A planning that left the run since (released, CT cancel / failure: stop key and run date cleared, or keyed for
	 * another run) is neither in the file nor locked by a late success. An overlapping send of the same run re-keying it does not matter.
	 */
	private IQuery<I_M_Delivery_Planning> queryPlanningsOfFile(final I_CT_Send send)
	{
		final IQuery<I_CT_Send_Planning> snapshot = queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, send.getCT_Send_ID())
				.create();

		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addInSubQueryFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, snapshot)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, send.getCT_RunDate())
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_TourType, send.getCT_TourType())
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create();
	}

	/** Reads committed data (out of transaction). @return {@code true} if the run has a final send that is pending or succeeded */
	public boolean hasFinalSendPendingOrSucceeded(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, X_CT_Send.CT_SENDSTATUS_S, X_CT_Send.CT_SENDSTATUS_P)
				.create()
				.anyMatch();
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
