package de.metas.connecttransport.reentry;

import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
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
public class CTReEntryService
{
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);

	@NonNull private final CTRunLock runLock;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTRunTours runTours;

	public CTReEntryService(
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository,
			@NonNull final CTTourRepository tourRepository)
	{
		this.runLock = runLock;
		this.planningRepository = planningRepository;
		this.runTours = new CTRunTours(planningRepository, tourRepository);
	}

	/**
	 * Per planning: {@code IsCT_FinalSent = N}, the stop and run fields and {@code CT_PickingReleasedAt} (a manual release for picking) empty and
	 * {@code CT_Status = O}; for every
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
			resetPlanning(planning, reason, leftTourIds);
			releaseScheduleLock(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()), reason);
		}
		deactivateToursWithoutStopInRun(leftTourIds);
	}

	/** See {@link CTRunTours#deactivateToursWithoutStopInRun} */
	public void deactivateToursWithoutStopInRun(@NonNull final Set<CTTourId> ctTourIds)
	{
		runTours.deactivateToursWithoutStopInRun(ctTourIds);
	}

	/** @param leftTourIds gets the tour the planning left, if it was on one */
	private void resetPlanning(final I_M_Delivery_Planning planning, final CTReEntryReason reason, final Set<CTTourId> leftTourIds)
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
		planning.setCT_PickingReleasedAt(null); // a re-entered stop is a new stop of a new run: the picking gate applies to it again
		CTRunTours.leaveTour(planning, leftTourIds); // the tour belongs to the run the planning leaves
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
