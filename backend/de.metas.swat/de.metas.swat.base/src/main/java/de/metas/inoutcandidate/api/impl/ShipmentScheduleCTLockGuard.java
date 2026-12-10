package de.metas.inoutcandidate.api.impl;

import com.google.common.collect.ImmutableSet;
import de.metas.i18n.AdMessageKey;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;

/**
 * While a shipment schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), a USER must not change its
 * delivery data: the {@link #getLockedColumns() locked columns} and closing the schedule are refused with
 * {@link #MSG_CT_LOCKED_BY_FINAL_SEND}.
 * <p>
 * It checks a user change. System writes (shipping the order, closing on shipment completion or for an out-of-stock notice,
 * the recompute, ...) must not call it.
 */
@UtilityClass
public class ShipmentScheduleCTLockGuard
{
	/** A user's change or close of a schedule locked by the Connect-Transport final send is refused with this message. */
	public static final AdMessageKey MSG_CT_LOCKED_BY_FINAL_SEND = AdMessageKey.of("de.metas.inoutcandidate.CTLockedByFinalSend");

	private static final ImmutableSet<String> LOCKED_COLUMNS = ImmutableSet.of(
			I_M_ShipmentSchedule.COLUMNNAME_QtyOrdered_Override,
			I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override,
			I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override,
			I_M_ShipmentSchedule.COLUMNNAME_C_BP_Location_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_M_Warehouse_Override_ID,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryRule_Override,
			I_M_ShipmentSchedule.COLUMNNAME_DeliveryViaRule_Override,
			I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID);

	/**
	 * @return the override columns a user must not change on a locked schedule (closing is checked in addition)
	 */
	@NonNull
	public static ImmutableSet<String> getLockedColumns()
	{
		return LOCKED_COLUMNS;
	}

	/**
	 * @throws AdempiereException if the schedule is locked and its pending (unsaved) change touches a locked column or closes it
	 */
	public static void assertUserMayChange(@NonNull final I_M_ShipmentSchedule schedule)
	{
		if (!schedule.isCT_Locked())
		{
			return;
		}

		final boolean isLockedColumnChanged = InterfaceWrapperHelper.isValueChanged(schedule, LOCKED_COLUMNS.toArray(new String[0]));
		// closing a processed (fully shipped) schedule changes no delivery: Connect-Transport has nothing left to plan for it
		final boolean isClosing = schedule.isClosed() && !schedule.isProcessed() && InterfaceWrapperHelper.isValueChanged(schedule, I_M_ShipmentSchedule.COLUMNNAME_IsClosed);
		if (isLockedColumnChanged || isClosing)
		{
			throw newLockedException();
		}
	}

	private static AdempiereException newLockedException()
	{
		return new AdempiereException(MSG_CT_LOCKED_BY_FINAL_SEND);
	}
}
