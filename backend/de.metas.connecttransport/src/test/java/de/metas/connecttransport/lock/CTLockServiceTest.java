package de.metas.connecttransport.lock;

import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.CTRunTourTestHelper;
import com.google.common.collect.ImmutableList;
import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.result.CTResultTestServices;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.deliveryplanning.interceptor.M_Delivery_Planning;
import de.metas.i18n.IMsgBL;
import de.metas.i18n.TranslatableStrings;
import de.metas.i18n.impl.PlainMsgBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.order.OrderId;
import de.metas.shipping.TransportDirection;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import java.util.concurrent.atomic.AtomicReference;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.exceptions.DBDeadLockDetectedException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.TimeZone;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * Back-office release of the Connect-Transport lock, per schedule case: (i) not delivered, (ii) delivered with a partially
 * shipped remainder, (iii) delivered, nothing shipped, (iv) delivered with a draft shipment.
 */
public class CTLockServiceTest
{
	private TimeZone jvmTimeZoneBackup;
	private CommentsRepository commentsRepository;
	private DeliveryPlanningService deliveryPlanningService;
	private CTLockService service;
	private CTRunLock runLock;

	private static final LocalDate MON = LocalDate.of(2026, 12, 7);
	/** a key in the format metasfresh sends, of the night run of {@link #MON} */
	private static final String OWN_KEY = "20261207-N-1000101-D-0-1";
	private static final long T_FINISHED = 1796152215069L;

