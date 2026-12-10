package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.location.CountryId;
import de.metas.location.LocationId;
import de.metas.order.OrderLineId;
import de.metas.product.ProductId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.TourId;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;

import javax.annotation.Nullable;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** The master data the stops of one Connect-Transport file are mapped with ({@link CTStopJsonMapper}). */
@Value
@Builder
class CTStopsMasterData
{
	@NonNull CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> schedules;
	@NonNull CTRecordsById<ShipperId, I_M_Shipper> shippers;
	@NonNull CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> locations;
	@NonNull CTRecordsById<BPartnerId, I_C_BPartner> bpartners;
	@NonNull CTRecordsById<LocationId, I_C_Location> addresses;
	@NonNull CTRecordsById<CountryId, I_C_Country> countries;
	@NonNull CTRecordsById<WarehouseId, I_M_Warehouse> warehouses;
	/** for the tour of the send */
	@NonNull ImmutableMap<WarehouseId, I_CT_DepotTimeWindow> depotTimeWindows;
	@NonNull CTRecordsById<ProductId, I_M_Product> products;
	@NonNull CTRecordsById<OrderLineId, I_C_OrderLine> orderLines;

	@Nullable
	String getCountryCodeOrNull(@Nullable final I_C_Location address)
	{
		if (address == null || address.getC_Country_ID() <= 0)
		{
			return null;
		}
		return countries.get(CountryId.ofRepoId(address.getC_Country_ID())).getCountryCode();
	}

	/** Everything the given stops need, with one query per table (and one for the depot time windows of the tour). */
	static CTStopsMasterData load(@NonNull final List<CTStop> stops, @NonNull final TourId tourId, @NonNull final CTMasterDataRepository masterDataRepository)
	{
		final CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> schedules = masterDataRepository.getByIds(
				stops.stream().flatMap(stop -> stop.getItems().stream()).map(CTStopItem::getShipmentScheduleId).collect(ImmutableSet.toImmutableSet()),
				I_M_ShipmentSchedule.class);
		final CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> locations = masterDataRepository.getByIds(
				stops.stream().map(CTStop::getBpartnerLocationId).collect(ImmutableSet.toImmutableSet()),
				I_C_BPartner_Location.class);
		final CTRecordsById<WarehouseId, I_M_Warehouse> warehouses = masterDataRepository.getByIds(
				stops.stream().map(CTStop::getWarehouseId).collect(ImmutableSet.toImmutableSet()),
				I_M_Warehouse.class);
		final CTRecordsById<ProductId, I_M_Product> products = masterDataRepository.getByIds(
				schedules.getRecords().stream().map(schedule -> ProductId.ofRepoIdOrNull(schedule.getM_Product_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()),
				I_M_Product.class);

		final Set<BPartnerId> bpartnerIds = new LinkedHashSet<>();
		stops.forEach(stop -> bpartnerIds.add(stop.getBpartnerLocationId().getBpartnerId()));
		products.getRecords().forEach(product -> addIfNotNull(bpartnerIds, BPartnerId.ofRepoIdOrNull(product.getManufacturer_ID()))); // the brand

		final Set<LocationId> addressIds = new LinkedHashSet<>();
		locations.getRecords().forEach(location -> addIfNotNull(addressIds, LocationId.ofRepoIdOrNull(location.getC_Location_ID())));
		warehouses.getRecords().forEach(warehouse -> addIfNotNull(addressIds, LocationId.ofRepoIdOrNull(warehouse.getC_Location_ID())));
		final CTRecordsById<LocationId, I_C_Location> addresses = masterDataRepository.getByIds(addressIds, I_C_Location.class);

		return CTStopsMasterData.builder()
				.schedules(schedules)
				.shippers(masterDataRepository.getByIds(
						schedules.getRecords().stream().map(schedule -> ShipperId.ofRepoIdOrNull(schedule.getM_Shipper_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()),
						I_M_Shipper.class))
				.locations(locations)
				.bpartners(masterDataRepository.getByIds(bpartnerIds, I_C_BPartner.class))
				.addresses(addresses)
				.countries(masterDataRepository.getByIds(
						addresses.getRecords().stream().map(address -> CountryId.ofRepoIdOrNull(address.getC_Country_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()),
						I_C_Country.class))
				.warehouses(warehouses)
				.depotTimeWindows(masterDataRepository.getDepotTimeWindows(
						warehouses.getRecords().stream().map(warehouse -> WarehouseId.ofRepoId(warehouse.getM_Warehouse_ID())).collect(ImmutableList.toImmutableList()),
						tourId))
				.products(products)
				.orderLines(masterDataRepository.getByIds(
						schedules.getRecords().stream().map(schedule -> OrderLineId.ofRepoIdOrNull(schedule.getC_OrderLine_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()),
						I_C_OrderLine.class))
				.build();
	}

	private static <T> void addIfNotNull(final Set<T> set, @Nullable final T element)
	{
		if (element != null)
		{
			set.add(element);
		}
	}
}
