package de.metas.frontend_testing.masterdata.ct_tour;

import com.google.common.collect.ImmutableList;
import de.metas.common.util.time.SystemTime;
import de.metas.deliveryplanning.DeliveryPlanningRepository;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.order.IOrderDAO;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.tourplanning.api.ITourDAO;
import de.metas.tourplanning.api.ITourInstanceDAO;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.MTable;
import org.compiere.model.PO;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;

/**
 * Creates a Connect-Transport tour with its stops, for a test of the tour window.
 * <p>
 * The stops are the delivery plannings metasfresh created for the given sales orders (async, after their completion). The command sets on each of them
 * the tour, its position on the tour, a stop key of the send's format and the status "planned"; it sets no ETAs and no event time. The tour
 * ({@code CT_Tour}: tour reference, start) is on its own tour instance of today.
 * On request, a waiting result ({@code CT_PendingResult}) of the first stop is created too.
 * Uses a generic PO for {@code CT_Tour} and {@code CT_PendingResult}, since {@code de.metas.frontend-testing} does not depend on {@code de.metas.connecttransport}.
 */
@Builder
public class CreateCTTourCommand
{
	private static final Duration PLANNING_POLL_TIMEOUT = Duration.ofSeconds(120);
	private static final Duration PLANNING_POLL_SLEEP = Duration.ofMillis(1000);
	/** {@code M_Delivery_Planning.CT_Status} "planned" */
	private static final String CT_STATUS_PLANNED = "P";
	/** the carrier place id of the depot, the last part of a stop key */
	private static final String CARRIER_PLACE_ID = "0-E2E";

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IOrderDAO orderDAO = Services.get(IOrderDAO.class);
	@NonNull private final ITourDAO tourDAO = Services.get(ITourDAO.class);
	@NonNull private final ITourInstanceDAO tourInstanceDAO = Services.get(ITourInstanceDAO.class);
	@NonNull private final DeliveryPlanningRepository deliveryPlanningRepository = SpringContextHolder.instance.getBean(DeliveryPlanningRepository.class);

	@NonNull private final MasterdataContext context;
	@NonNull private final JsonCTTourRequest request;
	@NonNull private final Identifier identifier;

	public JsonCTTourResponse execute()
	{
		// Wait OUTSIDE of a transaction: the plannings are created by an async workpackage after the order completion
		final ImmutableList.Builder<I_M_Delivery_Planning> stops = ImmutableList.builder();
		for (final Identifier salesOrder : request.getSalesOrders())
		{
			stops.addAll(awaitPlannings(context.getId(salesOrder, OrderId.class)));
		}
		return trxManager.callInThreadInheritedTrx(() -> createTour(stops.build()));
	}

	private List<I_M_Delivery_Planning> awaitPlannings(@NonNull final OrderId orderId)
	{
		final ImmutableList<OrderLineId> orderLineIds = orderDAO.retrieveOrderLines(orderId)
				.stream()
				.map(orderLine -> OrderLineId.ofRepoId(orderLine.getC_OrderLine_ID()))
				.collect(ImmutableList.toImmutableList());
		if (orderLineIds.isEmpty())
		{
			throw new AdempiereException("No order lines found for order " + orderId);
		}

		final Instant deadline = SystemTime.asInstant().plus(PLANNING_POLL_TIMEOUT);
		while (true)
		{
			final List<I_M_Delivery_Planning> plannings = orderLineIds.stream()
					.flatMap(deliveryPlanningRepository::retrieveForOrderLine)
					.filter(I_M_Delivery_Planning::isActive)
					.sorted(Comparator.comparing(I_M_Delivery_Planning::getM_Delivery_Planning_ID))
					.collect(ImmutableList.toImmutableList());
			if (!plannings.isEmpty())
			{
				return plannings;
			}
			if (SystemTime.asInstant().isAfter(deadline))
			{
				throw new AdempiereException("No delivery planning was created for order " + orderId + " within " + PLANNING_POLL_TIMEOUT
						+ "; does its shipper create delivery plannings?");
			}
			sleep();
		}
	}

