package de.metas.connecttransport.portal.json;

import de.metas.connecttransport.send.CTPlanningStatus;
import lombok.NonNull;

/** The status of a stop in the portal lookup ({@code M_Delivery_Planning.CT_Status}) */
public enum JsonCTPortalStopStatus
{
	/** sent; no tour yet, or back after a red stop */
	WAITING_FOR_TOUR,
	/** on a tour of Connect-Transport */
	PLANNED,
	DELIVERED,
	/** not delivered on this stop: cancelled by Connect-Transport (red stop, cancelled tour), or left at the nightly re-entry; the order goes out again on a later stop */
	FAILED;

	@NonNull
	public static JsonCTPortalStopStatus of(@NonNull final CTPlanningStatus status)
	{
		switch (status)
		{
			case WAITING_FOR_TOUR:
				return WAITING_FOR_TOUR;
			case PLANNED:
				return PLANNED;
			case DELIVERED:
				return DELIVERED;
			case FAILED:
				return FAILED;
			default:
				throw new IllegalArgumentException("Unknown status " + status);
		}
	}
}
