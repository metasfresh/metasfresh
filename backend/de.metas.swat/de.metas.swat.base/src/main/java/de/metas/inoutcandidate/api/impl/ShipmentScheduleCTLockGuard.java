package de.metas.inoutcandidate.api.impl;

import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;

/**
 * While a shipment schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), a USER must not change its
 * delivery data: the override columns {@link #LOCKED_COLUMNS} and closing the schedule are refused.
 * <p>
 * Called only on user paths: a save from a window ({@code M_ShipmentSchedule_CTLock}, {@code ifUIAction = true}), the user
 * change requests of {@link ShipmentScheduleBL} (shipment-candidates editor, shipments REST API) and the "close shipment
 * schedules" process. System writes (auto-close of partially shipped schedules on shipment completion, the delivery-planning
 * shipment date, closing a rejected pick, the recompute) do not call it and pass.
 */
@UtilityClass
public class ShipmentScheduleCTLockGuard
{
	public static final String[] LOCKED_COLUMNS = {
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

	/**
	 * @throws AdempiereException if the schedule is CT-locked and the pending (unsaved) change touches a locked column or closes it
	 */
	public static void assertUserMayChange(@NonNull final I_M_ShipmentSchedule schedule)
	{
		if (!schedule.isCT_Locked())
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
