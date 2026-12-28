package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.CoalesceUtil;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.product.ProductCategoryId;
import de.metas.product.ProductId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Selects the open Connect-Transport shipment schedules a run sends, with the quantity that is available for delivery (a schedule with nothing
 * available is not sent), and those that would be sent but cannot be
 * ({@link CTSelection}: no or no unique tour type, tour not every week, warehouse without depot code).
 * <p>
 * The run type of a schedule is the order's {@code TourType}; without it, the tour type of the customer tours the delivery address is on
 * ({@link CTTourMasterDeliveryDayFilter}). The address is sent on the weekdays of its tours of the run's type. An order with its own
 * {@code TourType} whose address is on no tour of that type is sent in the next run of that type: the order's tour type is the dispatcher's
 * explicit decision.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTScheduleSelector
{
	private final IShipmentScheduleBL shipmentScheduleBL = Services.get(IShipmentScheduleBL.class);
	private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);

	@NonNull private final CTShippingTypeFilter shippingTypeFilter;
	@NonNull private final CTTourMasterDeliveryDayFilter tourMasterDeliveryDayFilter;
	@NonNull private final CTPlanningEnsurer planningEnsurer;
	@NonNull private final CTMasterDataLoader masterDataLoader;

	public CTSelection select(@NonNull final CTDueSend dueSend)
	{
		final ImmutableList.Builder<CTScheduleLine> selected = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> onToursOfBothTourTypes = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> warehouseWithoutPlaceId = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> withoutTourType = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> unsupportedTourFrequency = ImmutableList.builder();

		// only schedules of Connect-Transport shippers are loaded; the (replaceable) shippingTypeFilter is still applied to the candidates
		final List<I_M_ShipmentSchedule> candidates = shipmentScheduleBL.retrieveOpenOfShipperGateway(CTShipperGateway.ID);

		// loaded once per send, not per schedule
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings = planningEnsurer.getCurrentPlannings(toIds(candidates));
		// the (replaceable) filter gets all loaded candidates at once
		final ImmutableSet<ShipmentScheduleId> ctShippingTypeIds = shippingTypeFilter.retainCTShippingType(candidates);
		final List<I_M_ShipmentSchedule> due = candidates.stream()
				.filter(schedule -> ctShippingTypeIds.contains(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID())))
				.filter(schedule -> isDue(schedule, currentPlannings, dueSend))
				.collect(ImmutableList.toImmutableList());
		final MasterData masterData = loadMasterData(due);
		final ImmutableMap<BPartnerLocationId, CTAddressTours> addressTours = tourMasterDeliveryDayFilter.getAddressTours(
				due.stream().map(scheduleEffectiveBL::getBPartnerLocationId).collect(ImmutableSet.toImmutableSet()),
				dueSend.getTourDay());

		for (final I_M_ShipmentSchedule schedule : due)
		{
			final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
			final BPartnerLocationId locationId = scheduleEffectiveBL.getBPartnerLocationId(schedule);
			final CTAddressTours tours = addressTours.getOrDefault(locationId, CTAddressTours.NONE);

			final CTTourType orderTourType = getOrderTourType(schedule, masterData);
			final CTTourType tourType;
			if (orderTourType != null)
			{
				tourType = orderTourType;
			}
			else if (tours.getTourTypes().isEmpty())
			{
				withoutTourType.add(scheduleId);
				continue;
			}
			else if (tours.getTourTypes().size() > 1)
			{
				onToursOfBothTourTypes.add(scheduleId);
				continue;
			}
			else
			{
				tourType = tours.getTourTypes().iterator().next();
			}
			if (tourType != dueSend.getTourType())
			{
				continue;
			}

			final CTTourDayDecision dayDecision = tours.decide(tourType, dueSend.getTourDay().getDayOfWeek());
			if (dayDecision == CTTourDayDecision.NOT_TODAY)
			{
				continue; // held back until a weekday of its tours
			}
			if (dayDecision == CTTourDayDecision.UNSUPPORTED_FREQUENCY)
			{
				unsupportedTourFrequency.add(scheduleId);
				continue;
			}
			// SCHEDULED, or NO_TOUR_OF_TYPE: only reached with the order's own tour type, and deliberately sent (decided 2026-12-21): the
			// order's TourType is the dispatcher's explicit routing of this order, typically to the other tour type than the address's tours;
			// holding it back would make the override useless. Pinned by CTScheduleSelectorTest#orderTourType_addressOnNoTourOfThatType_*

			final Optional<CTScheduleLine> line = toLine(schedule, scheduleId, locationId, dueSend, masterData);
			if (line.isPresent())
			{
				selected.add(line.get());
			}
			else
			{
				warehouseWithoutPlaceId.add(scheduleId);
			}
		}

		return new CTSelection(selected.build(), onToursOfBothTourTypes.build(), warehouseWithoutPlaceId.build(), withoutTourType.build(), unsupportedTourFrequency.build());
	}

	/**
	 * The lines of the given schedules for the given run, without applying any selection condition. Loads the schedules and their master data
	 * with one query per table.
	 *
	 * @return the lines by schedule, in the order of the given ids; a schedule whose warehouse has no {@code M_Warehouse.CarrierPlaceId} is missing
	 */
	public ImmutableMap<ShipmentScheduleId, CTScheduleLine> getLines(@NonNull final Collection<ShipmentScheduleId> scheduleIds, @NonNull final CTDueSend dueSend)
	{
		final CTRecordsById<ShipmentScheduleId, I_M_ShipmentSchedule> schedules = masterDataLoader.getShipmentSchedulesByIds(scheduleIds);
		final MasterData masterData = loadMasterData(schedules.getRecords());

		final Map<ShipmentScheduleId, CTScheduleLine> lines = new LinkedHashMap<>();
		for (final ShipmentScheduleId scheduleId : scheduleIds)
		{
			final I_M_ShipmentSchedule schedule = schedules.get(scheduleId);
			toLine(schedule, scheduleId, scheduleEffectiveBL.getBPartnerLocationId(schedule), dueSend, masterData)
					.ifPresent(line -> lines.putIfAbsent(scheduleId, line));
		}
		return ImmutableMap.copyOf(lines);
	}

	/** Every condition except the shipping type, the tour type and the tour master weekdays. */
	private boolean isDue(
			final I_M_ShipmentSchedule schedule,
			final Map<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings,
			final CTDueSend dueSend)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());

		// Processed / IsClosed / IsDeliveryStop are excluded by the select() query, the shipping type by the shippingTypeFilter in select();
		// nothing available for delivery at the warehouse: not sent and not reported, a later run sends it once there is stock
		if (computeQtyToDeliver(schedule).signum() <= 0)
		{
			return false;
		}

		final I_M_Delivery_Planning planning = currentPlannings.get(scheduleId);
		if (planning != null
				&& (planning.isCT_FinalSent() || CTPlanningStatus.isDeliveredCode(planning.getCT_Status())))
		{
			return false;
		}
		if (hasLeftRun(planning, dueSend))
		{
			return false;
		}

		final ZonedDateTime effectiveDeliveryDate = scheduleEffectiveBL.getDeliveryDate(schedule);
		if (effectiveDeliveryDate == null || effectiveDeliveryDate.toLocalDate().isAfter(dueSend.getDeliveryDate()))
		{
			return false;
		}

		return true;
	}

	/**
	 * @param currentPlanning the current planning of a schedule, {@code null} if it has none
	 * @return {@code true} if the planning left the run of the given send (back-office release, CT cancel / failure:
	 * {@code CT_ReEntryFromRunDate} = the run date): no later send of that run carries it; it goes with another run, whose send clears the field
	 */
	static boolean hasLeftRun(@Nullable final I_M_Delivery_Planning currentPlanning, @NonNull final CTDueSend dueSend)
	{
		return currentPlanning != null
				&& dueSend.getRunDate().equals(TimeUtil.asLocalDate(currentPlanning.getCT_ReEntryFromRunDate()));
	}

	/**
	 * The quantity a run sends for the schedule.
	 *
	 * @return the effective {@code QtyToDeliver} of the schedule ({@code QtyToDeliver_Override} if set): what the shipment schedule updater
	 * found available for delivery at the schedule's warehouse, according to its delivery rule
	 */
	BigDecimal computeQtyToDeliver(@NonNull final I_M_ShipmentSchedule schedule)
	{
		return computeQtyToDeliver(scheduleEffectiveBL, schedule);
	}

	/** The quantity a run sends for the schedule, see {@link #computeQtyToDeliver(I_M_ShipmentSchedule)}; also what the schedule's tour labels count. */
	public static BigDecimal computeQtyToDeliver(@NonNull final IShipmentScheduleEffectiveBL scheduleEffectiveBL, @NonNull final I_M_ShipmentSchedule schedule)
	{
		return CoalesceUtil.coalesce(scheduleEffectiveBL.getQtyToDeliverBD(schedule), BigDecimal.ZERO);
	}

	@Nullable
	private CTTourType getOrderTourType(final I_M_ShipmentSchedule schedule, final MasterData masterData)
	{
		final I_C_Order order = masterData.getOrders().getOrNull(OrderId.ofRepoIdOrNull(schedule.getC_Order_ID()));
		final String orderTourType = order != null ? StringUtils.trimBlankToNull(order.getTourType()) : null;
		return orderTourType != null ? CTTourType.ofCode(orderTourType) : null;
	}

	/**
	 * @return empty if the schedule's warehouse has no {@code M_Warehouse.CarrierPlaceId}: the stop key needs the depot code, so the schedule is
	 * excluded from the run instead of aborting the run for every other customer (the final send reports it).
	 */
	private Optional<CTScheduleLine> toLine(
			final I_M_ShipmentSchedule schedule,
			final ShipmentScheduleId scheduleId,
			final BPartnerLocationId locationId,
			final CTDueSend dueSend,
			final MasterData masterData)
	{
		final I_C_Order order = masterData.getOrders().getOrNull(OrderId.ofRepoIdOrNull(schedule.getC_Order_ID()));
		final I_C_BPartner bpartner = masterData.getBpartners().get(scheduleEffectiveBL.getBPartnerId(schedule));
		final I_M_Product product = masterData.getProducts().get(ProductId.ofRepoId(schedule.getM_Product_ID()));
		final I_M_Product_Category category = masterData.getCategories().getOrNull(ProductCategoryId.ofRepoIdOrNull(product.getM_Product_Category_ID()));

		final WarehouseId warehouseId = scheduleEffectiveBL.getWarehouseId(schedule);
		final String ctPlaceId = StringUtils.trimBlankToNull(masterData.getWarehouses().get(warehouseId).getCarrierPlaceId());
		if (ctPlaceId == null)
		{
			// configuration error of one warehouse: exclude the schedule and keep the run going
			log.warn("Excluding {} from the Connect-Transport run: warehouse {} has no CarrierPlaceId (depot code)", scheduleId, warehouseId);
			return Optional.empty();
		}

		final String orderNo = order != null ? order.getDocumentNo() : "";
		final String customerOrderReference = order != null ? StringUtils.trimBlankToNull(order.getPOReference()) : null;
		return Optional.of(CTScheduleLine.builder()
				.shipmentScheduleId(scheduleId)
				.orderNo(orderNo)
				.orderReference(customerOrderReference != null ? customerOrderReference : orderNo)
				.customerNo(bpartner.getValue())
				.bpartnerLocationId(locationId)
				.ctPlaceId(ctPlaceId)
				.direction(CTDirection.DELIVERY)
				.warehouseId(warehouseId)
				.tourType(dueSend.getTourType())
				.runDate(dueSend.getRunDate())
				.deliveryDate(dueSend.getDeliveryDate())
				.productNo(product.getValue())
				.productName(product.getName())
				.productCategoryName(category != null ? category.getName() : null)
				.qtyToDeliver(computeQtyToDeliver(schedule))
				.unitGrossWeightKg(CoalesceUtil.coalesce(product.getGrossWeight(), BigDecimal.ZERO))
				.build());
	}

	private static ImmutableList<ShipmentScheduleId> toIds(final Collection<I_M_ShipmentSchedule> schedules)
	{
		return schedules.stream()
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.collect(ImmutableList.toImmutableList());
	}

	/** The orders, partners, products, product categories and warehouses of the given schedules: one query per table. */
	private MasterData loadMasterData(final Collection<I_M_ShipmentSchedule> schedules)
	{
		final CTRecordsById<ProductId, I_M_Product> products = masterDataLoader.getProductsByIds(
				schedules.stream().map(schedule -> ProductId.ofRepoIdOrNull(schedule.getM_Product_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet()));

		return MasterData.builder()
				.orders(masterDataLoader.getOrdersByIds(
						schedules.stream().map(schedule -> OrderId.ofRepoIdOrNull(schedule.getC_Order_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet())))
				.bpartners(masterDataLoader.getBPartnersByIds(
						schedules.stream().map(scheduleEffectiveBL::getBPartnerId).collect(ImmutableSet.toImmutableSet())))
				.products(products)
				.categories(masterDataLoader.getProductCategoriesByIds(
						products.getRecords().stream().map(product -> ProductCategoryId.ofRepoIdOrNull(product.getM_Product_Category_ID())).filter(Objects::nonNull).collect(ImmutableSet.toImmutableSet())))
				.warehouses(masterDataLoader.getWarehousesByIds(
						schedules.stream().map(scheduleEffectiveBL::getWarehouseId).collect(ImmutableSet.toImmutableSet())))
				.build();
	}

	@Value
	@Builder
	private static class MasterData
	{
		@NonNull CTRecordsById<OrderId, I_C_Order> orders;
		@NonNull CTRecordsById<BPartnerId, I_C_BPartner> bpartners;
		@NonNull CTRecordsById<ProductId, I_M_Product> products;
		@NonNull CTRecordsById<ProductCategoryId, I_M_Product_Category> categories;
		@NonNull CTRecordsById<WarehouseId, I_M_Warehouse> warehouses;
	}
}
