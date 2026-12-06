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

		final boolean isLockedColumnChanged = InterfaceWrapperHelper.isValueChanged(schedule, LOCKED_COLUMNS);
		final boolean isClosing = schedule.isClosed() && InterfaceWrapperHelper.isValueChanged(schedule, I_M_ShipmentSchedule.COLUMNNAME_IsClosed);
		if (isLockedColumnChanged || isClosing)
		{
			throw new AdempiereException(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED);
		}
	}
}
