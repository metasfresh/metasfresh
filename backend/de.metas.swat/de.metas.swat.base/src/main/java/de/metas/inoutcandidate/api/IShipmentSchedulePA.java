package de.metas.inoutcandidate.api;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateRepository;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.shipping.ShipperGatewayId;
import de.metas.shipping.ShipperId;
import de.metas.util.ISingletonService;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_M_InOutLine;
import org.compiere.model.MOrderLine;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Implementers give database access to {@link I_M_ShipmentSchedule} instances (DAO).
 *
 * @author ts
 */
public interface IShipmentSchedulePA extends ISingletonService
{
	/** A user's change or close of a schedule locked by the Connect-Transport final send is refused with this message. */
	AdMessageKey MSG_CT_LOCKED_BY_FINAL_SEND = AdMessageKey.of("de.metas.inoutcandidate.CTLockedByFinalSend");

	I_M_ShipmentSchedule getById(ShipmentScheduleId id);

	<T extends I_M_ShipmentSchedule> T getById(ShipmentScheduleId id, Class<T> modelClass);

	Map<ShipmentScheduleId, I_M_ShipmentSchedule> getByIdsOutOfTrx(Set<ShipmentScheduleId> ids);

	<T extends I_M_ShipmentSchedule> Map<ShipmentScheduleId, T> getByIdsOutOfTrx(Set<ShipmentScheduleId> ids, Class<T> modelClass);

	Map<ShipmentScheduleId, I_M_ShipmentSchedule> getByIds(Set<ShipmentScheduleId> ids);

	<T extends I_M_ShipmentSchedule> Map<ShipmentScheduleId, T> getByIds(Set<ShipmentScheduleId> ids, Class<T> clazz);

	@Nullable
	I_M_ShipmentSchedule getByOrderLineId(OrderLineId orderLineId);

	List<I_M_ShipmentSchedule> getByOrderLineIds(@NonNull Set<OrderLineId> orderLineIds);

	@Nullable
	ShipmentScheduleId getShipmentScheduleIdByOrderLineId(OrderLineId orderLineId);

	boolean existsExportedShipmentScheduleForOrder(@NonNull final OrderId orderId);

	boolean existsSheduledForPickingShipmentScheduleForOrder(@NonNull OrderId orderId);

	/** @return {@code true} if an unprocessed schedule of the order is locked by the Connect-Transport final send ({@code IsCT_Locked}) */
	boolean existsCTLockedShipmentScheduleForOrder(@NonNull OrderId orderId);

	/**
	 * @param invoiceCandidates the query is copied, not modified; only its sales candidates are considered
	 * @return the order lines of those candidates whose shipment schedule is locked by the Connect-Transport final send and still open
	 * for delivery (not processed, not closed); one query
	 */
	ImmutableSet<OrderLineId> retrieveOrderLineIdsWithCTLockedOpenSchedule(@NonNull IQueryBuilder<I_C_Invoice_Candidate> invoiceCandidates);

	/**
	 * Like {@link #retrieveOrderLineIdsWithCTLockedOpenSchedule(IQueryBuilder)}, for the given candidates.
	 */
	ImmutableSet<OrderLineId> retrieveOrderLineIdsWithCTLockedOpenSchedule(@NonNull Set<InvoiceCandidateId> invoiceCandidateIds);

	/**
	 * For a user process that changes or closes all schedules of a selection: refuses the whole selection with
	 * {@link #MSG_CT_LOCKED_BY_FINAL_SEND} if it contains a schedule locked by the Connect-Transport final send.
	 *
	 * @param selection the selection's query; it is copied, not modified
	 */
	void assertNoneCTLocked(@NonNull IQueryBuilder<I_M_ShipmentSchedule> selection);

	/** @return the order's active schedules (processed or not), ordered by {@code M_ShipmentSchedule_ID} */
	List<I_M_ShipmentSchedule> retrieveActiveByOrderId(@NonNull OrderId orderId);

	/**
	 * @return the active, unprocessed, not closed schedules without delivery stop whose shipper is an active shipper with the given
	 * {@code ShipperGateway}, ordered by {@code M_ShipmentSchedule_ID}
	 */
	List<I_M_ShipmentSchedule> retrieveOpenOfShipperGateway(@NonNull ShipperGatewayId shipperGatewayId);

	Set<ShipmentScheduleId> retrieveUnprocessedIdsByOrderId(OrderId orderId);

