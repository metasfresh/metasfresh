package de.metas.connecttransport.result;

import de.metas.connecttransport.rest.JsonCTEvent;
import lombok.NonNull;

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
}
