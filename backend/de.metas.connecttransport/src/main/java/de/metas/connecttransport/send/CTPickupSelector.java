package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.CoalesceUtil;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.product.ProductId;
import de.metas.util.Check;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Selects the return pickups a send takes: only together with a delivery to the same address in this send, in that delivery's run and
 * depot (with deliveries from two depots: the lowest warehouse id). A pickup without a delivery is not sent; it waits for the next
 * delivery to its address.
 * <ul>
 * <li>open pickups, and pickups sent with this run or with a run that delivers earlier ({@link CTRun#deliversBefore}), not finally sent;
 * a pickup sent with another run that delivers on the same day or later stays in that run;</li>
 * <li>a pickup Connect-Transport reported not done in this run ({@code CT_ReEntryFromRunDate} = this run date) goes with a later run.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class CTPickupSelector
{
	@NonNull private final ReturnPickupRepository returnPickupRepository;
	@NonNull private final CTMasterDataLoader masterDataLoader;

	/** @return one line per selected pickup (direction pickup, in pickup id order), to be built into stops with the delivery lines */
	public List<CTScheduleLine> select(@NonNull final CTDueSend dueSend, @NonNull final List<CTStop> deliveryStops)
	{
		final Map<Integer, CTStop> deliveryStopByLocation = deliveryStopByLocation(deliveryStops);
		if (deliveryStopByLocation.isEmpty())
		{
			return ImmutableList.of();
		}

		final ImmutableList<I_M_ReturnPickup> pickups;
		try (final Stream<I_M_ReturnPickup> selectable = returnPickupRepository.streamSelectable())
		{
			pickups = selectable
					.filter(pickup -> deliveryStopByLocation.containsKey(pickup.getC_BPartner_Location_ID()))
					.filter(pickup -> isDue(pickup, dueSend))
					.sorted(Comparator.comparingInt(I_M_ReturnPickup::getM_ReturnPickup_ID))
					.collect(ImmutableList.toImmutableList());
		}
		return toLines(pickups, pickup -> deliveryStopByLocation.get(pickup.getC_BPartner_Location_ID()), loadDepots(deliveryStopByLocation.values()), dueSend);
	}

	/**
	 * For the file of a send, rebuilt at its export: the given pickups of the send's snapshot go into the file only while a delivery stop to their
	 * address from the depot they were keyed with is in it. Under another depot's key CT's result would match no key metasfresh stored, so such a
	 * pickup is left out (and leaves the run; the next send keys it with the depot then delivering).
	 *
	 * @return one line per given pickup that goes into the file, in pickup id order, each with the key the pickup was sent with
	 */
	public List<CTScheduleLine> getLinesOfFile(
			@NonNull final List<I_M_ReturnPickup> pickupsOfSnapshot,
			@NonNull final CTDueSend dueSend,
			@NonNull final List<CTStop> deliveryStops)
	{
		final ImmutableList<CTStop> stops = deliveryStops.stream().filter(stop -> stop.getDirection() == CTDirection.DELIVERY).collect(ImmutableList.toImmutableList());
		final CTRecordsById<WarehouseId, I_M_Warehouse> depots = loadDepots(stops);
		final Map<Integer, CTStop> stopByPickupId = new HashMap<>();
		for (final I_M_ReturnPickup pickup : pickupsOfSnapshot)
		{
			stops.stream()
					.filter(stop -> stop.getBpartnerLocationId().getRepoId() == pickup.getC_BPartner_Location_ID())
					.filter(stop -> pickupKeyOf(stop, depots).getAsString().equalsIgnoreCase(pickup.getCT_StopKey()))
					.findFirst()
					.ifPresent(stop -> stopByPickupId.put(pickup.getM_ReturnPickup_ID(), stop));
		}
		return toLines(
				pickupsOfSnapshot.stream()
						.filter(pickup -> stopByPickupId.containsKey(pickup.getM_ReturnPickup_ID()))
						.sorted(Comparator.comparingInt(I_M_ReturnPickup::getM_ReturnPickup_ID))
						.collect(ImmutableList.toImmutableList()),
				pickup -> stopByPickupId.get(pickup.getM_ReturnPickup_ID()),
				depots,
				dueSend);
	}

	/**
	 * For the re-upload of a run: the run's finally sent pickups go with a delivery stop to their address in the file, with the depot of that stop
	 * (lowest warehouse with two depots), as when they were selected.
	 *
	 * @return one line per given pickup at an address of the given delivery stops, in pickup id order
	 */
	public List<CTScheduleLine> getLinesForReUpload(
			@NonNull final List<I_M_ReturnPickup> finallySentPickups,
			@NonNull final CTDueSend dueSend,
			@NonNull final List<CTStop> deliveryStops)
	{
		final Map<Integer, CTStop> deliveryStopByLocation = deliveryStopByLocation(deliveryStops);
		return toLines(
				finallySentPickups.stream()
						.filter(pickup -> deliveryStopByLocation.containsKey(pickup.getC_BPartner_Location_ID()))
						.sorted(Comparator.comparingInt(I_M_ReturnPickup::getM_ReturnPickup_ID))
						.collect(ImmutableList.toImmutableList()),
				pickup -> deliveryStopByLocation.get(pickup.getC_BPartner_Location_ID()),
				loadDepots(deliveryStopByLocation.values()),
				dueSend);
	}

	/** @return the key a pickup at the stop's address gets with the stop's depot */
	private static CTStopKey pickupKeyOf(@NonNull final CTStop deliveryStop, @NonNull final CTRecordsById<WarehouseId, I_M_Warehouse> depots)
	{
		return CTStopKey.of(deliveryStop.getRunDate(), deliveryStop.getTourType(), deliveryStop.getBpartnerLocationId(), CTDirection.PICKUP, carrierPlaceIdOf(deliveryStop, depots));
	}

	/** the delivery stop was built with its depot's place ID, so it is set */
	private static String carrierPlaceIdOf(@NonNull final CTStop deliveryStop, @NonNull final CTRecordsById<WarehouseId, I_M_Warehouse> depots)
	{
		return Check.assumeNotNull(StringUtils.trimBlankToNull(depots.get(deliveryStop.getWarehouseId()).getCarrierPlaceId()),
				"the depot {} of the delivery stop has a CarrierPlaceId", deliveryStop.getWarehouseId());
	}

	private CTRecordsById<WarehouseId, I_M_Warehouse> loadDepots(@NonNull final Collection<CTStop> deliveryStops)
	{
		return masterDataLoader.getWarehousesByIds(deliveryStops.stream().map(CTStop::getWarehouseId).collect(ImmutableSet.toImmutableSet()));
	}

	/** with two depots for one address: the stop of the lowest {@code M_Warehouse_ID} */
	private static Map<Integer, CTStop> deliveryStopByLocation(@NonNull final List<CTStop> deliveryStops)
	{
		return deliveryStops.stream()
				.filter(stop -> stop.getDirection() == CTDirection.DELIVERY)
				.collect(Collectors.toMap(
						stop -> stop.getBpartnerLocationId().getRepoId(),
						Function.identity(),
						(a, b) -> a.getWarehouseId().getRepoId() <= b.getWarehouseId().getRepoId() ? a : b));
	}

	private List<CTScheduleLine> toLines(
			@NonNull final ImmutableList<I_M_ReturnPickup> pickups,
			@NonNull final Function<I_M_ReturnPickup, CTStop> deliveryStopOfPickup,
			@NonNull final CTRecordsById<WarehouseId, I_M_Warehouse> depots,
			@NonNull final CTDueSend dueSend)
	{
		if (pickups.isEmpty())
		{
			return ImmutableList.of();
		}

		final CTRecordsById<ProductId, I_M_Product> products = masterDataLoader.getProductsByIds(
				pickups.stream().map(pickup -> ProductId.ofRepoId(pickup.getM_Product_ID())).collect(ImmutableSet.toImmutableSet()));
		final CTRecordsById<BPartnerId, I_C_BPartner> bpartners = masterDataLoader.getBPartnersByIds(
				pickups.stream().map(pickup -> BPartnerId.ofRepoId(pickup.getC_BPartner_ID())).collect(ImmutableSet.toImmutableSet()));

		return pickups.stream()
				.map(pickup -> toLine(pickup, deliveryStopOfPickup.apply(pickup), dueSend, products, bpartners, depots))
				.collect(ImmutableList.toImmutableList());
	}

	private static boolean isDue(@NonNull final I_M_ReturnPickup pickup, @NonNull final CTDueSend dueSend)
	{
		// Connect-Transport reported it not done in this run: it goes with a later delivery
		if (dueSend.getRunDate().equals(TimeUtil.asLocalDate(pickup.getCT_ReEntryFromRunDate())))
		{
			return false;
		}
		if (ReturnPickupStatus.OPEN.getCode().equals(pickup.getReturnPickupStatus()))
		{
			return true;
		}
		final CTRun keyedRun = CTRun.ofReturnPickupOrNull(pickup);
		return keyedRun != null && (keyedRun.isSameRun(dueSend.getRun()) || keyedRun.deliversBefore(dueSend.getRun()));
	}

	private static CTScheduleLine toLine(
			@NonNull final I_M_ReturnPickup pickup,
			@NonNull final CTStop deliveryStop,
			@NonNull final CTDueSend dueSend,
			@NonNull final CTRecordsById<ProductId, I_M_Product> products,
			@NonNull final CTRecordsById<BPartnerId, I_C_BPartner> bpartners,
			@NonNull final CTRecordsById<WarehouseId, I_M_Warehouse> depots)
	{
		final String ctPlaceId = carrierPlaceIdOf(deliveryStop, depots);
		final I_M_Product product = products.get(ProductId.ofRepoId(pickup.getM_Product_ID()));
		final String pickupNo = "R" + pickup.getM_ReturnPickup_ID();
		return CTScheduleLine.builder()
				.itemRef(CTItemRef.ofPickup(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID())))
				.productId(ProductId.ofRepoId(product.getM_Product_ID()))
				.orderNo(pickupNo)
				.orderReference(pickupNo)
				.customerNo(bpartners.get(BPartnerId.ofRepoId(pickup.getC_BPartner_ID())).getValue())
				.bpartnerLocationId(BPartnerLocationId.ofRepoId(pickup.getC_BPartner_ID(), pickup.getC_BPartner_Location_ID()))
				.ctPlaceId(ctPlaceId)
				.direction(CTDirection.PICKUP)
				.warehouseId(deliveryStop.getWarehouseId())
				.tourType(dueSend.getTourType())
				.runDate(dueSend.getRunDate())
				.deliveryDate(dueSend.getDeliveryDate())
				.productNo(product.getValue())
				.productName(product.getName())
				.qtyToDeliver(pickup.getQty())
				.unitGrossWeightKg(CoalesceUtil.coalesceNotNull(product.getGrossWeight(), BigDecimal.ZERO))
				.pickupUpdatedAsRead(pickup.getUpdated())
				.build();
	}
}
