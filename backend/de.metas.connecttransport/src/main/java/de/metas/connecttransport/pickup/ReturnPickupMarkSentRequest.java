package de.metas.connecttransport.pickup;

import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTStopKey;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.sql.Timestamp;

/** A selected pickup to be keyed into the run's send ({@link ReturnPickupRepository#markSent}). */
@Value
@Builder
public class ReturnPickupMarkSentRequest
{
	@NonNull ReturnPickupId returnPickupId;
	/** {@code Updated} of the pickup as the selection read it: the stored row must still have it */
	@NonNull Timestamp updatedAsRead;
	@NonNull CTStopKey stopKey;
	@NonNull CTRun run;
}
