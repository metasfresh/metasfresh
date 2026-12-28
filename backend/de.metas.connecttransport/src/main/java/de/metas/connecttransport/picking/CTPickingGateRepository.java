package de.metas.connecttransport.picking;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTShippingTypeFilter;
import de.metas.connecttransport.send.CTSqlCondition;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.dao.impl.TypedSqlQueryFilter;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.Set;

/**
 * The picking-gate rule of Connect-Transport as one SQL condition: a Connect-Transport schedule is released for picking only when its
 * current delivery planning (the newest active one)
 * <ul>
 *     <li>got Connect-Transport's tour assignment ({@code CT_AssignedReceivedAt}) after the final send ({@code M_Tour_Instance.CT_FinalSentAt}) of
 *     its tour's run and is finally sent, or</li>
 *     <li>was released for picking by hand ({@code CT_PickingReleasedAt}),</li>
 * </ul>
 * and Connect-Transport did not report its stop delivered. Other schedules are released. Which schedules are Connect-Transport schedules decides
 * {@link CTShippingTypeFilter}, the same bean the send and the manual release use.
 * <p>
 * Repository Tables: M_ShipmentSchedule, M_Shipper (by the default CTShippingTypeFilter), M_Delivery_Planning, CT_Tour, M_Tour_Instance, M_Packageable_V (all read only, in the filter)
 * Repository Cluster: CTPickingGateRepository, CTDeliveryPlanningRepository, CTTourRepository, CTTourInstanceRepository, ShipmentScheduleRepository,
 * ShipperRepository, DeliveryPlanningRepository (read only, in the filter; core does not name this downstream class by design)
 */
@Repository
public class CTPickingGateRepository
{
	private static final String SCHEDULE_ALIAS = "ct_ss";
	/**
	 * {@code %1$s}: the SQL expression of the shipment schedule ID; {@code %2$s}: the Connect-Transport schedule condition of {@link CTShippingTypeFilter}
	 * on {@link #SCHEDULE_ALIAS}; parameters: those of that condition, then the delivered status
	 */
	private static final String SQL_RELEASED_FOR_PICKING = "NOT EXISTS (SELECT 1 FROM M_ShipmentSchedule " + SCHEDULE_ALIAS
			+ " WHERE ct_ss.M_ShipmentSchedule_ID = %1$s"
			+ " AND (%2$s)" // parenthesised: an OR in the condition must not escape the other conditions
			+ " AND NOT EXISTS (SELECT 1 FROM M_Delivery_Planning ct_p"
			// the current planning: the newest active one
			+ " WHERE ct_p.M_Delivery_Planning_ID = (SELECT MAX(ct_cp.M_Delivery_Planning_ID) FROM M_Delivery_Planning ct_cp"
			+ " WHERE ct_cp.M_ShipmentSchedule_ID = ct_ss.M_ShipmentSchedule_ID AND ct_cp.IsActive = 'Y')"
			+ " AND ct_p.CT_Status IS DISTINCT FROM ?"
			+ " AND (ct_p.CT_PickingReleasedAt IS NOT NULL"
			+ " OR (ct_p.IsCT_FinalSent = 'Y' AND EXISTS (SELECT 1 FROM CT_Tour ct_t"
			+ " JOIN M_Tour_Instance ct_ti ON ct_ti.M_Tour_Instance_ID = ct_t.M_Tour_Instance_ID"
			+ " WHERE ct_t.CT_Tour_ID = ct_p.CT_Tour_ID AND ct_ti.CT_FinalSentAt < ct_p.CT_AssignedReceivedAt)))))";

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final CTShippingTypeFilter shippingTypeFilter;

	public CTPickingGateRepository(@NonNull final CTShippingTypeFilter shippingTypeFilter)
	{
		this.shippingTypeFilter = shippingTypeFilter;
	}

	/** @return the filter on {@code M_Packageable_V} that keeps the rows released for picking */
	@NonNull
	public IQueryFilter<I_M_Packageable_V> createReleasedFilter()
	{
		return releasedForPicking(I_M_Packageable_V.Table_Name + "." + I_M_Packageable_V.COLUMNNAME_M_ShipmentSchedule_ID, false);
	}

	/** @return of the given schedules, the first one (by order, then by ID) that is not released for picking */
	@NonNull
	public Optional<NotReleasedSchedule> getFirstNotReleased(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		if (shipmentScheduleIds.isEmpty())
		{
			return Optional.empty();
		}
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleIds)
				.filter(releasedForPicking(I_M_ShipmentSchedule.Table_Name + "." + I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, true))
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.firstOptional(I_M_ShipmentSchedule.class)
				.map(schedule -> NotReleasedSchedule.of(ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()), OrderId.ofRepoIdOrNull(schedule.getC_Order_ID())));
	}

	/** A schedule that is not released for picking, and its order (if it has one) */
	@Value(staticConstructor = "of")
	public static class NotReleasedSchedule
	{
		@NonNull ShipmentScheduleId shipmentScheduleId;
		@Nullable OrderId orderId;
	}

	private <T> IQueryFilter<T> releasedForPicking(@NonNull final String shipmentScheduleIdSql, final boolean isNegated)
	{
		final CTSqlCondition ctSchedule = shippingTypeFilter.toSqlCondition(SCHEDULE_ALIAS);
		final String sql = String.format(SQL_RELEASED_FOR_PICKING, shipmentScheduleIdSql, ctSchedule.getSql());
		return TypedSqlQueryFilter.of(
				isNegated ? "NOT (" + sql + ")" : sql,
				ImmutableList.<Object>builder().addAll(ctSchedule.getParams()).add(CTPlanningStatus.DELIVERED.getCode()).build());
	}
}
