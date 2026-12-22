package de.metas.inoutcandidate.api.impl;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Maps;
import com.google.common.collect.Multimaps;
import de.metas.bpartner.BPartnerId;
import de.metas.cache.CacheMgt;
import de.metas.cache.model.CacheInvalidateMultiRequest;
import de.metas.error.IErrorManager;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inout.model.I_M_InOutLine;
import de.metas.inoutcandidate.api.IShipmentScheduleAllocDAO;
import de.metas.inoutcandidate.api.IShipmentScheduleHandlerBL;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.api.OlAndSched;
import de.metas.inoutcandidate.exportaudit.APIExportStatus;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateRepository;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.invoicecandidate.InvoiceCandidateId;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.logging.LogManager;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderAndLineId;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.shipping.ShipperGatewayId;
import de.metas.shipping.ShipperId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.ICompositeQueryFilter;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.ad.dao.QueryLimit;
import org.adempiere.ad.dao.impl.ModelColumnNameValue;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.model.PlainContextAware;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.CreateSelectionResponse;
import org.compiere.model.IQuery;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.MOrderLine;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.loadByRepoIdAwares;
import static org.adempiere.model.InterfaceWrapperHelper.loadByRepoIdAwaresOutOfTrx;

public class ShipmentSchedulePA implements IShipmentSchedulePA
{
	private final static Logger logger = LogManager.getLogger(ShipmentSchedulePA.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IShipmentScheduleHandlerBL shipmentScheduleHandlerBL = Services.get(IShipmentScheduleHandlerBL.class);
	@NonNull private final IErrorManager errorManager = Services.get(IErrorManager.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final IShipmentScheduleAllocDAO shipmentScheduleAllocDAO = Services.get(IShipmentScheduleAllocDAO.class);
	// lazy: ShipmentScheduleInvalidateRepository needs the Spring context on construction, but this service is created while Spring is still starting up
	@Nullable private IShipmentScheduleInvalidateRepository _invalidSchedulesRepo; // null = not yet initialized

	private IShipmentScheduleInvalidateRepository invalidSchedulesRepo()
	{
		if (_invalidSchedulesRepo == null)
		{
			_invalidSchedulesRepo = Services.get(IShipmentScheduleInvalidateRepository.class);
		}
		return _invalidSchedulesRepo;
	}

	/**
	 * When mass cache invalidation, above this threshold we will invalidate ALL shipment schedule records instead of particular IDS
	 */
	private static final int CACHE_INVALIDATE_ALL_THRESHOLD = 200;

	/**
	 * Order by clause used to fetch {@link I_M_ShipmentSchedule}s.
	 * <p>
	 * NOTE: this ordering is VERY important because that's the order in which the available QtyOnHand will be allocated.
	 */
	private static final String ORDER_CLAUSE = "\n ORDER BY " //
 			// If the qty was actively scheduled for picking, the qtyToDeliver should have the highest priority
			// as this qty is fix planned and this should prevent it from decreasing because of other changes
			+ "\n " + I_M_ShipmentSchedule.COLUMNNAME_IsScheduledForPicking + " DESC,"
			//
			// Priority
			+ "\n   COALESCE(" + I_M_ShipmentSchedule.COLUMNNAME_PriorityRule_Override + ", " + I_M_ShipmentSchedule.COLUMNNAME_PriorityRule + ")," //
			//
			// QtyToDeliver_Override:
			// NOTE: (Mark) If we want to force delivering something, that shall get higher priority,
			// so that's why QtyToDeliver_Override is much more important than PreparationDate, DeliveryDate etc
			+ "\n   COALESCE(" + I_M_ShipmentSchedule.COLUMNNAME_QtyToDeliver_Override + ", 0) DESC,"
			//
			// manufacture-to-order - look at scheds for whose order lines actual HUs were created
			+ "\n CASE WHEN EXISTS(SELECT 1"
			+ "\n                  FROM PP_Order ppo"
			+ "\n                       JOIN PP_Order_Qty ppoq ON ppoq.PP_Order_ID=ppo.PP_Order_ID"
			+ "\n                            JOIN M_HU hu ON hu.M_HU_ID=ppoq.M_HU_ID"
			+ "\n                  WHERE ppo.C_OrderLine_ID = M_ShipmentSchedule.C_OrderLine_ID"
			+ "\n                        AND ppoq.IsActive = 'Y'"
			+ "\n                        AND hu.IsActive='Y' AND hu.HUStatus NOT IN ('D'/*Destroyed*/, 'P'/*Planning*/, 'E'/*Shipped*/))"
			+ "\n THEN FALSE ELSE TRUE END," // false comes before true, so we evaluate to false if there is such a PP_Order
			//
			// Reservation 1 - look at scheds for which there is a reservation
			+ "\n CASE WHEN EXISTS(SELECT 1"
			+ "\n                  FROM M_HU_Reservation res"
			+ "\n                            JOIN M_HU hu ON hu.M_HU_ID=res.VHU_ID"
			+ "\n                  WHERE res.C_OrderLineSO_ID = M_ShipmentSchedule.C_OrderLine_ID"
			+ "\n                        AND res.IsActive = 'Y'"
			+ "\n                        AND hu.IsActive='Y' AND hu.HUStatus NOT IN ('D'/*Destroyed*/, 'P'/*Planning*/, 'E'/*Shipped*/))"
			+ "\n THEN FALSE ELSE TRUE END,"
			//
			// Reservation 1b - look at scheds for which there is a Qty reservation (from Material Cockpit V2)
			+ "\n CASE WHEN EXISTS(SELECT 1"
			+ "\n                  FROM M_QtyReservation qres"
			+ "\n                  WHERE qres.C_OrderLine_ID = M_ShipmentSchedule.C_OrderLine_ID"
			+ "\n                        AND qres.IsActive = 'Y'"
			+ "\n                        AND qres.QtyTU > 0)"
			+ "\n THEN FALSE ELSE TRUE END,"
			//
			// Reservation 2 - look at scheds for whose bpartners there are *dedicated* HUs.
			+ "\n CASE WHEN EXISTS(SELECT 1"
			+ "\n                  FROM M_HU hu"
			+ "\n                  WHERE hu.C_BPartner_ID = COALESCE(M_ShipmentSchedule.C_BPartner_Override_ID, M_ShipmentSchedule.C_BPartner_ID)"
			+ "\n                        AND hu.IsActive = 'Y'"
			+ "\n                        AND hu.HUStatus NOT IN ('D'/*Destroyed*/, 'P'/*Planning*/, 'E'/*Shipped*/)) "
			+ "\n THEN FALSE ELSE TRUE END," // false comes before true, so we evaluate to false if there is such an HU
			//
			// Preparation Date
			+ "\n   COALESCE(" + I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override + ", " +
			I_M_ShipmentSchedule.COLUMNNAME_PreparationDate + "),"
			//
			// Delivery Date
			// NOTE: stuff that shall be delivered first shall have a higher prio
			+ "\n   COALESCE(" + I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override + ", " + I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate + ")," // stuff that shall be delivered first shall have
			// a higher prio
			//
			// Date Ordered
			+ "\n   " + I_M_ShipmentSchedule.COLUMNNAME_DateOrdered + ", "
			//
			// Order Line
			+ "\n   " + I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID;

	@Override
	public I_M_ShipmentSchedule getById(@NonNull final ShipmentScheduleId id)
	{
		return getById(id, I_M_ShipmentSchedule.class);
	}

	@Override
	public <T extends I_M_ShipmentSchedule> T getById(@NonNull final ShipmentScheduleId id, @NonNull final Class<T> modelClass)
	{
		final T shipmentSchedule = load(id, modelClass);
		if (shipmentSchedule == null)
		{
			throw new AdempiereException("@NotFound@ @M_ShipmentSchedule_ID@: " + id);
		}
		return shipmentSchedule;
	}

	@Override
	public Map<ShipmentScheduleId, I_M_ShipmentSchedule> getByIdsOutOfTrx(@NonNull final Set<ShipmentScheduleId> ids)
	{
		return getByIdsOutOfTrx(ids, I_M_ShipmentSchedule.class);
	}

	@Override
	public <T extends I_M_ShipmentSchedule> Map<ShipmentScheduleId, T> getByIdsOutOfTrx(@NonNull final Set<ShipmentScheduleId> ids, final Class<T> modelClass)
	{
		final List<T> shipmentSchedules = loadByRepoIdAwaresOutOfTrx(ids, modelClass);
		return Maps.uniqueIndex(shipmentSchedules, ss -> ShipmentScheduleId.ofRepoId(ss.getM_ShipmentSchedule_ID()));
	}

	@Override
	public Map<ShipmentScheduleId, I_M_ShipmentSchedule> getByIds(@NonNull final Set<ShipmentScheduleId> ids)
	{
		if (ids.isEmpty()) {return ImmutableMap.of();}
		final List<I_M_ShipmentSchedule> shipmentSchedules = loadByRepoIdAwares(ids, I_M_ShipmentSchedule.class);
		return Maps.uniqueIndex(shipmentSchedules, ss -> ShipmentScheduleId.ofRepoId(ss.getM_ShipmentSchedule_ID()));
	}

	@Override
	public I_M_ShipmentSchedule getByOrderLineId(@NonNull final OrderLineId orderLineId)
	{
		return getByOrderLineIdsQuery(orderLineId)
				.create()
				.firstOnly(I_M_ShipmentSchedule.class);
	}

	@Override
	public List<I_M_ShipmentSchedule> getByOrderLineIds(@NonNull final Set<OrderLineId> orderLineIds)
	{
		if (orderLineIds.isEmpty()) {return ImmutableList.of();}
		return getByOrderLineIdsQuery(orderLineIds).list();
	}

	@Override
	public ShipmentScheduleId getShipmentScheduleIdByOrderLineId(@NonNull final OrderLineId orderLineId)
	{
		return getByOrderLineIdsQuery(orderLineId)
				.create()
				.firstIdOnly(ShipmentScheduleId::ofRepoIdOrNull);
	}

	@Override
	public boolean existsExportedShipmentScheduleForOrder(@NonNull final OrderId orderId)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_ExportStatus, APIExportStatus.EXPORTED_STATES)
				.anyMatch();
	}

