package de.metas.connecttransport.reentry;

import de.metas.deliveryplanning.DeliveryPlanningId;
import lombok.NonNull;

import java.util.Collection;

/**
 * Called by {@link CTReEntryService#reset} after the plannings were reset; implementations are Spring beans that follow the
 * re-entry (e.g. the transportation-order sync). Runs in the transaction of the reset.
 */
public interface CTReEntryListener
{
	void onReEntry(@NonNull Collection<DeliveryPlanningId> deliveryPlanningIds, @NonNull CTReEntryReason reason);
}
