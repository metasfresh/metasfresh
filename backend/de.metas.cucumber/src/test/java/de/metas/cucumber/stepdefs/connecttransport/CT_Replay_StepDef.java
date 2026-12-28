package de.metas.cucumber.stepdefs.connecttransport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.base.Strings;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTDirection;
import de.metas.connecttransport.send.CTRunCalendar;
import de.metas.connecttransport.send.CTSendId;
import de.metas.connecttransport.send.CTSendService;
import de.metas.connecttransport.send.CTSendStatus;
import de.metas.connecttransport.send.CTShipperGateway;
import de.metas.connecttransport.send.CTStopBuilder;
import de.metas.connecttransport.send.CTStopJsonMapper;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDef;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDef;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileComparator;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser.CTUploadFile;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser.Item;
import de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser.Row;
import de.metas.cucumber.stepdefs.inventory.M_Inventory_StepDef;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDef;
import de.metas.cucumber.stepdefs.order.C_OrderLine_StepDefData;
import de.metas.cucumber.stepdefs.order.C_Order_StepDef;
import de.metas.cucumber.stepdefs.order.C_Order_StepDefData;
import de.metas.cucumber.stepdefs.pricing.M_PriceList_StepDef;
import de.metas.cucumber.stepdefs.product.M_Product_StepDef;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.shipper.M_Shipper_StepDef;
import de.metas.cucumber.stepdefs.tourplanning.M_Tour_StepDef;
import de.metas.cucumber.stepdefs.tourplanning.M_Tour_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDef;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.location.ILocationDAO;
import de.metas.location.LocationId;
import de.metas.order.IOrderDAO;
import de.metas.product.IProductDAO;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.datatable.DataTableTypeRegistry;
import io.cucumber.datatable.DataTableTypeRegistryTableConverter;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions to replay a Connect-Transport (CT) upload file: they rebuild the masterdata and the sales orders behind a reference file,
 * run the final send of the run day and compare what the final send hands to the CT export with the reference file.
 * <p>
 * The masterdata is created with the existing step definitions (pricing, shipper, tour, warehouse, partner, location, product, order),
 * including their CT columns; the few columns no step definition offers are set with typed setters and saved by the entity's DAO. The file parsing and the comparison are in
 * {@link de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileParser} and
 * {@link de.metas.cucumber.stepdefs.connecttransport.replay.CTUploadFileComparator}.
 *
 * @see CT_Send_StepDef
 */
@RequiredArgsConstructor
public class CT_Replay_StepDef
{
	private static final String PRICING_SYSTEM = "replayPricingSystem";
	private static final String PRICE_LIST = "replayPriceList";
	private static final String PRICE_LIST_VERSION = "replayPriceListVersion";
	private static final String SHIPPER = "replayShipper";
	private static final String NIGHT_TOUR = "replayNightTour";
	private static final String DAY_TOUR = "replayDayTour";
	/** the customer tours (tour master) of the delivery addresses, every day of the week */
	private static final String CUSTOMER_NIGHT_TOUR_VERSION = "replayCustomerNightTourVersion";
	private static final String CUSTOMER_DAY_TOUR_VERSION = "replayCustomerDayTourVersion";
	private static final String ACCESSORIES_CATEGORY_NAME = "Accessories";
	private static final String DEFAULT_PRICE = "50.00";
	/** send start 06:30, cut-off 14:30 + final send delay 10 min = final send at 14:40 */
	private static final String FINAL_SEND_TIME = "T14:40";
	private static final String COLUMN_FileStop = "FileStop";
	private static final String COLUMN_Z_PLACE_ID = "Z_PLACE_ID";
	private static final String COLUMN_A_PLACE_ID = "A_PLACE_ID";
	/** {@code side} of an event of the import script: the {@code Z_} row of a stop, its delivery address */
	private static final String SIDE_DELIVERY = "Z";

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final IShipmentScheduleInvalidateBL shipmentScheduleInvalidateBL = Services.get(IShipmentScheduleInvalidateBL.class);
	@NonNull private final ILocationDAO locationDAO = Services.get(ILocationDAO.class);
	@NonNull private final IProductDAO productDAO = Services.get(IProductDAO.class);
	@NonNull private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final CTSendService sendService = SpringContextHolder.instance.getBean(CTSendService.class);
	@NonNull private final CTRunCalendar runCalendar = SpringContextHolder.instance.getBean(CTRunCalendar.class);

	@NonNull private final CT_Send_StepDef ctSendStepDef;
	@NonNull private final CT_StepDefData ctSendTable;
	@NonNull private final M_PriceList_StepDef priceListStepDef;
	@NonNull private final M_Shipper_StepDef shipperStepDef;
	@NonNull private final M_Warehouse_StepDef warehouseStepDef;
	@NonNull private final C_BPartner_StepDef bpartnerStepDef;
	@NonNull private final C_BPartner_Location_StepDef bpartnerLocationStepDef;
	@NonNull private final M_Product_StepDef productStepDef;
	@NonNull private final C_Order_StepDef orderStepDef;
	@NonNull private final C_OrderLine_StepDef orderLineStepDef;
	@NonNull private final M_Tour_StepDef tourStepDef;
	@NonNull private final M_Inventory_StepDef inventoryStepDef;
	@NonNull private final C_OrderLine_StepDefData orderLineTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_Order_StepDefData orderTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final M_Tour_StepDefData tourTable;
	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final CTDeliveryPlanningRepository deliveryPlanningRepository = SpringContextHolder.instance.getBean(CTDeliveryPlanningRepository.class);