	@Override
	public boolean existsSheduledForPickingShipmentScheduleForOrder(@NonNull final OrderId orderId)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsScheduledForPicking, true)
				.anyMatch();
	}

	@Override
	public boolean existsDeliveryDataLockedUnprocessedScheduleForOrder(@NonNull final OrderId orderId)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryDataLocked, true)
				.anyMatch();
	}

	@Override
	public List<I_M_ShipmentSchedule> retrieveActiveByOrderId(@NonNull final OrderId orderId)
	{
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_Order_ID, orderId)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.list(I_M_ShipmentSchedule.class);
	}

	@Override
	public List<I_M_ShipmentSchedule> retrieveOpenOfShipperGateway(@NonNull final ShipperGatewayId shipperGatewayId)
	{
		final IQuery<I_M_Shipper> gatewayShippersQuery = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_ShipperGateway, shipperGatewayId.toJson())
				.create();

		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsClosed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryStop, false)
				.addInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Shipper_ID, I_M_Shipper.COLUMNNAME_M_Shipper_ID, gatewayShippersQuery)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.list(I_M_ShipmentSchedule.class);
	}

	@Override
	public ImmutableSet<OrderLineId> retrieveOrderLineIdsWithDeliveryDataLockedOpenSchedule(@NonNull final IQueryBuilder<I_C_Invoice_Candidate> invoiceCandidates)
	{
		final IQuery<I_C_Invoice_Candidate> salesCandidates = invoiceCandidates.copy()
				.addEqualsFilter(I_C_Invoice_Candidate.COLUMNNAME_IsSOTrx, true)
				.create();

		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryDataLocked, true)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsClosed, false)
				.addInSubQueryFilter(I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID, I_C_Invoice_Candidate.COLUMNNAME_C_OrderLine_ID, salesCandidates)
				.create()
				.listDistinct(I_M_ShipmentSchedule.COLUMNNAME_C_OrderLine_ID, Integer.class)
				.stream()
				.map(OrderLineId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	@Override
	public ImmutableSet<OrderLineId> retrieveOrderLineIdsWithDeliveryDataLockedOpenSchedule(@NonNull final Set<InvoiceCandidateId> invoiceCandidateIds)
	{
		if (invoiceCandidateIds.isEmpty())
		{
			return ImmutableSet.of();
		}

		return retrieveOrderLineIdsWithDeliveryDataLockedOpenSchedule(queryBL.createQueryBuilder(I_C_Invoice_Candidate.class)
				.addInArrayFilter(I_C_Invoice_Candidate.COLUMNNAME_C_Invoice_Candidate_ID, invoiceCandidateIds));
	}

	@Override
	public void assertNoneDeliveryDataLocked(@NonNull final IQueryBuilder<I_M_ShipmentSchedule> selection)
	{
		final boolean isAnyLocked = selection.copy()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_IsDeliveryDataLocked, true)
				.create()
				.anyMatch();
		if (isAnyLocked)
		{
			throw new AdempiereException(IShipmentScheduleBL.MSG_DeliveryDataLocked);
		}
	}

	private IQueryBuilder<I_M_ShipmentSchedule> getByOrderLineIdsQuery(@NonNull final OrderLineId... orderLineIds)
	{
		return getByOrderLineIdsQuery(ImmutableSet.copyOf(orderLineIds));
	}

	private IQueryBuilder<I_M_ShipmentSchedule> getByOrderLineIdsQuery(@NonNull final Set<OrderLineId> orderLineIds)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_AD_Table_ID, InterfaceWrapperHelper.getTableId(I_C_OrderLine.class))
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_Record_ID, orderLineIds)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID);
	}

	@Override
	public Set<ShipmentScheduleId> retrieveUnprocessedIdsByOrderId(@NonNull final OrderId orderId)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_C_Order_ID, orderId)
				.create()
				.idsAsSet(ShipmentScheduleId::ofRepoId);
	}

	@Override
	public Set<ShipmentScheduleId> retrieveUnprocessedIdsByShipperId(@NonNull final ShipperId shipperId)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_M_Shipper_ID, shipperId)
				.create()
				.idsAsSet(ShipmentScheduleId::ofRepoId);
	}

	@Override
	public ImmutableSet<TableRecordReference> retrieveRecordsWithUnprocessedSchedules(@NonNull final Collection<TableRecordReference> recordRefs)
	{
		final ImmutableListMultimap<AdTableId, TableRecordReference> recordRefsByTableId = Multimaps.index(recordRefs, TableRecordReference::getAdTableId);
		return recordRefsByTableId.keySet()
				.stream()
				.flatMap(adTableId -> streamRecordsWithUnprocessedSchedules(adTableId, recordRefsByTableId.get(adTableId)))
				.collect(ImmutableSet.toImmutableSet());
	}

	private Stream<TableRecordReference> streamRecordsWithUnprocessedSchedules(@NonNull final AdTableId adTableId, @NonNull final Collection<TableRecordReference> recordRefs)
	{
		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_Processed, false)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_AD_Table_ID, adTableId)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_Record_ID, recordRefs.stream().map(TableRecordReference::getRecord_ID).collect(ImmutableSet.toImmutableSet()))
				.create()
				.listDistinct(I_M_ShipmentSchedule.COLUMNNAME_Record_ID, Integer.class)
				.stream()
				.map(recordId -> TableRecordReference.of(adTableId.getRepoId(), recordId));
	}

	/**
	 * Note: The {@link I_C_OrderLine}s contained in the {@link OlAndSched} instances are {@link MOrderLine}s.
	 */
	@Override
	public List<OlAndSched> retrieveInvalid(@NonNull final PInstanceId pinstanceId, @NonNull final QueryLimit maxToProcess)
	{
		// 1.
		// Mark the M_ShipmentSchedule_Recompute records that point to the scheds which we will work with
		// This allows us to distinguish them from records created later

		// task 08727: Tag the recompute records out-of-trx.
		// This is crucial because the invalidation-SQL checks if there exist un-tagged recompute records to avoid creating too many unneeded records.
		// So if the tagging was in-trx, then the invalidation-SQL would still see them as un-tagged and therefore the invalidation would fail.
		invalidSchedulesRepo().markAllToRecomputeOutOfTrx(pinstanceId, maxToProcess);

		// 2.
		// Lock the scheds that are pointed to by our marked M_ShipmentSchedule_Recompute records, in M_ShipmentSchedule_ID order.
		// Below they are loaded and later updated in the order in which they get the QtyOnHand allocated; if the updates took the row locks in that order,
		// this pass could deadlock with another writer of the same scheds, e.g. an order's reactivation that closes them (see IShipmentSchedulePA#getByIdsLockedInIdOrder).
		queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.filter(invalidSchedulesRepo().createInvalidShipmentSchedulesQueryFilter(pinstanceId))
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE) // the PK is never changed by the updates; see ForUpdate#FOR_NO_KEY_UPDATE
				.listIds();

		// 3.
		// Load the scheds that are pointed to by our marked M_ShipmentSchedule_Recompute records
		final List<I_M_ShipmentSchedule> shipmentSchedules = queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.filter(invalidSchedulesRepo().createInvalidShipmentSchedulesQueryFilter(pinstanceId))
				.create()
				.setOrderBy(queryBL.createSqlQueryOrderBy(ORDER_CLAUSE))
				.list();
		if (shipmentSchedules.isEmpty())
		{
			return ImmutableList.of();
		}

		return createOlAndScheds(shipmentSchedules);
	}

	private static OrderAndLineId extractOrderAndLineId(final I_M_ShipmentSchedule shipmentSchedule)
	{
		return OrderAndLineId.ofRepoIdsOrNull(shipmentSchedule.getC_Order_ID(), shipmentSchedule.getC_OrderLine_ID());
	}

	@VisibleForTesting
	List<OlAndSched> createOlAndScheds(final List<I_M_ShipmentSchedule> shipmentSchedules)
	{
		final Set<OrderAndLineId> orderLineIds = shipmentSchedules.stream()
				.map(ShipmentSchedulePA::extractOrderAndLineId)
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());

		final Map<OrderAndLineId, I_C_OrderLine> orderLines = orderDAO.getOrderLinesByIds(orderLineIds);

		final ImmutableSet<OrderId> orderIds = orderLineIds.stream().map(OrderAndLineId::getOrderId).collect(ImmutableSet.toImmutableSet());

		final Map<OrderId, I_C_Order> orderId2record = Maps.uniqueIndex(orderDAO.getByIds(orderIds, I_C_Order.class), order -> OrderId.ofRepoId(order.getC_Order_ID()));

		final List<OlAndSched> result = new ArrayList<>();

		for (final I_M_ShipmentSchedule schedule : shipmentSchedules)
		{
			// A schedule whose AD_Table_ID has no registered handler cannot be recomputed. Skip it (surfaced
			// as an AD_Issue) instead of letting OlAndSched -> getHandlerFor throw and abort the WHOLE batch --
			// one such row (a self-referential test-seed row, or genuine data corruption) would otherwise jam
			// every other schedule in the recompute queue.
			if (shipmentScheduleHandlerBL.getHandlerForOrNull(schedule) == null)
			{
				reportHandlerlessScheduleAndSkip(schedule);
				continue;
			}

			final OrderAndLineId orderLineId = extractOrderAndLineId(schedule);
			final I_C_OrderLine orderLine;
			final I_C_Order order;
			if (orderLineId == null)
			{
				orderLine = null;
				order = null;
			}
			else
			{
				orderLine = orderLines.get(orderLineId);
				order = orderId2record.get(orderLineId.getOrderId());
			}

			final OlAndSched olAndSched = OlAndSched.builder()
					.shipmentSchedule(schedule)
					.orderLineOrNull(orderLine)
					.orderOrNull(order)
					.build();
			result.add(olAndSched);
		}
		return result;
	}

	/**
	 * Report (as an AD_Issue) a shipment schedule whose {@code AD_Table_ID} has no registered
	 * {@link de.metas.inoutcandidate.spi.ShipmentScheduleHandler}, so it stays visible while the recompute
	 * batch continues. Its {@code M_ShipmentSchedule_Recompute} marker is cleared with the rest of the batch
	 * (tagged with this pass's selection) at the end of the pass, so it is not re-swept forever.
	 */
	private void reportHandlerlessScheduleAndSkip(@NonNull final I_M_ShipmentSchedule schedule)
	{
		final AdempiereException issue = new AdempiereException(
				"Skipping M_ShipmentSchedule with no registered ShipmentScheduleHandler for its AD_Table_ID"
						+ " (it cannot be recomputed): " + schedule);
		logger.warn(issue.getLocalizedMessage(), issue);

		// A handler-less schedule cannot be recomputed; since the pass no longer aborts on it, raise the
		// AD_Issue explicitly to keep it visible. Best-effort: creating the issue must never itself break
		// the recompute pass.
		try
		{
			errorManager.createIssue(issue);
		}
		catch (final Exception issueCreationFailed)
		{
			logger.warn("Failed to create AD_Issue for handler-less M_ShipmentSchedule", issueCreationFailed);
		}
	}

	@Override
	public void setIsDiplayedForProduct(@NonNull final ProductId productId, final boolean displayed)
	{
		queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_M_Product_ID, productId)
				.create()
				.updateDirectly()
				.addSetColumnValue(I_M_ShipmentSchedule.COLUMNNAME_IsDisplayed, displayed)
				.execute();
	}

	@Override
	public Stream<I_M_ShipmentSchedule> streamUnprocessedByPartnerIdAndAllowConsolidateInOut(
			@NonNull final BPartnerId bpartnerId,
			final boolean allowConsolidateInOut)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addCoalesceEqualsFilter(bpartnerId, I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Override_ID, I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_ID)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_AllowConsolidateInOut, allowConsolidateInOut)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				//
				.create()
				.setOption(IQuery.OPTION_GuaranteedIteratorRequired, true) // because the Processed flag might change while we iterate
				.setOption(IQuery.OPTION_IteratorBufferSize, 500)
				.iterateAndStream();
	}

	/**
	 * Mass-update a given shipment schedule column.
	 * <p>
	 * If there were any changes and the invalidate parameter is on true, those shipment schedules will be invalidated.
	 *
	 * @param inoutCandidateColumnName {@link I_M_ShipmentSchedule}'s column to update
	 * @param value                    value to set (you can also use {@link ModelColumnNameValue})
	 * @param updateOnlyIfNull         if true then it will update only if column value is null (not set)
	 * @param selectionId              ShipmentSchedule selection (AD_PInstance_ID)
	 */
	private <ValueType> void updateColumnForSelection(
			final String inoutCandidateColumnName,
			final ValueType value,
			final boolean updateOnlyIfNull,
			final PInstanceId selectionId,
			final boolean invalidate)
	{
		//
		// Create the selection which we will need to update
		final IQueryBuilder<I_M_ShipmentSchedule> selectionQueryBuilder = queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.setOnlySelection(selectionId)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false) // do not touch the processed shipment schedules
				;

		if (updateOnlyIfNull)
		{
			selectionQueryBuilder.addEqualsFilter(inoutCandidateColumnName, null);
		}
		final PInstanceId selectionToUpdateId = selectionQueryBuilder.create().createSelection()
				.map(CreateSelectionResponse::getSelectionId)
				.orElse(null);
		if (selectionToUpdateId == null)
		{
			// nothing to update
			return;
		}

		//
		// Update our new selection
		final int countUpdated = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.setOnlySelection(selectionToUpdateId)
				.create()
				.updateDirectly()
				.addSetColumnValue(inoutCandidateColumnName, value)
				.execute();

		//
		// Cache invalidate
		// We have to do this even if invalidate=false
		cacheInvalidateBySelectionId(selectionToUpdateId, countUpdated);

		//
		// Invalidate the inout candidates which we updated
		if (invalidate)
		{
			invalidSchedulesRepo().invalidateSchedulesForSelection(selectionToUpdateId);
		}
	}

	private void cacheInvalidateBySelectionId(
			@NonNull final PInstanceId selectionId,
			final long estimatedSize)
	{
		final CacheInvalidateMultiRequest request;
		if (estimatedSize < 0)
		{
			// unknown estimated size
			request = CacheInvalidateMultiRequest.allRecordsForTable(I_M_ShipmentSchedule.Table_Name);
		}
		else if (estimatedSize == 0)
		{
			// no records
			// unknown estimated size
			request = null;
		}
		else if (estimatedSize <= CACHE_INVALIDATE_ALL_THRESHOLD)
		{
			// relatively small amount of records
			// => fetch and reset individually
			final ImmutableSet<ShipmentScheduleId> shipmentScheduleIds = queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
					.setOnlySelection(selectionId)
					.create()
					.idsAsSet(ShipmentScheduleId::ofRepoId);
			if (!shipmentScheduleIds.isEmpty())
			{
				request = CacheInvalidateMultiRequest.rootRecords(I_M_ShipmentSchedule.Table_Name, shipmentScheduleIds);
			}
			else
			{
				// no records found => do nothing
				request = null;
			}
		}
		else
		{
			// large amount of records
			// => instead of fetching all IDs better invalidate the whole table
			request = CacheInvalidateMultiRequest.allRecordsForTable(I_M_ShipmentSchedule.Table_Name);
		}

		//
		// Perform the actual cache invalidation
		if (request != null)
		{
			CacheMgt.get().resetLocalNowAndBroadcastOnTrxCommit(ITrx.TRXNAME_ThreadInherited, request);
		}
	}

	@Override
	public void updateDeliveryDate_Override(final Timestamp deliveryDate, final PInstanceId pinstanceId)
	{
		// No need of invalidation after deliveryDate update because it is not used for anything else than preparation date calculation.
		// In case this calculation is needed, the invalidation will be done on preparation date updating
		// see de.metas.inoutcandidate.api.impl.ShipmentSchedulePA.updatePreparationDate_Override(Timestamp, int, String)

		final boolean invalidate = false;

		updateColumnForSelection(
				I_M_ShipmentSchedule.COLUMNNAME_DeliveryDate_Override,               // inoutCandidateColumnName
				deliveryDate,               // value
				false,               // updateOnlyIfNull
				pinstanceId,               // selectionId
				invalidate               // invalidate schedules = false
		);
	}

	@Override
	public void updatePreparationDate_Override(final Timestamp preparationDate, final PInstanceId pinstanceId)
	{
		// in case the preparation date is given, it will only be set. No Invalidation needed
		// in case it is not given (null) an invalidation is needed because it will be calculated based on the delivery date
		final boolean invalidate = preparationDate == null;

		updateColumnForSelection(
				I_M_ShipmentSchedule.COLUMNNAME_PreparationDate_Override,               // inoutCandidateColumnName
				preparationDate,               // value
				false,               // updateOnlyIfNull
				pinstanceId,               // selectionId
				invalidate               // invalidate schedules
		);
	}

	@Override
	public IQueryBuilder<I_M_ShipmentSchedule> createQueryForShipmentScheduleSelection(final Properties ctx, final IQueryFilter<I_M_ShipmentSchedule> userSelectionFilter)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class, ctx, ITrx.TRXNAME_None)
				.filter(userSelectionFilter)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_Processed, false)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient();
	}

	@Override
	public Set<I_M_ShipmentSchedule> retrieveForInvoiceCandidate(@NonNull final I_C_Invoice_Candidate candidate)
	{
		final Set<I_M_ShipmentSchedule> schedules;

		final int tableID = candidate.getAD_Table_ID();

		// invoice candidate references an orderline
		if (tableID == InterfaceWrapperHelper.getTableId(I_C_OrderLine.class))
		{
			Check.errorIf(candidate.getC_OrderLine_ID() <= 0, "C_Invoice_Candidate has AD_Table_ID=>C_OrderLine, but does not reference any C_OrderLine_ID; candidate={}", candidate);
			final OrderLineId orderLineId = OrderLineId.ofRepoId(candidate.getC_OrderLine_ID());
			final I_M_ShipmentSchedule shipmentSchedule = getByOrderLineId(orderLineId);
			schedules = shipmentSchedule != null ? ImmutableSet.of(shipmentSchedule) : ImmutableSet.of();
		}

		// invoice candidate references an inoutline
		else if (tableID == InterfaceWrapperHelper.getTableId(I_M_InOutLine.class))
		{
			final I_M_InOutLine inoutLine = TableRecordReference
					.ofReferenced(candidate)
					.getModel(PlainContextAware.newWithThreadInheritedTrx(), I_M_InOutLine.class);

			schedules = ImmutableSet.copyOf(retrieveForInOutLine(inoutLine));
		}
		else
		{
			schedules = ImmutableSet.of();
		}

		return schedules;
	}

	@Override
	public Set<I_M_ShipmentSchedule> retrieveForInOutLine(@NonNull final org.compiere.model.I_M_InOutLine inoutLine)
	{
		final Map<Integer, I_M_ShipmentSchedule> schedules = new LinkedHashMap<>();

		// add all the shipment schedules from the QtyPicked entries
		final Map<Integer, I_M_ShipmentSchedule> schedulesForInOutLine = shipmentScheduleAllocDAO.retrieveSchedulesForInOutLineQuery(inoutLine)
				.create()
				.mapById(I_M_ShipmentSchedule.class);
		schedules.putAll(schedulesForInOutLine);

		// fallback to the case when the inoutline has an orderline set but has no Qty Picked entries
		// this happens when we create manual Shipments
		final OrderLineId orderLineId = OrderLineId.ofRepoIdOrNull(inoutLine.getC_OrderLine_ID());
		if (orderLineId != null)
		{
			final I_M_ShipmentSchedule schedForOrderLine = getByOrderLineId(orderLineId);
			if (schedForOrderLine != null)
			{
				schedules.put(schedForOrderLine.getM_ShipmentSchedule_ID(), schedForOrderLine);
			}
		}

		return ImmutableSet.copyOf(schedules.values());
	}

	@Override
	public void deleteAllForReference(@Nullable final TableRecordReference referencedRecord)
	{
		if (referencedRecord == null)
		{
			logger.debug("given parameter referencedRecord is null; nothing to delete");
			return;
		}
		final int deletedCount = queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_AD_Table_ID, referencedRecord.getAD_Table_ID())
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_Record_ID, referencedRecord.getRecord_ID())
				.create()
				.delete(); // don't "deleteDirectly". we need model interceptors to fire

		logger.debug("Deleted {} M_ShipmentSchedule records for referencedRecord={}", deletedCount, referencedRecord);
	}

	@Override
	public Set<ProductId> getProductIdsByShipmentScheduleIds(@NonNull final Collection<ShipmentScheduleId> shipmentScheduleIds)
	{
		if (shipmentScheduleIds.isEmpty())
		{
			return ImmutableSet.of();
		}

		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMN_M_ShipmentSchedule_ID, shipmentScheduleIds)
				.create()
				.listDistinct(I_M_ShipmentSchedule.COLUMNNAME_M_Product_ID, Integer.class)
				.stream()
				.map(ProductId::ofRepoId)
				.collect(ImmutableSet.toImmutableSet());
	}

	@Override
	public void save(@NonNull final I_M_ShipmentSchedule record)
	{
		InterfaceWrapperHelper.saveRecord(record);
	}

	@Override
	public ImmutableList<I_M_ShipmentSchedule> getByReferences(@NonNull final ImmutableList<TableRecordReference> recordRefs)
	{
		final IQueryBuilder<I_M_ShipmentSchedule> queryBuilder = queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.setJoinOr()
				.setOption(IQueryBuilder.OPTION_Explode_OR_Joins_To_SQL_Unions, true);

		for (final TableRecordReference recordRef : recordRefs)
		{
			final ICompositeQueryFilter<I_M_ShipmentSchedule> filter = queryBL.createCompositeQueryFilter(I_M_ShipmentSchedule.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_AD_Table_ID, recordRef.getAD_Table_ID())
					.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_Record_ID, recordRef.getRecord_ID());
			queryBuilder.filter(filter);
		}

		return queryBuilder
				.create()
				.listImmutable(I_M_ShipmentSchedule.class);
	}

	@Override
	public ImmutableList<I_M_ShipmentSchedule> getByIdsLockedInIdOrder(@NonNull final Set<ShipmentScheduleId> ids)
	{
		if (ids.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, ids)
				.orderBy(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE) // the PK is never changed by the writers; see ForUpdate#FOR_NO_KEY_UPDATE
				.listImmutable(I_M_ShipmentSchedule.class);
	}

	@Override
	public ImmutableSet<ShipmentScheduleId> retrieveScheduleIdsByOrderId(@NonNull final OrderId orderId)
	{
		return queryBL
				.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMN_C_Order_ID, orderId)
				.create()
				.idsAsSet(ShipmentScheduleId::ofRepoId);
	}

	@Override
	public <T extends I_M_ShipmentSchedule> Map<ShipmentScheduleId, T> getByIds(@NonNull final Set<ShipmentScheduleId> ids, @NonNull final Class<T> clazz)
	{
		if (ids.isEmpty()) {return ImmutableMap.of();}

		return queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)
				.addInArrayFilter(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID, ids)
				.create()
				.mapByRepoIdAware(ShipmentScheduleId::ofRepoId, clazz);
	}
}