	Set<ShipmentScheduleId> retrieveUnprocessedIdsByShipperId(@NonNull final ShipperId shipperId);

	/**
	 * @return those of the given records that are referenced by at least one active, unprocessed shipment schedule
	 */
	ImmutableSet<TableRecordReference> retrieveRecordsWithUnprocessedSchedules(@NonNull Collection<TableRecordReference> recordRefs);

	Stream<I_M_ShipmentSchedule> streamUnprocessedByPartnerIdAndAllowConsolidateInOut(BPartnerId bpartnerId, boolean allowConsolidateInOut);

	/**
	 * Retrieves from the DB "invalid" {@link I_M_ShipmentSchedule}s (i.e. those instances that need some updating) together with their {@link I_C_OrderLine}s. The
	 * <code>M_SipmentSchedule_Recompute</code> records that point to those scheds, are marked with the given <code>adPinstanceId</code>.<br>
	 * Task 08727: Note that this "marking/tagging" is done
	 * out-of-trx so that the info is directly available.
	 * <p>
	 * <b>IMPORTANT:</b> even if a shipment schedule is locked (by a <code>T_Lock</code>) record, then that schedule is still retrieved and its <code>M_SipmentSchedule_Recompute</code> record is
	 * marked with the given <code>adPinstanceId</code>.
	 *
	 * @param maxToProcess bounds the underlying tagging to whole products (see {@link IShipmentScheduleInvalidateRepository#markAllToRecomputeOutOfTrx(PInstanceId, QueryLimit)});
	 *                      the number of schedules actually retrieved can therefore exceed {@code maxToProcess} by up to one product's worth of schedules.
	 *                      {@link QueryLimit#NO_LIMIT} keeps the previous unbounded behavior.
	 * @return the {@link I_C_OrderLine}s contained in the {@link OlAndSched} instances are {@link MOrderLine}s.
	 */
	List<OlAndSched> retrieveInvalid(PInstanceId pinstanceId, QueryLimit maxToProcess);

	void setIsDiplayedForProduct(ProductId productId, boolean displayed);

	/**
	 * Mass update DeliveryDate_Override
	 * No invalidation.
	 */
	void updateDeliveryDate_Override(Timestamp deliveryDate, PInstanceId pinstanceId);

	/**
	 * Mass update PreparationDate_Override
	 * Invalidation in case preparationDate is null
	 */
	void updatePreparationDate_Override(Timestamp preparationDate, PInstanceId pinstanceId);

	/**
	 * Create selection based on the userSelectionFilter and ad_Pinstance_ID
	 * <ul>
	 * <li>Method used for processes that are based on user selection
	 * <li>The selection will be created out of transaction
	 * </ul>
	 */
	IQueryBuilder<I_M_ShipmentSchedule> createQueryForShipmentScheduleSelection(Properties ctx, IQueryFilter<I_M_ShipmentSchedule> userSelectionFilter);

	/**
	 * Retrieve all the Shipment Schedules that the given invoice candidate is based on.
	 */
	Set<I_M_ShipmentSchedule> retrieveForInvoiceCandidate(I_C_Invoice_Candidate candidate);

	/**
	 * Retrieve all the SHipment Schedules that the given inout line is based on
	 */
	Set<I_M_ShipmentSchedule> retrieveForInOutLine(I_M_InOutLine inoutLine);

	void deleteAllForReference(TableRecordReference referencedRecord);

	Set<ProductId> getProductIdsByShipmentScheduleIds(Collection<ShipmentScheduleId> shipmentScheduleIds);

	void save(I_M_ShipmentSchedule record);

	ImmutableList<I_M_ShipmentSchedule> getByReferences(ImmutableList<TableRecordReference> recordRefs);

	/**
	 * Locks the given shipment schedules ({@code FOR NO KEY UPDATE}, until the current transaction ends) in ascending
	 * {@code M_ShipmentSchedule_ID} order, and returns them in that order, as they are after the lock was acquired.
	 * <p>
	 * Every writer that updates several shipment schedules in one transaction shall lock them in this order before it updates the first one,
	 * like the recompute pass does in {@link #retrieveInvalid(PInstanceId, QueryLimit)}; writers that lock them in different orders deadlock each other.
	 */
	ImmutableList<I_M_ShipmentSchedule> getByIdsLockedInIdOrder(Set<ShipmentScheduleId> ids);

	ImmutableSet<ShipmentScheduleId> retrieveScheduleIdsByOrderId(OrderId orderId);
}
