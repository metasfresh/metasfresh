package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;

import java.time.LocalDate;

/**
 * Decides whether the customer of a schedule may be sent in a run with the given tour day (the customer's delivery days; {@link CTDueSend#getTourDay()}).
 */
public interface CTDeliveryDayFilter
{
	boolean isScheduled(@NonNull ShipmentScheduleId shipmentScheduleId, @NonNull LocalDate tourDay);
}
