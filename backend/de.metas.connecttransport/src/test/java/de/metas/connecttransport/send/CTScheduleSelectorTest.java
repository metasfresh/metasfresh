package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.deliveryplanning.DeliveryInstructionRepository;
import de.metas.deliveryplanning.DeliveryInstructionService;
import de.metas.deliveryplanning.DeliveryPlanningAllocRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.deliveryplanning.DeliveryPlanningRepository;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.deliveryplanning.MeansOfTransportationService;
import de.metas.document.dimension.DimensionService;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.notification.INotificationBL;
import de.metas.organization.OrgId;
import de.metas.shipping.MPackageRepository;
import de.metas.shipping.ShipperId;
import de.metas.shipping.ShipperRepository;
import de.metas.shipping.ShipperTransportationDocSubTypeGuard;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import de.metas.tourplanning.model.I_M_TourVersion;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.time.DayOfWeek;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static de.metas.connecttransport.CTTourMasterTestHelper.VALID_SINCE_EVER;
import static de.metas.connecttransport.CTTourMasterTestHelper.line;
import static de.metas.connecttransport.CTTourMasterTestHelper.tour;
import static de.metas.connecttransport.CTTourMasterTestHelper.weeklyVersion;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CTScheduleSelectorTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");
	// 2026-11-23 is a Monday
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private static final LocalDate DELIVERY_DATE = RUN_DATE;
	/** night tour: the run date X delivers X + 1 */
	private static final LocalDate NIGHT_DELIVERY_DATE = RUN_DATE.plusDays(1);

	private OrgId orgId;
	private I_M_Shipper ctShipper;
	private I_C_UOM uom;
	private I_M_Warehouse warehouse;
	private I_M_Product product;
	private I_C_BPartner bpartner;

	private final List<LocalDate> tourMasterTourDays = new ArrayList<>();
	private CTScheduleSelector selector;
	private CTPlanningEnsurer planningEnsurer;
	private DeliveryPlanningService deliveryPlanningService;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setLoggedUserId(Env.getCtx(), UserId.METASFRESH);
		Services.registerService(INotificationBL.class, Mockito.mock(INotificationBL.class));

		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);

		// the REAL planning service and repository, so that "planning created when missing" exercises the real creation code;
		// the shipper repository is a mock that knows no shipper, i.e. the IsCreateDeliveryPlanning auto-create gate says "no" for every shipper
		final DeliveryPlanningRepository deliveryPlanningRepository = new DeliveryPlanningRepository(Mockito.mock(DimensionService.class));
		final DeliveryPlanningAllocRepository allocRepository = new DeliveryPlanningAllocRepository();
		final DeliveryInstructionService instructionService = new DeliveryInstructionService(
				deliveryPlanningRepository, allocRepository, new DeliveryInstructionRepository(Mockito.mock(DimensionService.class)), new MPackageRepository());
		deliveryPlanningService = new DeliveryPlanningService(
				Mockito.mock(ShipperRepository.class),
				deliveryPlanningRepository,
				allocRepository,
				instructionService,
				Mockito.mock(DimensionService.class),
				Mockito.mock(MeansOfTransportationService.class),
				new ShipperTransportationDocSubTypeGuard());

		planningEnsurer = new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository());
		final CTTourMasterDeliveryDayFilter tourMasterFilter = new CTTourMasterDeliveryDayFilter(CTMasterDataLoader.newInstanceForUnitTesting(), new CTTourInstanceRepository())
		{
			@Override
			public ImmutableMap<BPartnerLocationId, CTAddressTours> getAddressTours(final Collection<BPartnerLocationId> locationIds, final LocalDate tourDay)
			{
				tourMasterTourDays.add(tourDay);
				return super.getAddressTours(locationIds, tourDay);
			}
		};
		selector = new CTScheduleSelector(new CTShipperShippingTypeFilter(CTMasterDataLoader.newInstanceForUnitTesting()), tourMasterFilter, planningEnsurer, CTMasterDataLoader.newInstanceForUnitTesting());

		ctShipper = shipper(true);

		uom = newInstance(I_C_UOM.class);
		saveRecord(uom);

		warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setValue("DEPOT");
		warehouse.setName("Depot");
		warehouse.setCarrierPlaceId("DEPOT-1");
		saveRecord(warehouse);

		final I_M_Product_Category category = newInstance(I_M_Product_Category.class);
		category.setName("Reifen");
		saveRecord(category);

		product = newInstance(I_M_Product.class);
		product.setValue("P1");
		product.setName("Tyre");
		product.setC_UOM_ID(uom.getC_UOM_ID());
		product.setM_Product_Category_ID(category.getM_Product_Category_ID());
		product.setGrossWeight(new BigDecimal("9.80"));
		saveRecord(product);

		bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue("CUST-1");
		bpartner.setName("Customer");
		saveRecord(bpartner);
	}

	// ---------------------------------------------------------------- selection

	@Test
	public void plainOpenSchedule_selected_withLineData()
	{
		final ScheduleBuilder s = schedule();
		final CTSelection selection = select();

		assertThat(selection.getOnToursOfBothTourTypes()).isEmpty();
		assertThat(selection.getSelected()).hasSize(1);
		final CTScheduleLine line = selection.getSelected().get(0);
		assertThat(line.getShipmentScheduleId()).isEqualTo(s.id());
		assertThat(line.getCustomerNo()).isEqualTo("CUST-1");
		assertThat(line.getCtPlaceId()).isEqualTo("DEPOT-1");
		assertThat(line.getTourType()).isEqualTo(CTTourType.NIGHT);
		assertThat(line.getDirection()).isEqualTo(CTDirection.DELIVERY);
		assertThat(line.getRunDate()).isEqualTo(RUN_DATE);
		assertThat(line.getDeliveryDate()).isEqualTo(NIGHT_DELIVERY_DATE);
		assertThat(line.getProductNo()).isEqualTo("P1");
		assertThat(line.getProductCategoryName()).isEqualTo("Reifen");
		assertThat(line.getQtyToDeliver()).isEqualByComparingTo("4");
		assertThat(line.getUnitGrossWeightKg()).isEqualByComparingTo("9.80");
	}

	@Test
	public void warehouseWithoutCtPlaceId_excluded_runContinuesWithOtherSchedules()
	{
		final I_M_Warehouse noDepotWarehouse = newInstance(I_M_Warehouse.class);
		noDepotWarehouse.setValue("NODEPOT");
		noDepotWarehouse.setName("No depot");
		saveRecord(noDepotWarehouse);

		final ScheduleBuilder broken = schedule().warehouse(noDepotWarehouse);
		final ScheduleBuilder valid = schedule();

		final CTSelection selection = select();

		assertThat(selection.getOnToursOfBothTourTypes()).isEmpty();
		assertThat(selection.getSelected()).extracting(CTScheduleLine::getShipmentScheduleId)
				.containsExactly(valid.id())
				.doesNotContain(broken.id());
		assertThat(selection.getWarehouseWithoutPlaceId()).as("returned, so the final send can report it").containsExactly(broken.id());
	}

	@Test
	public void warehouseWithoutCtPlaceId_butNotDue_notListed()
	{
		final I_M_Warehouse noDepotWarehouse = newInstance(I_M_Warehouse.class);
		noDepotWarehouse.setValue("NODEPOT");
		noDepotWarehouse.setName("No depot");
		saveRecord(noDepotWarehouse);

		schedule().warehouse(noDepotWarehouse).shipper(shipper(false));

		assertThat(select().getWarehouseWithoutPlaceId()).isEmpty();
	}

	@Test
	public void otherShipper_notSelected()
	{
		schedule().shipper(shipper(false));
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void addressOnToursOfBothTourTypes_withoutOrderTourType_goesToOnToursOfBothTourTypes_inEveryRun()
	{
		final ScheduleBuilder s = schedule().alsoOnTourOfType(CTTourType.DAY);

		final CTSelection selection = select();

		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getOnToursOfBothTourTypes()).containsExactly(s.id());
		assertThat(select(CTTourType.DAY).getOnToursOfBothTourTypes()).containsExactly(s.id());
	}

	@Test
	public void addressOnToursOfBothTourTypes_withOrderTourType_selectedInTheRunOfTheOrder()
	{
		final ScheduleBuilder s = schedule().alsoOnTourOfType(CTTourType.DAY).orderTourType(X_M_Delivery_Planning.CT_TOURTYPE_Day);

		assertThat(select(CTTourType.NIGHT).getSelected()).isEmpty();
		assertThat(select(CTTourType.NIGHT).getOnToursOfBothTourTypes()).isEmpty();
		assertThat(select(CTTourType.DAY).getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(s.id());
	}

	@Test
	public void addressOnToursOfBothTourTypes_andAlsoDeliveryStop_notListed()
	{
		schedule().alsoOnTourOfType(CTTourType.DAY).deliveryStop(true);

		final CTSelection selection = select();

		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getOnToursOfBothTourTypes()).isEmpty();
	}

	@Test
	public void otherShipper_andAddressOnToursOfBothTourTypes_notListed()
	{
		schedule().shipper(shipper(false)).alsoOnTourOfType(CTTourType.DAY);

		final CTSelection selection = select();

		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getOnToursOfBothTourTypes()).isEmpty();
	}

	@Test
	public void deliveryStop_notSelected()
	{
		schedule().deliveryStop(true);
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void processedOrClosed_notSelected()
	{
		schedule().processed(true);
		schedule().closed(true);
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void alreadyFinallySent_notSelected()
	{
		final ScheduleBuilder s = schedule();
		planning(s, null, true);
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void futureEffectiveDate_notSelected()
	{
		schedule().deliveryDate(NIGHT_DELIVERY_DATE.plusDays(1));
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void overdueEffectiveDate_selected()
	{
		schedule().deliveryDate(DELIVERY_DATE.minusDays(3));
		assertThat(select().getSelected()).hasSize(1);
	}

	@Test
	public void effectiveDateIsTheOverrideWhenSet()
	{
		// DeliveryDate would be due, the override is in the future
		schedule().deliveryDate(DELIVERY_DATE.minusDays(1)).deliveryDateOverride(DELIVERY_DATE.plusDays(2));
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void nightTour_weekdayOfTheTourDay_notOfTheDeliveryDate()
	{
		// RUN_DATE is a Monday; the night tour departs on Monday and delivers on Tuesday
		final ScheduleBuilder monday = schedule().deliveryDate(RUN_DATE).weekDays(DayOfWeek.MONDAY);
		schedule().deliveryDate(RUN_DATE).weekDays(DayOfWeek.TUESDAY);

		assertThat(select().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(monday.id());
		assertThat(tourMasterTourDays).containsOnly(RUN_DATE); // the departure day, not X + 1
	}

	@Test
	public void filtersGetTheLoadedCandidates_theyAreNotLoadedPerCandidate()
	{
		schedule().deliveryDate(RUN_DATE);
		schedule().deliveryDate(RUN_DATE);
		schedule().deliveryDate(RUN_DATE);

		final List<Integer> shippingTypeBulkCalls = new ArrayList<>();
		final List<Integer> tourMasterBulkCalls = new ArrayList<>();
		final CTShippingTypeFilter shippingTypeFilter = new CTShipperShippingTypeFilter(CTMasterDataLoader.newInstanceForUnitTesting())
		{
			@Override
			public boolean isCTShippingType(final ShipmentScheduleId shipmentScheduleId)
			{
				throw new AssertionError("the selector must hand the loaded schedules over, not ids to load: " + shipmentScheduleId);
			}

			@Override
			public ImmutableSet<ShipmentScheduleId> retainCTShippingType(final Collection<I_M_ShipmentSchedule> schedules)
			{
				shippingTypeBulkCalls.add(schedules.size());
				return super.retainCTShippingType(schedules);
			}
		};
		final CTTourMasterDeliveryDayFilter tourMasterFilter = new CTTourMasterDeliveryDayFilter(CTMasterDataLoader.newInstanceForUnitTesting(), new CTTourInstanceRepository())
		{
			@Override
			public ImmutableMap<BPartnerLocationId, CTAddressTours> getAddressTours(final Collection<BPartnerLocationId> locationIds, final LocalDate tourDay)
			{
				tourMasterBulkCalls.add(locationIds.size());
				return super.getAddressTours(locationIds, tourDay);
			}
		};
		selector = new CTScheduleSelector(shippingTypeFilter, tourMasterFilter, planningEnsurer, CTMasterDataLoader.newInstanceForUnitTesting());

		assertThat(select().getSelected()).hasSize(3);

		assertThat(shippingTypeBulkCalls).containsExactly(3); // one call for all candidates
		assertThat(tourMasterBulkCalls).containsExactly(3); // one call for the addresses of all candidates
	}

	@Test
	public void nightTour_orderDatedXAndXPlus1Selected_XPlus2NotSelected()
	{
		schedule().deliveryDate(RUN_DATE);
		schedule().deliveryDate(RUN_DATE.plusDays(1));
		schedule().deliveryDate(RUN_DATE.plusDays(2));

		assertThat(select().getSelected()).hasSize(2);
	}

	@Test
	public void tourOfTheAddressNotOnTheTourDay_heldBack_notReported()
	{
		schedule().weekDays(DayOfWeek.TUESDAY);

		final CTSelection selection = select();
		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getUnsupportedTourFrequency()).isEmpty();
		assertThat(selection.getWithoutTourType()).isEmpty();
	}

	@Test
	public void tourOfTheAddressWithoutWeekdays_heldBack_notReported()
	{
		schedule().weekDays();

		final CTSelection selection = select();
		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getUnsupportedTourFrequency()).isEmpty();
	}

	@Test
	public void tourOfTheAddressNotEveryWeek_heldBackAndReturnedForTheNotice()
	{
		final ScheduleBuilder s = schedule().everyOtherWeek();

		final CTSelection selection = select();
		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getUnsupportedTourFrequency()).containsExactly(s.id());
	}

	@Test
	public void orderTourType_addressOnNoTourOfThatType_selectedInTheNextRunOfThatType()
	{
		// the address is on a Nachttour only (Tuesdays); the order's own tour type is Tagtour: the dispatcher's explicit choice is sent
		final ScheduleBuilder s = schedule().orderTourType(X_M_Delivery_Planning.CT_TOURTYPE_Day).weekDays(DayOfWeek.TUESDAY);

		final CTSelection day = select(CTTourType.DAY);
		assertThat(day.getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(s.id());
		assertThat(day.getWithoutTourType()).as("not reported as without tour type").isEmpty();
		assertThat(day.getOnToursOfBothTourTypes()).isEmpty();
		assertThat(day.getUnsupportedTourFrequency()).isEmpty();
		assertThat(select(CTTourType.NIGHT).getSelected()).as("not in the run of the address's tours").isEmpty();
	}

	/** The schedule's delivery address override ({@code C_BP_Location_Override_ID}) decides the tours, not the order's address. */
	@Test
	public void scheduleAddressOverride_itsToursDecide_notTheOrderAddress()
	{
		// RUN_DATE is a Monday; the order's address is on a Tuesday-only Nachttour
		final I_C_BPartner_Location mondayAddress = newInstance(I_C_BPartner_Location.class);
		mondayAddress.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		mondayAddress.setC_Location_ID(newCLocation().getC_Location_ID());
		saveRecord(mondayAddress);
		line(weeklyVersion(tour(CTTourType.NIGHT), VALID_SINCE_EVER, DayOfWeek.MONDAY), mondayAddress);
		final ScheduleBuilder overridden = schedule().weekDays(DayOfWeek.TUESDAY).locationOverride(mondayAddress);
		schedule().weekDays(DayOfWeek.TUESDAY); // same order address, no override

		final List<CTScheduleLine> selected = select().getSelected();
		assertThat(selected).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(overridden.id());
		assertThat(selected.get(0).getBpartnerLocationId().getRepoId()).isEqualTo(mondayAddress.getC_BPartner_Location_ID());
	}

	@Test
	public void ctDeliveredPlanning_withOpenSchedule_notSelected()
	{
		final ScheduleBuilder s = schedule();
		planning(s, X_M_Delivery_Planning.CT_STATUS_D, false);
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void deliveredPlanning_plusNewerOpenPlanning_selectedViaTheNewer()
	{
		final ScheduleBuilder s = schedule();
		planning(s, X_M_Delivery_Planning.CT_STATUS_D, false);
		planning(s, null, false); // the remainder's planning, created later => higher ID

		assertThat(select().getSelected()).hasSize(1);
	}

	@Test
	public void newerDeliveredPlanning_olderOpen_notSelected()
	{
		final ScheduleBuilder s = schedule();
		planning(s, null, false);
		planning(s, X_M_Delivery_Planning.CT_STATUS_D, false);

		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void nothingAvailableForDelivery_notSelected_andNotReported()
	{
		// open qty 4, nothing on stock at the warehouse: QtyToDeliver 0
		schedule().qtyOrdered("4").qtyOnHand("0").qtyToDeliver("0");

		final CTSelection selection = select();
		assertThat(selection.getSelected()).isEmpty();
		assertThat(selection.getOnToursOfBothTourTypes()).isEmpty();
		assertThat(selection.getWarehouseWithoutPlaceId()).isEmpty();
		assertThat(selection.getWithoutTourType()).isEmpty();
	}

	@Test
	public void nothingAvailableForDelivery_withoutTourType_notReported()
	{
		schedule().locationTourType(null).qtyToDeliver("0");

		assertThat(select().getWithoutTourType()).isEmpty();
	}

	@Test
	public void partlyAvailable_selectedWithTheAvailableQty()
	{
		schedule().qtyOrdered("4").qtyOnHand("2").qtyToDeliver("2");

		final List<CTScheduleLine> selected = select().getSelected();
		assertThat(selected).hasSize(1);
		assertThat(selected.get(0).getQtyToDeliver()).isEqualByComparingTo("2");
	}

	@Test
	public void fullyDelivered_notSelected()
	{
		schedule().qtyOrdered("4").qtyDelivered("4").qtyToDeliver("0");
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void sentQtyIsTheQtyToDeliver_notOrderedMinusDelivered()
	{
		schedule().qtyOrdered("10").qtyDelivered("3").qtyToDeliver("5");
		assertThat(select().getSelected().get(0).getQtyToDeliver()).isEqualByComparingTo("5");
	}

	@Test
	public void qtyToDeliverOverrideWins()
	{
		schedule().qtyOrdered("10").qtyToDeliver("2").qtyToDeliverOverride("6");
		assertThat(select().getSelected().get(0).getQtyToDeliver()).isEqualByComparingTo("6");
	}

	@Test
	public void getLines_useTheQtyToDeliver()
	{
		final ScheduleBuilder s = schedule().qtyOrdered("4").qtyToDeliver("1");

		assertThat(selector.getLines(ImmutableList.of(s.id()), dueSend(CTTourType.NIGHT)).get(s.id()).getQtyToDeliver()).isEqualByComparingTo("1");
	}

	@Test
	public void reEnteredOrderWithLock_selected()
	{
		// an order re-entered by the nightly check (delivery day over) keeps IsDeliveryDataLocked = Y until the next final send; the lock must NOT exclude it
		final ScheduleBuilder s = schedule().locked(true);
		planning(s, null, false);

		assertThat(select().getSelected()).hasSize(1);
	}

	@Test
	public void leftThisRun_notSelected_selectedForAnotherRun()
	{
		final ScheduleBuilder s = schedule().deliveryDate(RUN_DATE);
		final I_M_Delivery_Planning planning = planning(s, X_M_Delivery_Planning.CT_STATUS_O, false);
		planning.setCT_ReEntryFromRunDate(TimeUtil.asTimestamp(RUN_DATE)); // released / CT cancel or failure from the run of RUN_DATE
		saveRecord(planning);

		assertThat(select().getSelected()).as("no later send of the run it left").isEmpty();
		assertThat(select().getOnToursOfBothTourTypes()).isEmpty();

		final CTDueSend nextRun = CTDueSend.builder()
				.runDate(RUN_DATE.plusDays(1))
				.deliveryDate(NIGHT_DELIVERY_DATE.plusDays(1))
				.tourType(CTTourType.NIGHT)
				.isFinal(false)
				.slotStart(Instant.parse("2026-11-24T05:30:00Z"))
				.build();
		assertThat(selector.select(nextRun).getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(s.id());
	}

	@Test
	public void orderTourTypeOverride_winsOverLocation()
	{
		schedule().locationTourType(X_M_Delivery_Planning.CT_TOURTYPE_Night).orderTourType(X_M_Delivery_Planning.CT_TOURTYPE_Day);

		assertThat(select(CTTourType.NIGHT).getSelected()).isEmpty();
		assertThat(select(CTTourType.DAY).getSelected()).hasSize(1);
	}

	@Test
	public void noOrderOverride_tourTypeOfTheAddressToursUsed()
	{
		schedule().locationTourType(X_M_Delivery_Planning.CT_TOURTYPE_Day);

		assertThat(select(CTTourType.NIGHT).getSelected()).isEmpty();
		assertThat(select(CTTourType.DAY).getSelected()).hasSize(1);
	}

	@Test
	public void neitherOrderNorLocationHasTourType_notSelected()
	{
		schedule().locationTourType(null);
		assertThat(select().getSelected()).isEmpty();
	}

	@Test
	public void neitherOrderNorLocationHasTourType_returnedAsWithoutTourType_inEveryRun()
	{
		final ScheduleBuilder noTourType = schedule().locationTourType(null);
		final ScheduleBuilder valid = schedule();

		final CTSelection night = select(CTTourType.NIGHT);
		assertThat(night.getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(valid.id());
		assertThat(night.getWithoutTourType()).as("returned, so the final send can report it").containsExactly(noTourType.id());
		assertThat(night.getOnToursOfBothTourTypes()).isEmpty();
		assertThat(select(CTTourType.DAY).getWithoutTourType()).as("it belongs to no run, so every run reports it").containsExactly(noTourType.id());
	}

	@Test
	public void orderTourTypeOnly_notListedAsWithoutTourType()
	{
		schedule().locationTourType(null).orderTourType(X_M_Delivery_Planning.CT_TOURTYPE_Day);

		assertThat(select(CTTourType.NIGHT).getWithoutTourType()).isEmpty();
	}

	@Test
	public void neitherOrderNorLocationHasTourType_butNotDue_notListed()
	{
		schedule().locationTourType(null).shipper(shipper(false));

		assertThat(select().getWithoutTourType()).isEmpty();
	}

	// ---------------------------------------------------------------- planning

	@Test
	public void planningCreatedWhenMissing_evenThoughShipperDoesNotAutoCreate()
	{
		final ScheduleBuilder s = schedule();
		assertThat(ctShipper.isCreateDeliveryPlanning()).isFalse();
		// the auto-create gate (used by the AFTER_NEW interceptor) says "no" for this shipper ...
		assertThat(deliveryPlanningService.isAutoCreateEnabled(ShipperId.ofRepoId(ctShipper.getM_Shipper_ID()))).isFalse();
		assertThat(planningEnsurer.getCurrentPlanning(s.id())).isEmpty();

		// ... yet the ensurer creates the planning through DeliveryPlanningService.generateOutgoingDeliveryPlanning
		final DeliveryPlanningId planningId = planningEnsurer.ensureCurrentPlanning(s.id());

		final I_M_Delivery_Planning planning = InterfaceWrapperHelper.load(planningId, I_M_Delivery_Planning.class);
		assertThat(planning.getM_ShipmentSchedule_ID()).isEqualTo(s.id().getRepoId());
		assertThat(planning.getTransportDirection()).isEqualTo(X_M_Delivery_Planning.TRANSPORTDIRECTION_Outgoing);
	}

	@Test
	public void existingPlanningReused_newestWins()
	{
		final ScheduleBuilder s = schedule();
		final I_M_Delivery_Planning older = planning(s, X_M_Delivery_Planning.CT_STATUS_D, false);
		final I_M_Delivery_Planning newer = planning(s, null, false);

		final DeliveryPlanningId planningId = planningEnsurer.ensureCurrentPlanning(s.id());

		assertThat(planningId.getRepoId()).isEqualTo(newer.getM_Delivery_Planning_ID());
		assertThat(planningId.getRepoId()).isGreaterThan(older.getM_Delivery_Planning_ID());
		assertThat(planningEnsurer.ensureCurrentPlanning(s.id())).isEqualTo(planningId); // idempotent, nothing created
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_M_Delivery_Planning.class).create().count()).isEqualTo(2);
	}

	/** Several schedules at once: per schedule its newest planning, a planning created only for the schedule that had none. */
	@Test
	public void ensureCurrentPlannings_ofSeveralSchedules_newestPerSchedule_createsOnlyTheMissingOne()
	{
		final ScheduleBuilder withTwo = schedule();
		final ScheduleBuilder withOne = schedule();
		final ScheduleBuilder withNone = schedule();
		planning(withTwo, X_M_Delivery_Planning.CT_STATUS_D, false);
		final I_M_Delivery_Planning newestOfFirst = planning(withTwo, null, false);
		final I_M_Delivery_Planning onlyOfSecond = planning(withOne, null, false);

		final Map<ShipmentScheduleId, I_M_Delivery_Planning> plannings = planningEnsurer.ensureCurrentPlannings(
				ImmutableList.of(withTwo.id(), withOne.id(), withNone.id(), withTwo.id()));

		assertThat(plannings).containsOnlyKeys(withTwo.id(), withOne.id(), withNone.id());
		assertThat(plannings.get(withTwo.id()).getM_Delivery_Planning_ID()).isEqualTo(newestOfFirst.getM_Delivery_Planning_ID());
		assertThat(plannings.get(withOne.id()).getM_Delivery_Planning_ID()).isEqualTo(onlyOfSecond.getM_Delivery_Planning_ID());
		assertThat(plannings.get(withNone.id()).getM_ShipmentSchedule_ID()).isEqualTo(withNone.id().getRepoId());
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_M_Delivery_Planning.class).create().count()).as("one created").isEqualTo(4);
		assertThat(planningEnsurer.getCurrentPlannings(ImmutableList.of(withNone.id())).get(withNone.id()).getM_Delivery_Planning_ID())
				.as("idempotent").isEqualTo(plannings.get(withNone.id()).getM_Delivery_Planning_ID());
	}

	/** Queried in chunks (bind parameter limit): the newest planning per schedule wins in every chunk, duplicates are queried once. */
	@Test
	public void getCurrentPlannings_inChunks_newestPerSchedule()
	{
		final ScheduleBuilder first = schedule();
		final ScheduleBuilder second = schedule();
		final ScheduleBuilder third = schedule();
		planning(first, X_M_Delivery_Planning.CT_STATUS_D, false);
		final I_M_Delivery_Planning newestOfFirst = planning(first, null, false);
		final I_M_Delivery_Planning onlyOfSecond = planning(second, null, false);
		planning(third, X_M_Delivery_Planning.CT_STATUS_D, false);
		final I_M_Delivery_Planning newestOfThird = planning(third, null, false);

		final Map<ShipmentScheduleId, I_M_Delivery_Planning> plannings = planningEnsurer.getCurrentPlannings(
				ImmutableList.of(first.id(), second.id(), first.id(), third.id()), 2);

		assertThat(plannings).containsOnlyKeys(first.id(), second.id(), third.id());
		assertThat(plannings.get(first.id()).getM_Delivery_Planning_ID()).isEqualTo(newestOfFirst.getM_Delivery_Planning_ID());
		assertThat(plannings.get(second.id()).getM_Delivery_Planning_ID()).isEqualTo(onlyOfSecond.getM_Delivery_Planning_ID());
		assertThat(plannings.get(third.id()).getM_Delivery_Planning_ID()).isEqualTo(newestOfThird.getM_Delivery_Planning_ID());
	}

	/** The lines of several schedules in the order asked for; a schedule whose warehouse has no CarrierPlaceId has none. */
	@Test
	public void getLines_ofSeveralSchedules_inTheGivenOrder_withoutTheOneWithoutPlaceId()
	{
		final ScheduleBuilder first = schedule();
		final ScheduleBuilder second = schedule();
		final I_M_Warehouse noDepotWarehouse = newInstance(I_M_Warehouse.class);
		noDepotWarehouse.setValue("NODEPOT");
		noDepotWarehouse.setName("No depot");
		saveRecord(noDepotWarehouse);
		final ScheduleBuilder noPlaceId = schedule().warehouse(noDepotWarehouse);

		final Map<ShipmentScheduleId, CTScheduleLine> lines = selector.getLines(ImmutableList.of(second.id(), noPlaceId.id(), first.id()), dueSend(CTTourType.NIGHT));

		assertThat(lines.keySet()).containsExactly(second.id(), first.id());
		assertThat(lines.get(first.id()).getShipmentScheduleId()).isEqualTo(first.id());
	}

	// ---------------------------------------------------------------- helpers

	private CTSelection select()
	{
		return select(CTTourType.NIGHT);
	}

	private CTSelection select(final CTTourType tourType)
	{
		return selector.select(dueSend(tourType));
	}

	private static CTDueSend dueSend(final CTTourType tourType)
	{
		return CTDueSend.builder()
				.runDate(RUN_DATE)
				.deliveryDate(tourType.isNight() ? NIGHT_DELIVERY_DATE : DELIVERY_DATE) // night tour as CTRunCalendar (X + 1); day tour: a hand-fed date, only the tour type matters for the DAY tests
				.tourType(tourType)
				.isFinal(false)
				.slotStart(Instant.parse("2026-11-23T05:30:00Z"))
				.build();
	}

	private I_M_Shipper shipper(final boolean ctEnabled)
	{
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setAD_Org_ID(orgId.getRepoId());
		shipper.setName("Shipper" + ctEnabled);
		shipper.setShipperGateway(ctEnabled ? CTShipperGateway.ID.toJson() : null);
		shipper.setIsCreateDeliveryPlanning(false);
		saveRecord(shipper);
		return shipper;
	}

	private I_M_Delivery_Planning planning(final ScheduleBuilder s, final String ctStatus, final boolean finalSent)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setTransportDirection(X_M_Delivery_Planning.TRANSPORTDIRECTION_Outgoing);
		planning.setM_ShipmentSchedule_ID(s.id().getRepoId());
		planning.setCT_Status(ctStatus);
		planning.setIsCT_FinalSent(finalSent);
		saveRecord(planning);
		return planning;
	}

	private static I_C_Location newCLocation()
	{
		final I_C_Country country = newInstance(I_C_Country.class);
		country.setCountryCode("DE");
		saveRecord(country);
		final I_C_Location cLocation = newInstance(I_C_Location.class);
		cLocation.setC_Country_ID(country.getC_Country_ID());
		cLocation.setPostal("12345");
		saveRecord(cLocation);
		return cLocation;
	}

	private ScheduleBuilder schedule()
	{
		return new ScheduleBuilder();
	}

	private class ScheduleBuilder
	{
		private final I_M_ShipmentSchedule record = newInstance(I_M_ShipmentSchedule.class);
		private final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		private final I_C_Order order = newInstance(I_C_Order.class);
		private final I_C_Location cLocation = newCLocation();
		/** the tour type of the customer tour the address is on; {@code null}: on no tour */
		private String locationTourType = X_M_Delivery_Planning.CT_TOURTYPE_Night;
		private DayOfWeek[] weekDays = DayOfWeek.values();
		private boolean everyOtherWeek;
		private CTTourType alsoOnTourOfType;
		private final List<I_M_TourVersionLine> tourLines = new ArrayList<>();
		private String orderTourType;
		private I_M_Shipper shipper = ctShipper;
		private I_C_BPartner_Location locationOverride;
		private I_M_Warehouse scheduleWarehouse = warehouse;
		private LocalDate deliveryDate = DELIVERY_DATE;
		private LocalDate deliveryDateOverride;
		private BigDecimal qtyOrdered = new BigDecimal("4");
		private BigDecimal qtyOrderedOverride;
		private BigDecimal qtyDelivered = BigDecimal.ZERO;
		private boolean processed;
		private boolean closed;
		private boolean deliveryStop;
		private boolean locked;
		private BigDecimal qtyOnHand = BigDecimal.ZERO;
		/** what the shipment schedule updater computed as available for delivery; by default the whole default order quantity */
		private BigDecimal qtyToDeliver = new BigDecimal("4");
		private BigDecimal qtyToDeliverOverride;

		ScheduleBuilder()
		{
			saveAll();
		}

		ScheduleBuilder warehouse(final I_M_Warehouse v) { scheduleWarehouse = v; return saveAll(); }
		ScheduleBuilder shipper(final I_M_Shipper v) { shipper = v; return saveAll(); }
		ScheduleBuilder weekDays(final DayOfWeek... v) { weekDays = v; return saveAll(); }
		ScheduleBuilder everyOtherWeek() { everyOtherWeek = true; return saveAll(); }
		ScheduleBuilder alsoOnTourOfType(final CTTourType v) { alsoOnTourOfType = v; return saveAll(); }
		ScheduleBuilder locationOverride(final I_C_BPartner_Location v) { locationOverride = v; return saveAll(); }
		ScheduleBuilder locationTourType(final String v) { locationTourType = v; return saveAll(); }
		ScheduleBuilder orderTourType(final String v) { orderTourType = v; return saveAll(); }
		ScheduleBuilder deliveryDate(final LocalDate v) { deliveryDate = v; return saveAll(); }
		ScheduleBuilder deliveryDateOverride(final LocalDate v) { deliveryDateOverride = v; return saveAll(); }
		ScheduleBuilder qtyOrdered(final String v) { qtyOrdered = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyOrderedOverride(final String v) { qtyOrderedOverride = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyDelivered(final String v) { qtyDelivered = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyOnHand(final String v) { qtyOnHand = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyToDeliver(final String v) { qtyToDeliver = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyToDeliverOverride(final String v) { qtyToDeliverOverride = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder processed(final boolean v) { processed = v; return saveAll(); }
		ScheduleBuilder closed(final boolean v) { closed = v; return saveAll(); }
		ScheduleBuilder deliveryStop(final boolean v) { deliveryStop = v; return saveAll(); }
		ScheduleBuilder locked(final boolean v) { locked = v; return saveAll(); }

		ShipmentScheduleId id()
		{
			return ShipmentScheduleId.ofRepoId(record.getM_ShipmentSchedule_ID());
		}

		/** The customer tours of the address: replaced on every change of the builder. */
		private void putOnTours()
		{
			tourLines.forEach(InterfaceWrapperHelper::delete);
			tourLines.clear();
			if (locationTourType != null)
			{
				final I_M_TourVersion version = weeklyVersion(tour(CTTourType.ofCode(locationTourType)), VALID_SINCE_EVER, weekDays);
				if (everyOtherWeek)
				{
					version.setIsWeekly(false);
					version.setEveryWeek(2);
					saveRecord(version);
				}
				tourLines.add(line(version, location));
			}
			if (alsoOnTourOfType != null)
			{
				tourLines.add(line(weeklyVersion(tour(alsoOnTourOfType), VALID_SINCE_EVER, DayOfWeek.values()), location));
			}
		}

		private ScheduleBuilder saveAll()
		{
			location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			location.setC_Location_ID(cLocation.getC_Location_ID());
			saveRecord(location);
			putOnTours();

			order.setAD_Org_ID(orgId.getRepoId());
			order.setDocumentNo("ORD-1");
			order.setTourType(orderTourType);
			order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			order.setC_BPartner_Location_Value_ID(cLocation.getC_Location_ID());
			saveRecord(order);

			record.setAD_Org_ID(orgId.getRepoId());
			record.setC_Order_ID(order.getC_Order_ID());
			record.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			record.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			record.setC_BPartner_Override_ID(locationOverride != null ? locationOverride.getC_BPartner_ID() : -1);
			record.setC_BP_Location_Override_ID(locationOverride != null ? locationOverride.getC_BPartner_Location_ID() : -1);
			record.setM_Warehouse_ID(scheduleWarehouse.getM_Warehouse_ID());
			record.setM_Product_ID(product.getM_Product_ID());
			record.setM_Shipper_ID(shipper.getM_Shipper_ID());
			record.setDeliveryDate(TimeUtil.asTimestamp(deliveryDate.atTime(8, 0).atZone(ORG_ZONE)));
			record.setDeliveryDate_Override(deliveryDateOverride == null ? null : TimeUtil.asTimestamp(deliveryDateOverride.atTime(8, 0).atZone(ORG_ZONE)));
			record.setQtyOrdered_Calculated(qtyOrdered);
			record.setQtyOrdered_Override(qtyOrderedOverride);
			record.setQtyDelivered(qtyDelivered);
			record.setQtyOnHand(qtyOnHand);
			record.setQtyToDeliver(qtyToDeliver);
			record.setQtyToDeliver_Override(qtyToDeliverOverride);
			record.setProcessed(processed);
			record.setIsClosed(closed);
			record.setIsDeliveryStop(deliveryStop);
			record.setIsDeliveryDataLocked(locked);
			saveRecord(record);
			return this;
		}
	}
}
