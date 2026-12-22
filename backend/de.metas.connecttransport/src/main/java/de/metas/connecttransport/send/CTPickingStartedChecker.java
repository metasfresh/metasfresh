package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * "Picking started" for Connect-Transport: a picking job line exists for the shipment schedule. Once it does, the warehouse works on the
 * order as it was sent. The one definition of that, used by the re-upload refusal and by the notices about late changes of a stop.
 */
@Component
@RequiredArgsConstructor
public class CTPickingStartedChecker
{
	@NonNull private final PickingJobRepository pickingJobRepository;

	/** @return the given shipment schedules that have a picking job line */
	@NonNull
	public ImmutableSet<ShipmentScheduleId> getScheduleIdsInPicking(@NonNull final Collection<ShipmentScheduleId> scheduleIds)
	{
		return pickingJobRepository.retrieveScheduleIdsWithPickingJobLine(scheduleIds);
	}

	public boolean isPickingStarted(@NonNull final ShipmentScheduleId scheduleId)
	{
		return !getScheduleIdsInPicking(ImmutableSet.of(scheduleId)).isEmpty();
	}
}
