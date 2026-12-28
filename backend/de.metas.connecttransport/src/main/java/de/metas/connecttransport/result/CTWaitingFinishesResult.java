package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableSet;
import de.metas.deliveryplanning.DeliveryPlanningId;
import lombok.NonNull;
import lombok.Value;

/** What {@link CTEventApplier#applyWaitingFinishesOfStops} did */
@Value
public class CTWaitingFinishesResult
{
	/** a stop had finishes waiting for their PDF: they were applied (all, or those before an unreadable one), so the caller reads its plannings again */
	boolean anyWaiting;
	/** the plannings of the stops with a waiting finish that cannot be read (reported, left open): such a stop may be delivered */
	@NonNull ImmutableSet<DeliveryPlanningId> unreadablePlanningIds;
}
