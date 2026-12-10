package de.metas.connecttransport.reentry;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Puts delivery plannings back into the state "never sent to Connect-Transport" (every re-entry), so that the next
 * send picks their schedules up again.
 */
@Service
public class CTReEntryService
{
	private final IShipmentSchedulePA shipmentSchedulePA = Services.get(IShipmentSchedulePA.class);

	private final List<CTReEntryListener> listeners;
	private final CTRunLock runLock;
	private final CTDeliveryPlanningRepository planningRepository;

	public CTReEntryService(
			@NonNull final Optional<List<CTReEntryListener>> listeners,
			@NonNull final CTRunLock runLock,
			@NonNull final CTDeliveryPlanningRepository planningRepository)
	{
		this.listeners = listeners.orElseGet(ImmutableList::of);
		this.runLock = runLock;
		this.planningRepository = planningRepository;
	}

	/**
	 * Per planning: {@code IsCT_FinalSent = N}, the stop / run / tour / ETA / assignment fields empty and {@code CT_Status = O}; for every
	 * reason except {@link CTReEntryReason#NIGHTLY}, {@code CT_ReEntryFromRunDate} = the run date it leaves, so no later send of that run (hourly, final, re-upload)
	 * carries it.
	 * Per schedule: {@code IsCT_ReadyForPicking = N}, and {@code IsCT_Locked = N} for every reason except {@link CTReEntryReason#NIGHTLY}.
	 * Afterwards the {@link CTReEntryListener}s are called.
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
		for (final I_M_Delivery_Planning planning : plannings)
		{
			resetPlanning(planning, reason);
			resetSchedule(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()), reason);
		}

		listeners.forEach(listener -> listener.onReEntry(deliveryPlanningIds, reason));
	}

	private void resetPlanning(final I_M_Delivery_Planning planning, final CTReEntryReason reason)
	{
		if (reason.isLeavesTheRun())
		{
			planning.setCT_ReEntryFromRunDate(planning.getCT_RunDate());
		}
		planning.setIsCT_FinalSent(false);
		planning.setCT_StopKey(null);
		planning.setCT_Send_ID(-1); // the planning is no longer in the file of that send
		planning.setCT_RunDate(null);
		planning.setCT_DeliveryDate(null);
		planning.setCT_Tour_ID(-1);
		InterfaceWrapperHelper.setValue(planning, I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo, null); // NULL, not 0: 0 would read as a sequence number
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_AssignedReceivedAt(null);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
		planningRepository.save(planning);
	}

	private void resetSchedule(final ShipmentScheduleId shipmentScheduleId, final CTReEntryReason reason)
	{
		if (shipmentScheduleId == null)
		{
			return;
		}

		final I_M_ShipmentSchedule schedule = shipmentSchedulePA.getById(shipmentScheduleId);
		schedule.setIsCT_ReadyForPicking(false);
		if (reason.isReleasesLock())
		{
			schedule.setIsCT_Locked(false);
		}
		shipmentSchedulePA.save(schedule);
	}
}
