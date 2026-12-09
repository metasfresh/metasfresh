package de.metas.inoutcandidate.api.impl;

import com.google.common.collect.ImmutableSet;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;

/**
 * While a shipment schedule is locked by the Connect-Transport final send ({@code IsCT_Locked = Y}), a USER must not change its
 * delivery data: the {@link #getLockedColumns() locked columns} and closing the schedule are refused with
 * {@link ShipmentScheduleBL#MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED}.
 * <p>
 * Each method checks a user change. System writes (shipping the order, closing on shipment completion or for an out-of-stock notice,
 * the recompute, ...) must not call them.
 */
@UtilityClass
public class ShipmentScheduleCTLockGuard
{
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
		final boolean isClosing = schedule.isClosed() && InterfaceWrapperHelper.isValueChanged(schedule, I_M_ShipmentSchedule.COLUMNNAME_IsClosed);
		if (isLockedColumnChanged || isClosing)
		{
			throw newLockedException();
		}
	}

	/**
	 * Closing a sales invoice candidate closes the shipment schedules behind it.
	 *
	 * @throws AdempiereException if one of those schedules is locked and still open
	 */
	public static void assertUserMayCloseShipmentSchedulesOf(@NonNull final I_C_Invoice_Candidate invoiceCandidate)
	{
		if (!invoiceCandidate.isSOTrx())
		{
			return;
		}

		final boolean isAnyLockedScheduleToClose = Services.get(IShipmentSchedulePA.class)
				.retrieveForInvoiceCandidate(invoiceCandidate)
				.stream()
				.anyMatch(schedule -> schedule.isCT_Locked() && !schedule.isClosed());
		if (isAnyLockedScheduleToClose)
		{
			throw newLockedException();
		}
	}

	/**
	 * For a user process that changes or closes all schedules of a selection: refuses the whole selection if it contains a locked schedule.
	 *
	 * @param selection the selection's query; it is copied, not modified
	 */
	public static void assertNoneLocked(@NonNull final IQueryBuilder<I_M_ShipmentSchedule> selection)
	{
		final boolean isAnyLocked = selection.copy()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsCT_Locked, true)
				.create()
				.anyMatch();
		if (isAnyLocked)
		{
			throw newLockedException();
		}
	}

	private static AdempiereException newLockedException()
	{
		return new AdempiereException(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED);
	}
}
