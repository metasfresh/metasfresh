package de.metas.inoutcandidate.modelvalidator;

import de.metas.inoutcandidate.api.impl.ShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.ModelValidator;
import org.springframework.stereotype.Component;

/**
 * While a shipment schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), its delivery data must not
 * change any more: the ten override columns below and closing the schedule are rejected.
 * <p>
 * The Connect-Transport code's own writes (the {@code IsCT_*} flags, re-entry) touch none of these columns and pass.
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

	// every guarded column except QtyToDeliver_Override — used to confirm the system fulfilled-reset is the ONLY change
	private static final String[] GUARDED_COLUMNS_EXCEPT_QTY_TO_DELIVER_OVERRIDE = {
			I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_Override,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override,
			I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override,
			I_M_ShipmentSchedule.COLUMNNAME_C_BP_Location_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryRule_Override,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryViaRule_Override,
			I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID,
			I_M_ShipmentSchedule.COLUMNNAME_IsClosed,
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

		// The shipment-schedule recompute (ShipmentScheduleQtysHelper) CLEARS QtyToDeliver_Override to null once the
		// user-set override quantity has been shipped. That is the system's own fulfilment bookkeeping, not a user
		// modification of the locked order, so it must pass — otherwise the recompute work package throws, the whole batch
		// rolls back, and the schedule stays flagged and poisons the system-wide recompute queue (one locked order would
		// then stall ALL shipment-schedule computation). Only clearing it to null and nothing else is allowed; SETTING the
		// override to a value, or changing any other guarded column in the same save, is still rejected.
		if (isDeliveryQtyOverrideClearedOnly(schedule))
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

	/**
	 * {@code true} when the only guarded change is clearing {@code QtyToDeliver_Override} to {@code null} — the system's
	 * post-shipment reset of the delivery-quantity override ({@code ShipmentScheduleQtysHelper} nulls it once the user-set
	 * override quantity has shipped; it also nulls {@code QtyToDeliver_OverrideFulfilled}, which is not a guarded column).
	 * SETTING the override to a value, or changing any other guarded column in the same save, does not match and stays rejected.
	 */
	private static boolean isDeliveryQtyOverrideClearedOnly(final I_M_ShipmentSchedule schedule)
	{
		final boolean overrideClearedToNull =
				InterfaceWrapperHelper.isValueChanged(schedule, I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override)
						&& schedule.getQtyToDeliver_Override() == null;
		// clearing must be the ONLY guarded change; a user editing another override while locked stays rejected
		return overrideClearedToNull
				&& !InterfaceWrapperHelper.isValueChanged(schedule, GUARDED_COLUMNS_EXCEPT_QTY_TO_DELIVER_OVERRIDE);
	}
}
