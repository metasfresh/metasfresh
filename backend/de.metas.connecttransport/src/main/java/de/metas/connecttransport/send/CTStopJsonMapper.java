package de.metas.connecttransport.send;

import com.google.common.base.Joiner;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.CoalesceUtil;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.json.JsonCTStopItem;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.location.CountryId;
import de.metas.location.LocationId;
import de.metas.order.OrderLineId;
import de.metas.product.ProductId;
import de.metas.tourplanning.model.TourId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Maps the stops of a Connect-Transport file to the outbound JSON (one {@link JsonCTStop} per stop). */
@Component
@RequiredArgsConstructor
public class CTStopJsonMapper
{
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
	/** REST-API custom column of {@code C_OrderLine} (copied by name from {@code C_OLCand}), not part of the generated model */
	public static final String COLUMNNAME_C_OrderLine_EndCustomerReference = "EndCustomerReference";

	/**
	 * Connect-Transport limit of {@code A_NAME} / {@code Z_NAME}, in characters. CT does not truncate: a longer name
	 * makes CT drop the stop, and since its import deletes an order before re-creating it, the version already in CT vanishes too. Only the
	 * customer name can exceed it ({@code C_BPartner_Location.BPartnerName} is varchar(255)); the depot name ({@code M_Warehouse.Name},
	 * varchar(60)) and {@code C_BPartner.Name} (varchar(100)) cannot.
	 */
	public static final int MAX_NAME_LENGTH = 200;

	/**
	 * Connect-Transport limit of the address: street, postcode, city and country name together, in characters; same
	 * consequence as the name. Street (100), postcode (10) and city (60) plus a country name (up to 60) can exceed it.
	 */
	public static final int MAX_ADDRESS_LENGTH = 200;

	/** {@code Z_ASG} of every delivery stop; empty = none */
	public static final String SYSCONFIG_DropOffPermissionText = "de.metas.connecttransport.DropOffPermissionText";

	/**
	 * {@code Z_EMAIL} of every stop when set; empty = off. Set on every instance that uploads to Connect-Transport's test client, never on
	 * production: the test client sends real tour and proof-of-delivery mails to the stop's e-mail.
	 */
	public static final String SYSCONFIG_TestEmailOverride = "de.metas.connecttransport.TestEmailOverride";

	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	@NonNull private final CTMasterDataLoader masterDataLoader;
	@NonNull private final CTInvoiceEmailSource invoiceEmailSource;

	/** @param tourId the tour of the send's tour instance: its depot time windows apply */
	public List<JsonCTStop> toJson(@NonNull final List<CTStop> stops, @NonNull final TourId tourId)
	{
		final ImmutableMap<BPartnerId, String> invoiceEmails = invoiceEmailSource.getInvoiceEmails(
				stops.stream().map(stop -> stop.getBpartnerLocationId().getBpartnerId()).collect(ImmutableSet.toImmutableSet()));
		final ImmutableMap<BPartnerLocationId, String> shipToContactEmails = masterDataLoader.getShipToContactEmails(
				stops.stream().map(CTStop::getBpartnerLocationId).collect(ImmutableSet.toImmutableSet()));
		final CTStopsMasterData masterData = CTStopsMasterData.load(stops, tourId, masterDataLoader);
		final String dropOffPermission = StringUtils.trimBlankToNull(sysConfigBL.getValue(SYSCONFIG_DropOffPermissionText, ""));
		final String testEmailOverride = StringUtils.trimBlankToNull(sysConfigBL.getValue(SYSCONFIG_TestEmailOverride, ""));
		return stops.stream()
				.map(stop -> toJson(stop, invoiceEmails, shipToContactEmails, dropOffPermission, testEmailOverride, masterData))
				.collect(Collectors.toList());
	}

