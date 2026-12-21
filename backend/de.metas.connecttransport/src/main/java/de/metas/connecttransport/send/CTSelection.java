package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import lombok.Value;

/**
 * Result of {@link CTScheduleSelector#select(CTDueSend)}.
 *
 * @param selected            the schedules to send in the run
 * @param notSendableAddress       schedules that fail only because the delivery address is not allowed for Connect-Transport
 * @param warehouseWithoutPlaceId  schedules that are due but not sent because their warehouse has no {@code M_Warehouse.CarrierPlaceId} (depot code)
 * @param withoutTourType          schedules that are due but not sent because neither the order ({@code TourType}) nor the delivery
 *                                 address ({@code CT_TourType}) has a tour type, so they belong to no run
 */
@Value
public class CTSelection
{
	@NonNull ImmutableList<CTScheduleLine> selected;
	@NonNull ImmutableList<ShipmentScheduleId> notSendableAddress;
	@NonNull ImmutableList<ShipmentScheduleId> warehouseWithoutPlaceId;
	@NonNull ImmutableList<ShipmentScheduleId> withoutTourType;
}
