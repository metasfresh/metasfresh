package de.metas.connecttransport.portal;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTSendId;
import com.google.common.collect.ImmutableMap;
import lombok.Value;
import org.adempiere.model.InterfaceWrapperHelper;
import java.util.Map;
import java.util.function.Function;
import de.metas.connecttransport.send.CTSendStatus;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.order.OrderId;
import de.metas.security.permissions.Access;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.impl.UpperCaseQueryFilterModifier;
import org.compiere.model.I_C_Order;
import org.compiere.model.X_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * What the portal lookup reads: the sales orders and their outgoing delivery plannings that the role of the logged-in API user may read
 * ({@link Access#READ}: client, organisations, record access), and the sends the plannings went out in. Read only.
 * <p>
 * Repository Tables: C_Order (read), M_Delivery_Planning (read), CT_Send_Planning (read), CT_Send (read: the run of a send, and sub-query filter)
 * Repository Cluster: CTPortalRepository, CTDeliveryPlanningRepository, DeliveryPlanningRepository, CTSendRepository, CTTourInstanceRepository, OrderDAO
 * (read only and filtered on the role's access, which {@link CTDeliveryPlanningRepository} does not do)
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
				.setRequiredAccess(Access.READ)
				.list(I_C_Order.class);
	}

	/**
	 * @return the sales orders that carry the reference as {@code POReference} (the customer's order reference) or as {@code ExternalId} (the customer's
	 * supplier order reference, from the order candidate's {@code externalHeaderId})
	 */
	@NonNull
	public List<I_C_Order> getSalesOrdersByCustomerReference(@NonNull final String customerReference)
	{
		final IQueryBuilder<I_C_Order> queryBuilder = querySalesOrders();
		queryBuilder.addCompositeQueryFilter()
				.setJoinOr()
				.addEqualsFilter(I_C_Order.COLUMNNAME_POReference, customerReference)
				.addEqualsFilter(I_C_Order.COLUMNNAME_ExternalId, customerReference);
		return queryBuilder.create()
				.setRequiredAccess(Access.READ)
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
				.setRequiredAccess(Access.READ)
				.list(I_C_Order.class);
	}

	private IQueryBuilder<I_C_Order> querySalesOrders()
	{
		return queryBL.createQueryBuilder(I_C_Order.class)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient()
				.addEqualsFilter(I_C_Order.COLUMNNAME_IsSOTrx, true)
				// completed, closed, or reactivated for a correction (in progress); not drafted, voided, reversed
				.addInArrayFilter(I_C_Order.COLUMNNAME_DocStatus, X_C_Order.DOCSTATUS_Completed, X_C_Order.DOCSTATUS_Closed, X_C_Order.DOCSTATUS_InProgress)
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
				.setRequiredAccess(Access.READ)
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
				.setRequiredAccess(Access.READ)
				.list(I_M_Delivery_Planning.class);
	}

	/** @return the stop keys under which the plannings went out in a final send that reached Connect-Transport, per planning (a planning that re-entered has left the key) */
	@NonNull
	public ImmutableSetMultimap<DeliveryPlanningId, SentStop> getFinallySentStops(@NonNull final Collection<DeliveryPlanningId> planningIds)
	{
		if (planningIds.isEmpty())
		{
			return ImmutableSetMultimap.of();
		}
		final List<I_CT_Send_Planning> rows = queryFinallySent()
				.addInArrayFilter(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, planningIds)
				.addNotNull(I_CT_Send_Planning.COLUMNNAME_CT_StopKey)
				.create()
				.list(I_CT_Send_Planning.class);
		final Map<CTSendId, I_CT_Send> sendsById = InterfaceWrapperHelper.loadByRepoIdAwares(
						rows.stream().map(row -> CTSendId.ofRepoId(row.getCT_Send_ID())).collect(ImmutableSet.toImmutableSet()), I_CT_Send.class)
				.stream()
				.collect(ImmutableMap.toImmutableMap(send -> CTSendId.ofRepoId(send.getCT_Send_ID()), Function.identity()));
		return rows.stream()
				.collect(ImmutableSetMultimap.toImmutableSetMultimap(
						row -> DeliveryPlanningId.ofRepoId(row.getM_Delivery_Planning_ID()),
						row -> new SentStop(row.getCT_StopKey().trim(), CTRun.ofSend(sendsById.get(CTSendId.ofRepoId(row.getCT_Send_ID()))).getTourDay())));
	}

	/** a key under which a planning went out in a final send, and the day its tour drives */
	@Value
	public static class SentStop
	{
		@NonNull String stopKey;
		@NonNull LocalDate tourDay;
	}

	/** @return the plannings that went out under the stop key (case-insensitive) in a final send, also those that left the stop since */
	@NonNull
	public ImmutableSet<DeliveryPlanningId> getPlanningIdsFinallySentAs(@NonNull final String stopKey)
	{
		return queryFinallySent()
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_StopKey, stopKey, UpperCaseQueryFilterModifier.instance)
				.create()
				.listDistinct(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, Integer.class)
				.stream()
				.map(DeliveryPlanningId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	private IQueryBuilder<I_CT_Send_Planning> queryFinallySent()
	{
		return queryBL.createQueryBuilder(I_CT_Send_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient()
				.addInSubQueryFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, I_CT_Send.COLUMNNAME_CT_Send_ID,
						queryBL.createQueryBuilder(I_CT_Send.class)
								.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
								.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, CTSendStatus.SENT, CTSendStatus.RESULT_UNKNOWN) // reached Connect-Transport
								.create());
	}

	/** @return the active plannings, in the order of their ids */
	@NonNull
	public List<I_M_Delivery_Planning> getPlanningsByIds(@NonNull final Collection<DeliveryPlanningId> planningIds)
	{
		if (planningIds.isEmpty())
		{
			return ImmutableList.of();
		}
		return queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient()
				.addInArrayFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, planningIds)
				.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.setRequiredAccess(Access.READ)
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
