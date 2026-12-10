package de.metas.connecttransport.reentry;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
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
	private final List<CTReEntryListener> listeners;
	private final CTRunLock runLock;

	public CTReEntryService(
			@NonNull final Optional<List<CTReEntryListener>> listeners,
			@NonNull final CTRunLock runLock)
	{
		this.listeners = listeners.orElseGet(ImmutableList::of);
		this.runLock = runLock;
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
				() -> loadPlannings(deliveryPlanningIds),
				Function.identity());
		for (final I_M_Delivery_Planning planning : plannings)
		{
			resetPlanning(planning, reason);
			resetSchedule(ShipmentScheduleId.ofRepoIdOrNull(planning.getM_ShipmentSchedule_ID()), reason);
		}

		listeners.forEach(listener -> listener.onReEntry(deliveryPlanningIds, reason));
	}

	/** @return the plannings in the order of the given ids, loaded with one query */
	private static List<I_M_Delivery_Planning> loadPlannings(final Collection<DeliveryPlanningId> deliveryPlanningIds)
	{
		final ImmutableMap<Integer, I_M_Delivery_Planning> planningsById = Maps.uniqueIndex(
				InterfaceWrapperHelper.loadByRepoIdAwares(ImmutableSet.copyOf(deliveryPlanningIds), I_M_Delivery_Planning.class),
				I_M_Delivery_Planning::getM_Delivery_Planning_ID);
		return deliveryPlanningIds.stream()
				.map(deliveryPlanningId -> {
					final I_M_Delivery_Planning planning = planningsById.get(deliveryPlanningId.getRepoId());
					if (planning == null)
					{
						throw new AdempiereException("No M_Delivery_Planning found for " + deliveryPlanningId);
					}
					return planning;
				})
				.collect(ImmutableList.toImmutableList());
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
		InterfaceWrapperHelper.setValue(planning, I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo, null); // NULL, not 0: 0 would read as a sequence number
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
