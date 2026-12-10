package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import lombok.NonNull;

import java.time.LocalDate;

/**
 * Decides whether the customer of a schedule may be sent in a run with the given tour day (the customer's delivery days; {@link CTDueSend#getTourDay()}).
 * <p>
 * The selector calls {@link #isScheduled(I_M_ShipmentSchedule, LocalDate)} with the schedule it has already loaded. An implementation that
 * only implements {@link #isScheduled(ShipmentScheduleId, LocalDate)} keeps working.
 */
public interface CTDeliveryDayFilter
{
	boolean isScheduled(@NonNull ShipmentScheduleId shipmentScheduleId, @NonNull LocalDate tourDay);

	/** Same decision as {@link #isScheduled(ShipmentScheduleId, LocalDate)}, for an already loaded schedule. */
	default boolean isScheduled(@NonNull final I_M_ShipmentSchedule schedule, @NonNull final LocalDate tourDay)
	{
		return isScheduled(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()), tourDay);
	}
}
