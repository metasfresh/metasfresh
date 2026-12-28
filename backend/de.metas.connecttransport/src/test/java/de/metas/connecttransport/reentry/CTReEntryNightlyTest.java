package de.metas.connecttransport.reentry;

import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.CTRunTourTestHelper;
import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_PendingResult;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.result.CTResultTestServices;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.connecttransport.send.CTPlanningStatus;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.shipping.TransportDirection;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.adempiere.ad.trx.api.DeadlockRetryPolicy;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.DBDeadLockDetectedException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;

/**
 * Nightly re-entry of open orders of past runs. The run date X is a Monday, 2026-12-07; the nightly run of day D happens at 02:00 of D.
 * Day tour: delivered on its delivery date, so it is over from the night of delivery date + 1. Night tour: delivery date = X + 1 (the goods
 * arrive the morning of X + 1), so it is over from the night of X + 2.
 */
public class CTReEntryNightlyTest
{
	private static final LocalDate X = LocalDate.of(2026, 12, 7);
	/** a key in the format metasfresh sends, of the day run of {@link #X} */
	private static final String OWN_KEY = "20261207-T-1000101-D-0-1";
	private static final long T_FINISHED = 1796152215069L;

	private CTNotifier notifier;
	private CTReEntryNightlyService service;
	private CTRunLock runLock;
	private I_C_UOM uom;
	private I_M_Product product;
	private int orderCounter = 0;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		notifier = Mockito.mock(CTNotifier.class);
		final CTPlanningEnsurer planningEnsurer = new CTPlanningEnsurer(Mockito.mock(DeliveryPlanningService.class), new CTDeliveryPlanningRepository());
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		service = new CTReEntryNightlyService(
				planningEnsurer,
				new CTReEntryService(runLock, new CTDeliveryPlanningRepository(), new CTRunTours(new CTDeliveryPlanningRepository(), new CTTourRepository())),
				notifier,
				runLock,
				new CTDeliveryPlanningRepository(),
				CTResultTestServices.newApplier(runLock, new CTDeliveryPlanningRepository(), Mockito.mock(CTNotifier.class)),
				DeadlockRetryPolicy.builder().backoffMillis(0).build());

