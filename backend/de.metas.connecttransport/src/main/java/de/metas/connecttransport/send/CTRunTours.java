package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Set;

/**
 * A stop leaves the Connect-Transport tour of its run when its planning leaves the run or is keyed for another stop (re-entry, a send that drops or re-keys
 * it): the planning loses its tour fields, and a tour left without a stop in a run is deactivated.
 */
@Component
@RequiredArgsConstructor
public class CTRunTours
{
	@NonNull private final CTDeliveryPlanningRepository planningRepository;
	@NonNull private final CTTourRepository tourRepository;

	/**
	 * Clears the tour, the position, the ETAs and the time the assignment was received (not saved): the next {@code tour_assigned} of the planning's new
	 * stop sets them. The result of the stop stays.
	 *
	 * @param leftTourIds gets the tour the planning left, if it was on one
	 */
	public static void leaveTour(@NonNull final I_M_Delivery_Planning planning, @NonNull final Set<CTTourId> leftTourIds)
	{
		final CTTourId ctTourId = CTTourId.ofRepoIdOrNull(planning.getCT_Tour_ID());
		if (ctTourId != null)
		{
			leftTourIds.add(ctTourId);
		}
		planning.setCT_Tour_ID(-1);
		planning.setCT_StopSeqNo(0);
		planning.setCT_ETA_Arrived(null);
		planning.setCT_ETA_Done(null);
		planning.setCT_AssignedReceivedAt(null);
	}

	/**
	 * The planning leaves its run (re-entry, a send that drops it or keys it for another run): its stop in a later run is a new stop, so the picking gate
	 * applies to it again and the manual release for picking ({@code CT_PickingReleasedAt}) is cleared (not saved).
	 */
	public static void leaveRun(@NonNull final I_M_Delivery_Planning planning)
	{
		planning.setCT_PickingReleasedAt(null);
	}

	/** A tour without a stop left in a run is deactivated: one query for the tours that still have one. */
	public void deactivateToursWithoutStopInRun(@NonNull final Collection<CTTourId> ctTourIds)
	{
		final Set<CTTourId> stillUsed = planningRepository.getTourIdsInRun(ctTourIds);
		tourRepository.deactivateAll(ctTourIds.stream().filter(ctTourId -> !stillUsed.contains(ctTourId)).collect(ImmutableSet.toImmutableSet()));
	}
}
