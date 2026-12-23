package de.metas.connecttransport.send;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A send that is due now, as decided by {@link CTRunCalendar}.
 * <p>
 * {@code slotStart} is the slot this send belongs to; it is stored in {@code CT_Send.CT_SlotStart} and is the idempotency key
 * (together with run date, tour type and the final flag). For a final-send retry it is the start of the retry slot.
 */
@Value
@Builder
public class CTDueSend
{
	@NonNull LocalDate runDate;
	@NonNull LocalDate deliveryDate;
	@NonNull CTTourType tourType;
	boolean isFinal;
	@NonNull Instant slotStart;

	public CTRun getRun()
	{
		return CTRun.of(runDate, tourType, deliveryDate);
	}

	/** @return the day the tour departs: the run date for a night tour, else the delivery date; the delivery-day filter is asked about this day */
	public LocalDate getTourDay()
	{
		return tourType.isNight() ? runDate : deliveryDate;
	}
}
