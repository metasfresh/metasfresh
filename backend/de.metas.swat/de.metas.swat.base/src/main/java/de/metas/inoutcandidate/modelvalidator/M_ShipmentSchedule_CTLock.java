package de.metas.inoutcandidate.modelvalidator;

import de.metas.inoutcandidate.api.IShipmentScheduleUpdater;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * While a shipment schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), a USER must not change
 * its delivery data any more: the ten override columns below and closing the schedule are rejected.
 * <p>
 * The Connect-Transport code's own writes (the {@code IsCT_*} flags, re-entry) touch none of these columns and pass.
 * <p>
 * The shipment-schedule recompute ({@link IShipmentScheduleUpdater}) is a SYSTEM process that legitimately rewrites some of
 * these override columns as bookkeeping (e.g. {@code ShipmentScheduleQtysHelper} clears {@code QtyToDeliver_Override} once the
 * overridden qty has shipped; {@code ShipmentScheduleUpdater} fills {@code PreparationDate_Override} from a delivery-date
 * override). Those are not user modifications, so the guard is skipped while the updater is running — otherwise the recompute
 * work package throws, its batch rolls back, and the schedule stays flagged in {@code M_ShipmentSchedule_Recompute} and
 * retries forever, so one locked order with such a write would stall ALL shipment-schedule computation on the instance.
 */
@Interceptor(I_M_ShipmentSchedule.class)
@Component
public class M_ShipmentSchedule_CTLock
{
	private static final String[] LOCKED_COLUMNS = {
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
	};

	@ModelChange(timings = ModelValidator.TYPE_BEFORE_CHANGE, ifColumnsChanged = {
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

		// Skip the guard for the shipment-schedule recompute's own writes (see the class javadoc). A user edit never runs
		// inside the updater, so the user-facing lock stays fully intact; only the system recompute bypasses it.
		// Resolve the updater lazily (as InOutCandidateValidator does): this interceptor is a @Component constructed during
		// Spring start-up, before ShipmentScheduleUpdater's bean is registered, so a field initializer would throw there.
		if (Services.get(IShipmentScheduleUpdater.class).isRunning())
		{
			return;
		}

		final boolean isLockedColumnChanged = InterfaceWrapperHelper.isValueChanged(schedule, LOCKED_COLUMNS);
		final boolean isClosing = schedule.isClosed() && InterfaceWrapperHelper.isValueChanged(schedule, I_M_ShipmentSchedule.COLUMNNAME_IsClosed);
		if (isLockedColumnChanged || isClosing)
		{
			throw new AdempiereException(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED);
		}
	}
}
