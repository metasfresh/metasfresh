package de.metas.connecttransport.send;

/** What the answer of Connect-Transport says, when it arrives after the send was declared result unknown; picks the notice the dispatcher gets */
public enum CTLateAnswer
{
	/** The file was imported */
	IMPORTED,

	/** The file was imported except the failing steps */
	PARTLY_IMPORTED,

	/** Nothing was imported; the final send of the run is locked as sent, so the run can be re-uploaded */
	REJECTED_RUN_LOCKED,

	/** Nothing was imported; an hourly send locks nothing, the next hourly file carries the orders again */
	REJECTED_NOT_LOCKED,
}
