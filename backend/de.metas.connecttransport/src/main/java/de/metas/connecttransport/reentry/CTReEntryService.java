package de.metas.connecttransport.reentry;

import com.google.common.collect.ImmutableList;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Puts delivery plannings back into the state "never sent to Connect-Transport" (DESIGN 6 "every re-entry"), so that the next
 * send picks their schedules up again.
 */
@Service
public class CTReEntryService
{
	private final List<CTReEntryListener> listeners;

	public CTReEntryService(@NonNull final Optional<List<CTReEntryListener>> listeners)
	{
		this.listeners = listeners.orElseGet(ImmutableList::of);
	}

	/**
	 * Per planning: {@code IsCT_FinalSent = N}, the stop / run / tour / ETA / assignment fields empty and {@code CT_Status = O}; for every
	 * reason except {@link CTReEntryReason#NIGHTLY}, {@code CT_ReEntryFromRunDate} = the run date it leaves, so a re-upload of that run
	 * leaves it out (AC36, AC15).
	 * Per schedule: {@code IsCT_ReadyForPicking = N}, and {@code IsCT_Locked = N} for every reason except {@link CTReEntryReason#NIGHTLY} (D27).
	 * Afterwards the {@link CTReEntryListener}s are called.
	 */
	public void reset(@NonNull final Collection<DeliveryPlanningId> deliveryPlanningIds, @NonNull final CTReEntryReason reason)
	{
		if (deliveryPlanningIds.isEmpty())
		{
			return;
		}

		for (final DeliveryPlanningId deliveryPlanningId : deliveryPlanningIds)
		{
			final I_M_Delivery_Planning planning = InterfaceWrapperHelper.load(deliveryPlanningId, I_M_Delivery_Planning.class);
			resetPlanning(planning, reason);
			resetSchedule(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()), reason);
		}

		listeners.forEach(listener -> listener.onReEntry(deliveryPlanningIds, reason));
	}

	private static void resetPlanning(final I_M_Delivery_Planning planning, final CTReEntryReason reason)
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
		InterfaceWrapperHelper.setValue(planning, I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo, null);
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_AssignedReceivedAt(null);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
		InterfaceWrapperHelper.saveRecord(planning);
	}

	private static void resetSchedule(final ShipmentScheduleId shipmentScheduleId, final CTReEntryReason reason)
	{
		if (shipmentScheduleId == null)
		{
			return;
		}

		final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(shipmentScheduleId, I_M_ShipmentSchedule.class);
		schedule.setIsCT_ReadyForPicking(false);
		if (reason.isReleasesLock())
		{
			schedule.setIsCT_Locked(false);
		}
		InterfaceWrapperHelper.saveRecord(schedule);
	}
}