	private I_C_Order order;
	private I_M_Tour nightTour;
	private I_M_Product product;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// dates go to Timestamp in the time source's zone (TimeUtil.asTimestamp) and back in the JVM zone (Timestamp#toLocalDateTime):
		// pin both to the same zone, as they are in production
		jvmTimeZoneBackup = TimeZone.getDefault();
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));
		SystemTime.setFixedTimeSource(ZonedDateTime.of(2026, 12, 7, 9, 30, 0, 0, ZoneId.of("Europe/Berlin")));
		Services.registerService(IMsgBL.class, new PlainMsgBL()); // renders an AD_Message as "key - param, param, ..."

		commentsRepository = Mockito.mock(CommentsRepository.class);
		deliveryPlanningService = Mockito.mock(DeliveryPlanningService.class);
		// the BEFORE_CHANGE coupling PlannedLoadedQuantity -> PlannedDischargeQuantity
		POJOLookupMap.get().addModelValidator(new M_Delivery_Planning(deliveryPlanningService));
		Mockito.doAnswer(invocation -> {
			final I_M_ShipmentSchedule schedule = invocation.getArgument(0);
			final I_M_Delivery_Planning generated = newInstance(I_M_Delivery_Planning.class);
			generated.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
			generated.setTransportDirection(TransportDirection.Outgoing.getCode());
			generated.setPlannedLoadedQuantity(schedule.getQtyOrdered_Calculated());
			saveRecord(generated);
			return null;
		}).when(deliveryPlanningService).generateOutgoingDeliveryPlanning(any());

		final CTPlanningEnsurer planningEnsurer = new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository());
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		service = new CTLockService(
				planningEnsurer,
				deliveryPlanningService,
				new CTReEntryService(runLock, new CTDeliveryPlanningRepository(), new CTRunTours(new CTDeliveryPlanningRepository(), new CTTourRepository())),
				commentsRepository,
				runLock,
				new CTDeliveryPlanningRepository(),
				CTResultTestServices.newApplier(runLock, new CTDeliveryPlanningRepository(), Mockito.mock(CTNotifier.class)),
				DeadlockRetryPolicy.builder().backoffMillis(0).build());

		final I_C_UOM uom = newInstance(I_C_UOM.class);
		saveRecord(uom);
		product = newInstance(I_M_Product.class);
		product.setC_UOM_ID(uom.getC_UOM_ID());
		saveRecord(product);
		order = newInstance(I_C_Order.class);
		order.setDocumentNo("SO-1");
		saveRecord(order);
	}

	@AfterEach
	public void afterEach()
	{
		SystemTime.resetTimeSource();
		TimeZone.setDefault(jvmTimeZoneBackup);
	}

	// ---------------------------------------------------------------- (i)

	@Test
	public void caseI_notDelivered_resetsPlanning_unlocks_writesExactlyOneComment()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true);
		final I_M_Delivery_Planning planning = newPlanning(schedule, CTPlanningStatus.PLANNED);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "customer called");

		refresh(planning);
		refresh(schedule);
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(planning.getCT_Status()).isEqualTo(CTPlanningStatus.WAITING_FOR_TOUR.getCode());
		assertThat(schedule.isDeliveryDataLocked()).isFalse();

		final ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(text.capture(), any());
		// no logged-in user here: the comment names Connect-Transport; the date and time is translated per language
		assertThat(text.getValue()).isEqualTo(CTLockService.MSG_LockReleasedComment.toAD_Message()
				+ " - Connect-Transport, "
				+ TranslatableStrings.dateAndTime(ZonedDateTime.of(2026, 12, 7, 9, 30, 0, 0, ZoneId.of("Europe/Berlin"))).getDefaultValue()
				+ ", customer called");
	}

	// ---------------------------------------------------------------- a finish that waits for its PDF

	/**
	 * Connect-Transport reported the stop delivered, its PDF has not arrived: the stop is delivered, so the release treats it as case (ii): the waiting
	 * finish is applied, the delivered planning keeps its stop, and only the open remainder is released.
	 */
	@Test
	public void aStopWhoseFinishWaitsForItsPdf_isDelivered_onlyTheRemainderIsReleased()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 2, true);
		final I_M_Delivery_Planning planning = newPlanningWithOwnKey(schedule);
		final I_CT_PendingResult waiting = CTResultTestServices.waitingFinish(OWN_KEY, T_FINISHED);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "remainder");

		refresh(planning);
		assertThat(planning.getCT_StopKey()).as("not re-entered").isEqualTo(OWN_KEY);
		assertThat(planning.getCT_Status()).isEqualTo(CTPlanningStatus.DELIVERED.getCode());
		assertThat(planning.getCT_ResultCode()).isEqualTo(29999);
		refresh(waiting);
		assertThat(waiting.isProcessed()).isTrue();
		final List<I_M_Delivery_Planning> all = plannings(schedule);
		assertThat(all).hasSize(2);
		assertThat(all.get(1).getPlannedLoadedQuantity()).isEqualByComparingTo("2");
		refresh(schedule);
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
	}

	/** A stop whose finish waits for its PDF and that has nothing shipped is refused as any delivered stop with nothing shipped (case (iii)). */
	@Test
	public void aStopWhoseFinishWaitsForItsPdf_nothingShipped_refused()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true);
		final I_M_Delivery_Planning planning = newPlanningWithOwnKey(schedule);
		CTResultTestServices.waitingFinish(OWN_KEY, T_FINISHED);

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "customer called"))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTLockService.MSG_DeliveredCompleteShipmentFirst.toAD_Message());

		refresh(planning);
		assertThat(planning.getCT_StopKey()).as("not re-entered").isEqualTo(OWN_KEY);
		refresh(schedule);
		assertThat(schedule.isDeliveryDataLocked()).isTrue();
		Mockito.verifyZeroInteractions(commentsRepository);
	}

	/** A waiting finish that cannot be read may be a delivered stop: the release is refused, nothing is released, the finish stays open and is reported. */
	@Test
	public void aStopWhoseWaitingFinishCannotBeRead_refused()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true);
		final I_M_Delivery_Planning planning = newPlanningWithOwnKey(schedule);
		final I_CT_PendingResult broken = CTResultTestServices.unreadableWaitingFinish(OWN_KEY, T_FINISHED);

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "customer called"))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("SO-1");

		refresh(planning);
		assertThat(planning.getCT_StopKey()).as("not re-entered").isEqualTo(OWN_KEY);
		assertThat(planning.getCT_Status()).isEqualTo(CTPlanningStatus.PLANNED.getCode());
		refresh(schedule);
		assertThat(schedule.isDeliveryDataLocked()).isTrue();
		refresh(broken);
		assertThat(broken.isProcessed()).isFalse();
		assertThat(CTResultTestServices.issues()).hasSize(1);
		Mockito.verifyZeroInteractions(commentsRepository);
	}

	// ---------------------------------------------------------------- (ii)

	@Test
	public void caseII_deliveredWithShippedPart_newCurrentPlanningForTheRemainder()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 2, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, CTPlanningStatus.DELIVERED);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "remainder");

		// the delivered planning stays untouched
		refresh(delivered);
		assertThat(delivered.getCT_Status()).isEqualTo(CTPlanningStatus.DELIVERED.getCode());
		assertThat(delivered.getCT_StopKey()).isEqualTo("KEY-1");

		final List<I_M_Delivery_Planning> all = plannings(schedule);
		assertThat(all).hasSize(2);
		final I_M_Delivery_Planning current = all.get(1);
		assertThat(current.getM_Delivery_Planning_ID()).isGreaterThan(delivered.getM_Delivery_Planning_ID());
		assertThat(current.getPlannedLoadedQuantity()).isEqualByComparingTo("2");
		assertThat(current.getPlannedDischargeQuantity()).isEqualByComparingTo("2");

		refresh(schedule);
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(anyString(), any());
	}

	/** The remainder of a delivered order leaves the run of the delivered stop: no later send of that run carries it, the next run does. */
	@Test
	public void caseII_remainderLeavesTheRunOfTheDeliveredPlanning()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 2, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, CTPlanningStatus.DELIVERED);
		delivered.setCT_RunDate(TimeUtil.asTimestamp(MON));
		saveRecord(delivered);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "remainder");

		final I_M_Delivery_Planning remainder = plannings(schedule).get(1);
		assertThat(remainder.getM_Delivery_Planning_ID()).isNotEqualTo(delivered.getM_Delivery_Planning_ID());
		assertThat(TimeUtil.asLocalDate(remainder.getCT_ReEntryFromRunDate())).as("the run the order leaves").isEqualTo(MON);
		refresh(delivered);
		assertThat(delivered.getCT_ReEntryFromRunDate()).as("the delivered planning is not touched").isNull();
	}

	// ---------------------------------------------------------------- (iii)

	@Test
	public void caseIII_deliveredNothingShipped_refused_nothingChanged()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, CTPlanningStatus.DELIVERED);

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTLockService.MSG_DeliveredCompleteShipmentFirst.toAD_Message());

		assertNothingChanged(schedule, delivered);
	}

	// ---------------------------------------------------------------- (iv)

	@Test
	public void caseIV_shippedOnCompletedAndDraftShipment_refusedWithDraftMessage_noNewPlanning()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 2, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, CTPlanningStatus.DELIVERED);
		newAlloc(schedule, 2, true); // on a completed shipment
		newAlloc(schedule, 2, false); // on a draft shipment

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTLockService.MSG_DeliveredShipmentInDraft.toAD_Message());

		assertNothingChanged(schedule, delivered);
	}

	@Test
	public void caseIV_isCheckedBeforeIII()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true); // nothing shipped (iii) ...
		newPlanning(schedule, CTPlanningStatus.DELIVERED);
		newAlloc(schedule, 4, false); // ... but a draft shipment (iv)

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.hasMessageContaining(CTLockService.MSG_DeliveredShipmentInDraft.toAD_Message());
	}

	@Test
	public void refusalOfOneSchedule_refusesTheWholeRelease_noCommentAndNoPartialReset()
	{
		final I_M_ShipmentSchedule fine = newSchedule(4, 0, true);
		final I_M_Delivery_Planning finePlanning = newPlanning(fine, CTPlanningStatus.PLANNED);
		final I_M_ShipmentSchedule blocked = newSchedule(4, 0, true);
		newPlanning(blocked, CTPlanningStatus.DELIVERED);

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.isInstanceOf(AdempiereException.class);

		assertNothingChanged(fine, finePlanning);
		Mockito.verifyZeroInteractions(commentsRepository);
	}

	// ---------------------------------------------------------------- others

	@Test
	public void deliveredWithNothingOpen_doesNothingForThatSchedule()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 4, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, CTPlanningStatus.DELIVERED);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x");

		refresh(delivered);
		assertThat(delivered.getCT_Status()).isEqualTo(CTPlanningStatus.DELIVERED.getCode());
		assertThat(plannings(schedule)).hasSize(1);
		Mockito.verify(commentsRepository, Mockito.never()).createCommentEntry(anyString(), any()); // nothing released, no comment
	}

	@Test
	public void scheduleOfAnotherOrder_isLeftAlone()
	{
		final I_C_Order other = newInstance(I_C_Order.class);
		saveRecord(other);
		final I_M_ShipmentSchedule otherSchedule = newSchedule(4, 0, true);
		otherSchedule.setC_Order_ID(other.getC_Order_ID());
		saveRecord(otherSchedule);
		final I_M_Delivery_Planning otherPlanning = newPlanning(otherSchedule, CTPlanningStatus.PLANNED);
		newPlanning(newSchedule(4, 0, true), CTPlanningStatus.PLANNED);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x");

		refresh(otherSchedule);
		refresh(otherPlanning);
		assertThat(otherSchedule.isDeliveryDataLocked()).isTrue();
		assertThat(otherPlanning.getCT_StopKey()).isEqualTo("KEY-1");
	}

	// ---------------------------------------------------------------- helpers

	// ---------------------------------------------------------------- run lock

	/**
	 * The release takes the lock of the run its planning is keyed for before it writes anything. While it waits, a send of the next run
	 * re-keys the planning and commits: the release reads again, locks that run as well and releases the planning from the run it is in now.
	 */
	@Test
	public void release_locksTheRunBeforeWriting_andActsOnThePlanningAsReadAfterTheLock()
	{
		final I_M_Tour_Instance mondayRun = newRun(MON);
		final I_M_Tour_Instance tuesdayRun = newRun(MON.plusDays(1));
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true);
		final I_M_Delivery_Planning planning = keyedFor(newPlanning(schedule, CTPlanningStatus.PLANNED), MON);
		final List<Integer> lockedTourInstanceIds = new ArrayList<>();
		Mockito.doAnswer(invocation -> {
			final TourInstanceId tourInstanceId = invocation.getArgument(0);
			assertThat(refreshed(schedule).isDeliveryDataLocked()).as("nothing written before the run lock").isTrue();
			if (lockedTourInstanceIds.isEmpty())
			{
				keyedFor(InterfaceWrapperHelper.load(planning.getM_Delivery_Planning_ID(), I_M_Delivery_Planning.class), MON.plusDays(1));
			}
			lockedTourInstanceIds.add(tourInstanceId.getRepoId());
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "moved");

		assertThat(lockedTourInstanceIds).startsWith(mondayRun.getM_Tour_Instance_ID(), tuesdayRun.getM_Tour_Instance_ID());
		refresh(planning);
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(planning.getCT_ReEntryFromRunDate()).as("left the run it was keyed for after the lock").isEqualTo(TimeUtil.asTimestamp(MON.plusDays(1)));
		assertThat(refreshed(schedule).isDeliveryDataLocked()).isFalse();
	}

	/** One release over several runs locks them in ascending tour instance order, whatever the order of its schedules. */
	@Test
	public void release_overTwoRuns_locksThemInAscendingTourInstanceOrder()
	{
		final I_M_Tour_Instance mondayRun = newRun(MON);
		final I_M_Tour_Instance tuesdayRun = newRun(MON.plusDays(1));
		keyedFor(newPlanning(newSchedule(4, 0, true), CTPlanningStatus.PLANNED), MON.plusDays(1));
		keyedFor(newPlanning(newSchedule(4, 0, true), CTPlanningStatus.PLANNED), MON);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "two runs");

		final InOrder inOrder = Mockito.inOrder(runLock);
		inOrder.verify(runLock).lockById(TourInstanceId.ofRepoId(mondayRun.getM_Tour_Instance_ID()));
		inOrder.verify(runLock).lockById(TourInstanceId.ofRepoId(tuesdayRun.getM_Tour_Instance_ID()));
	}

	/** A release locks several runs, so it can deadlock with another multi-run writer: the whole release is run again. */
	@Test
	public void release_retriesOnceOnDeadlock()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true);
		final I_M_Delivery_Planning planning = newPlanning(schedule, CTPlanningStatus.PLANNED);
		final ITrxManager trxManager = Services.get(ITrxManager.class);
		final List<String> trxNamesOfReads = new ArrayList<>();
		Mockito.doAnswer(invocation -> {
					trxNamesOfReads.add(trxManager.getThreadInheritedTrxName());
					if (trxNamesOfReads.size() == 1)
					{
						throw new DBDeadLockDetectedException(new SQLException("deadlock detected", "40P01"), null);
					}
					return invocation.callRealMethod();
				})
				.when(runLock).readUnderRunLocks(any(), any());
		final AtomicReference<String> callerTrxName = new AtomicReference<>();

		trxManager.runInNewTrx(() -> {
			callerTrxName.set(trxManager.getThreadInheritedTrxName());
			service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "customer called");
		});

		refresh(planning);
		refresh(schedule);
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(schedule.isDeliveryDataLocked()).isFalse();
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(anyString(), any());
		// the failed read, then the second attempt's read of the release and of the re-entry
		Mockito.verify(runLock, Mockito.times(3)).readUnderRunLocks(any(), any());
		// each attempt runs in a new transaction of its own: a deadlocked one cannot be reused, and the caller's is not one to roll back
		assertThat(trxNamesOfReads).doesNotContain(callerTrxName.get()).doesNotContainNull();
		assertThat(trxNamesOfReads.get(1)).isNotEqualTo(trxNamesOfReads.get(0));
	}

	private I_M_Tour_Instance newRun(final LocalDate runDate)
	{
		if (nightTour == null)
		{
			nightTour = newInstance(I_M_Tour.class);
			nightTour.setTourType(CTTourType.NIGHT.getCode());
			saveRecord(nightTour);
			CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, nightTour);
		}
		final I_M_Tour_Instance tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(nightTour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(runDate.plusDays(1))); // the night run's delivery date
		saveRecord(tourInstance);
		return tourInstance;
	}

	private static I_M_Delivery_Planning keyedFor(final I_M_Delivery_Planning planning, final LocalDate runDate)
	{
		planning.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(runDate.plusDays(1)));
		planning.setCT_TourType(CTTourType.NIGHT.getCode());
		saveRecord(planning);
		return planning;
	}

	private static <T> T refreshed(final T record)
	{
		refresh(record);
		return record;
	}

	private void assertNothingChanged(final I_M_ShipmentSchedule schedule, final I_M_Delivery_Planning planning)
	{
		refresh(schedule);
		refresh(planning);
		assertThat(schedule.isDeliveryDataLocked()).isTrue();
		assertThat(planning.getCT_StopKey()).isEqualTo("KEY-1");
		assertThat(plannings(schedule)).hasSize(1);
		Mockito.verify(commentsRepository, Mockito.never()).createCommentEntry(anyString(), any());
	}

	private I_M_ShipmentSchedule newSchedule(final int qtyOrdered, final int qtyDelivered, final boolean locked)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		schedule.setM_Product_ID(product.getM_Product_ID());
		schedule.setQtyOrdered_Calculated(BigDecimal.valueOf(qtyOrdered));
		schedule.setQtyDelivered(BigDecimal.valueOf(qtyDelivered));
		schedule.setIsDeliveryDataLocked(locked);
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning newPlanning(final I_M_ShipmentSchedule schedule, final CTPlanningStatus ctStatus)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setTransportDirection(TransportDirection.Outgoing.getCode());
		planning.setCT_StopKey("KEY-1");
		planning.setCT_Status(ctStatus.getCode());
		saveRecord(planning);
		return planning;
	}

	/** A planning of status {@code P}, keyed as metasfresh keys a stop ({@link #OWN_KEY}, run date {@link #MON}) */
	private static I_M_Delivery_Planning newPlanningWithOwnKey(final I_M_ShipmentSchedule schedule)
	{
		final I_M_Delivery_Planning planning = newPlanning(schedule, CTPlanningStatus.PLANNED);
		planning.setCT_StopKey(OWN_KEY);
		planning.setCT_RunDate(TimeUtil.asTimestamp(MON));
		saveRecord(planning);
		return planning;
	}

	private static void newAlloc(final I_M_ShipmentSchedule schedule, final int qty, final boolean processed)
	{
		final I_M_ShipmentSchedule_QtyPicked alloc = newInstance(I_M_ShipmentSchedule_QtyPicked.class);
		alloc.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		alloc.setQtyPicked(BigDecimal.valueOf(qty));
		alloc.setM_InOutLine_ID(1000 + qty + (processed ? 1 : 0)); // already on a shipment line
		alloc.setProcessed(processed);
		saveRecord(alloc);
	}

	private static List<I_M_Delivery_Planning> plannings(final I_M_ShipmentSchedule schedule)
	{
		return POJOLookupMap.get().getRecords(I_M_Delivery_Planning.class).stream()
				.filter(p -> p.getM_ShipmentSchedule_ID() == schedule.getM_ShipmentSchedule_ID())
				.sorted(Comparator.comparingInt(I_M_Delivery_Planning::getM_Delivery_Planning_ID))
				.collect(Collectors.toList());
	}
}
