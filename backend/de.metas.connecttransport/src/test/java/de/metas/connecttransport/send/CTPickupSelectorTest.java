package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.inout.ShipmentScheduleId;
import de.metas.product.ProductId;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/** Return pickups go only together with a delivery to the same address, in that delivery's run and depot. */
class CTPickupSelectorTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 28);
	private static final CTDueSend DUE = CTDueSend.builder()
			.runDate(RUN_DATE).deliveryDate(RUN_DATE.plusDays(1)).tourType(CTTourType.NIGHT).isFinal(false).slotStart(Instant.parse("2026-12-28T09:00:00Z"))
			.build();

	private CTPickupSelector selector;

	private I_C_BPartner customer;
	private I_C_BPartner_Location address;
	private I_C_BPartner_Location otherAddress;
	private I_M_Product tyre;
	private I_M_Warehouse depot;
	private I_M_Warehouse otherDepot;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		selector = new CTPickupSelector(new ReturnPickupRepository(), CTMasterDataLoader.newInstanceForUnitTesting());

		customer = newInstance(I_C_BPartner.class);
		customer.setValue("10001");
		customer.setName("Kunde");
		saveRecord(customer);
		address = location();
		otherAddress = location();

		tyre = newInstance(I_M_Product.class);
		tyre.setValue("90000001");
		tyre.setName("Tyre 205/55R16");
		tyre.setGrossWeight(new BigDecimal("9.50"));
		saveRecord(tyre);

		otherDepot = warehouse("0-55600"); // created first: the lower id
		depot = warehouse("0-55500");
	}

	@Test
	void addressWithDeliveryInRun_selectedWithItsTourTypeAndDepot()
	{
		final I_M_ReturnPickup pickup = pickup(address, "2");

		final List<CTScheduleLine> lines = selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)));

		assertThat(lines).hasSize(1);
		final CTScheduleLine line = lines.get(0);
		assertThat(line.getItemRef()).isEqualTo(CTItemRef.ofPickup(idOf(pickup)));
		assertThat(line.getDirection()).isEqualTo(CTDirection.PICKUP);
		assertThat(line.getTourType()).isEqualTo(CTTourType.NIGHT);
		assertThat(line.getRunDate()).isEqualTo(RUN_DATE);
		assertThat(line.getDeliveryDate()).isEqualTo(RUN_DATE.plusDays(1));
		assertThat(line.getWarehouseId()).isEqualTo(WarehouseId.ofRepoId(depot.getM_Warehouse_ID()));
		assertThat(line.getCtPlaceId()).isEqualTo("0-55500");
		assertThat(line.getBpartnerLocationId().getRepoId()).isEqualTo(address.getC_BPartner_Location_ID());
		assertThat(line.getCustomerNo()).isEqualTo("10001");
		assertThat(line.getOrderNo()).isEqualTo("R" + pickup.getM_ReturnPickup_ID());
		assertThat(line.getOrderReference()).isEqualTo("R" + pickup.getM_ReturnPickup_ID());
		assertThat(line.getProductId()).isEqualTo(ProductId.ofRepoId(tyre.getM_Product_ID()));
		assertThat(line.getProductNo()).isEqualTo("90000001");
		assertThat(line.getProductName()).isEqualTo("Tyre 205/55R16");
		assertThat(line.getQtyToDeliver()).isEqualByComparingTo("2");
		assertThat(line.getUnitGrossWeightKg()).isEqualByComparingTo("9.50");
	}

	@Test
	void addressWithoutDelivery_notSelected_waits()
	{
		final I_M_ReturnPickup pickup = pickup(otherAddress, "1");

		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)))).isEmpty();
		assertThat(selector.select(DUE, ImmutableList.of())).isEmpty();

		// it waits for a delivery to its address
		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(otherAddress, depot))))
				.extracting(CTScheduleLine::getItemRef).containsExactly(CTItemRef.ofPickup(idOf(pickup)));
	}

	@Test
	void keyedToOtherRunNotFinal_staysThere()
	{
		// sent with the day run that delivers on the same day as this night run: it stays in that run
		pickupSentWith(address, CTRun.of(RUN_DATE.plusDays(1), CTTourType.DAY, RUN_DATE.plusDays(1)));
		// sent with a run that delivers later
		pickupSentWith(address, CTRun.of(RUN_DATE.plusDays(1), CTTourType.NIGHT, RUN_DATE.plusDays(2)));

		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)))).isEmpty();
	}

	@Test
	void keyedToEarlierRunNotFinal_selectedAgain()
	{
		final I_M_ReturnPickup ofEarlierRun = pickupSentWith(address, CTRun.of(RUN_DATE.minusDays(1), CTTourType.NIGHT, RUN_DATE));
		final I_M_ReturnPickup ofThisRun = pickupSentWith(address, DUE.getRun());

		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(address, depot))))
				.extracting(CTScheduleLine::getItemRef)
				.containsExactly(CTItemRef.ofPickup(idOf(ofEarlierRun)), CTItemRef.ofPickup(idOf(ofThisRun)));
	}

	@Test
	void reEntryFromThisRun_notSelected_nextRunSelects()
	{
		final I_M_ReturnPickup pickup = pickup(address, "1");
		pickup.setCT_ReEntryFromRunDate(TimeUtil.asTimestamp(RUN_DATE));
		saveRecord(pickup);

		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)))).isEmpty();

		final CTDueSend nextRun = CTDueSend.builder()
				.runDate(RUN_DATE.plusDays(1)).deliveryDate(RUN_DATE.plusDays(2)).tourType(CTTourType.NIGHT).isFinal(false).slotStart(Instant.parse("2026-12-29T09:00:00Z"))
				.build();
		assertThat(selector.select(nextRun, ImmutableList.of(deliveryStop(address, depot))))
				.extracting(CTScheduleLine::getItemRef).containsExactly(CTItemRef.ofPickup(idOf(pickup)));
	}

	@Test
	void finallySent_notSelected()
	{
		final I_M_ReturnPickup ofThisRun = pickupSentWith(address, DUE.getRun());
		ofThisRun.setIsCT_FinalSent(true);
		saveRecord(ofThisRun);
		final I_M_ReturnPickup ofEarlierRun = pickupSentWith(address, CTRun.of(RUN_DATE.minusDays(1), CTTourType.NIGHT, RUN_DATE));
		ofEarlierRun.setIsCT_FinalSent(true);
		saveRecord(ofEarlierRun);

		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)))).isEmpty();
	}

	@Test
	void cancelledInactivePickedUpReceived_notSelected()
	{
		withStatus(pickup(address, "1"), ReturnPickupStatus.CANCELLED);
		withStatus(pickup(address, "1"), ReturnPickupStatus.PICKED_UP);
		withStatus(pickup(address, "1"), ReturnPickupStatus.RECEIVED);
		final I_M_ReturnPickup inactive = pickup(address, "1");
		inactive.setIsActive(false);
		saveRecord(inactive);

		assertThat(selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)))).isEmpty();
	}

	@Test
	void deliveriesFromTwoDepots_lowestWarehouseId()
	{
		pickup(address, "1");

		final List<CTScheduleLine> lines = selector.select(DUE, ImmutableList.of(deliveryStop(address, depot), deliveryStop(address, otherDepot)));

		assertThat(lines).hasSize(1);
		assertThat(lines.get(0).getWarehouseId()).isEqualTo(WarehouseId.ofRepoId(otherDepot.getM_Warehouse_ID()));
		assertThat(lines.get(0).getCtPlaceId()).isEqualTo("0-55600");
	}

	@Test
	void selectedLine_carriesUpdatedAsRead()
	{
		final I_M_ReturnPickup pickup = pickup(address, "1");

		final List<CTScheduleLine> lines = selector.select(DUE, ImmutableList.of(deliveryStop(address, depot)));

		assertThat(lines.get(0).getPickupUpdatedAsRead()).isEqualTo(pickup.getUpdated());
	}

	private I_M_ReturnPickup pickup(final I_C_BPartner_Location location, final String qty)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setC_BPartner_ID(customer.getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		pickup.setM_Product_ID(tyre.getM_Product_ID());
		pickup.setQty(new BigDecimal(qty));
		pickup.setReturnPickupStatus(ReturnPickupStatus.OPEN.getCode());
		saveRecord(pickup);
		return pickup;
	}

	private I_M_ReturnPickup pickupSentWith(final I_C_BPartner_Location location, final CTRun run)
	{
		final I_M_ReturnPickup pickup = pickup(location, "1");
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		pickup.setCT_StopKey("key");
		pickup.setCT_RunDate(TimeUtil.asTimestamp(run.getRunDate()));
		pickup.setCT_TourType(run.getTourType().getCode());
		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(run.getDeliveryDate()));
		saveRecord(pickup);
		return pickup;
	}

	private static void withStatus(final I_M_ReturnPickup pickup, final ReturnPickupStatus status)
	{
		pickup.setReturnPickupStatus(status.getCode());
		saveRecord(pickup);
	}

	private CTStop deliveryStop(final I_C_BPartner_Location location, final I_M_Warehouse warehouse)
	{
		final BPartnerLocationId locationId = BPartnerLocationId.ofRepoId(customer.getC_BPartner_ID(), location.getC_BPartner_Location_ID());
		return new CTStop(
				CTStopKey.of(RUN_DATE, CTTourType.NIGHT, locationId, CTDirection.DELIVERY, warehouse.getCarrierPlaceId()),
				RUN_DATE, RUN_DATE.plusDays(1), CTTourType.NIGHT, CTDirection.DELIVERY, locationId, WarehouseId.ofRepoId(warehouse.getM_Warehouse_ID()),
				ImmutableList.of(new CTStopItem(CTItemRef.ofSchedule(ShipmentScheduleId.ofRepoId(1)), null, "ORD-1", "ORD-1", "P", "Product", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)),
				BigDecimal.ONE, BigDecimal.ONE);
	}

	private I_C_BPartner_Location location()
	{
		final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		location.setC_BPartner_ID(customer.getC_BPartner_ID());
		location.setIsShipTo(true);
		saveRecord(location);
		return location;
	}

	private static I_M_Warehouse warehouse(final String carrierPlaceId)
	{
		final I_M_Warehouse warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setValue(carrierPlaceId);
		warehouse.setName("Depot " + carrierPlaceId);
		warehouse.setCarrierPlaceId(carrierPlaceId);
		saveRecord(warehouse);
		return warehouse;
	}

	private static ReturnPickupId idOf(final I_M_ReturnPickup pickup)
	{
		return ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID());
	}
}
