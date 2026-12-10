package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.common.util.CoalesceUtil;
import de.metas.order.OrderId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.compiere.model.IQuery;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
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
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Optional;

/**
 * Selects the open shipment schedules a run sends. A schedule is selected iff all of:
 * <ul>
 *     <li>{@link CTShippingTypeFilter} says it is a Connect-Transport schedule;</li>
 *     <li>{@code Processed = N}, {@code IsClosed = N}, {@code IsDeliveryStop = N};</li>
 *     <li>open quantity (effective {@code QtyOrdered} minus {@code QtyDelivered}) &gt; 0 - regardless of stock;</li>
 *     <li>the current planning is not finally sent ({@code IsCT_FinalSent = N}) - <b>not</b> {@code IsCT_Locked}: a re-entered
 *     order keeps its lock - and is not CT-delivered ({@code CT_Status <> D}; a remainder has a newer planning);</li>
 *     <li>{@link CTDeliveryDayFilter} says the customer is scheduled for the run's tour day;</li>
 *     <li>the effective delivery date is on or before the run's delivery date; a schedule without a delivery date is not due;</li>
 *     <li>tour type {@code coalesce(C_Order.CT_TourType, delivery location CT_TourType)} equals the run's;</li>
 *     <li>the delivery location has {@code IsCT_DeliveryAllowed = Y}.</li>
 * </ul>
 * A schedule that fails <b>only</b> the last condition is returned in {@link CTSelection#getNotSendableAddress()}; a schedule that meets
 * every condition but whose warehouse has no {@code CT_PlaceId} (depot code) is not sent and returned in
 * {@link CTSelection#getWarehouseWithoutPlaceId()}.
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

		// only schedules of Connect-Transport shippers are loaded; the (replaceable) shippingTypeFilter is still applied per candidate in isDue
		final IQuery<I_M_Shipper> ctShippersQuery = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_IsCT_Enabled, true)
				.create();

		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsClosed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryStop, false)
				.addInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID, I_M_Shipper.COLUMNNAME_M_Shipper_ID, ctShippersQuery)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.stream(I_M_ShipmentSchedule.class)
				.forEach(schedule -> {
					final ShipmentScheduleId scheduleId = ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
					if (!isDue(schedule, scheduleId, dueSend))
					{
						return;
					}

					final BPartnerLocationId locationId = scheduleEffectiveBL.getBPartnerLocationId(schedule);
					final I_C_BPartner_Location location = InterfaceWrapperHelper.load(locationId, I_C_BPartner_Location.class);
					if (location.isCT_DeliveryAllowed())
					{
						final Optional<CTScheduleLine> line = toLine(schedule, scheduleId, locationId, dueSend);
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
				});

		return new CTSelection(selected.build(), notSendableAddress.build(), warehouseWithoutPlaceId.build());
	}

	/**
	 * The line of one schedule for the given run, without applying any selection condition (used by the re-upload for the run's finally
	 * sent schedules, which this selector skips).
	 *
	 * @return empty if the schedule's warehouse has no {@code CT_PlaceId}
	 */
	public Optional<CTScheduleLine> getLine(@NonNull final ShipmentScheduleId scheduleId, @NonNull final CTDueSend dueSend)
	{
		final I_M_ShipmentSchedule schedule = InterfaceWrapperHelper.load(scheduleId, I_M_ShipmentSchedule.class);
		return toLine(schedule, scheduleId, scheduleEffectiveBL.getBPartnerLocationId(schedule), dueSend);
	}

	/** Every condition except the address one. */
	private boolean isDue(final I_M_ShipmentSchedule schedule, final ShipmentScheduleId scheduleId, final CTDueSend dueSend)
	{
		// Processed / IsClosed / IsDeliveryStop are already excluded by the select() query
		if (!shippingTypeFilter.isCTShippingType(scheduleId))
		{
			return false;
		}

		if (computeOpenQty(schedule).signum() <= 0)
		{
			return false;
		}

		final Optional<I_M_Delivery_Planning> planning = planningEnsurer.getCurrentPlanning(scheduleId);
		if (planning.isPresent()
				&& (planning.get().isCT_FinalSent() || X_M_Delivery_Planning.CT_STATUS_D.equals(planning.get().getCT_Status())))
		{
			return false;
		}

		final ZonedDateTime effectiveDeliveryDate = scheduleEffectiveBL.getDeliveryDate(schedule);
		if (effectiveDeliveryDate == null || effectiveDeliveryDate.toLocalDate().isAfter(dueSend.getDeliveryDate()))
		{
			return false;
		}

		if (!deliveryDayFilter.isScheduled(scheduleId, dueSend.getTourDay()))
		{
			return false;
		}

		return getTourType(schedule) == dueSend.getTourType();
	}

	private BigDecimal computeOpenQty(final I_M_ShipmentSchedule schedule)
	{
		final BigDecimal qtyDelivered = CoalesceUtil.coalesce(schedule.getQtyDelivered(), BigDecimal.ZERO);
		return scheduleEffectiveBL.computeQtyOrdered(schedule).subtract(qtyDelivered);
	}

	@Nullable
	private CTTourType getTourType(final I_M_ShipmentSchedule schedule)
	{
		final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
		final I_C_Order order = orderId != null ? InterfaceWrapperHelper.load(orderId, I_C_Order.class) : null;
		final String orderTourType = order != null ? StringUtils.trimBlankToNull(order.getCT_TourType()) : null;
		if (orderTourType != null)
		{
			return CTTourType.ofCode(orderTourType);
		}

		final I_C_BPartner_Location location = InterfaceWrapperHelper.load(scheduleEffectiveBL.getBPartnerLocationId(schedule), I_C_BPartner_Location.class);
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
			final CTDueSend dueSend)
	{
		final OrderId orderId = OrderId.ofRepoIdOrNull(schedule.getC_Order_ID());
		final I_C_Order order = orderId != null ? InterfaceWrapperHelper.load(orderId, I_C_Order.class) : null;
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(scheduleEffectiveBL.getBPartnerId(schedule), I_C_BPartner.class);
		final I_M_Product product = InterfaceWrapperHelper.load(schedule.getM_Product_ID(), I_M_Product.class);
		final I_M_Product_Category category = product.getM_Product_Category_ID() > 0
				? InterfaceWrapperHelper.load(product.getM_Product_Category_ID(), I_M_Product_Category.class)
				: null;

		final WarehouseId warehouseId = scheduleEffectiveBL.getWarehouseId(schedule);
		final String ctPlaceId = StringUtils.trimBlankToNull(InterfaceWrapperHelper.load(warehouseId, I_M_Warehouse.class).getCT_PlaceId());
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
}
