package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.common.util.CoalesceUtil;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import de.metas.util.lang.RepoIdAwares;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.compiere.model.IQuery;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Selects the open shipment schedules a run sends. A schedule is selected iff all of:
 * <ul>
 *     <li>{@link CTShippingTypeFilter} says it is a Connect-Transport schedule;</li>
 *     <li>{@code Processed = N}, {@code IsClosed = N}, {@code IsDeliveryStop = N};</li>
 *     <li>open quantity (effective {@code QtyOrdered} minus {@code QtyDelivered}) &gt; 0 - regardless of stock;</li>
 *     <li>the current planning is not finally sent ({@code IsCT_FinalSent = N}) - <b>not</b> {@code IsCT_Locked}: a re-entered
 *     order keeps its lock - and is not CT-delivered ({@code CT_Status <> D}; a remainder has a newer planning);</li>
 *     <li>the current planning did not leave the run ({@code CT_ReEntryFromRunDate} &lt;&gt; the run date, see {@link #hasLeftRun}): an
 *     order released by the back office or by a CT cancel / failure is in no later send of the run it left;</li>
 *     <li>{@link CTDeliveryDayFilter} says the customer is scheduled for the run's tour day;</li>
 *     <li>the effective delivery date is on or before the run's delivery date; a schedule without a delivery date is not due;</li>
 *     <li>tour type {@code coalesce(C_Order.CT_TourType, delivery location CT_TourType)} equals the run's;</li>
 *     <li>the delivery location has {@code IsCT_DeliveryAllowed = Y}.</li>
 * </ul>
 * A schedule that fails <b>only</b> the last condition is returned in {@link CTSelection#getNotSendableAddress()}; a schedule that meets
 * every condition but whose warehouse has no {@code CT_PlaceId} (depot code) is not sent and returned in
 * {@link CTSelection#getWarehouseWithoutPlaceId()}. A schedule that meets every condition before the tour type one but has no tour type
 * at all (neither on the order nor on the delivery location) belongs to no run: it is not sent and returned in
 * {@link CTSelection#getWithoutTourType()}, in the selection of every run.
 * <p>
 * A schedule without a planning yet is treated as not finally sent / not delivered; its planning is created by
 * {@link CTPlanningEnsurer} when the send happens.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class CTScheduleSelector
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);

	@NonNull private final CTShippingTypeFilter shippingTypeFilter;
	@NonNull private final CTDeliveryDayFilter deliveryDayFilter;
	@NonNull private final CTPlanningEnsurer planningEnsurer;

	public CTSelection select(@NonNull final CTDueSend dueSend)
	{
		final ImmutableList.Builder<CTScheduleLine> selected = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> notSendableAddress = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> warehouseWithoutPlaceId = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> withoutTourType = ImmutableList.builder();

		// only schedules of Connect-Transport shippers are loaded; the (replaceable) shippingTypeFilter is still applied to the candidates
		final IQuery<I_M_Shipper> ctShippersQuery = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_IsCT_Enabled, true)
				.create();

		final List<I_M_ShipmentSchedule> candidates = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsClosed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryStop, false)
				.addInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID, I_M_Shipper.COLUMNNAME_M_Shipper_ID, ctShippersQuery)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.list(I_M_ShipmentSchedule.class);

		// loaded once per send, not per schedule
		final ImmutableMap<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings = planningEnsurer.getCurrentPlannings(toIds(candidates));
		// the (replaceable) filter gets all loaded candidates at once
		final ImmutableSet<ShipmentScheduleId> ctShippingTypeIds = shippingTypeFilter.retainCTShippingType(candidates);
		final List<I_M_ShipmentSchedule> due = candidates.stream()
				.filter(schedule -> ctShippingTypeIds.contains(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID())))
				.filter(schedule -> isDue(schedule, currentPlannings, dueSend))
				.collect(ImmutableList.toImmutableList());
		final MasterData masterData = loadMasterData(due);

		for (final I_M_ShipmentSchedule schedule : due)
		{
			final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
			final CTTourType tourType = getTourType(schedule, masterData);
			if (tourType == null)
			{
				withoutTourType.add(scheduleId);
				continue;
			}
			if (tourType != dueSend.getTourType())
			{
				continue;
			}

			final BPartnerLocationId locationId = scheduleEffectiveBL.getBPartnerLocationId(schedule);
			final I_C_BPartner_Location location = masterData.getLocation(locationId);
			if (location.isCT_DeliveryAllowed())
			{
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
			else
			{
				notSendableAddress.add(scheduleId);
			}
		}

		return new CTSelection(selected.build(), notSendableAddress.build(), warehouseWithoutPlaceId.build(), withoutTourType.build());
	}

	/**
	 * The lines of the given schedules for the given run, without applying any selection condition (used by the re-upload for the run's
	 * finally sent schedules, which this selector skips, and to build the file of a send). Loads the schedules and their master data with one
	 * query per table.
	 *
	 * @return the lines by schedule, in the order of the given ids; a schedule whose warehouse has no {@code CT_PlaceId} is missing
	 */
	public ImmutableMap<ShipmentScheduleId, CTScheduleLine> getLines(@NonNull final Collection<ShipmentScheduleId> scheduleIds, @NonNull final CTDueSend dueSend)
	{
		final ImmutableMap<Integer, I_M_ShipmentSchedule> schedulesById = CTBulkLoader.loadByIds(RepoIdAwares.asRepoIds(scheduleIds), I_M_ShipmentSchedule.class);
		final MasterData masterData = loadMasterData(schedulesById.values());

		final Map<ShipmentScheduleId, CTScheduleLine> lines = new LinkedHashMap<>();
		for (final ShipmentScheduleId scheduleId : scheduleIds)
		{
			final I_M_ShipmentSchedule schedule = schedulesById.get(scheduleId.getRepoId());
			if (schedule == null)
			{
				throw new AdempiereException("No M_ShipmentSchedule found for " + scheduleId);
			}
			toLine(schedule, scheduleId, scheduleEffectiveBL.getBPartnerLocationId(schedule), dueSend, masterData)
					.ifPresent(line -> lines.putIfAbsent(scheduleId, line));
		}
		return ImmutableMap.copyOf(lines);
	}

	/** Every condition except the shipping type, the address and the tour type one. */
	private boolean isDue(
			final I_M_ShipmentSchedule schedule,
			final Map<ShipmentScheduleId, I_M_Delivery_Planning> currentPlannings,
			final CTDueSend dueSend)
	{
		final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());

		// Processed / IsClosed / IsDeliveryStop are excluded by the select() query, the shipping type by the shippingTypeFilter in select()
		if (computeOpenQty(schedule).signum() <= 0)
		{
			return false;
		}

		final I_M_Delivery_Planning planning = currentPlannings.get(scheduleId);
		if (planning != null
				&& (planning.isCT_FinalSent() || X_M_Delivery_Planning.CT_STATUS_D.equals(planning.getCT_Status())))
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

		return deliveryDayFilter.isScheduled(schedule, dueSend.getTourDay());
	}

	/**
	 * Used by every send of a run (hourly, final, re-upload).
	 *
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
	 * Also used by the re-upload for the run's finally sent schedules.
	 *
	 * @return the open quantity of the schedule: effective {@code QtyOrdered} minus {@code QtyDelivered} (regardless of stock)
	 */
	BigDecimal computeOpenQty(@NonNull final I_M_ShipmentSchedule schedule)
	{
		final BigDecimal qtyDelivered = CoalesceUtil.coalesce(schedule.getQtyDelivered(), BigDecimal.ZERO);
		return scheduleEffectiveBL.computeQtyOrdered(schedule).subtract(qtyDelivered);
	}

	@Nullable
	private CTTourType getTourType(final I_M_ShipmentSchedule schedule, final MasterData masterData)
	{
		final I_C_Order order = masterData.getOrderOrNull(schedule.getC_Order_ID());
		final String orderTourType = order != null ? StringUtils.trimBlankToNull(order.getCT_TourType()) : null;
		if (orderTourType != null)
		{
			return CTTourType.ofCode(orderTourType);
		}

		final I_C_BPartner_Location location = masterData.getLocation(scheduleEffectiveBL.getBPartnerLocationId(schedule));
		final String locationTourType = StringUtils.trimBlankToNull(location.getCT_TourType());
		return locationTourType != null ? CTTourType.ofCode(locationTourType) : null;
	}

	/**
	 * @return empty if the schedule's warehouse has no {@code CT_PlaceId}: the stop key needs the depot code, so the schedule is
	 * excluded from the run instead of aborting the run for every other customer (the final send reports it).
	 */
	private Optional<CTScheduleLine> toLine(
			final I_M_ShipmentSchedule schedule,
			final ShipmentScheduleId scheduleId,
			final BPartnerLocationId locationId,
			final CTDueSend dueSend,
			final MasterData masterData)
	{
		final I_C_Order order = masterData.getOrderOrNull(schedule.getC_Order_ID());
		final I_C_BPartner bpartner = masterData.getBPartner(scheduleEffectiveBL.getBPartnerId(schedule));
		final I_M_Product product = masterData.getProduct(schedule.getM_Product_ID());
		final I_M_Product_Category category = masterData.getCategoryOrNull(product.getM_Product_Category_ID());

		final WarehouseId warehouseId = scheduleEffectiveBL.getWarehouseId(schedule);
		final String ctPlaceId = StringUtils.trimBlankToNull(masterData.getWarehouse(warehouseId).getCT_PlaceId());
		if (ctPlaceId == null)
		{
			// configuration error of one warehouse: exclude the schedule and keep the run going
			log.warn("Excluding {} from the Connect-Transport run: warehouse {} has no CT_PlaceId (depot code)", scheduleId, warehouseId);
			return Optional.empty();
		}

		return Optional.of(CTScheduleLine.builder()
				.shipmentScheduleId(scheduleId)
				.orderNo(order != null ? order.getDocumentNo() : "")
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
				.openQty(computeOpenQty(schedule))
				.unitGrossWeightKg(CoalesceUtil.coalesce(product.getGrossWeight(), BigDecimal.ZERO))
				.build());
	}

	private static ImmutableList<ShipmentScheduleId> toIds(final Collection<I_M_ShipmentSchedule> schedules)
	{
		return schedules.stream()
				.map(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.collect(ImmutableList.toImmutableList());
	}

	/** The orders, delivery locations, partners, products, product categories and warehouses of the given schedules: one query per table. */
	private MasterData loadMasterData(final Collection<I_M_ShipmentSchedule> schedules)
	{
		final ImmutableMap<Integer, I_M_Product> products = CTBulkLoader.loadByIds(
				schedules.stream().map(I_M_ShipmentSchedule::getM_Product_ID).collect(ImmutableSet.toImmutableSet()),
				I_M_Product.class);

		return MasterData.builder()
				.orders(CTBulkLoader.loadByIds(
						schedules.stream().map(I_M_ShipmentSchedule::getC_Order_ID).collect(ImmutableSet.toImmutableSet()),
						I_C_Order.class))
				.locations(CTBulkLoader.loadByIds(
						schedules.stream().map(schedule -> scheduleEffectiveBL.getBPartnerLocationId(schedule).getRepoId()).collect(ImmutableSet.toImmutableSet()),
						I_C_BPartner_Location.class))
				.bpartners(CTBulkLoader.loadByIds(
						schedules.stream().map(schedule -> scheduleEffectiveBL.getBPartnerId(schedule).getRepoId()).collect(ImmutableSet.toImmutableSet()),
						I_C_BPartner.class))
				.products(products)
				.categories(CTBulkLoader.loadByIds(
						products.values().stream().map(I_M_Product::getM_Product_Category_ID).collect(ImmutableSet.toImmutableSet()),
						I_M_Product_Category.class))
				.warehouses(CTBulkLoader.loadByIds(
						schedules.stream().map(schedule -> scheduleEffectiveBL.getWarehouseId(schedule).getRepoId()).collect(ImmutableSet.toImmutableSet()),
						I_M_Warehouse.class))
				.build();
	}

	@Builder
	private static class MasterData
	{
		@NonNull ImmutableMap<Integer, I_C_Order> orders;
		@NonNull ImmutableMap<Integer, I_C_BPartner_Location> locations;
		@NonNull ImmutableMap<Integer, I_C_BPartner> bpartners;
		@NonNull ImmutableMap<Integer, I_M_Product> products;
		@NonNull ImmutableMap<Integer, I_M_Product_Category> categories;
		@NonNull ImmutableMap<Integer, I_M_Warehouse> warehouses;

		@Nullable
		I_C_Order getOrderOrNull(final int orderId)
		{
			return orders.get(orderId);
		}

		I_C_BPartner_Location getLocation(final BPartnerLocationId locationId)
		{
			return get(locations, locationId.getRepoId(), I_C_BPartner_Location.class);
		}

		I_C_BPartner getBPartner(final BPartnerId bpartnerId)
		{
			return get(bpartners, bpartnerId.getRepoId(), I_C_BPartner.class);
		}

		I_M_Product getProduct(final int productId)
		{
			return get(products, productId, I_M_Product.class);
		}

		@Nullable
		I_M_Product_Category getCategoryOrNull(final int productCategoryId)
		{
			return categories.get(productCategoryId);
		}

		I_M_Warehouse getWarehouse(final WarehouseId warehouseId)
		{
			return get(warehouses, warehouseId.getRepoId(), I_M_Warehouse.class);
		}

		private static <T> T get(final Map<Integer, T> recordsById, final int id, final Class<T> modelClass)
		{
			final T record = recordsById.get(id);
			if (record == null)
			{
				throw new AdempiereException("No " + modelClass.getSimpleName() + " found for ID=" + id);
			}
			return record;
		}
	}
}
