package de.metas.connecttransport.result;

import de.metas.connecttransport.rest.JsonCTEvent;
import lombok.NonNull;

/**
 * Applies one feedback event of Connect-Transport (spec 1.9) to the delivery plannings. Implementations must be idempotent: the same
 * event may arrive again after a failed delete on the server.
 */
public interface CTEventApplier
{
	void apply(@NonNull JsonCTEvent event);
}
