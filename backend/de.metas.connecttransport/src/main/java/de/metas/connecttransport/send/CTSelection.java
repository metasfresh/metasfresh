package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.inout.ShipmentScheduleId;
import lombok.NonNull;
import lombok.Value;

/**
 * Result of {@link CTScheduleSelector#select(CTDueSend)}.
 *
 * @param selected                  the schedules to send in the run
 * @param onToursOfBothTourTypes    schedules that are due but not sent because the order has no {@code TourType} and the delivery address is on
 *                                  tours of both tour types, so their run is not known
 * @param warehouseWithoutPlaceId   schedules that are due but not sent because their warehouse has no {@code M_Warehouse.CarrierPlaceId} (depot code)
 * @param withoutTourType           schedules that are due but not sent because the order has no {@code TourType} and the delivery address is on
 *                                  no tour with a tour type, so they belong to no run
 * @param unsupportedTourFrequency  schedules of the run held back because the tours of the run's type with their address do not run every week
 */
@Value
public class CTSelection
{
	@NonNull ImmutableList<CTScheduleLine> selected;
	@NonNull ImmutableList<ShipmentScheduleId> onToursOfBothTourTypes;
	@NonNull ImmutableList<ShipmentScheduleId> warehouseWithoutPlaceId;
	@NonNull ImmutableList<ShipmentScheduleId> withoutTourType;
	@NonNull ImmutableList<ShipmentScheduleId> unsupportedTourFrequency;
}
