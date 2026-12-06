package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import lombok.Value;

/**
 * Result of {@link CTScheduleSelector#select(CTDueSend)}.
 *
 * @param selected            the schedules to send in the run
 * @param notSendableAddress  schedules that fail only because the delivery address is not allowed for Connect-Transport
 */
@Value
public class CTSelection
{
	@NonNull ImmutableList<CTScheduleLine> selected;
	@NonNull ImmutableList<ShipmentScheduleId> notSendableAddress;
}
