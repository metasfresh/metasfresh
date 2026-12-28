package de.metas.frontend_testing.masterdata.ct_tour;

import com.google.common.collect.ImmutableList;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.order.OrderId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.MTable;
import org.compiere.model.PO;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Creates a Connect-Transport tour with its stops: the state the carrier's {@code tour_assigned} feedback leaves after a send.
 * <p>
 * The stops are the delivery plannings that metasfresh created for the given sales orders (async, after their completion). They get the tour, their
 * position on it, a stop key and the status "planned", as {@code CTEventApplierImpl} sets them. The tour is on its own tour instance of today.
 * Uses a generic PO for {@code CT_Tour}, since {@code de.metas.frontend-testing} does not depend on {@code de.metas.connecttransport}.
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

	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);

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
		final Instant deadline = Instant.now().plus(PLANNING_POLL_TIMEOUT);
		while (true)
		{
			final List<I_M_Delivery_Planning> plannings = queryBL.createQueryBuilder(I_M_Delivery_Planning.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_C_Order_ID, orderId)
					.orderBy(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
					.create()
					.list();
			if (!plannings.isEmpty())
			{
				return plannings;
			}
			if (Instant.now().isAfter(deadline))
			{
				throw new AdempiereException("No delivery planning was created for order " + orderId + " within " + PLANNING_POLL_TIMEOUT
						+ "; does its shipper create delivery plannings?");
			}
			sleep();
		}
	}

	private JsonCTTourResponse createTour(@NonNull final List<I_M_Delivery_Planning> stops)
	{
		final String uniqueSuffix = Instant.now().toString().replace(":", "").replace("-", "");
		final LocalDate today = LocalDate.now();

		final I_M_Tour tour = InterfaceWrapperHelper.newInstance(I_M_Tour.class);
		tour.setAD_Org_ID(MasterdataContext.ORG_ID.getRepoId());
		tour.setName("CT_" + identifier.getAsString() + "_" + uniqueSuffix);
		InterfaceWrapperHelper.saveRecord(tour);

		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.newInstance(I_M_Tour_Instance.class);
		tourInstance.setAD_Org_ID(MasterdataContext.ORG_ID.getRepoId());
		tourInstance.setM_Tour_ID(tour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(today));
		InterfaceWrapperHelper.saveRecord(tourInstance);

		final String tourRef = identifier.getAsString() + "_" + uniqueSuffix;
		final PO ctTour = MTable.get(Env.getCtx(), "CT_Tour").getPO(0, ITrx.TRXNAME_ThreadInherited);
		ctTour.set_ValueOfColumn("AD_Org_ID", MasterdataContext.ORG_ID.getRepoId());
		ctTour.set_ValueOfColumn("M_Tour_Instance_ID", tourInstance.getM_Tour_Instance_ID());
		ctTour.set_ValueOfColumn("TourRef", tourRef);
		ctTour.set_ValueOfColumn("TourStart", Timestamp.from(Instant.now()));
		ctTour.saveEx();
		final int ctTourId = ctTour.get_ID();

		final Timestamp assignedAt = Timestamp.from(Instant.now());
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
			stop.setCT_AssignedReceivedAt(assignedAt);
			InterfaceWrapperHelper.saveRecord(stop);
			planningIds.add(stop.getM_Delivery_Planning_ID());
		}

		return JsonCTTourResponse.builder()
				.ctTourId(ctTourId)
				.tourRef(tourRef)
				.deliveryPlanningIds(planningIds.build())
				.build();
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