	/** The files whose pickup rows were left out when the data was built: the comparison leaves them out, too. */
	private final Set<String> filesWithoutPickups = new HashSet<>();
	/** The ids of the final sends of the last "final send" step. */
	private List<Integer> finalSendIds = ImmutableList.of();
	/** the delivery stops of the feedback files applied to the replayed run: the stop key in the file (without {@code A_} / {@code Z_}) and the run's stop it was put on */
	private final Map<String, RekeyedStop> rekeyedStopsByFileStop = new HashMap<>();
	/** the price list versions of the last rebuilt reference data, one per delivery country */
	private List<String> priceListVersionIdentifiers = ImmutableList.of();

	// ------------------------------------------------------------------------------------------------------------
	// reference data
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Rebuilds the masterdata and the completed sales orders behind a CT upload file: depots (warehouse, CT place id, time windows), customers
	 * (partner, ship-to location allowed for Connect-Transport, tour type from {@code TOUR_NAME}, driver note, e-mail, price flag), products
	 * (no., name, brand as manufacturer, GTIN, unit weight, category "Accessories" for delivery rows without space), the Connect-Transport shipper and
	 * one sales order per customer, order reference and tour type, and the stock of every depot for the quantities it delivers. The promised date
	 * of every order is the delivery date of its tour type for the run date. Rebuilt customers get no delivery-day rows. Fails when the file has pickup rows.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: C_Order_StepDefData, C_OrderLine_StepDefData, M_Warehouse_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Given CT reference data is created from CT upload file "replay-smoke.csv" for run date "2026-11-23"
	 * }</pre>
	 */
	@Given("^CT reference data is created from CT upload file \"([^\"]*)\" for run date \"([^\"]*)\"$")
	public void createReferenceData(@NonNull final String fileName, @NonNull final String runDateString) throws Throwable
	{
		createReferenceData(fileName, runDateString, false);
	}

	/**
	 * Like the step without {@code without pickups}, but rows with direction pickup ({@code Z_ITEM_RETURNCODE} = 400) are skipped, so the expected stop count
	 * excludes them; the comparison step of the same scenario then skips the pickup rows of the reference file, too.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * Given CT reference data is created from CT upload file "replay-smoke-pickup.csv" for run date "2026-11-23" without pickups
	 * }</pre>
	 */
	@Given("^CT reference data is created from CT upload file \"([^\"]*)\" for run date \"([^\"]*)\" without pickups$")
	public void createReferenceDataWithoutPickups(@NonNull final String fileName, @NonNull final String runDateString) throws Throwable
	{
		createReferenceData(fileName, runDateString, true);
	}

	private void createReferenceData(final String fileName, final String runDateString, final boolean withoutPickups) throws Throwable
	{
		CTUploadFile file = CTUploadFileParser.parse(fileName);
		if (file.hasPickups())
		{
			if (!withoutPickups)
			{
				throw new AdempiereException("pickup rows are not rebuilt here; use the 'without pickups' variant");
			}
			file = file.withoutPickups();
			filesWithoutPickups.add(fileName);
		}
		assertThat(file.getRows()).as("rows of CT upload file %s", fileName).isNotEmpty();

		final LocalDate runDate = LocalDate.parse(runDateString);
		for (final Row row : file.getRows())
		{
			assertThat(row.getTourNameDate()).as("date of TOUR_NAME in record %s", row.getLineNo()).isEqualTo(runDate);
		}

		createPricing(file);
		createShipperAndTours(file);
		final Map<String, String> depotIdentifiers = createDepots(file);
		createProducts(file);
		createCustomers(file);
		createStock(file, runDate, depotIdentifiers);
		createOrders(file, runDate, depotIdentifiers);
	}

	/**
	 * A run sends only what is available for delivery: every depot gets the quantity of each product its rows deliver, by one completed
	 * inventory per depot, before the orders are created.
	 */
	private void createStock(final CTUploadFile file, final LocalDate runDate, final Map<String, String> depotIdentifiers)
	{
		final Map<String, Map<String, BigDecimal>> qtyByProductNoByDepot = new LinkedHashMap<>();
		for (final Row row : file.getRows())
		{
			qtyByProductNoByDepot.computeIfAbsent(depotIdentifiers.get(row.getTrimmed("A_PLACE_ID")), k -> new LinkedHashMap<>())
					.merge(row.getItem().getProductNo(), row.getItem().getQty(), BigDecimal::add);
		}

		int inventoryNo = 0;
		for (final Map.Entry<String, Map<String, BigDecimal>> depotEntry : qtyByProductNoByDepot.entrySet())
		{
			final String inventoryIdentifier = "replayStock" + (++inventoryNo);
			inventoryStepDef.createInventories(table(columns("Identifier", "M_Warehouse_ID", "MovementDate"), values(inventoryIdentifier, depotEntry.getKey(), runDate.minusDays(3).toString())));

			final List<List<String>> lineValues = new ArrayList<>();
			for (final Map.Entry<String, BigDecimal> productEntry : depotEntry.getValue().entrySet())
			{
				lineValues.add(values(inventoryIdentifier + "_" + productEntry.getKey(), inventoryIdentifier, productIdentifier(productEntry.getKey()), "PCE", productEntry.getValue().toPlainString(), "0"));
			}
			inventoryStepDef.addNewInventoryLines(tableOfRows(columns("Identifier", "M_Inventory_ID.Identifier", "M_Product_ID.Identifier", "UOM.X12DE355", "QtyCount", "QtyBook"), lineValues));
			inventoryStepDef.inventory_is_completed(inventoryIdentifier);
		}
	}

	/** one price list (and version) per delivery country of the file, all of the one pricing system */
	private void createPricing(final CTUploadFile file)
	{
		priceListStepDef.add_M_PricingSystem(table(columns("Identifier"), values(PRICING_SYSTEM)));
		final Set<String> countryCodes = new LinkedHashSet<>();
		countryCodes.add("DE");
		for (final Row row : file.getRows())
		{
			countryCodes.add(orDefault(row.getTrimmed("Z_ADDRESS_COUNTRYCODE"), "DE"));
		}
		for (final String countryCode : countryCodes)
		{
			priceListStepDef.add_M_PriceList(table(
					columns("Identifier", "M_PricingSystem_ID", "C_Country.CountryCode", "C_Currency.ISO_Code", "SOTrx"),
					values(PRICE_LIST + countryCode, PRICING_SYSTEM, countryCode, "EUR", "true")));
			priceListStepDef.add_M_PriceListVersion(table(
					columns("Identifier", "M_PriceList_ID"),
					values(PRICE_LIST_VERSION + countryCode, PRICE_LIST + countryCode)));
		}
		priceListVersionIdentifiers = countryCodes.stream().map(countryCode -> PRICE_LIST_VERSION + countryCode).collect(Collectors.toList());
	}

	private void createShipperAndTours(final CTUploadFile file)
	{
		shipperStepDef.createOrUpdateShippers(table(columns("Identifier"), values(SHIPPER)));

		final String agreementText = file.getRows().stream()
				.map(row -> row.getTrimmed("Z_ASG"))
				.filter(text -> !text.isEmpty())
				.findFirst()
				.orElse(null);
		shipperStepDef.updateShipper(table(
				columns("Identifier", "ShipperGateway", "OrderTransmissionStartTime", "OrderCutOffTime"),
				values(SHIPPER, CTShipperGateway.ID.toJson(), "06:30", "14:30")));
		// Z_ASG is the same text for every delivery stop: the drop-off permission sysconfig
		sysConfigBL.setValue(CTStopJsonMapper.SYSCONFIG_DropOffPermissionText, agreementText != null ? agreementText : "", ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);

		tourStepDef.metasfresh_contains_M_Tours(tableOfRows(columns("Identifier", "TourType"), ImmutableList.of(values(NIGHT_TOUR, "N"), values(DAY_TOUR, "T"))));
		sysConfigBL.setValue(CTTourInstanceRepository.SYSCONFIG_RunTourId_Night, String.valueOf(tourTable.get(NIGHT_TOUR).getM_Tour_ID()), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
		sysConfigBL.setValue(CTTourInstanceRepository.SYSCONFIG_RunTourId_Day, String.valueOf(tourTable.get(DAY_TOUR).getM_Tour_ID()), ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);

		tourStepDef.metasfresh_contains_M_Tours(tableOfRows(columns("Identifier", "TourType"),
				ImmutableList.of(values("replayCustomerNightTour", "N"), values("replayCustomerDayTour", "T"))));
		final List<String> versionColumns = columns("Identifier", "M_Tour_ID", "ValidFrom", "IsWeekly", "OnMonday", "OnTuesday", "OnWednesday", "OnThursday", "OnFriday", "OnSaturday", "OnSunday");
		tourStepDef.metasfresh_contains_M_TourVersions(tableOfRows(versionColumns, ImmutableList.of(
				values(CUSTOMER_NIGHT_TOUR_VERSION, "replayCustomerNightTour", "2000-01-01", "Y", "Y", "Y", "Y", "Y", "Y", "Y", "Y"),
				values(CUSTOMER_DAY_TOUR_VERSION, "replayCustomerDayTour", "2000-01-01", "Y", "Y", "Y", "Y", "Y", "Y", "Y", "Y"))));
	}

	/** @return the warehouse identifier by depot place id ({@code A_PLACE_ID}) */
	private Map<String, String> createDepots(final CTUploadFile file)
	{
		final Map<String, String> identifierByPlaceId = new LinkedHashMap<>();
		final Set<String> windows = new HashSet<>();
		for (final Row row : file.getRows())
		{
			final String placeId = row.getTrimmed("A_PLACE_ID");
			String identifier = identifierByPlaceId.get(placeId);
			if (identifier == null)
			{
				identifier = depotIdentifier(placeId);
				identifierByPlaceId.put(placeId, identifier);

				warehouseStepDef.create_M_Warehouse(table(columns("Identifier", "CarrierPlaceId"), values(identifier, placeId)));

				final I_C_Location location = InterfaceWrapperHelper.newInstance(I_C_Location.class);
				location.setC_Country_ID(StepDefConstants.COUNTRY_ID.getRepoId());
				location.setAddress1(blankToNull(row.getTrimmed("A_ADDRESS_STREET")));
				location.setPostal(blankToNull(postcode(row.getTrimmed("A_ADDRESS_POSTCODE"), placeId)));
				location.setCity(blankToNull(row.getTrimmed("A_ADDRESS_CITY")));
				locationDAO.save(location);

				// no step definition and no record DAO sets the address and the name of a warehouse
				final I_M_Warehouse warehouse = warehouseTable.get(identifier);
				warehouse.setC_Location_ID(location.getC_Location_ID());
				if (!row.getTrimmed("A_NAME").isEmpty() && !CTUploadFileComparator.isPlaceholder(row.getTrimmed("A_NAME")))
				{
					warehouse.setName(row.getTrimmed("A_NAME"));
				}
				InterfaceWrapperHelper.saveRecord(warehouse);
			}

			final String earliest = row.getTrimmed("A_ORDER_TIME_EARLIEST");
			final String latest = row.getTrimmed("A_ORDER_TIME_LATEST");
			if (!earliest.isEmpty() && !latest.isEmpty() && windows.add(identifier + "/" + row.getTourType()))
			{
				final I_CT_DepotTimeWindow window = InterfaceWrapperHelper.newInstance(I_CT_DepotTimeWindow.class);
				window.setM_Warehouse_ID(warehouseTable.get(identifier).getM_Warehouse_ID());
				window.setM_Tour_ID(tourTable.get("N".equals(row.getTourType()) ? NIGHT_TOUR : DAY_TOUR).getM_Tour_ID());
				window.setCT_TimeEarliest(timeOfDay(earliest));
				window.setCT_TimeLatest(timeOfDay(latest));
				InterfaceWrapperHelper.saveRecord(window);
			}
		}
		return identifierByPlaceId;
	}

	private void createProducts(final CTUploadFile file) throws Throwable
	{
		// brands are the manufacturers of the products
		final Map<String, String> brandIdentifiers = new LinkedHashMap<>();
		for (final Row row : file.getRows())
		{
			final String brand = row.getItem().getBrand();
			if (brand != null && !brandIdentifiers.containsKey(brand))
			{
				final String identifier = "brand_" + brandIdentifiers.size();
				brandIdentifiers.put(brand, identifier);
				bpartnerStepDef.metasfresh_contains_c_bpartners_without_locations(table(columns("Identifier", "Name", "IsVendor"), values(identifier, brand, "Y")));
			}
		}

		final Map<String, List<Row>> rowsByProductNo = new LinkedHashMap<>();
		for (final Row row : file.getRows())
		{
			rowsByProductNo.computeIfAbsent(row.getItem().getProductNo(), k -> new ArrayList<>()).add(row);
		}

		int accessoriesCategoryId = 0;
		for (final Map.Entry<String, List<Row>> entry : rowsByProductNo.entrySet())
		{
			final String productNo = entry.getKey();
			final Row first = entry.getValue().get(0);
			final Item item = first.getItem();

			final List<String> columns = new ArrayList<>(Arrays.asList("Identifier", "Value", "Name"));
			final List<String> values = new ArrayList<>(Arrays.asList(productIdentifier(productNo), productNo, item.getName()));
			if (!first.getTrimmed("ITEM_BARCODE").isEmpty())
			{
				columns.add("GTIN");
				values.add(first.getTrimmed("ITEM_BARCODE"));
			}
			productStepDef.metasfresh_contains_m_product(table(columns, values));

			final I_M_Product product = productTable.get(productIdentifier(productNo));
			final BigDecimal unitWeight = first.getDecimal("ITEM_WEIGHT");
			if (unitWeight != null)
			{
				product.setGrossWeight(unitWeight);
			}
			if (item.getBrand() != null)
			{
				product.setManufacturer_ID(bpartnerTable.get(brandIdentifiers.get(item.getBrand())).getC_BPartner_ID());
			}
			// deliveries without space (valves, sensors, ...) are the excluded category
			final boolean isAccessory = entry.getValue().stream()
					.allMatch(row -> row.getDecimal("ITEM_SPACE") != null && row.getDecimal("ITEM_SPACE").signum() == 0);
			if (isAccessory)
			{
				if (accessoriesCategoryId <= 0)
				{
					accessoriesCategoryId = getOrCreateAccessoriesCategoryId();
					sysConfigBL.setValue(CTStopBuilder.SYSCONFIG_SpaceExcludedProductCategoryNames, ACCESSORIES_CATEGORY_NAME, ClientId.SYSTEM, StepDefConstants.ORG_ID_SYSTEM);
				}
				product.setM_Product_Category_ID(accessoriesCategoryId);
			}
			else
			{
				product.setM_Product_Category_ID(StepDefConstants.PRODUCT_CATEGORY_STANDARD_ID.getRepoId());
			}
			productDAO.save(product);

			for (final String priceListVersionIdentifier : priceListVersionIdentifiers)
			{
				priceListStepDef.add_M_ProductPrice(table(
						columns("M_PriceList_Version_ID", "M_Product_ID", "PriceStd", "C_UOM_ID.X12DE355", "C_TaxCategory_ID.InternalName"),
						values(priceListVersionIdentifier, productIdentifier(productNo), DEFAULT_PRICE, "PCE", "Normal")));
			}
		}
	}

	private int getOrCreateAccessoriesCategoryId()
	{
		final I_M_Product_Category existing = queryBL.createQueryBuilder(I_M_Product_Category.class)
				.addEqualsFilter(I_M_Product_Category.COLUMNNAME_Name, ACCESSORIES_CATEGORY_NAME)
				.addOnlyActiveRecordsFilter()
				.create()
				.first(I_M_Product_Category.class);
		if (existing != null)
		{
			return existing.getM_Product_Category_ID();
		}

		final I_M_Product_Category category = InterfaceWrapperHelper.newInstance(I_M_Product_Category.class);
		category.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		category.setValue(ACCESSORIES_CATEGORY_NAME);
		category.setName(ACCESSORIES_CATEGORY_NAME);
		InterfaceWrapperHelper.saveRecord(category);
		return category.getM_Product_Category_ID();
	}

	private void createCustomers(final CTUploadFile file) throws Throwable
	{
		final Map<String, List<Row>> rowsByCustomerNo = new LinkedHashMap<>();
		for (final Row row : file.getRows())
		{
			rowsByCustomerNo.computeIfAbsent(row.getCustomerNo(), k -> new ArrayList<>()).add(row);
		}

		for (final Map.Entry<String, List<Row>> entry : rowsByCustomerNo.entrySet())
		{
			final String customerNo = entry.getKey();
			final List<Row> rows = entry.getValue();
			final Row first = rows.get(0);

			bpartnerStepDef.metasfresh_contains_c_bpartners_without_locations(table(
					columns("Identifier", "Value", "Name", "IsCustomer", "M_PricingSystem_ID"),
					values(customerIdentifier(customerNo), customerNo, orDefault(first.getTrimmed("Z_NAME"), "Customer " + customerNo), "Y", PRICING_SYSTEM)));
			// the price is printed in ITEM_DESCRIPTION for the customers that have a price there
			final boolean isPriceInItemText = rows.stream().anyMatch(row -> row.getItem().getPrice() != null);
			final I_C_BPartner customer = bpartnerTable.get(customerIdentifier(customerNo));
			customer.setIsShipmentPricePrinted(isPriceInItemText);
			bpartnerDAO.save(customer);

			// one ship-to location per delivery address (Z_PLACE_ID) of the customer
			final Map<String, List<Row>> rowsByPlaceId = new LinkedHashMap<>();
			for (final Row row : rows)
			{
				rowsByPlaceId.computeIfAbsent(row.getTrimmed("Z_PLACE_ID"), k -> new ArrayList<>()).add(row);
			}
			boolean isFirstLocation = true;
			for (final Map.Entry<String, List<Row>> placeEntry : rowsByPlaceId.entrySet())
			{
				createLocation(customerNo, placeEntry.getKey(), placeEntry.getValue(), isFirstLocation);
				isFirstLocation = false;
			}
		}
	}

	private void createLocation(final String customerNo, final String placeId, final List<Row> rows, final boolean isDefault) throws Throwable
	{
		final Row first = rows.get(0);
		final String locationIdentifier = locationIdentifier(placeId);
		// the GLN only keeps the locations of one customer apart (the step reuses the location with the same partner and GLN)
		bpartnerLocationStepDef.createC_BPartner_Location(table(
				columns("Identifier", "C_BPartner_ID", "IsBillToDefault", "IsShipToDefault", "C_Country_ID", "City", "Postal", "Address1", "GLN"),
				values(locationIdentifier, customerIdentifier(customerNo), String.valueOf(isDefault), String.valueOf(isDefault),
						orDefault(first.getTrimmed("Z_ADDRESS_COUNTRYCODE"), "DE"), first.getTrimmed("Z_ADDRESS_CITY"), postcode(first.getTrimmed("Z_ADDRESS_POSTCODE"), placeId), first.getTrimmed("Z_ADDRESS_STREET"), placeId)));

		final BigDecimal latitude = first.getDecimal("Z_ADDRESS_LATITUDE");
		final BigDecimal longitude = first.getDecimal("Z_ADDRESS_LONGITUDE");
		if (latitude != null || longitude != null)
		{
			final I_C_BPartner_Location bpLocation = bpartnerLocationTable.get(locationIdentifier);
			final I_C_Location location = locationDAO.getById(LocationId.ofRepoId(bpLocation.getC_Location_ID()));
			location.setLatitude(latitude);
			location.setLongitude(longitude);
			locationDAO.save(location);
		}

		// the address is on the every-day customer tour of its tour type
		tourStepDef.metasfresh_contains_M_TourVersionLines(table(
				columns("M_TourVersion_ID", "C_BPartner_Location_ID", "IsToBeFetched", "SeqNo"),
				values("N".equals(first.getTourType()) ? CUSTOMER_NIGHT_TOUR_VERSION : CUSTOMER_DAY_TOUR_VERSION, locationIdentifier, "N", "10")));

		final List<String> columns = new ArrayList<>(Arrays.asList("C_BPartner_Location_ID"));
		final List<String> values = new ArrayList<>(Arrays.asList(locationIdentifier));
		addIfNotBlank(columns, values, "EMail", firstNotBlank(rows, "Z_EMAIL"));
		addIfNotBlank(columns, values, "DeliveryInfo", firstNotBlank(rows, "Z_ORDER_REMARK"));
		bpartnerLocationStepDef.update_C_BPartner_Location(table(columns, values));
	}

	private void createOrders(final CTUploadFile file, final LocalDate runDate, final Map<String, String> depotIdentifiers) throws InterruptedException
	{
		// one order per customer, order reference (ITEM_DESCRIPTION) and tour type
		final Map<String, List<Row>> rowsByOrder = new LinkedHashMap<>();
		for (final Row row : file.getRows())
		{
			rowsByOrder.computeIfAbsent(row.getTrimmed("Z_PLACE_ID") + "/" + row.getItem().getOrderRef() + "/" + row.getTourType(), k -> new ArrayList<>()).add(row);
		}

		final List<String> orderColumns = columns("Identifier", "IsSOTrx", "C_BPartner_ID.Identifier", "DateOrdered", "OPT.C_BPartner_Location_ID.Identifier", "OPT.M_Warehouse_ID.Identifier");
		final List<List<String>> orderValues = new ArrayList<>();
		final List<String> lineColumns = columns("Identifier", "C_Order_ID.Identifier", "M_Product_ID.Identifier", "QtyEntered", "OPT.DatePromised", "OPT.M_Warehouse_ID.Identifier", "OPT.M_Shipper_ID.Identifier", "Price");
		final List<List<String>> lineValues = new ArrayList<>();
		final Map<String, Integer> lineCountByOrder = new LinkedHashMap<>();

		int orderNo = 0;
		int lineNo = 0;
		for (final List<Row> rows : rowsByOrder.values())
		{
			final Row first = rows.get(0);
			final String orderIdentifier = "replayOrder" + (++orderNo);
			orderValues.add(values(orderIdentifier, "true", customerIdentifier(first.getCustomerNo()), runDate.minusDays(3).toString(),
					locationIdentifier(first.getTrimmed("Z_PLACE_ID")), depotIdentifiers.get(first.getTrimmed("A_PLACE_ID"))));

			final LocalDate deliveryDate = runCalendar.getDeliveryDate(runDate, CTTourType.ofCode(first.getTourType()));
			for (final Row row : rows)
			{
				final Item item = row.getItem();
				lineValues.add(values("replayLine" + (++lineNo), orderIdentifier, productIdentifier(item.getProductNo()), item.getQty().toPlainString(),
						deliveryDate.toString(), depotIdentifiers.get(row.getTrimmed("A_PLACE_ID")), SHIPPER,
						item.getPrice() != null ? item.getPrice().toPlainString() : DEFAULT_PRICE));
			}
			lineCountByOrder.put(orderIdentifier, rows.size());
		}

		orderStepDef.metasfresh_contains_c_orders(tableOfRows(orderColumns, orderValues));
		orderLineStepDef.metasfresh_contains_c_order_lines(tableOfRows(lineColumns, lineValues));

		// the tour type of the order is the one of its rows; the commission text is a column of the order line
		orderNo = 0;
		lineNo = 0;
		for (final List<Row> rows : rowsByOrder.values())
		{
			orderStepDef.update_order(table(columns("C_Order_ID", "TourType"), values("replayOrder" + (++orderNo), rows.get(0).getTourType())));
			for (final Row row : rows)
			{
				lineNo++;
				final String commissionText = row.getItem().getCommissionText();
				if (commissionText != null && !commissionText.trim().isEmpty())
				{
					final I_C_OrderLine orderLine = orderLineTable.get("replayLine" + lineNo);
					// EndCustomerReference is not part of the generated model; the CT JSON mapper reads it by column name, too
					InterfaceWrapperHelper.setValue(orderLine, CTStopJsonMapper.COLUMNNAME_C_OrderLine_EndCustomerReference, commissionText.trim());
					orderDAO.save(orderLine);
				}
			}
		}

		for (final String orderIdentifier : lineCountByOrder.keySet())
		{
			orderStepDef.completeOrder(orderTable.get(orderIdentifier));
		}

		// the shipment schedules are created and recomputed asynchronously: wait before anything reads them
		for (final Map.Entry<String, Integer> entry : lineCountByOrder.entrySet())
		{
			final int orderId = orderTable.get(entry.getKey()).getC_Order_ID();
			final int expectedLineCount = entry.getValue();
			StepDefUtil.tryAndWait(60, 1000, () -> areShipmentSchedulesReady(orderId, expectedLineCount));
		}
	}

	private boolean areShipmentSchedulesReady(final int orderId, final int expectedLineCount)
	{
		final List<I_M_ShipmentSchedule> schedules = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.create()
				.list();
		return schedules.size() == expectedLineCount
				&& schedules.stream().noneMatch(schedule -> shipmentScheduleInvalidateBL.isFlaggedForRecompute(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID())));
	}

	// ------------------------------------------------------------------------------------------------------------
	// final send + comparison
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Runs the scheduler at the final send time of the run date (14:40 for the shipper of the reference data: cut-off 14:30 + 10 min) and reports
	 * the upload of the final sends (night tour and day tour, one file of that time slot) as successful, as Camel does after the SFTP put: one
	 * report for the file, after which every final send of the file has succeeded. Needs the scripted-export config of the feature's Background.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When the CT final send of run date "2026-11-23" is executed and reported uploaded
	 * }</pre>
	 */
	@When("^the CT final send of run date \"([^\"]*)\" is executed and reported uploaded$")
	public void executeFinalSend(@NonNull final String runDateString) throws java.io.IOException
	{
		final LocalDate runDate = LocalDate.parse(runDateString);
		ctSendStepDef.schedulerTicks(runDate + FINAL_SEND_TIME);

		final List<I_CT_Send> finalSends = retrieveFinalSends(runDate);
		assertThat(finalSends).as("final sends of run date %s (one per tour type)", runDate).hasSize(CTTourType.values().length);

		final ImmutableList.Builder<Integer> ids = ImmutableList.builder();
		final List<String> identifiers = new ArrayList<>();
		for (final I_CT_Send send : finalSends)
		{
			final String identifier = "replayFinal" + send.getCT_TourType();
			ctSendTable.putOrReplace(identifier, send);
			identifiers.add(identifier);
			ids.add(send.getCT_Send_ID());
		}
		finalSendIds = ids.build();

		ctSendStepDef.assertUploadedInOneFile(String.join(",", identifiers));
		ctSendStepDef.uploadReportedOk(identifiers.get(0));
		assertThat(retrieveFinalSends(runDate))
				.as("final sends of run date %s after the upload of their file was reported OK", runDate)
				.extracting(I_CT_Send::getCT_SendStatus)
				.containsOnly(CTSendStatus.SENT.getCode());
	}

	private List<I_CT_Send> retrieveFinalSends(final LocalDate runDate)
	{
		return queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.list();
	}

	/**
	 * Compares the stops of the last final send with a CT upload file, per stop (tour x depot x delivery address x direction): weights, space, item
	 * rows (unit weight, space, brand, price and Kommission part of the description), address fields, time windows, place ids, return codes. The
	 * allowed differences of the replay (separator, empty skills, new order key and ERP references, order numbers, placeholders, e-mail, depot
	 * coordinates, the depot split of one key, the pickup rows of a file read {@code without pickups}) are not differences. Fails with a report of
	 * all differences per stop.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>StopCount</b> — (required) the number of stops of the final send (and of the reference file, without its skipped pickup rows)
	 * @cucumber.example
	 * <pre>{@code
	 * Then the CT file of that final send matches CT upload file "replay-smoke.csv" with the allowed differences
	 *   | StopCount |
	 *   | 5         |
	 * }</pre>
	 */
	@Then("^the CT file of that final send matches CT upload file \"([^\"]*)\" with the allowed differences$")
	public void assertFinalSendMatches(@NonNull final String fileName, @NonNull final DataTable dataTable)
	{
		assertThat(finalSendIds).as("final sends (step 'the CT final send of run date ... is executed and reported uploaded')").isNotEmpty();
		final int expectedStopCount = DataTableRows.of(dataTable).singleRow().getAsInt("StopCount");

		CTUploadFile reference = CTUploadFileParser.parse(fileName);
		if (filesWithoutPickups.contains(fileName))
		{
			reference = reference.withoutPickups();
		}

		final List<JsonCTStop> produced = new ArrayList<>();
		for (final int sendId : finalSendIds)
		{
			produced.addAll(sendService.getStopsJson(CTSendId.ofRepoId(sendId)));
		}

		final List<String> diffs = CTUploadFileComparator.compare(reference, produced, expectedStopCount);
		if (!diffs.isEmpty())
		{
			throw new AssertionError("The final send differs from CT upload file " + fileName + " in " + diffs.size() + " places:\n  " + String.join("\n  ", diffs));
		}
	}

	// ------------------------------------------------------------------------------------------------------------
	// feedback of the carrier on the replayed run
	// ------------------------------------------------------------------------------------------------------------

	/**
	 * Applies a feedback file of the carrier (a spec 1.9 fixture, see {@link CTFeedbackFile}) to the delivery stops of the replayed run of the run date, as the
	 * poller does: the file is converted by the poller's import script, its stops are re-keyed onto the run's delivery stops, the events are posted to the
	 * events endpoint and then every proof-of-delivery PDF the file names for a re-keyed stop is posted (from the fixtures' PDFs, under the re-keyed name).
	 * The n-th delivery stop of the file (in the order its {@code Z_} rows first appear) is put on the n-th delivery stop of the run's final sends in
	 * {@code Z_PLACE_ID} order (customer no. and postcode; ties in stop key order); its {@code A_} rows go with it. Rows whose key is no delivery stop of
	 * the file get no stop of the run: depot rows give no event, and the events of a key without a {@code Z_} row are posted with the file's key. Fails when
	 * the file has more delivery stops than the run.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>{@code
	 * When CT feedback file "1796136351971_tour_assigned_dispatch_example.com.csv" is applied to the stops of run date "2026-11-23"
	 * }</pre>
	 */
	@When("^CT feedback file \"([^\"]*)\" is applied to the stops of run date \"([^\"]*)\"$")
	public void applyFeedbackFileToRunStops(@NonNull final String fileName, @NonNull final String runDateString) throws java.io.IOException
	{
		final LocalDate runDate = LocalDate.parse(runDateString);
		final List<String> runStopKeys = getDeliveryStopKeysInPlaceIdOrder(runDate);

		final ObjectNode request = CTFeedbackFile.toEventsRequest(fileName);
		final List<String> fileStops = new ArrayList<>();
		for (final JsonNode event : request.get("events"))
		{
			final String fileStop = event.path("orderKey").asText();
			if (SIDE_DELIVERY.equals(event.path("side").asText()) && !fileStops.contains(fileStop))
			{
				fileStops.add(fileStop);
			}
		}
		assertThat(fileStops).as("delivery stops of feedback file %s; delivery stops of run date %s: %s", fileName, runDate, runStopKeys)
				.hasSizeLessThanOrEqualTo(runStopKeys.size());

		final Map<String, String> stopKeyByFileStop = new HashMap<>();
		for (int i = 0; i < fileStops.size(); i++)
		{
			stopKeyByFileStop.put(fileStops.get(i), runStopKeys.get(i));
			rekeyedStopsByFileStop.put(fileStops.get(i), new RekeyedStop(runDate, runStopKeys.get(i)));
		}

		final Map<String, String> pdfFixtureByPdfFileName = new LinkedHashMap<>();
		for (final JsonNode node : request.get("events"))
		{
			final ObjectNode event = (ObjectNode)node;
			final String fileStop = event.path("orderKey").asText();
			final String stopKey = stopKeyByFileStop.get(fileStop);
			if (stopKey == null)
			{
				continue;
			}
			final String pdfFixture = event.path("pdfFileName").asText("");
			final String pdfFileName = CT_Result_StepDef.rekey(event, fileStop, stopKey);
			if (!pdfFixture.isEmpty())
			{
				pdfFixtureByPdfFileName.put(pdfFileName, pdfFixture);
			}
		}

		CT_Result_StepDef.postEvents(request);
		for (final Map.Entry<String, String> pdf : pdfFixtureByPdfFileName.entrySet())
		{
			CT_Result_StepDef.postPod(pdf.getKey(), CTFeedbackFile.readPdf(pdf.getValue()));
		}
	}

	/**
	 * Registers the shipment schedule of the run's stop a delivery stop of an applied feedback file was put on (step
	 * {@code CT feedback file ... is applied to the stops of run date ...}), so the steps of the feedback side can be used for it. The stop's first
	 * delivery planning (by id) gives the shipment schedule.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>FileStop</b> — (required) the key of a delivery stop of an applied feedback file, without {@code A_} / {@code Z_}<br>
	 *   <b>M_ShipmentSchedule_ID</b> — (required) identifier under which the shipment schedule is registered<br>
	 *   <b>Z_PLACE_ID</b>, <b>A_PLACE_ID</b> — (optional) expected place ids of the run's stop in the reference CT upload file: its delivery address and its depot
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, C_BPartner_Location_StepDefData, M_Warehouse_StepDefData
	 * @cucumber.example
	 * <pre>{@code
	 * Given the shipment schedules of the CT feedback file stops are loaded:
	 *   | FileStop                     | M_ShipmentSchedule_ID | Z_PLACE_ID  | A_PLACE_ID |
	 *   | 20261201-N-1000102-D-0-12345 | replaySchedule1       | 10001-54321 | 0-55500    |
	 * }</pre>
	 */
	@Given("^the shipment schedules of the CT feedback file stops are loaded:$")
	public void loadShipmentSchedulesOfFeedbackFileStops(@NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);
		CTDataTableColumns.assertOnlyKnownColumns(rows, ImmutableSet.of(COLUMN_FileStop, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, COLUMN_Z_PLACE_ID, COLUMN_A_PLACE_ID));
		for (final DataTableRow row : rows.toList())
		{
			final String fileStop = row.getAsString(COLUMN_FileStop);
			final RekeyedStop stop = rekeyedStopsByFileStop.get(fileStop);
			assertThat(stop).as("stop %s of an applied feedback file; applied: %s", fileStop, rekeyedStopsByFileStop.keySet()).isNotNull();
			final List<I_M_Delivery_Planning> plannings = deliveryPlanningRepository.getByStopKey(stop.getRunDate(), stop.getStopKey());
			assertThat(plannings).as("delivery plannings of stop %s (file stop %s)", stop.getStopKey(), fileStop).isNotEmpty();
			final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(plannings.get(0).getM_ShipmentSchedule_ID(), I_M_ShipmentSchedule.class);
			row.getAsOptionalString(COLUMN_Z_PLACE_ID).ifPresent(placeId -> assertThat(schedule.getC_BPartner_Location_ID())
					.as("delivery address of the run's stop of file stop %s: %s", fileStop, placeId)
					.isEqualTo(bpartnerLocationTable.get(locationIdentifier(placeId)).getC_BPartner_Location_ID()));
			row.getAsOptionalString(COLUMN_A_PLACE_ID).ifPresent(placeId -> assertThat(schedule.getM_Warehouse_ID())
					.as("depot of the run's stop of file stop %s: %s", fileStop, placeId)
					.isEqualTo(warehouseTable.get(depotIdentifier(placeId)).getM_Warehouse_ID()));
			shipmentScheduleTable.putOrReplace(row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID), schedule);
		}
	}

	/** @return the keys of the delivery stops of the final sends of the run date, in {@code Z_PLACE_ID} order (customer no. and postcode), ties in stop key order */
	private List<String> getDeliveryStopKeysInPlaceIdOrder(final LocalDate runDate)
	{
		final List<I_CT_Send> finalSends = retrieveFinalSends(runDate);
		assertThat(finalSends).as("final sends of run date %s (step 'the CT final send of run date ... is executed and reported uploaded')", runDate).isNotEmpty();
		return finalSends.stream()
				.flatMap(send -> sendService.getStopsJson(CTSendId.ofRepoId(send.getCT_Send_ID())).stream())
				.filter(stop -> CTDirection.DELIVERY.getCode().equals(stop.getDirection()))
				.sorted(Comparator.comparing((JsonCTStop stop) -> stop.getCustomerNo() + "-" + Strings.nullToEmpty(stop.getPostal()))
						.thenComparing(stop -> stop.getStopKey().getAsString()))
				.map(stop -> stop.getStopKey().getAsString())
				.collect(ImmutableList.toImmutableList());
	}

	@Value
	private static class RekeyedStop
	{
		@NonNull LocalDate runDate;
		@NonNull String stopKey;
	}

	// ------------------------------------------------------------------------------------------------------------
	// helpers
	// ------------------------------------------------------------------------------------------------------------

	private static String productIdentifier(final String productNo)
	{
		return "product_" + productNo;
	}

	private static String customerIdentifier(final String customerNo)
	{
		return "customer_" + customerNo;
	}

	private static String depotIdentifier(final String placeId)
	{
		return "depot_" + placeId;
	}

	private static String locationIdentifier(final String placeId)
	{
		return "location_" + placeId;
	}

	/** the postcode of an address: the file's, or - where the file has a placeholder - the one in the place id ({@code <no>-<postcode>}) */
	private static String postcode(final String postcodeColumn, final String placeId)
	{
		if (!postcodeColumn.isEmpty() && !CTUploadFileComparator.isPlaceholder(postcodeColumn))
		{
			return postcodeColumn;
		}
		return placeId.substring(placeId.indexOf('-') + 1);
	}

	private static String blankToNull(final String value)
	{
		return value == null || value.trim().isEmpty() ? null : value;
	}

	private static String orDefault(final String value, final String defaultValue)
	{
		return value == null || value.trim().isEmpty() ? defaultValue : value;
	}

	private static String firstNotBlank(final List<Row> rows, final String column)
	{
		return rows.stream().map(row -> row.getTrimmed(column)).filter(value -> !value.isEmpty()).findFirst().orElse(null);
	}

	private static void addIfNotBlank(final List<String> columns, final List<String> values, final String column, final String value)
	{
		if (value != null && !value.isEmpty())
		{
			columns.add(column);
			values.add(value);
		}
	}

	private static Timestamp timeOfDay(final String hhmm)
	{
		final String[] parts = hhmm.split(":");
		return Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, Integer.parseInt(parts[0]), Integer.parseInt(parts[1])));
	}

	private static List<String> columns(final String... columns)
	{
		return Arrays.asList(columns);
	}

	private static List<String> values(final String... values)
	{
		return Arrays.asList(values);
	}

	private static DataTable table(final List<String> columns, final List<String> values)
	{
		return tableOfRows(columns, ImmutableList.of(values));
	}

	private static DataTable tableOfRows(final List<String> columns, final List<List<String>> rows)
	{
		final List<List<String>> raw = new ArrayList<>();
		raw.add(columns);
		raw.addAll(rows);
		return DataTable.create(raw, new DataTableTypeRegistryTableConverter(new DataTableTypeRegistry(Locale.ENGLISH)));
	}
}
