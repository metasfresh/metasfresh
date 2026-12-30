package de.metas.connecttransport.result;

import de.metas.connecttransport.rest.JsonCTEvent;
import lombok.NonNull;
import org.compiere.model.I_M_Delivery_Planning;

import java.util.Collection;
import java.util.List;

/**
 * Applies one feedback event of Connect-Transport (spec 1.9) to the delivery plannings. Implementations must be idempotent: the same
 * event may arrive again after a failed delete on the server.
 */
public interface CTEventApplier
{
	void apply(@NonNull JsonCTEvent event);

	/**
	 * Applies the events of one file in order. Implementations may announce the effects of the whole batch once (one notification per batch, not per
	 * event). A failing event ends the batch: the events before it stay applied.
	 */
	void applyAll(@NonNull List<JsonCTEvent> events);

	/**
	 * Applies one event without holding an {@code order_finished} back for its proof of delivery: for a result that waited for it long enough, or whose PDF
	 * arrived. Otherwise as {@link #apply(JsonCTEvent)}.
	 */
	void applyWithoutWaitingForPod(@NonNull JsonCTEvent event);

	/**
	 * Applies the finishes that wait for their proof of delivery of the stops of the given plannings, to all plannings of each such stop. For Connect-Transport a
	 * stop with such a finish is delivered: a path that would take the stop off its run (and so send it again) calls this first, as a cancel and a newer
	 * {@code tour_assigned} do, so that it finds the stop delivered. The caller holds the locks of the plannings' runs and reads them again if
	 * {@link CTWaitingFinishesResult#isAnyWaiting()}.
	 */
	@NonNull
	CTWaitingFinishesResult applyWaitingFinishesOfStops(@NonNull Collection<I_M_Delivery_Planning> plannings);
}