	private static JsonCTStop toJson(
			final CTStop stop,
			final Map<BPartnerId, String> invoiceEmails,
			final Map<BPartnerLocationId, String> shipToContactEmails,
			@Nullable final String dropOffPermission,
			@Nullable final String testEmailOverride,
			final CTStopsMasterData masterData)
	{
		final List<JsonCTStopItem> items = new ArrayList<>();
		final Set<String> orderNos = new LinkedHashSet<>();
		for (final CTStopItem item : stop.getItems())
		{
			final I_M_ShipmentSchedule schedule = masterData.getSchedules().get(item.getShipmentScheduleId());
			orderNos.add(item.getOrderNo());
			items.add(toJson(item, schedule, masterData));
		}

		final BPartnerLocationId locationId = stop.getBpartnerLocationId();
		final I_C_BPartner_Location location = masterData.getLocations().get(locationId);
		final I_C_BPartner bpartner = masterData.getBpartners().get(locationId.getBpartnerId());
		final I_C_Location address = getCustomerAddressOrNull(masterData.getAddresses(), location);

		final I_M_Warehouse warehouse = masterData.getWarehouses().get(stop.getWarehouseId());
		final I_C_Location depotAddress = masterData.getAddresses().getOrNull(LocationId.ofRepoIdOrNull(warehouse.getC_Location_ID()));
		final I_CT_DepotTimeWindow window = masterData.getDepotTimeWindows().get(stop.getWarehouseId());

		return JsonCTStop.builder()
				.stopKey(stop.getKey())
				.runDate(stop.getRunDate().toString())
				.deliveryDate(stop.getDeliveryDate().toString())
				.tourType(stop.getTourType().getCode())
				.direction(stop.getDirection().getCode())
				.weightKg(stop.getWeightKg())
				.space(stop.getSpace())
				.depotName(warehouse.getName())
				.depotAddress1(depotAddress != null ? depotAddress.getAddress1() : null)
				.depotAddress2(depotAddress != null ? depotAddress.getAddress2() : null)
				.depotPostal(depotAddress != null ? depotAddress.getPostal() : null)
				.depotCity(depotAddress != null ? depotAddress.getCity() : null)
				.depotCountryCode(masterData.getCountryCodeOrNull(depotAddress))
				.depotPlaceId(warehouse.getCarrierPlaceId())
				.depotTimeEarliest(window != null ? formatTime(window.getCT_TimeEarliest()) : null)
				.depotTimeLatest(window != null ? formatTime(window.getCT_TimeLatest()) : null)
				.customerNo(bpartner.getValue())
				.customerName(getCustomerName(location, bpartner))
				.address1(address != null ? address.getAddress1() : null)
				.address2(address != null ? address.getAddress2() : null)
				.postal(address != null ? address.getPostal() : null)
				.city(address != null ? address.getCity() : null)
				.countryCode(masterData.getCountryCodeOrNull(address))
				// The generated I_C_Location getter returns BigDecimal.ZERO for a NULL column, so a null-check is required:
				// a location without coordinates must send empty, not 0 (0,0 is a real but wrong location).
				.latitude(address != null && !InterfaceWrapperHelper.isNull(address, I_C_Location.COLUMNNAME_Latitude) ? address.getLatitude() : null)
				.longitude(address != null && !InterfaceWrapperHelper.isNull(address, I_C_Location.COLUMNNAME_Longitude) ? address.getLongitude() : null)
				.email(testEmailOverride != null
						? testEmailOverride
						: getDeliveryEmail(shipToContactEmails.get(locationId), location, invoiceEmails.get(locationId.getBpartnerId())))
				.deliveryInfo(StringUtils.trimBlankToNull(location.getDeliveryInfo()))
				.dropOffPermission(stop.getDirection() == CTDirection.DELIVERY ? dropOffPermission : null)
				.orderNos(orderNos)
				.shipmentPricePrinted(bpartner.isShipmentPricePrinted())
				.items(items)
				.build();
	}

