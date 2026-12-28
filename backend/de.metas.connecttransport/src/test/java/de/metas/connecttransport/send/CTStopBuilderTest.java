package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.product.ProductId;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.warehouse.WarehouseId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.common.collect.ImmutableList;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fixtures follow the shape of a real upload (counts, weights, number formats) with neutral values only. */
public class CTStopBuilderTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private int nextScheduleId = 1;

	private CTStopBuilder builder;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		builder = new CTStopBuilder();
		Services.get(ISysConfigBL.class).setValue(
				"de.metas.connecttransport.SpaceExcludedProductCategoryNames",
				"Misc,Spare parts,Électrique,Services",
				ClientId.SYSTEM,
				OrgId.ANY);
	}

	private CTScheduleLine.CTScheduleLineBuilder line(final String orderNo, final String qty, final String unitWeight, final String category)
	{
		return CTScheduleLine.builder()
				.shipmentScheduleId(ShipmentScheduleId.ofRepoId(nextScheduleId++))
				.orderNo(orderNo)
				.orderReference(orderNo)
				.customerNo("10001")
				.bpartnerLocationId(BPartnerLocationId.ofRepoId(BPartnerId.ofRepoId(2000001), 1012345))
				.ctPlaceId("0-55500")
				.direction(CTDirection.DELIVERY)
				.warehouseId(WarehouseId.ofRepoId(1000001))
				.tourType(CTTourType.NIGHT)
				.runDate(RUN_DATE)
				.deliveryDate(RUN_DATE.plusDays(1)) // night tour: X + 1
				.productNo("90000001")
				.productName("Produkt A")
				.productCategoryName(category)
				.qtyToDeliver(new BigDecimal(qty))
				.unitGrossWeightKg(new BigDecimal(unitWeight));
	}

	/**
	 * Return pickups ride through the stop builder like order lines: one pickup stop per address, depot and run, separate from the delivery
	 * stop of the address (own key with {@code -P-}); space 0; weight = qty x gross weight.
	 */
	@Test
	public void pickupLines_oneStopPerAddressDepotRun_spaceZero_weightQtyTimesGross()
	{
		final List<CTScheduleLine> lines = new ArrayList<>();
		lines.add(line("5000001", "4", "12.50", "Reifen").build()); // the delivery to the address
		lines.add(pickupLine(4711, "2", "9.50").build());
		lines.add(pickupLine(4712, "1", "11.00").build());
		lines.add(pickupLine(4713, "3", "1.00").ctPlaceId("0-55600").build()); // another depot

		final List<CTStop> stops = builder.build(lines);

		assertThat(stops).hasSize(3);
		final CTStop delivery = stops.get(0);
		assertThat(delivery.getDirection()).isEqualTo(CTDirection.DELIVERY);
		final CTStop pickups = stops.get(1);
		assertThat(pickups.getDirection()).isEqualTo(CTDirection.PICKUP);
		assertThat(pickups.getKey().getAsString()).isEqualTo("20261123-N-1012345-P-0-55500");
		assertThat(pickups.getKey()).isNotEqualTo(delivery.getKey());
		assertThat(pickups.getItems()).extracting(CTStopItem::getItemRef)
				.containsExactly(CTItemRef.ofPickup(ReturnPickupId.ofRepoId(4711)), CTItemRef.ofPickup(ReturnPickupId.ofRepoId(4712)));
		assertThat(pickups.getItems()).extracting(CTStopItem::getProductId).containsOnly(ProductId.ofRepoId(4000));
		assertThat(pickups.getSpace()).isEqualByComparingTo("0");
		assertThat(pickups.getItems()).extracting(CTStopItem::getSpaceQty).allSatisfy(space -> assertThat(space).isEqualByComparingTo("0"));
		assertThat(pickups.getWeightKg()).isEqualByComparingTo("30"); // 2 x 9.50 + 1 x 11.00
		assertThat(stops.get(2).getKey().getAsString()).isEqualTo("20261123-N-1012345-P-0-55600");
	}

	private CTScheduleLine.CTScheduleLineBuilder pickupLine(final int returnPickupId, final String qty, final String unitWeight)
	{
		return line("R" + returnPickupId, qty, unitWeight, "Reifen")
				.itemRef(CTItemRef.ofPickup(ReturnPickupId.ofRepoId(returnPickupId)))
				.productId(ProductId.ofRepoId(4000))
				.direction(CTDirection.PICKUP);
	}

	@Test
	public void stopWith4Orders4Lines_weight13284_11pieces_itemAndOrderWeight()
	{
		final List<CTScheduleLine> lines = new ArrayList<>();
		lines.add(line("5000001", "4", "12.6225", "Reifen").build()); // item 12,62 kg / order 50,49 kg
		lines.add(line("5000002", "3", "9.80", "Reifen").build());
		lines.add(line("5000003", "2", "15.00", "Reifen").build());
		lines.add(line("5000004", "2", "11.475", "Reifen").build());

		final List<CTStop> stops = builder.build(lines);

		assertThat(stops).hasSize(1);
		final CTStop stop = stops.get(0);
		assertThat(stop.getKey().getAsString()).isEqualTo("20261123-N-1012345-D-0-55500");
		assertThat(stop.getItems()).hasSize(4);
		assertThat(stop.getWeightKg()).isEqualByComparingTo("132.84");
		assertThat(stop.getSpace()).isEqualByComparingTo("11");
		final CTStopItem first = stop.getItems().get(0);
		assertThat(first.getWeightKg()).isEqualByComparingTo("12.6225");
		assertThat(first.getQty().multiply(first.getWeightKg())).isEqualByComparingTo("50.49");
	}

	@Test
	public void excludedCategoryRows_spaceZero_weightKept_caseInsensitive()
	{
		final List<CTScheduleLine> lines = new ArrayList<>();
		for (int i = 0; i < 18; i++)
		{
			lines.add(line("5000010", "1", "0.20", "Misc").build());
		}
		lines.add(line("5000011", "1", "0.02", "Spare parts").build());
		lines.add(line("5000012", "1", "0.90", "ÉLECTRIQUE").build()); // upper case, non-ASCII
		lines.add(line("5000013", "1", "0.10", "services").build()); // lower case

		final List<CTStop> stops = builder.build(lines);

		assertThat(stops).hasSize(1);
		assertThat(stops.get(0).getItems()).hasSize(21);
		assertThat(stops.get(0).getSpace()).isEqualByComparingTo("0");
		assertThat(stops.get(0).getWeightKg()).isEqualByComparingTo("4.62");
	}

	@Test
	public void weightCappedAt1000()
	{
		final CTStop stop = builder.build(ImmutableList.of(line("5000020", "30", "40.00", "Reifen").build())).get(0);

		assertThat(stop.getWeightKg()).isEqualByComparingTo("1000");
	}

	@Test
	public void spaceCappedAt120()
	{
		final CTStop stop = builder.build(ImmutableList.of(line("5000021", "130", "1.00", "Reifen").build())).get(0);

		assertThat(stop.getSpace()).isEqualByComparingTo("120");
	}

	@Test
	public void sameAddressTwoDepots_twoStops_distinctKeys()
	{
		final List<CTStop> stops = builder.build(ImmutableList.of(
				line("5000030", "1", "10.00", "Reifen").ctPlaceId("0-55501").warehouseId(WarehouseId.ofRepoId(1000001)).build(),
				line("5000031", "1", "10.00", "Reifen").ctPlaceId("0-55500").warehouseId(WarehouseId.ofRepoId(1000002)).build()));

		assertThat(stops).hasSize(2);
		assertThat(stops).extracting(stop -> stop.getKey().getAsString()).containsExactlyInAnyOrder("20261123-N-1012345-D-0-55501", "20261123-N-1012345-D-0-55500");
		assertThat(stops).extracting(CTStop::getWarehouseId).containsExactlyInAnyOrder(WarehouseId.ofRepoId(1000001), WarehouseId.ofRepoId(1000002));
	}

	@Test
	public void sameAddressSameDepot_mergedIntoOneStop()
	{
		final List<CTStop> stops = builder.build(ImmutableList.of(
				line("5000032", "1", "10.00", "Reifen").build(),
				line("5000033", "2", "10.00", "Reifen").build()));

		assertThat(stops).hasSize(1);
		assertThat(stops.get(0).getItems()).hasSize(2);
		assertThat(stops.get(0).getWarehouseId()).isEqualTo(WarehouseId.ofRepoId(1000001));
	}

	@Test
	public void pickup_spaceZero_ownStop()
	{
		final List<CTStop> stops = builder.build(ImmutableList.of(
				line("5000040", "5", "10.00", "Reifen").build(),
				line("5000041", "5", "10.00", "Reifen").direction(CTDirection.PICKUP).build()));

		assertThat(stops).hasSize(2);
		final CTStop pickup = stops.stream().filter(s -> s.getDirection() == CTDirection.PICKUP).findFirst().get();
		assertThat(pickup.getSpace()).isEqualByComparingTo("0");
		assertThat(pickup.getKey().getAsString()).isEqualTo("20261123-N-1012345-P-0-55500");
	}

	@Test
	public void tourTypeAndRunDate_separateStops()
	{
		final List<CTStop> stops = builder.build(ImmutableList.of(
				line("5000050", "1", "1.00", "Reifen").build(),
				line("5000051", "1", "1.00", "Reifen").tourType(CTTourType.DAY).build(),
				line("5000052", "1", "1.00", "Reifen").runDate(RUN_DATE.plusDays(1)).build()));

		assertThat(stops).hasSize(3);
	}

	@Test
	public void keyLongerThan48_throws_neverTruncates()
	{
		final CTScheduleLine tooLong = line("5000060", "1", "1.00", "Reifen").ctPlaceId("0-555005550055500555005550055500").build();

		assertThatThrownBy(() -> builder.build(ImmutableList.of(tooLong))).isInstanceOf(AdempiereException.class);
	}
}
