package de.metas.connecttransport.reentry;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Puts delivery plannings back into the state "never sent to Connect-Transport" (every re-entry), so that the next
 * send picks their schedules up again.
 */
@Service
@RequiredArgsConstructor
public class CTReEntryService
{
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);

	@NonNull private final CTRunLock runLock;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTTourRepository tourRepository;

	/**
	 * Per planning: {@code IsCT_FinalSent = N}, the stop and run fields empty and {@code CT_Status = O}; for every
	 * reason except {@link CTReEntryReason#NIGHTLY}, {@code CT_ReEntryFromRunDate} = the run date it leaves, so no later send of that run (hourly, final, re-upload)
	 * carries it.
	 * Per schedule: {@code IsDeliveryDataLocked = N} for every reason except {@link CTReEntryReason#NIGHTLY}.
	 * <p>
	 * Takes the locks of the runs the plannings are keyed for ({@link CTRunLock}) before it writes anything.
	 */
	public void reset(@NonNull final Collection<DeliveryPlanningId> deliveryPlanningIds, @NonNull final CTReEntryReason reason)
	{
		if (deliveryPlanningIds.isEmpty())
		{
			return;
		}

		// the plannings are read again after the locks of their runs are taken: a send of the run that committed meanwhile is seen
		final List<I_M_Delivery_Planning> plannings = runLock.readUnderRunLocks(
				() -> planningRepository.getByIds(deliveryPlanningIds),
				Function.identity());
		final Set<CTTourId> leftTourIds = new HashSet<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final CTTourId ctTourId = CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID());
			if (ctTourId != null)
			{
				leftTourIds.add(ctTourId);
			}
			resetPlanning(planning, reason);
			releaseScheduleLock(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()), reason);
		}
		deactivateToursWithoutStopInRun(leftTourIds);
	}

	/** A tour without a stop left in a run is deactivated: one query for the tours that still have one. */
	public void deactivateToursWithoutStopInRun(@NonNull final Set<CTTourId> ctTourIds)
	{
		final Set<CTTourId> stillUsed = planningRepository.getTourIdsInRun(ctTourIds);
		tourRepository.deactivateAll(ctTourIds.stream().filter(ctTourId -> !stillUsed.contains(ctTourId)).collect(ImmutableSet.toImmutableSet()));
	}

	private void resetPlanning(final I_M_Delivery_Planning planning, final CTReEntryReason reason)
	{
		if (reason.isLeavingRun())
		{
			planning.setCT_ReEntryFromRunDate(planning.getCT_RunDate());
		}
		planning.setIsCT_FinalSent(false);
		planning.setCT_StopKey(null);
		planning.setCT_Send_ID(-1); // the planning is no longer in the file of that send
		planning.setCT_RunDate(null);
		planning.setCT_DeliveryDate(null);
		planning.setCT_Status(CTPlanningStatus.WAITING_FOR_TOUR.getCode());
		// the tour belongs to the run the planning leaves; the next tour_assigned sets the one of its new run. The result of that run stays.
		planning.setCT_Tour_ID(-1);
		planning.setCT_StopSeqNo(0);
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_AssignedReceivedAt(null);
		planningRepository.save(planning);
	}

	private void releaseScheduleLock(final ShipmentScheduleId shipmentScheduleId, final CTReEntryReason reason)
	{
		if (shipmentScheduleId == null || !reason.isReleasingLock())
		{
			return;
		}

		final I_M_ShipmentSchedule schedule = shipmentScheduleBL.getById(shipmentScheduleId);
		schedule.setIsDeliveryDataLocked(false);
		shipmentScheduleBL.save(schedule);
	}
}
