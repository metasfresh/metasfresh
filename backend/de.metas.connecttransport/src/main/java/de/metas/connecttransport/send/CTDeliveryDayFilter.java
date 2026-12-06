package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;

import java.time.LocalDate;

/**
 * Decides whether the customer of a schedule may be sent in a run with the given delivery date (the customer's delivery days).
 */
public interface CTDeliveryDayFilter
{
	boolean isScheduled(@NonNull ShipmentScheduleId shipmentScheduleId, @NonNull LocalDate runDeliveryDate);
}