	private JsonCTTourResponse createTour(@NonNull final List<I_M_Delivery_Planning> stops)
	{
		final LocalDate today = SystemTime.asLocalDate();

		final TourId tourId = tourDAO.createTour(identifier.toUniqueString(), MasterdataContext.ORG_ID);
		final TourInstanceId tourInstanceId = tourInstanceDAO.createTourInstance(tourId, today, MasterdataContext.ORG_ID);

		final String tourRef = identifier.toUniqueString();
		final PO ctTour = MTable.get(Env.getCtx(), "CT_Tour").getPO(0, ITrx.TRXNAME_ThreadInherited);
		ctTour.set_ValueOfColumn("AD_Org_ID", MasterdataContext.ORG_ID.getRepoId());
		ctTour.set_ValueOfColumn("M_Tour_Instance_ID", tourInstanceId.getRepoId());
		ctTour.set_ValueOfColumn("TourRef", tourRef);
		ctTour.set_ValueOfColumn("TourStart", SystemTime.asTimestamp());
		ctTour.saveEx();
		final int ctTourId = ctTour.get_ID();

		final Instant assignedAt = SystemTime.asInstant();
		final String runDate = today.format(DateTimeFormatter.BASIC_ISO_DATE);
		final ImmutableList.Builder<Integer> planningIds = ImmutableList.builder();
		int seqNo = 0;
		for (final I_M_Delivery_Planning stop : stops)
		{
			seqNo++;
			stop.setCT_Tour_ID(ctTourId);
			stop.setCT_StopSeqNo(seqNo);
			// the key format of the send (CTStopKey.of): run date, tour type, delivery address, direction, carrier place
			stop.setCT_StopKey(runDate + "-N-" + stop.getC_BPartner_Location_ID() + "-D-" + CARRIER_PLACE_ID);
			stop.setCT_Status(CT_STATUS_PLANNED);
			stop.setCT_AssignedReceivedAt(TimeUtil.asTimestamp(assignedAt));
			InterfaceWrapperHelper.saveRecord(stop);
			planningIds.add(stop.getM_Delivery_Planning_ID());
		}

		final Integer pendingResultId = request.isWithPendingResult() ? createPendingResult(stops.get(0).getCT_StopKey()) : null;

		return JsonCTTourResponse.builder()
				.ctTourId(ctTourId)
				.tourRef(tourRef)
				.deliveryPlanningIds(planningIds.build())
				.pendingResultId(pendingResultId)
				.build();
	}

	/** A finished result of the stop that waits for its PDF: not processed, no payload (the column is optional). Generic PO, as {@code CT_Tour}. */
	private static int createPendingResult(@NonNull final String stopKey)
	{
		final PO pendingResult = MTable.get(Env.getCtx(), "CT_PendingResult").getPO(0, ITrx.TRXNAME_ThreadInherited);
		pendingResult.set_ValueOfColumn("AD_Org_ID", MasterdataContext.ORG_ID.getRepoId());
		pendingResult.set_ValueOfColumn("CT_StopKey", stopKey);
		pendingResult.set_ValueOfColumn("EventTimestamp", SystemTime.asTimestamp());
		pendingResult.set_ValueOfColumn("ReceivedAt", SystemTime.asTimestamp());
		pendingResult.set_ValueOfColumn("Processed", false);
		pendingResult.saveEx();
		return pendingResult.get_ID();
	}

	private static void sleep()
	{
		try
		{
			Thread.sleep(PLANNING_POLL_SLEEP.toMillis());
		}
		catch (final InterruptedException e)
		{
			Thread.currentThread().interrupt();
			throw new AdempiereException("Interrupted while waiting for the delivery plannings", e);
		}
	}
}
