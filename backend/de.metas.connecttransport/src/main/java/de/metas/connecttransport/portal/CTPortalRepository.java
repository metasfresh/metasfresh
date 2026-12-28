package de.metas.connecttransport.portal;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.order.OrderId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.impl.UpperCaseQueryFilterModifier;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * What the portal lookup reads: the sales orders of the logged-in client and their outgoing delivery plannings. Read only.
 * <p>
 * Repository Tables: C_Order (read), M_Delivery_Planning (read)
 * Repository Cluster: CTPortalRepository, CTDeliveryPlanningRepository, OrderDAO
 */
@Repository
public class CTPortalRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull
	public List<I_C_Order> getSalesOrdersByDocumentNo(@NonNull final String documentNo)
	{
		return querySalesOrders()
				.addEqualsFilter(I_C_Order.COLUMNNAME_DocumentNo, documentNo)
				.create()
				.list(I_C_Order.class);
	}

	@NonNull
	public List<I_C_Order> getSalesOrdersByPOReference(@NonNull final String poReference)
	{
		return querySalesOrders()
				.addEqualsFilter(I_C_Order.COLUMNNAME_POReference, poReference)
				.create()
				.list(I_C_Order.class);
	}

	@NonNull
	public List<I_C_Order> getSalesOrdersByIds(@NonNull final Collection<OrderId> orderIds)
	{
		if (orderIds.isEmpty())
		{
			return ImmutableList.of();
		}
		return querySalesOrders()
				.addInArrayFilter(I_C_Order.COLUMNNAME_C_Order_ID, orderIds)
				.create()
				.list(I_C_Order.class);
	}

	private IQueryBuilder<I_C_Order> querySalesOrders()
	{
		return queryBL.createQueryBuilder(I_C_Order.class)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient()
				.addEqualsFilter(I_C_Order.COLUMNNAME_IsSOTrx, true)
				.orderBy(I_C_Order.COLUMNNAME_C_Order_ID);
	}

	/** @return the active outgoing plannings of the orders, in the order of their ids */
	@NonNull
	public List<I_M_Delivery_Planning> getOutgoingPlanningsByOrderIds(@NonNull final Collection<OrderId> orderIds)
	{
		if (orderIds.isEmpty())
		{
			return ImmutableList.of();
		}
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient()
				.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_C_Order_ID, orderIds)
				.addNotNull(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	/** @return the active plannings of the stop (key case-insensitive, run date of the key) */
	@NonNull
	public List<I_M_Delivery_Planning> getPlanningsOfStop(@NonNull final LocalDate runDate, @NonNull final String stopKey)
	{
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient()
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.list(I_M_Delivery_Planning.class);
	}

	@NonNull
	public static ImmutableSet<OrderId> getOrderIds(@NonNull final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream()
				.map(planning -> OrderId.ofRepoIdOrNull(planning.getC_Order_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
	}
}