		uom = newInstance(I_C_UOM.class);
		saveRecord(uom);
		product = newInstance(I_M_Product.class);
		product.setC_UOM_ID(uom.getC_UOM_ID());
		saveRecord(product);
	}

	// ---------------------------------------------------------------- day tour: delivery date X

	@Test
	public void dayTour_notResetTheNightOfTheDeliveryDate()
	{
		final Fixture f = sent(CTTourType.DAY, X);

		service.reEnterOpenOrdersOfPastRuns(X);
		assertNotReset(f);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void dayTour_notResetTheNightBeforeTheDeliveryDateEnded()
	{
		final Fixture f = sent(CTTourType.DAY, X);

		service.reEnterOpenOrdersOfPastRuns(X.minusDays(1));
		assertNotReset(f);
	}

	@Test
	public void dayTour_resetTheNightAfterTheDeliveryDate()
	{
		final Fixture f = sent(CTTourType.DAY, X);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		assertReset(f);
		Mockito.verify(notifier).notifyReEntered(ImmutableList.of("SO-1"), ImmutableList.of());
	}

	@Test
	public void dayTour_stillResetLaterOn()
	{
		final Fixture f = sent(CTTourType.DAY, X);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(5));

		assertReset(f);
	}

	// ---------------------------------------------------------------- night tour: delivery date = X + 1

	@Test
	public void nightTour_notResetTheNightAfterTheRun_goodsArriveThatMorning()
	{
		final Fixture f = sent(CTTourType.NIGHT, X.plusDays(1));

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		assertNotReset(f);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void nightTour_resetTheNightOfXPlus2()
	{
		final Fixture f = sent(CTTourType.NIGHT, X.plusDays(1));

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(2));

		assertReset(f);
		Mockito.verify(notifier).notifyReEntered(ImmutableList.of("SO-1"), ImmutableList.of());
	}

	@Test
	public void nightTour_notResetTheNightOfTheRunItself()
	{
		final Fixture f = sent(CTTourType.NIGHT, X.plusDays(1));

		service.reEnterOpenOrdersOfPastRuns(X);

		assertNotReset(f);
	}

	// ---------------------------------------------------------------- other conditions

	@Test
	public void notFinallySent_notReset()
	{
		final Fixture f = sent(CTTourType.DAY, X);
		f.planning.setIsCT_FinalSent(false);
		saveRecord(f.planning);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		assertThat(f.planning.getCT_StopKey()).isEqualTo("KEY-1");
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void completelyDelivered_notReset()
	{
		final Fixture f = sent(CTTourType.DAY, X, 4, 4);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		assertNotReset(f);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void processedOrClosedSchedule_notReset()
	{
		final Fixture processed = sent(CTTourType.DAY, X);
		processed.schedule.setProcessed(true);
		saveRecord(processed.schedule);
		final Fixture closed = sent(CTTourType.DAY, X);
		closed.schedule.setIsClosed(true);
		saveRecord(closed.schedule);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		assertNotReset(processed);
		assertNotReset(closed);
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void processedSchedule_planningIsNotEvenScanned()
	{
		final Fixture open = sent(CTTourType.DAY, X);
		final Fixture processed = sent(CTTourType.DAY, X);
		processed.schedule.setProcessed(true);
		saveRecord(processed.schedule);
		final Fixture processedDelivered = sent(CTTourType.DAY, X, 4, 2);
		processedDelivered.planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveRecord(processedDelivered.planning);
		processedDelivered.schedule.setProcessed(true);
		saveRecord(processedDelivered.schedule);
		final Fixture openDelivered = sent(CTTourType.DAY, X, 4, 2);
		openDelivered.planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveRecord(openDelivered.planning);

		assertThat(new CTDeliveryPlanningRepository().getFinallySentOfUnprocessedSchedules())
				.extracting(I_M_Delivery_Planning::getM_Delivery_Planning_ID)
				.contains(open.planning.getM_Delivery_Planning_ID(), openDelivered.planning.getM_Delivery_Planning_ID())
				.doesNotContain(processed.planning.getM_Delivery_Planning_ID(), processedDelivered.planning.getM_Delivery_Planning_ID());
		assertThat(new CTDeliveryPlanningRepository().getDeliveredOfUnprocessedSchedules())
				.extracting(I_M_Delivery_Planning::getM_Delivery_Planning_ID)
				.containsExactly(openDelivered.planning.getM_Delivery_Planning_ID());
	}

	@Test
	public void olderPlanningOfTheSchedule_isNotCurrent_notReset()
	{
		final Fixture f = sent(CTTourType.DAY, X);
		newPlanning(f.schedule, CTTourType.DAY, null, null, false); // newer, current planning without CT data

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		assertNotReset(f);
	}

	// ---------------------------------------------------------------- delivered + open: waiting remainder

	@Test
	public void deliveredAndOpen_notReset_butListedAsWaitingRemainder()
	{
		final Fixture f = sent(CTTourType.DAY, X, 4, 2);
		f.planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveRecord(f.planning);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		refresh(f.planning);
		assertThat(f.planning.isCT_FinalSent()).isTrue();
		assertThat(f.planning.getCT_Status()).isEqualTo(CTPlanningStatus.DELIVERED.getCode());
		assertThat(f.planning.getCT_StopKey()).isEqualTo("KEY-1");
		Mockito.verify(notifier).notifyReEntered(ImmutableList.of(), ImmutableList.of("SO-1"));
	}

	@Test
	public void nightWithOnlyAWaitingRemainder_notifies_evenBeforeTheDeliveryDayIsOver()
	{
		final Fixture f = sent(CTTourType.NIGHT, X.plusDays(1), 4, 2);
		f.planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveRecord(f.planning);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		Mockito.verify(notifier).notifyReEntered(ImmutableList.of(), ImmutableList.of("SO-1"));
	}

	@Test
	public void deliveredAndCompletelyShipped_isNoWaitingRemainder()
	{
		final Fixture f = sent(CTTourType.DAY, X, 4, 4);
		f.planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveRecord(f.planning);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void resetAndWaitingRemainder_oneNotificationWithBothLists()
	{
		final Fixture toReset = sent(CTTourType.DAY, X); // SO-1
		final Fixture waiting = sent(CTTourType.DAY, X, 4, 2); // SO-2
		waiting.planning.setCT_Status(CTPlanningStatus.DELIVERED.getCode());
		saveRecord(waiting.planning);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		assertReset(toReset);
		Mockito.verify(notifier, Mockito.times(1)).notifyReEntered(any(), any());
		Mockito.verify(notifier).notifyReEntered(ImmutableList.of("SO-1"), ImmutableList.of("SO-2"));
	}

	@Test
	public void nothingToDo_noNotification()
	{
		service.reEnterOpenOrdersOfPastRuns(X.plusDays(3));

		Mockito.verifyZeroInteractions(notifier);
	}

	// ---------------------------------------------------------------- a finish that waits for its PDF

	/**
	 * Connect-Transport reported the stop delivered, its PDF has not arrived: the stop is delivered and never re-enters. The waiting finish is
	 * applied under the run's lock, so the order is not sent a second time; its open quantity is a waiting remainder.
	 */
	@Test
	public void aStopWhoseFinishWaitsForItsPdf_isDelivered_notReset()
	{
		final Fixture f = sentWithOwnKey(CTTourType.DAY, X);
		final I_CT_PendingResult waiting = CTResultTestServices.waitingFinish(OWN_KEY, T_FINISHED);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		refresh(f.planning);
		assertThat(f.planning.isCT_FinalSent()).isTrue();
		assertThat(f.planning.getCT_StopKey()).isEqualTo(OWN_KEY);
		assertThat(f.planning.getCT_Status()).isEqualTo(CTPlanningStatus.DELIVERED.getCode());
		assertThat(f.planning.getCT_ResultCode()).isEqualTo(29999);
		refresh(waiting);
		assertThat(waiting.isProcessed()).isTrue();
		Mockito.verify(notifier).notifyReEntered(ImmutableList.of(), ImmutableList.of("SO-1"));
	}

	/** A waiting finish that cannot be read may be a delivered stop: the stop is not reset, the finish stays open and is reported. */
	@Test
	public void aStopWhoseWaitingFinishCannotBeRead_notReset_reported()
	{
		final Fixture f = sentWithOwnKey(CTTourType.DAY, X);
		final I_CT_PendingResult broken = CTResultTestServices.unreadableWaitingFinish(OWN_KEY, T_FINISHED);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		refresh(f.planning);
		assertThat(f.planning.isCT_FinalSent()).isTrue();
		assertThat(f.planning.getCT_StopKey()).isEqualTo(OWN_KEY);
		assertThat(f.planning.getCT_Status()).isEqualTo(CTPlanningStatus.PLANNED.getCode());
		refresh(broken);
		assertThat(broken.isProcessed()).isFalse();
		assertThat(CTResultTestServices.issues()).hasSize(1);
		assertThat(CTResultTestServices.issues().get(0).getIssueSummary()).contains(OWN_KEY);
		Mockito.verifyZeroInteractions(notifier);
	}

	/** Only the stop with the waiting finish is spared: another stop of the run whose delivery is over is reset as before. */
	@Test
	public void aWaitingFinishSparesOnlyItsStop()
	{
		final Fixture delivered = sentWithOwnKey(CTTourType.DAY, X); // SO-1
		CTResultTestServices.waitingFinish(OWN_KEY, T_FINISHED);
		final Fixture notDelivered = sent(CTTourType.DAY, X); // SO-2

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		refresh(delivered.planning);
		assertThat(delivered.planning.getCT_StopKey()).isEqualTo(OWN_KEY);
		assertReset(notDelivered);
		Mockito.verify(notifier).notifyReEntered(ImmutableList.of("SO-2"), ImmutableList.of("SO-1"));
	}

	// ---------------------------------------------------------------- lock stays, flag N

	@Test
	public void reset_keepsTheLock()
	{
		final Fixture f = sent(CTTourType.DAY, X);

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		refresh(f.schedule);
		assertThat(f.schedule.isDeliveryDataLocked()).isTrue();
	}

	// ---------------------------------------------------------------- run lock

	/**
	 * The re-entry decides under the lock of the planning's run: a back-office release of the order that commits while the nightly re-entry
	 * waits for that lock is not re-entered (and not reported) a second time.
	 */
	@Test
	public void decidesOnThePlanningAsReadAfterTheRunLock()
	{
		final Fixture f = sent(CTTourType.DAY, X);
		f.planning.setCT_RunDate(TimeUtil.asTimestamp(X));
		saveRecord(f.planning);
		final I_M_Tour dayTour = newInstance(I_M_Tour.class);
		dayTour.setTourType(CTTourType.DAY.getCode());
		saveRecord(dayTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, dayTour);
		final I_M_Tour_Instance run = newInstance(I_M_Tour_Instance.class);
		run.setM_Tour_ID(dayTour.getM_Tour_ID());
		run.setDeliveryDate(TimeUtil.asTimestamp(X));
		saveRecord(run);
		Mockito.doAnswer(invocation -> {
			final I_M_Delivery_Planning released = InterfaceWrapperHelper.load(f.planning.getM_Delivery_Planning_ID(), I_M_Delivery_Planning.class);
			released.setIsCT_FinalSent(false);
			released.setCT_StopKey(null);
			released.setCT_RunDate(null);
			released.setCT_ReEntryFromRunDate(TimeUtil.asTimestamp(X));
			released.setCT_Status(CTPlanningStatus.WAITING_FOR_TOUR.getCode());
			saveRecord(released);
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

		service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));

		Mockito.verify(runLock).lockById(TourInstanceId.ofRepoId(run.getM_Tour_Instance_ID()));
		Mockito.verifyZeroInteractions(notifier);
		refresh(f.planning);
		assertThat(f.planning.getCT_ReEntryFromRunDate()).as("the release's state stays").isEqualTo(TimeUtil.asTimestamp(X));
	}

	/** The nightly re-entry locks several runs, so it can deadlock with another multi-run writer: the whole re-entry is run again. */
	@Test
	public void nightly_retriesOnDeadlock()
	{
		final Fixture f = sent(CTTourType.DAY, X);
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

		final CTReEntryNightlyResult result = trxManager.callInNewTrx(() -> {
			callerTrxName.set(trxManager.getThreadInheritedTrxName());
			return service.reEnterOpenOrdersOfPastRuns(X.plusDays(1));
		});

		assertReset(f);
		assertThat(result.getResetPlanningCount()).isEqualTo(1);
		Mockito.verify(notifier, Mockito.times(1)).notifyReEntered(ImmutableList.of("SO-1"), ImmutableList.of());
		// the failed read, then the second attempt's read of the re-entry and of the reset
		Mockito.verify(runLock, Mockito.times(3)).readUnderRunLocks(any(), any());
		// each attempt runs in a new transaction of its own: a deadlocked one cannot be reused, and the caller's is not one to roll back
		assertThat(trxNamesOfReads).doesNotContain(callerTrxName.get()).doesNotContainNull();
		assertThat(trxNamesOfReads.get(1)).isNotEqualTo(trxNamesOfReads.get(0));
	}

	// ---------------------------------------------------------------- helpers

	private static void assertReset(final Fixture f)
	{
		refresh(f.planning);
		assertThat(f.planning.isCT_FinalSent()).isFalse();
		assertThat(f.planning.getCT_StopKey()).isNull();
		assertThat(f.planning.getCT_Status()).isEqualTo(CTPlanningStatus.WAITING_FOR_TOUR.getCode());
		assertThat(f.planning.getCT_Tour_ID()).as("the tour of the run it left").isLessThanOrEqualTo(0);
		assertThat(f.planning.getCT_StopSeqNo()).isZero();
		assertThat(f.planning.getCT_ETA_Arrived()).isNull();
		assertThat(f.planning.getCT_ETA_Done()).isNull();
		assertThat(f.planning.getCT_AssignedReceivedAt()).isNull();
	}

	private static void assertNotReset(final Fixture f)
	{
		refresh(f.planning);
		assertThat(f.planning.isCT_FinalSent()).isTrue();
		assertThat(f.planning.getCT_StopKey()).isEqualTo("KEY-1");
	}

	private Fixture sent(final CTTourType tourType, final LocalDate deliveryDate)
	{
		return sent(tourType, deliveryDate, 4, 0);
	}

	/** A finally sent, locked schedule; planning status {@code P}. */
	private Fixture sent(final CTTourType tourType, final LocalDate deliveryDate, final int qtyOrdered, final int qtyDelivered)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setDocumentNo("SO-" + (++orderCounter));
		saveRecord(order);

		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		schedule.setM_Product_ID(product.getM_Product_ID());
		schedule.setQtyOrdered_Calculated(BigDecimal.valueOf(qtyOrdered));
		schedule.setQtyDelivered(BigDecimal.valueOf(qtyDelivered));
		schedule.setIsDeliveryDataLocked(true);
		saveRecord(schedule);

		return new Fixture(schedule, newPlanning(schedule, tourType, deliveryDate, "KEY-1", true));
	}

	/** As {@link #sent(CTTourType, LocalDate)}, keyed as metasfresh keys a stop ({@link #OWN_KEY}, run date {@link #X}) */
	private Fixture sentWithOwnKey(final CTTourType tourType, final LocalDate deliveryDate)
	{
		final Fixture f = sent(tourType, deliveryDate);
		f.planning.setCT_StopKey(OWN_KEY);
		f.planning.setCT_RunDate(TimeUtil.asTimestamp(X));
		saveRecord(f.planning);
		return f;
	}

	private static I_M_Delivery_Planning newPlanning(
			final I_M_ShipmentSchedule schedule,
			final CTTourType tourType,
			final LocalDate deliveryDate,
			final String stopKey,
			final boolean finalSent)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setTransportDirection(TransportDirection.Outgoing.getCode());
		planning.setCT_TourType(tourType.getCode());
		planning.setCT_StopKey(stopKey);
		planning.setCT_DeliveryDate(deliveryDate != null ? TimeUtil.asTimestamp(deliveryDate) : null);
		planning.setIsCT_FinalSent(finalSent);
		planning.setCT_Status(CTPlanningStatus.PLANNED.getCode());
		final I_CT_Tour tour = newInstance(I_CT_Tour.class);
		saveRecord(tour);
		planning.setCT_Tour_ID(tour.getCT_Tour_ID());
		planning.setCT_StopSeqNo(5);
		planning.setCT_ETA_Arrived(TimeUtil.asTimestamp(X));
		planning.setCT_ETA_Done(TimeUtil.asTimestamp(X));
		planning.setCT_AssignedReceivedAt(TimeUtil.asTimestamp(X));
		saveRecord(planning);
		return planning;
	}

	private static class Fixture
	{
		final I_M_ShipmentSchedule schedule;
		final I_M_Delivery_Planning planning;

		Fixture(final I_M_ShipmentSchedule schedule, final I_M_Delivery_Planning planning)
		{
			this.schedule = schedule;
			this.planning = planning;
		}
	}
}
