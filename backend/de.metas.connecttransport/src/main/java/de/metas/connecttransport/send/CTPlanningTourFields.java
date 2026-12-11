package de.metas.connecttransport.send;

import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;

/**
 * The fields of a delivery planning that Connect-Transport reports for the tour of one run: tour, stop sequence, assignment, ETA, result and
 * last event.
 */
@UtilityClass
public class CTPlanningTourFields
{
	/** Empties the tour fields of the planning (not saved): a planning that leaves a run or its stop starts without the tour data of the old one. */
	public static void clear(@NonNull final I_M_Delivery_Planning planning)
	{
		planning.setCT_Tour_ID(-1);
		InterfaceWrapperHelper.setValue(planning, I_M_Delivery_Planning.COLUMNNAME_CT_StopSeqNo, null); // NULL, not 0: 0 would read as a sequence number
		planning.setCT_AssignedReceivedAt(null);
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_ResultCode(null);
		planning.setCT_ResultText(null);
		planning.setCT_ResultAt(null);
		planning.setCT_LastEventAt(null);
	}
}
