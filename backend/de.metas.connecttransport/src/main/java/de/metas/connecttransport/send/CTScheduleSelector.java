package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.IShipmentScheduleEffectiveBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_M_Delivery_Planning;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.Optional;

/**
 * Selects the open shipment schedules a run sends (DESIGN 4.3). A schedule is selected iff all of:
 * <ul>
 *     <li>{@link CTShippingTypeFilter} says it is a Connect-Transport schedule;</li>
 *     <li>{@code Processed = N}, {@code IsClosed = N}, {@code IsDeliveryStop = N};</li>
 *     <li>open quantity (effective {@code QtyOrdered} minus {@code QtyDelivered}) &gt; 0 - regardless of stock (D23);</li>
 *     <li>the current planning is not finally sent ({@code IsCT_FinalSent = N}) - <b>not</b> {@code IsCT_Locked}: a re-entered
 *     order keeps its lock (D27) - and is not CT-delivered ({@code CT_Status <> D}; a remainder has a newer planning, D27 / D36);</li>
 *     <li>{@link CTDeliveryDayFilter} says the customer is scheduled for the run's delivery date;</li>
 *     <li>the effective delivery date is on or before the run's delivery date (D28); a schedule without a delivery date is not due;</li>
 *     <li>tour type {@code coalesce(C_Order.CT_TourType, delivery location CT_TourType)} equals the run's;</li>
 *     <li>the delivery location has {@code IsCT_ReifenexpressAllowed = Y}.</li>
 * </ul>
 * A schedule that fails <b>only</b> the last condition is returned in {@link CTSelection#getNotSendableAddress()} (D31).
 * <p>
 * A schedule without a planning yet is treated as not finally sent / not delivered; its planning is created by
 * {@link CTPlanningEnsurer} when the send happens.
 */
@Service
public class CTScheduleSelector
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IShipmentScheduleEffectiveBL scheduleEffectiveBL = Services.get(IShipmentScheduleEffectiveBL.class);

	private final CTShippingTypeFilter shippingTypeFilter;
	private final CTDeliveryDayFilter deliveryDayFilter;
	private final CTPlanningEnsurer planningEnsurer;

	public CTScheduleSelector(
			@NonNull final CTShippingTypeFilter shippingTypeFilter,
			@NonNull final CTDeliveryDayFilter deliveryDayFilter,
			@NonNull final CTPlanningEnsurer planningEnsurer)
	{
		this.shippingTypeFilter = shippingTypeFilter;
		this.deliveryDayFilter = deliveryDayFilter;
		this.planningEnsurer = planningEnsurer;
	}

	public CTSelection select(@NonNull final CTDueSend dueSend)
	{
		final ImmutableList.Builder<CTScheduleLine> selected = ImmutableList.builder();
		final ImmutableList.Builder<ShipmentScheduleId> notSendableAddress = ImmutableList.builder();

		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsClosed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryStop, false)
				.addNotNull(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID)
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
					if (location.isCT_ReifenexpressAllowed())
					{
						selected.add(toLine(schedule, scheduleId, locationId, dueSend));
					}
					else
					{
						notSendableAddress.add(scheduleId);
					}
				});

		return new CTSelection(selected.build(), notSendableAddress.build());
	}

	/** Every condition except the address one. */
	private boolean isDue(final I_M_ShipmentSchedule schedule, final ShipmentScheduleId scheduleId, final CTDueSend dueSend)
	{
		if (!shippingTypeFilter.isCTShippingType(scheduleId)
				|| schedule.isProcessed()
				|| schedule.isClosed()
				|| schedule.isDeliveryStop())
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

		if (!deliveryDayFilter.isScheduled(scheduleId, dueSend.getDeliveryDate()))
		{
			return false;
		}

		return getTourType(schedule) == dueSend.getTourType();
	}

	private BigDecimal computeOpenQty(final I_M_ShipmentSchedule schedule)
	{
		final BigDecimal qtyDelivered = schedule.getQtyDelivered() != null ? schedule.getQtyDelivered() : BigDecimal.ZERO;
		return scheduleEffectiveBL.computeQtyOrdered(schedule).subtract(qtyDelivered);
	}

	@Nullable
	private CTTourType getTourType(final I_M_ShipmentSchedule schedule)
	{
		final I_C_Order order = schedule.getC_Order_ID() > 0 ? InterfaceWrapperHelper.load(schedule.getC_Order_ID(), I_C_Order.class) : null;
		final String orderTourType = order != null ? StringUtils.trimBlankToNull(order.getCT_TourType()) : null;
		if (orderTourType != null)
		{
			return CTTourType.ofCode(orderTourType);
		}

		final I_C_BPartner_Location location = InterfaceWrapperHelper.load(scheduleEffectiveBL.getBPartnerLocationId(schedule), I_C_BPartner_Location.class);
		final String locationTourType = StringUtils.trimBlankToNull(location.getCT_TourType());
		return locationTourType != null ? CTTourType.ofCode(locationTourType) : null;
	}

	private CTScheduleLine toLine(
			final I_M_ShipmentSchedule schedule,
			final ShipmentScheduleId scheduleId,
			final BPartnerLocationId locationId,
			final CTDueSend dueSend)
	{
		final I_C_Order order = schedule.getC_Order_ID() > 0 ? InterfaceWrapperHelper.load(schedule.getC_Order_ID(), I_C_Order.class) : null;
		final I_C_BPartner bpartner = InterfaceWrapperHelper.load(scheduleEffectiveBL.getBPartnerId(schedule), I_C_BPartner.class);
		final I_M_Product product = InterfaceWrapperHelper.load(schedule.getM_Product_ID(), I_M_Product.class);
		final I_M_Product_Category category = product.getM_Product_Category_ID() > 0
				? InterfaceWrapperHelper.load(product.getM_Product_Category_ID(), I_M_Product_Category.class)
				: null;

		final WarehouseId warehouseId = scheduleEffectiveBL.getWarehouseId(schedule);
		final String ctPlaceId = StringUtils.trimBlankToNull(InterfaceWrapperHelper.load(warehouseId, I_M_Warehouse.class).getCT_PlaceId());
		if (ctPlaceId == null)
		{
			// the stop key needs the depot code; sending without it would produce a wrong key, so fail loudly
			throw new AdempiereException("Warehouse " + warehouseId + " has no CT_PlaceId (depot code); needed to send " + scheduleId);
		}

		return CTScheduleLine.builder()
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
				.unitGrossWeightKg(product.getGrossWeight() != null ? product.getGrossWeight() : BigDecimal.ZERO)
				.build();
	}
}
