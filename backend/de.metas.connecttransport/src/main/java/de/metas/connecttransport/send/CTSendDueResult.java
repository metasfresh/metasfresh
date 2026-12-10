package de.metas.connecttransport.send;

import lombok.Value;

/** Outcome of one {@link CTSendScheduler#sendDue} run. */
@Value
public class CTSendDueResult
{
	/** the Connect-Transport shippers looked at */
	int shipperCount;
	/** sends that were created and handed to the export (a superseded send is not counted) */
	int sendCount;
	/** steps that failed: determining a shipper's due sends, its deadline check, or one send */
	int failedCount;

	public String getSummary()
	{
		return "Shippers: " + shipperCount + ", sends succeeded: " + sendCount + ", failed: " + failedCount;
	}
}