	/**
	 * Checks the master data of the stops, loaded once: which stops Connect-Transport would not create ({@link StopsCheck#getOverLimit()}), and
	 * which of the other stops have an address without postcode ({@link StopsCheck#getAddressesWithoutPostal()}).
	 */
	public StopsCheck checkStops(@NonNull final List<CTStop> stops)
	{
		if (stops.isEmpty())
		{
			return new StopsCheck(new StopsOverLimit(ImmutableList.of(), ImmutableList.of()), ImmutableList.of());
		}
		final CTRecordsById<WarehouseId, I_M_Warehouse> warehouses = masterDataLoader.getWarehousesByIds(
				stops.stream().map(CTStop::getWarehouseId).collect(ImmutableSet.toImmutableSet()));
		final Set<LocationId> depotAddressIds = new LinkedHashSet<>();
		warehouses.getRecords().forEach(warehouse -> addIfNotNull(depotAddressIds, LocationId.ofRepoIdOrNull(warehouse.getC_Location_ID())));
		final CustomerMasterData customers = loadCustomerMasterData(stops, depotAddressIds);

		final StopsOverLimit overLimit = getStopsOverLimit(stops, warehouses, customers);
		final List<CTStop> notOverLimit = stops.stream().filter(stop -> !overLimit.contains(stop)).collect(ImmutableList.toImmutableList());
		return new StopsCheck(overLimit, describeStopsWithoutPostal(notOverLimit, customers));
	}

