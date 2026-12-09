package de.metas.inoutcandidate.modelvalidator;

import de.metas.inoutcandidate.api.IShipmentScheduleUpdater;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleCTLockGuard;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * Refuses a user's change of a shipment schedule locked by the Connect-Transport final send ({@link ShipmentScheduleCTLockGuard}),
 * for saves from a window ({@code ifUIAction = true}: the WebUI marks the PO as a manual user action). Non-window saves are system
 * writes or check the guard themselves.
 * <p>
 * The guard is also skipped while the shipment-schedule recompute ({@link IShipmentScheduleUpdater}) runs: it rewrites some override
 * columns as bookkeeping (e.g. clears {@code QtyToDeliver_Override} once the overridden qty has shipped), and a failure there would
 * roll back its work package and keep the schedule flagged for recompute forever.
 */
@Interceptor(I_M_ShipmentSchedule.class)
@Component
public class M_ShipmentSchedule_CTLock
{
	@ModelChange(timings = ModelValidator.TYPE_BEFORE_CHANGE, ifUIAction = true, ifColumnsChanged = {
			I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_Override,
			I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override,
			I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override,
			I_M_ShipmentSchedule.COLUMNNAME_C_BP_Location_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryRule_Override,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryViaRule_Override,
			I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID,
			I_M_ShipmentSchedule.COLUMNNAME_IsClosed })
	public void rejectChangesWhileLocked(final I_M_ShipmentSchedule schedule)
	{
		if (!schedule.isCT_Locked())
		{
			return;
		}

		// Skip the guard for the shipment-schedule recompute's own writes (see the class javadoc).
		// Resolve the updater lazily (as InOutCandidateValidator does): this interceptor is a @Component constructed during
		// Spring start-up, before ShipmentScheduleUpdater's bean is registered, so a field initializer would throw there.
		if (Services.get(IShipmentScheduleUpdater.class).isRunning())
		{
			return;
		}

		ShipmentScheduleCTLockGuard.assertUserMayChange(schedule);
	}
}
