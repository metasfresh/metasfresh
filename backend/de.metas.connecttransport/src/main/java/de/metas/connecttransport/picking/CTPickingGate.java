package de.metas.connecttransport.picking;

import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTShipperGateway;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_Packageable_V;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.IOrderBL;
import de.metas.order.OrderId;
import de.metas.picking.api.PickingGate;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.dao.impl.TypedSqlQueryFilter;
import org.adempiere.exceptions.AdempiereException;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Picking gate of Connect-Transport: a schedule of a Connect-Transport shipper is offered for picking, and a picking job for it can start, only when
 * its current delivery planning (the newest active one)
 * <ul>
 *     <li>got Connect-Transport's tour assignment ({@code CT_AssignedReceivedAt}) after its run's final send ({@code M_Tour_Instance.CT_FinalSentAt}
 *     of the tour's run) and is finally sent, or</li>
 *     <li>was released for picking by hand ({@code CT_PickingReleasedAt}),</li>
 * </ul>
 * and Connect-Transport did not report its stop delivered. Schedules of other shippers pass.
 * <p>
 * The rule is one SQL condition, used for the lists (on {@code M_Packageable_V}) and for the job start (on {@code M_ShipmentSchedule}).
 */
@Component
public class CTPickingGate implements PickingGate
{
	public static final AdMessageKey MSG_OrderNotReleasedForPicking = AdMessageKey.of("de.metas.connecttransport.OrderNotReleasedForPicking");

	/** {@code %s}: the SQL expression of the shipment schedule ID; parameters: the Connect-Transport shipper gateway, the delivered status */
	private static final String SQL_RELEASED_FOR_PICKING = "NOT EXISTS (SELECT 1 FROM M_ShipmentSchedule ct_ss"
			+ " JOIN M_Shipper ct_sh ON ct_sh.M_Shipper_ID = ct_ss.M_Shipper_ID AND ct_sh.ShipperGateway = ?"
			+ " WHERE ct_ss.M_ShipmentSchedule_ID = %s"
			+ " AND NOT EXISTS (SELECT 1 FROM M_Delivery_Planning ct_p"
			// the current planning: the newest active one
			+ " WHERE ct_p.M_Delivery_Planning_ID = (SELECT MAX(ct_cp.M_Delivery_Planning_ID) FROM M_Delivery_Planning ct_cp"
			+ " WHERE ct_cp.M_ShipmentSchedule_ID = ct_ss.M_ShipmentSchedule_ID AND ct_cp.IsActive = 'Y')"
			+ " AND ct_p.CT_Status IS DISTINCT FROM ?"
			+ " AND (ct_p.CT_PickingReleasedAt IS NOT NULL"
			+ " OR (ct_p.IsCT_FinalSent = 'Y' AND EXISTS (SELECT 1 FROM CT_Tour ct_t"
			+ " JOIN M_Tour_Instance ct_ti ON ct_ti.M_Tour_Instance_ID = ct_t.M_Tour_Instance_ID"
			+ " WHERE ct_t.CT_Tour_ID = ct_p.CT_Tour_ID AND ct_ti.CT_FinalSentAt < ct_p.CT_AssignedReceivedAt)))))";

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IOrderBL orderBL = Services.get(IOrderBL.class);

	@Override
	@NonNull
	public IQueryFilter<I_M_Packageable_V> createReleasedFilter()
	{
		return releasedForPicking(I_M_Packageable_V.Table_Name + "." + I_M_Packageable_V.COLUMNNAME_M_ShipmentSchedule_ID, false);
	}

	/**
	 * @throws AdempiereException naming the order of the first schedule (by order) that is not released
	 */
	@Override
	public void assertReleasedForPicking(@NonNull final Set<ShipmentScheduleId> shipmentScheduleIds)
	{
		if (shipmentScheduleIds.isEmpty())
		{
			return;
		}

		final I_M_ShipmentSchedule notReleased = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleIds)
				.filter(releasedForPicking(I_M_ShipmentSchedule.Table_Name + "." + I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, true))
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.first(I_M_ShipmentSchedule.class);
		if (notReleased == null)
		{
			return;
		}

		final OrderId orderId = OrderId.ofRepoIdOrNull(notReleased.getC_Order_ID());
		final String orderDocumentNo = orderId != null ? orderBL.getDocumentNoById(orderId) : String.valueOf(notReleased.getM_ShipmentSchedule_ID());
		throw new AdempiereException(MSG_OrderNotReleasedForPicking, orderDocumentNo).markAsUserValidationError();
	}

	private static <T> IQueryFilter<T> releasedForPicking(@NonNull final String shipmentScheduleIdSql, final boolean isNegated)
	{
		final String sql = String.format(SQL_RELEASED_FOR_PICKING, shipmentScheduleIdSql);
		return TypedSqlQueryFilter.of(
				isNegated ? "NOT (" + sql + ")" : sql,
				new Object[] { CTShipperGateway.ID.toJson(), CTPlanningStatus.DELIVERED.getCode() });
	}
}