	/**
	 * @return the stops Connect-Transport would not create because a value is longer than its limit: the customer name ({@code Z_NAME} of a
	 * delivery, {@code A_NAME} of a pickup) longer than {@link #MAX_NAME_LENGTH}, or the address of the customer or of the depot as CT builds
	 * it ({@link #getCTAddress}) longer than {@link #MAX_ADDRESS_LENGTH} characters. A stop over both limits is reported for its name only.
	 */
	private StopsOverLimit getStopsOverLimit(
			@NonNull final List<CTStop> stops,
			@NonNull final CTRecordsById<WarehouseId, I_M_Warehouse> warehouses,
			@NonNull final CustomerMasterData customers)
	{
		final CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> locations = customers.getLocations();
		final CTRecordsById<BPartnerId, I_C_BPartner> bpartners = customers.getBpartners();
		final CTRecordsById<LocationId, I_C_Location> addresses = customers.getAddresses();
		final CTRecordsById<CountryId, I_C_Country> countries = masterDataLoader.getCountriesByIds(
				addresses.getRecords().stream().map(address -> CountryId.ofRepoIdOrNull(address.getC_Country_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()));

		final ImmutableList.Builder<CTStop> nameTooLong = ImmutableList.builder();
		final ImmutableList.Builder<CTStop> addressTooLong = ImmutableList.builder();
		for (final CTStop stop : stops)
		{
			final I_C_BPartner_Location location = locations.get(stop.getBpartnerLocationId());
			if (length(getCustomerName(location, bpartners.get(stop.getBpartnerLocationId().getBpartnerId()))) > MAX_NAME_LENGTH)
			{
				nameTooLong.add(stop);
				continue;
			}
			final I_C_Location customerAddress = getCustomerAddressOrNull(addresses, location);
			final I_C_Location depotAddress = addresses.getOrNull(LocationId.ofRepoIdOrNull(warehouses.get(stop.getWarehouseId()).getC_Location_ID()));
			if (length(getCTAddress(customerAddress, countries)) > MAX_ADDRESS_LENGTH || length(getCTAddress(depotAddress, countries)) > MAX_ADDRESS_LENGTH)
			{
				addressTooLong.add(stop);
			}
		}
		return new StopsOverLimit(nameTooLong.build(), addressTooLong.build());
	}

	/**
	 * @return one text per ADDRESS (bpartner location) without postcode (null or blank), e.g. {@code Muster (K1), Hauptstrasse 1, Ulm: 1001, 1002}:
	 * customer name and number, street, city, then the order numbers of all the address's stops (a delivery and a pickup stop of one address give
	 * one text). Such a stop is sent all the same, its place ID is the customer number only.
	 */
	private static List<String> describeStopsWithoutPostal(@NonNull final List<CTStop> stops, @NonNull final CustomerMasterData customers)
	{
		final Map<BPartnerLocationId, List<CTStop>> stopsByAddress = new LinkedHashMap<>();
		for (final CTStop stop : stops)
		{
			final I_C_BPartner_Location location = customers.getLocations().get(stop.getBpartnerLocationId());
			final I_C_Location address = getCustomerAddressOrNull(customers.getAddresses(), location);
			if (address == null || StringUtils.trimBlankToNull(address.getPostal()) == null)
			{
				stopsByAddress.computeIfAbsent(stop.getBpartnerLocationId(), k -> new ArrayList<>()).add(stop);
			}
		}

		final ImmutableList.Builder<String> result = ImmutableList.builder();
		stopsByAddress.forEach((locationId, addressStops) -> result.add(describeAddressWithoutPostal(customers, locationId, addressStops)));
		return result.build();
	}

	@NonNull
	private static String describeAddressWithoutPostal(
			@NonNull final CustomerMasterData customers,
			@NonNull final BPartnerLocationId locationId,
			@NonNull final List<CTStop> addressStops)
	{
		final I_C_BPartner_Location location = customers.getLocations().get(locationId);
		final I_C_Location address = getCustomerAddressOrNull(customers.getAddresses(), location);
		final I_C_BPartner bpartner = customers.getBpartners().get(locationId.getBpartnerId());
		final String orderNos = addressStops.stream().flatMap(stop -> stop.getItems().stream()).map(CTStopItem::getOrderNo).distinct().collect(Collectors.joining(", "));
		return Joiner.on(", ").skipNulls().join(
				getCustomerName(location, bpartner) + " (" + bpartner.getValue() + ")",
				address != null ? StringUtils.trimBlankToNull(address.getAddress1()) : null,
				address != null ? StringUtils.trimBlankToNull(address.getCity()) : null)
				+ ": " + orderNos;
	}

	/** the customer-side master data of the stops: bpartner locations, bpartners and the addresses of the locations (and of {@code extraAddressIds}) */
	private CustomerMasterData loadCustomerMasterData(@NonNull final List<CTStop> stops, @NonNull final Set<LocationId> extraAddressIds)
	{
		final CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> locations = masterDataLoader.getBPartnerLocationsByIds(
				stops.stream().map(CTStop::getBpartnerLocationId).collect(ImmutableSet.toImmutableSet()));
		final CTRecordsById<BPartnerId, I_C_BPartner> bpartners = masterDataLoader.getBPartnersByIds(
				stops.stream().map(stop -> stop.getBpartnerLocationId().getBpartnerId()).collect(ImmutableSet.toImmutableSet()));
		final Set<LocationId> addressIds = new LinkedHashSet<>();
		locations.getRecords().forEach(location -> addIfNotNull(addressIds, LocationId.ofRepoIdOrNull(location.getC_Location_ID())));
		addressIds.addAll(extraAddressIds);
		return new CustomerMasterData(locations, bpartners, masterDataLoader.getLocationsByIds(addressIds));
	}

	/** @return the address (C_Location) of the bpartner location, or {@code null} if it has none */
	@Nullable
	private static I_C_Location getCustomerAddressOrNull(@NonNull final CTRecordsById<LocationId, I_C_Location> addresses, @NonNull final I_C_BPartner_Location location)
	{
		return addresses.getOrNull(LocationId.ofRepoIdOrNull(location.getC_Location_ID()));
	}

	@Value
	private static class CustomerMasterData
	{
		@NonNull CTRecordsById<BPartnerLocationId, I_C_BPartner_Location> locations;
		@NonNull CTRecordsById<BPartnerId, I_C_BPartner> bpartners;
		@NonNull CTRecordsById<LocationId, I_C_Location> addresses;
	}

	@Value
	public static class StopsCheck
	{
		@NonNull StopsOverLimit overLimit;
		/** one text per address without postcode, of the stops that are not over a limit */
		@NonNull List<String> addressesWithoutPostal;
	}

	@Value
	public static class StopsOverLimit
	{
		@NonNull ImmutableList<CTStop> nameTooLong;
		@NonNull ImmutableList<CTStop> addressTooLong;

		public boolean contains(@NonNull final CTStop stop)
		{
			return nameTooLong.contains(stop) || addressTooLong.contains(stop);
		}
	}

	/**
	 * The address as Connect-Transport builds it to check its limit: street, postcode, city and country name, e.g.
	 * {@code Biberacher Straße 20, 88400 Biberach an der Riß, Deutschland}; blank parts left out. CT names the country itself from the country
	 * code; the country's name in metasfresh ({@code C_Country.Name}, German) stands in for it.
	 */
	static String getCTAddress(@Nullable final I_C_Location address, @NonNull final CTRecordsById<CountryId, I_C_Country> countries)
	{
		if (address == null)
		{
			return "";
		}
		final I_C_Country country = countries.getOrNull(CountryId.ofRepoIdOrNull(address.getC_Country_ID()));
		final String postalAndCity = Joiner.on(' ').skipNulls().join(StringUtils.trimBlankToNull(address.getPostal()), StringUtils.trimBlankToNull(address.getCity()));
		return Joiner.on(", ").skipNulls().join(
				StringUtils.trimBlankToNull(address.getAddress1()),
				StringUtils.trimBlankToNull(postalAndCity),
				country != null ? StringUtils.trimBlankToNull(country.getName()) : null);
	}

	/** Connect-Transport counts every character once */
	private static int length(@NonNull final String value)
	{
		return value.codePointCount(0, value.length());
	}

	private static <T> void addIfNotNull(final Set<T> set, @Nullable final T element)
	{
		if (element != null)
		{
			set.add(element);
		}
	}

	/** {@code Z_NAME} of a delivery, {@code A_NAME} of a pickup: the business partner name of the location, else the partner's name. */
	private static String getCustomerName(@NonNull final I_C_BPartner_Location location, @NonNull final I_C_BPartner bpartner)
	{
		return CoalesceUtil.coalesceNotNull(StringUtils.trimBlankToNull(location.getBPartnerName()), bpartner.getName());
	}

	/**
	 * {@code Z_EMAIL}: the first non-blank of the e-mail of the location's ship-to contact ({@link CTMasterDataLoader#getShipToContactEmails}),
	 * the location's e-mail, the partner's invoice e-mail. Not used while {@value #SYSCONFIG_TestEmailOverride} is set.
	 */
	@Nullable
	private static String getDeliveryEmail(@Nullable final String shipToContactEmail, @NonNull final I_C_BPartner_Location location, @Nullable final String invoiceEmail)
	{
		return CoalesceUtil.firstNotBlank(shipToContactEmail, location.getEMail(), invoiceEmail);
	}

	private static JsonCTStopItem toJson(final CTStopItem item, final I_M_ShipmentSchedule schedule, final CTStopsMasterData masterData)
	{
		final I_M_Product product = masterData.getProducts().get(ProductId.ofRepoId(schedule.getM_Product_ID()));
		final String brand = product.getManufacturer_ID() > 0
				? masterData.getBpartners().get(BPartnerId.ofRepoId(product.getManufacturer_ID())).getName()
				: null;

		BigDecimal priceActual = null;
		String endCustomerReference = null;
		if (schedule.getC_OrderLine_ID() > 0)
		{
			final I_C_OrderLine orderLine = masterData.getOrderLines().get(OrderLineId.ofRepoId(schedule.getC_OrderLine_ID()));
			priceActual = orderLine.getPriceActual();
			// REST-API custom column (IsRestAPICustomColumn = Y), filled from C_OLCand by name and not in the core generated model: read by name
			endCustomerReference = StringUtils.trimBlankToNull(InterfaceWrapperHelper.getValueOrNull(orderLine, COLUMNNAME_C_OrderLine_EndCustomerReference));
		}

		return JsonCTStopItem.builder()
				.shipmentScheduleId(item.getShipmentScheduleId().getRepoId())
				.orderNo(item.getOrderNo())
				.orderReference(item.getOrderReference())
				.qty(item.getQty())
				.productNo(item.getProductNo())
				.productName(item.getProductName())
				.brand(brand)
				.gtin(StringUtils.trimBlankToNull(product.getGTIN()))
				.unitGrossWeightKg(item.getWeightKg())
				.spaceQty(item.getSpaceQty())
				.priceActual(priceActual)
				.endCustomerReference(endCustomerReference)
				.build();
	}


	@Nullable
	private static String formatTime(@Nullable final Timestamp time)
	{
		return time != null ? time.toLocalDateTime().toLocalTime().format(TIME_FORMAT) : null;
	}
}
