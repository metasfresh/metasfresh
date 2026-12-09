package de.metas.inoutcandidate.modelvalidator;

import de.metas.inoutcandidate.api.IShipmentScheduleUpdater;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleBL;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleCTLockGuard;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * While a shipment schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), a USER must not change
 * its delivery data any more: the ten override columns and closing the schedule are rejected (see {@link ShipmentScheduleCTLockGuard}).
 * <p>
 * This interceptor covers a user's save from a window ({@code ifUIAction = true}: the WebUI marks the PO as a manual user action).
 * The user paths that do not save from a window call the guard themselves ({@link ShipmentScheduleBL#applyUserChangesInTrx},
 * {@link ShipmentScheduleBL#applyShipmentScheduleChanges}, the "close shipment schedules" process). SYSTEM writes are not user
 * changes and pass: e.g. the auto-close of partially shipped schedules on shipment completion, the {@code DeliveryDate_Override}
 * pinned by the delivery-planning shipment generation, closing the schedule of a rejected pick.
 * <p>
 * The Connect-Transport code's own writes (the {@code IsCT_*} flags, re-entry) touch none of these columns and pass.
 * <p>
 * The shipment-schedule recompute ({@link IShipmentScheduleUpdater}) is a SYSTEM process that legitimately rewrites some of
 * these override columns as bookkeeping (e.g. {@code ShipmentScheduleQtysHelper} clears {@code QtyToDeliver_Override} once the
 * overridden qty has shipped; {@code ShipmentScheduleUpdater} fills {@code PreparationDate_Override} from a delivery-date
 * override). Its writes are no UI actions; the guard is additionally skipped while the updater is running, so that a recompute
 * triggered within a user's window save cannot fail — otherwise the recompute work package throws, its batch rolls back, and
 * the schedule stays flagged in {@code M_ShipmentSchedule_Recompute} and retries forever.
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
