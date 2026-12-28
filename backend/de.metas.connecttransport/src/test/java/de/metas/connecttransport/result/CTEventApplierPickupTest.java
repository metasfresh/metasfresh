package de.metas.connecttransport.result;

import com.google.common.collect.ImmutableList;
import de.metas.attachments.AttachmentEntryService;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTDirection;
import de.metas.connecttransport.send.CTDueSend;
import de.metas.connecttransport.send.CTItemRef;
import de.metas.connecttransport.send.CTMasterDataLoader;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTPickupSelector;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTStop;
import de.metas.connecttransport.send.CTStopItem;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.inout.ShipmentScheduleId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_AD_Issue;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The results of spec 1.9 for a return pickup stop ({@code -P-} key): only the customer-side ({@code A_}) row counts; a finished pickup is picked up, a
 * cancelled one is open again for a later delivery to its address.
 */
public class CTEventApplierPickupTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final int LOCATION = 1000108;
	private static final String KEY = "20261201-N-" + LOCATION + "-P-0-12345";
	private static final long T_EVENT = 1796155960000L;

	private CTRunLock runLock;
	private CTNotifier notifier;
	private ReturnPickupRepository returnPickupRepository;
	private CTEventApplierImpl applier;
	private I_C_BPartner customer;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100);
		final CTDeliveryPlanningRepository planningRepository = new CTDeliveryPlanningRepository();
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), planningRepository));
		notifier = Mockito.mock(CTNotifier.class);
		returnPickupRepository = Mockito.spy(new ReturnPickupRepository());
		final AttachmentEntryService attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		final CTPodAttachments podAttachments = new CTPodAttachments(attachmentService);
		applier = new CTEventApplierImpl(
				planningRepository,
				new CTReEntryService(runLock, planningRepository, new CTRunTours(planningRepository, new CTTourRepository())),
				runLock,
				notifier,
				new CTTourRepository(),
				new CTTourInstanceRepository(),
				new CTPendingResultRepository(),
				podAttachments,
				new CTIssueReporter(),
				new CTShipmentAttachmentService(attachmentService, podAttachments, planningRepository, runLock, new CTIssueReporter()),
				new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()),
				new CTSendRepository(),
				returnPickupRepository);

		customer = newInstance(I_C_BPartner.class);
		customer.setValue("10008");
		customer.setName("Beispiel Kunde Acht GmbH");
		saveRecord(customer);
	}

	@AfterEach
	public void resetTime()
	{
		SystemTime.resetTimeSource();
	}

	@Test
	public void orderFinished_customerSide_pickedUp()
	{
		final I_M_ReturnPickup pickup = sentPickup();

		applier.apply(event("order_finished", "A", "100", T_EVENT));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.PICKED_UP.getCode());
		assertThat(pickup.getCT_ResultCode()).isEqualTo(100);
		assertThat(pickup.getCT_ResultAt()).isEqualTo(new Timestamp(T_EVENT));
		assertThat(pickup.getCT_LastEventAt()).isEqualTo(new Timestamp(T_EVENT));
		assertThat(pickup.getCT_StopKey()).as("a picked-up pickup keeps its key").isEqualTo(KEY);
		assertThat(issues()).isZero();

		// the same file again (a retry of the poller): nothing changes, not even saved again, no issue
		final Timestamp updatedBefore = pickup.getUpdated();
		SystemTime.setFixedTimeSource(SystemTime.asZonedDateTime().plusMinutes(5));
		applier.apply(event("order_finished", "A", "100", T_EVENT));
		refresh(pickup);
		assertThat(pickup.getCT_ResultCode()).isEqualTo(100);
		assertThat(pickup.getUpdated()).as("not saved again").isEqualTo(updatedBefore);
		assertThat(issues()).isZero();

		// a newer finish of the same stop: its code counts
		applier.apply(event("order_finished", "A", "120", T_EVENT + 1000));
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.PICKED_UP.getCode());
		assertThat(pickup.getCT_ResultCode()).isEqualTo(120);
		assertThat(pickup.getCT_LastEventAt()).isEqualTo(new Timestamp(T_EVENT + 1000));
		assertThat(issues()).isZero();

		// a cancel of the stop after it was picked up is odd: reported, not applied
		applier.apply(event("order_cancelled", "A", "1110", T_EVENT + 2000));
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.PICKED_UP.getCode());
		assertThat(pickup.getCT_ResultCode()).isEqualTo(120);
		assertThat(issues()).isEqualTo(1);
		Mockito.verifyZeroInteractions(notifier);
	}

	/** the depot side of a pickup stop is the delivery of the goods at the depot: not the result of the pickup */
	@Test
	public void depotSideRows_ignored()
	{
		final I_M_ReturnPickup pickup = sentPickup();

		applier.apply(event("order_finished", "Z", "202", T_EVENT));
		applier.apply(event("order_cancelled", "Z", "1210", T_EVENT + 1));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_ResultCode()).isZero();
		assertThat(issues()).isZero();
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void orderCancelled_backToOpen_codeKept_notified()
	{
		final I_M_ReturnPickup pickup = sentPickup();
		pickup.setIsCT_FinalSent(true);
		saveRecord(pickup);

		applier.apply(event("order_cancelled", "A", "1110", T_EVENT));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(pickup.getCT_ResultCode()).as("the code is kept").isEqualTo(1110);
		assertThat(pickup.getCT_LastEventAt()).isEqualTo(new Timestamp(T_EVENT));
		assertThat(TimeUtil.asLocalDate(pickup.getCT_ReEntryFromRunDate())).isEqualTo(RUN_DATE);
		assertThat(pickup.getCT_StopKey()).isNull();
		assertThat(pickup.getCT_RunDate()).isNull();
		assertThat(pickup.getCT_DeliveryDate()).isNull();
		assertThat(pickup.getCT_TourType()).isNull();
		assertThat(pickup.getCT_Send_ID()).isLessThanOrEqualTo(0);
		assertThat(pickup.isCT_FinalSent()).isFalse();

		@SuppressWarnings("unchecked") final ArgumentCaptor<Collection<String>> notice = ArgumentCaptor.forClass(Collection.class);
		Mockito.verify(notifier).notifyNotDelivered(notice.capture());
		assertThat(notice.getValue()).containsExactly("Rückholung R" + pickup.getM_ReturnPickup_ID() + " (10008): 1110 Abbruch (roter Stopp): Geopunkt falsch");
		assertThat(issues()).isZero();

		// the same file again: nothing more, no issue
		applier.apply(event("order_cancelled", "A", "1110", T_EVENT));
		Mockito.verify(notifier, Mockito.times(1)).notifyNotDelivered(ArgumentMatchers.any());
		assertThat(issues()).isZero();
	}

	@Test
	public void orderCancelled_notSentAgainInSameRun()
	{
		final I_M_ReturnPickup pickup = sentPickup();
		applier.apply(event("order_cancelled", "A", "1110", T_EVENT));

		final CTPickupSelector selector = new CTPickupSelector(returnPickupRepository, CTMasterDataLoader.newInstanceForUnitTesting());
		final I_M_Warehouse depot = newInstance(I_M_Warehouse.class);
		depot.setCarrierPlaceId("0-12345");
		saveRecord(depot);
		assertThat(selector.select(due(RUN_DATE), ImmutableList.of(deliveryStop(RUN_DATE, depot)))).as("not with a send of the run it left").isEmpty();
		assertThat(selector.select(due(RUN_DATE.plusDays(1)), ImmutableList.of(deliveryStop(RUN_DATE.plusDays(1), depot))))
				.extracting(line -> line.getItemRef().getReturnPickupIdNotNull().getRepoId())
				.containsExactly(pickup.getM_ReturnPickup_ID());
	}

	/** a cancelled tour: the sent pickup of the stop is open again, the one CT reported picked up before stays picked up */
	@Test
	public void tourCancelled_reopensSent_sparesPickedUp()
	{
		final I_M_ReturnPickup sent = sentPickup();
		final I_M_ReturnPickup pickedUp = sentPickup();
		pickedUp.setReturnPickupStatus(ReturnPickupStatus.PICKED_UP.getCode());
		pickedUp.setCT_ResultCode(100);
		saveRecord(pickedUp);

		applier.apply(event("tour_cancelled", "A", "1098", T_EVENT));

		refresh(sent);
		assertThat(sent.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(sent.getCT_ResultCode()).isEqualTo(1098);
		refresh(pickedUp);
		assertThat(pickedUp.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.PICKED_UP.getCode());
		assertThat(pickedUp.getCT_ResultCode()).isEqualTo(100);
		assertThat(issues()).isZero();
	}

	@Test
	public void olderEventIgnored()
	{
		final I_M_ReturnPickup pickup = sentPickup();
		pickup.setCT_LastEventAt(new Timestamp(T_EVENT + 1000));
		saveRecord(pickup);

		applier.apply(event("order_finished", "A", "100", T_EVENT));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_ResultCode()).isZero();
	}

	@Test
	public void resultOnOpenReceivedCancelled_noChange_issueOnly()
	{
		// a received pickup keeps its key; an open one with a key is the defensive case (a send or a result left it so by error)
		for (final ReturnPickupStatus status : ImmutableList.of(ReturnPickupStatus.OPEN, ReturnPickupStatus.RECEIVED))
		{
			POJOLookupMap.get().getRecords(I_M_ReturnPickup.class).forEach(pickup -> {
				pickup.setIsActive(false);
				saveRecord(pickup);
			});
			final int issuesBefore = issues();
			final I_M_ReturnPickup pickup = sentPickup();
			pickup.setReturnPickupStatus(status.getCode());
			saveRecord(pickup);

			applier.apply(event("order_finished", "A", "100", T_EVENT));
			applier.apply(event("order_cancelled", "A", "1110", T_EVENT + 1));

			refresh(pickup);
			assertThat(pickup.getReturnPickupStatus()).as("status %s", status).isEqualTo(status.getCode());
			assertThat(pickup.getCT_ResultCode()).as("status %s", status).isZero();
			assertThat(issues() - issuesBefore).as("status %s", status).isEqualTo(2);
		}
		Mockito.verifyZeroInteractions(notifier);
	}

	/** a cancelled pickup has no key any more: the result finds no pickup under the key */
	@Test
	public void resultOnCancelledPickup_noPickupUnderTheKey_issue()
	{
		final I_M_ReturnPickup pickup = sentPickup();
		pickup.setReturnPickupStatus(ReturnPickupStatus.CANCELLED.getCode());
		pickup.setCT_StopKey(null);
		saveRecord(pickup);

		applier.apply(event("order_finished", "A", "100", T_EVENT));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
		assertThat(issues()).isEqualTo(1);
		assertThat(POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary()).contains("has no return pickup");
	}

	/** a cancel that was not applied before (other time or code, or another address): reported */
	@Test
	public void cancelForKeyWithoutPickup_notAppliedBefore_issue()
	{
		applier.apply(event("order_cancelled", "A", "1110", T_EVENT));
		assertThat(issues()).isEqualTo(1);

		final I_M_ReturnPickup reopenedByOtherEvent = sentPickup();
		applier.apply(event("order_cancelled", "A", "1110", T_EVENT + 5000));
		refresh(reopenedByOtherEvent);
		assertThat(reopenedByOtherEvent.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());

		applier.apply(event("order_cancelled", "A", "1110", T_EVENT + 9000));
		assertThat(issues()).as("same code, other time").isEqualTo(2);
		applier.apply(event("order_cancelled", "A", "1120", T_EVENT + 5000));
		assertThat(issues()).as("same time, other code").isEqualTo(3);

		reopenedByOtherEvent.setC_BPartner_Location_ID(LOCATION + 1);
		saveRecord(reopenedByOtherEvent);
		applier.apply(event("order_cancelled", "A", "1110", T_EVENT + 5000));
		assertThat(issues()).as("same event, the pickup at another address").isEqualTo(4);
	}

	/** without this, every tour file would report an issue per pickup: a pickup has no tour of its own in metasfresh */
	@Test
	public void tourAssignedOrFinishedForPickupKey_noIssueNoChange()
	{
		final I_M_ReturnPickup pickup = sentPickup();

		applier.apply(JsonCTEvent.builder()
				.eventType("tour_assigned").eventTimestamp(T_EVENT).orderKey(KEY).side("A").stopPosition(2).tourRef("2026-12-01-Tour-28")
				.tourStart("").etaArrived("21:02").etaDone("21:04").resultCode("3050").resultText("").pdfFileName("")
				.build());
		applier.apply(JsonCTEvent.builder()
				.eventType("tour_finished").eventTimestamp(T_EVENT + 1).orderKey(KEY).side("A").tourRef("2026-12-01-Tour-28")
				.tourStart("2026-12-01 18:10:00").etaArrived("").etaDone("").resultCode("3099").resultText("").pdfFileName("")
				.build());

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_LastEventAt()).isNull();
		assertThat(issues()).isZero();
	}

	/** as for a delivery key: an issue for the support, no notice for the dispatcher */
	@Test
	public void unknownPickupKey_issueOnly()
	{
		applier.apply(event("order_finished", "A", "100", T_EVENT));

		assertThat(issues()).isEqualTo(1);
		assertThat(POJOLookupMap.get().getRecords(I_AD_Issue.class).get(0).getIssueSummary()).contains(KEY).contains("return pickup");
		Mockito.verifyZeroInteractions(notifier);
	}

	/**
	 * A send of a later-delivering run took the pickup over (it holds only its own run's lock) and committed while the result waited for the row: the
	 * pickup is read again under its row lock and is no longer under the key; the send's state stays.
	 */
	@Test
	public void pickupTakenOverByLaterRunMeanwhile_notOverwritten()
	{
		final I_M_ReturnPickup pickup = sentPickup();
		final String laterKey = "20261202-N-" + LOCATION + "-P-0-12345";
		Mockito.doAnswer(invocation -> {
			final I_M_ReturnPickup stored = returnPickupRepository.getById(ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID()));
			stored.setCT_StopKey(laterKey);
			stored.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
			stored.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(2)));
			saveRecord(stored);
			return invocation.callRealMethod();
		}).when(returnPickupRepository).getByStopKeyForUpdate(ArgumentMatchers.any(), ArgumentMatchers.any());

		applier.apply(event("order_cancelled", "A", "1110", T_EVENT));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_StopKey()).isEqualTo(laterKey);
		assertThat(TimeUtil.asLocalDate(pickup.getCT_RunDate())).isEqualTo(RUN_DATE.plusDays(1));
		assertThat(pickup.getCT_ResultCode()).isZero();
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void appliesUnderRunLock()
	{
		final I_M_Tour runTour = newInstance(I_M_Tour.class);
		runTour.setName("Nachttour");
		saveRecord(runTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		final I_M_Tour_Instance tourInstance = new CTTourInstanceRepository().getOrCreateByRun(CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1)));
		final I_M_ReturnPickup pickup = sentPickup();
		Mockito.doAnswer(invocation -> {
			// the pickup is not written before the lock of its run is held
			assertThat(load(pickup.getM_ReturnPickup_ID(), I_M_ReturnPickup.class).getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any());

		applier.apply(event("order_finished", "A", "100", T_EVENT));

		Mockito.verify(runLock).lockById(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()));
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.PICKED_UP.getCode());
	}

	// ------------------------------------------------------------------ helpers

	private I_M_ReturnPickup sentPickup()
	{
		final I_M_Product product = newInstance(I_M_Product.class);
		product.setValue("90000008");
		product.setName("Reifen");
		saveRecord(product);
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setC_BPartner_ID(customer.getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(LOCATION);
		pickup.setM_Product_ID(product.getM_Product_ID());
		pickup.setQty(BigDecimal.ONE);
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		pickup.setCT_StopKey(KEY);
		pickup.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
		pickup.setCT_TourType(CTTourType.NIGHT.getCode());
		pickup.setCT_Send_ID(4711);
		saveRecord(pickup);
		return pickup;
	}

	private static JsonCTEvent event(final String type, final String side, final String code, final long timestamp)
	{
		return JsonCTEvent.builder()
				.eventType(type)
				.eventTimestamp(timestamp)
				.orderKey(KEY)
				.side(side)
				.resultCode(code)
				.resultText("")
				.pdfFileName("")
				.build();
	}

	private static CTDueSend due(final LocalDate runDate)
	{
		return CTDueSend.builder().runDate(runDate).deliveryDate(runDate.plusDays(1)).tourType(CTTourType.NIGHT).isFinal(false).slotStart(Instant.EPOCH).build();
	}

	private CTStop deliveryStop(final LocalDate runDate, final I_M_Warehouse depot)
	{
		final BPartnerLocationId locationId = BPartnerLocationId.ofRepoId(customer.getC_BPartner_ID(), LOCATION);
		return new CTStop(
				CTStopKey.of(runDate, CTTourType.NIGHT, locationId, CTDirection.DELIVERY, depot.getCarrierPlaceId()),
				runDate, runDate.plusDays(1), CTTourType.NIGHT, CTDirection.DELIVERY, locationId, WarehouseId.ofRepoId(depot.getM_Warehouse_ID()),
				ImmutableList.of(new CTStopItem(CTItemRef.ofSchedule(ShipmentScheduleId.ofRepoId(1)), null, "ORD-1", "ORD-1", "P", "Product", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)),
				BigDecimal.ONE, BigDecimal.ONE);
	}

	private static int issues()
	{
		return POJOLookupMap.get().getRecords(I_AD_Issue.class).size();
	}
}
