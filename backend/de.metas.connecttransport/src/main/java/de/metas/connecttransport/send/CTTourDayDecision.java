package de.metas.connecttransport.send;

/** Whether the tour master lets a delivery address be sent in a run of a tour type on a tour day ({@link CTAddressTours#decide}). */
public enum CTTourDayDecision
{
	/** a tour of the type has the address and runs on the weekday */
	SCHEDULED,
	/** the address is on tours of the type, none runs on the weekday (incl. a weekly version without weekdays): held back, not reported */
	NOT_TODAY,
	/** the address is on tours of the type, none runs on the weekday and at least one has a frequency other than every week: held back and reported */
	UNSUPPORTED_FREQUENCY,
	/** the address is on no tour of the type */
	NO_TOUR_OF_TYPE
}
