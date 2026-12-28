package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.label.async.CTTourLabelPrintEnqueuer;
import de.metas.connecttransport.send.CTMasterDataLoader;
import de.metas.document.sequence.IDocumentNoBuilderFactory;
import de.metas.handlingunits.model.I_M_Picking_Job;
import de.metas.handlingunits.model.X_M_Picking_Job;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.connecttransport.tour.CTTourId;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.inout.ShipmentScheduleId;
import de.metas.order.OrderId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.X_M_Delivery_Planning;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;

/**
 * When tour labels print: at the later of the start of a picking job for one of the stop's orders and the arrival of the stop's tour
 * assignment; a moved printed stop gives a notice; the back office prints a whole tour and reprints an order or one label.
 */
public class CTTourLabelServiceTest
{
	private static final String STOP_KEY = "20270118-N-0001";

	private CTTourLabelPrinter printer;
	private CTNotifier notifier;
	private CTTourLabelService service;
	private CTTourLabelTestData testData;
	private I_CT_Tour tour;
	private I_C_Order order1;
	private I_C_Order order2;

	/** a service whose stop prints run right away (the work package of the enqueuer, without a queue) */
	static CTTourLabelService newService(final CTTourLabelPrinter printer, final CTNotifier notifier)
	{
		return newService(printer, notifier, Mockito.mock(CTTourLabelPrintEnqueuer.class));
	}

	private static CTTourLabelService newService(final CTTourLabelPrinter printer, final CTNotifier notifier, final CTTourLabelPrintEnqueuer printEnqueuer)
	{
		final CTDeliveryPlanningRepository planningRepository = new CTDeliveryPlanningRepository();
		final CTTourLabelService service = new CTTourLabelService(new CTTourLabelRepository(), planningRepository, new CTTourRepository(), printer, notifier,
				CTMasterDataLoader.newInstanceForUnitTesting(), new CTRunLock(new CTTourInstanceRepository(), planningRepository), printEnqueuer,
				Services.get(IDocumentNoBuilderFactory.class), new CTSendRepository());
		Mockito.doAnswer(invocation -> {
			final I_M_Delivery_Planning planningOfStop = invocation.getArgument(0);
			service.printDueLabelsOfStop(DeliveryPlanningId.ofRepoId(planningOfStop.getM_Delivery_Planning_ID()));
			return null;
		}).when(printEnqueuer).enqueue(any());
		return service;
	}

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		testData = new CTTourLabelTestData();
		printer = Mockito.mock(CTTourLabelPrinter.class);
		notifier = Mockito.mock(CTNotifier.class);
		service = newService(printer, notifier);

		tour = CTTourLabelTestData.tour("T-4711");
		order1 = testData.order("SO-1");
		order2 = testData.order("SO-2");
	}

	@Test
	public void pickingStarted_stopAssigned_printsOneLabelPerPieceOfTheStop()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		testData.planning(order2, 10, STOP_KEY, tour, 2, "P-200", "Felge", "1", null);

		service.onPickingStarted(scheduleIds(planning1));

		assertThat(printedLabelIds()).hasSize(5).doesNotHaveDuplicates();
		assertThat(allLabels()).hasSize(5).allSatisfy(label -> {
			assertThat(label.getCT_PrintCount()).isEqualTo(1);
			assertThat(label.getCT_LastPrintedAt()).isNotNull();
		});
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void pickingStarted_beforeAssignment_noPrintButNotice_thenAssignmentPrints()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "4", null);

		service.onPickingStarted(scheduleIds(planning1));

		Mockito.verifyZeroInteractions(printer);
		assertThat(allLabels()).as("created at the job start, not printed").hasSize(4).allSatisfy(label -> assertThat(label.getCT_PrintCount()).isZero());
		Mockito.verify(notifier).notifyLabelsWaitForTourAssignment("SO-1");

		// tour_assigned arrives; picking has started for the order
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		assertThat(printedLabelIds()).hasSize(4);
	}

	@Test
	public void tourAssigned_pickingNotStarted_noPrint()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "4", null);
		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);

		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		Mockito.verifyZeroInteractions(printer);
		Mockito.verifyZeroInteractions(notifier);
	}

	/** the picking job of an earlier delivery (completed) or an aborted one does not start the picking of the stop */
	@Test
	public void tourAssigned_onlyACompletedOrVoidedPickingJob_noPrint()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "4", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_Completed, planning1);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_Voided, planning1);
		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);

		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		Mockito.verifyZeroInteractions(printer);
	}

	/** picking started before the assignment and completed before it arrived: the labels still print at the assignment */
	@Test
	public void pickingStartedAndCompletedBeforeTheAssignment_labelsPrintAtTheAssignment()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "2", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onPickingStarted(scheduleIds(planning1));
		completeAllPickingJobs();

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		assertThat(printedLabelIds()).hasSize(2);
	}

	/** a stop with an assigned and a not yet assigned planning: the assigned one prints at the job start, the other one at its assignment */
	@Test
	public void pickingStarted_stopPartlyAssigned_theUnassignedPlanningPrintsAtItsAssignment()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		final I_M_Delivery_Planning planning2 = testData.planning(order2, 10, STOP_KEY, null, 0, "P-200", "Felge", "3", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning2);

		service.onPickingStarted(scheduleIds(planning1, planning2));

		assertThat(printedLabelIds()).hasSize(2);
		assertThat(allLabels()).hasSize(2 + 3);
		Mockito.verify(notifier).notifyLabelsWaitForTourAssignment("SO-2");

		completeAllPickingJobs();
		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning2);
		assign(planning2, tour, 2);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning2, before)));

		assertThat(printedLabelIds()).hasSize(2 + 3).doesNotHaveDuplicates();
		assertThat(allLabels()).allSatisfy(label -> assertThat(label.getCT_PrintCount()).isEqualTo(1));
	}

	/** picking started before the assignment, then its job was voided: the labels created at the job start do not print at the assignment */
	@Test
	public void pickingJobVoidedBeforeTheAssignment_noPrintAtTheAssignment()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "2", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onPickingStarted(scheduleIds(planning1));
		voidAllPickingJobs();

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		Mockito.verifyZeroInteractions(printer);
	}

	/** picking started before the assignment, then the quantity was cut to 0 pieces: the labels of the removed pieces do not print at the assignment */
	@Test
	public void quantityCutBeforeTheAssignment_labelsOfRemovedPiecesDoNotPrint()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "2", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onPickingStarted(scheduleIds(planning1));
		completeAllPickingJobs();
		CTTourLabelTestData.sent(planning1, "0");

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);
		final CTTourLabelPrintEnqueuer printEnqueuer = Mockito.mock(CTTourLabelPrintEnqueuer.class);
		newService(printer, notifier, printEnqueuer).onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		Mockito.verify(printEnqueuer, Mockito.never()).enqueue(any());
	}

	/** a manual print that failed leaves labels never printed; without a picking job, a later assignment of the stop does not print them */
	@Test
	public void failedManualPrint_noPickingJob_noPrintAtTheNextAssignment()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		Mockito.doThrow(new RuntimeException("printer offline")).when(printer).print(any());
		assertThatThrownBy(() -> service.printTour(CTTourId.ofRepoId(tour.getCT_Tour_ID())));
		Mockito.reset(printer);

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		Mockito.verifyZeroInteractions(printer);
	}

	/**
	 * the tour was cancelled after the picking (job completed, labels printed) and the stop got a new tour: the paper labels show the old tour and
	 * stop, the dispatcher is told to reprint (the goods are picked already, no new job start prints them)
	 */
	@Test
	public void tourCancelledAfterACompletedPicking_newAssignment_labelsOutdatedNotice()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onPickingStarted(scheduleIds(planning1));
		CTTourLabelTestData.picked(planning1, "2");
		completeAllPickingJobs();
		assertThat(printedLabelIds()).hasSize(2);

		// tour cancelled: the interceptor makes the printed labels due again
		planning1.setCT_Tour_ID(0);
		planning1.setCT_StopSeqNo(0);
		saveRecord(planning1);
		new CTTourLabelRepository().markDueAgain(planning1);

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		final I_CT_Tour newTour = CTTourLabelTestData.tour("T-4712");
		assign(planning1, newTour, 3);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		assertThat(printedLabelIds()).hasSize(2);
		Mockito.verify(notifier).notifyLabelsOutdated("SO-1", "T-4712", 30);
	}

	/** delivered (Connect-Transport reported the stop delivered): no labels to reprint */
	@Test
	public void reprintOrder_delivered_noLabels()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		service.onPickingStarted(scheduleIds(planning1));
		planning1.setCT_Status(X_M_Delivery_Planning.CT_STATUS_D);
		saveRecord(planning1);

		assertThatThrownBy(() -> service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), null))
				.hasMessageContaining(CTTourLabelService.MSG_NoTourLabels.toAD_Message());
		assertThatThrownBy(() -> service.printTour(CTTourId.ofRepoId(tour.getCT_Tour_ID())))
				.hasMessageContaining(CTTourLabelService.MSG_NoTourLabels.toAD_Message());
		assertThat(printedLabelIds()).hasSize(2);
	}

	/** the real manual-release case: picked completely before Connect-Transport assigned the tour; the assignment prints every piece */
	@Test
	public void pickedBeforeTheAssignment_assignmentPrintsAllPieces()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, null, 0, "P-100", "Winterreifen", "4", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onPickingStarted(scheduleIds(planning1));
		CTTourLabelTestData.picked(planning1, "4");
		completeAllPickingJobs();

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 3);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		assertThat(printedLabelIds()).hasSize(4).doesNotHaveDuplicates();
	}

	/** after the picking (goods picked, not shipped): the tour print and the order's reprint still give every piece, one label by its number too */
	@Test
	public void afterPicking_tourPrintAndReprint_everyPiece()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onPickingStarted(scheduleIds(planning1));
		CTTourLabelTestData.picked(planning1, "2");
		final List<String> firstPrint = printedLabelIds();

		assertThat(service.hasLabels(OrderId.ofRepoId(order1.getC_Order_ID()))).isTrue();
		service.printTour(CTTourId.ofRepoId(tour.getCT_Tour_ID()));
		service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), null);
		service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), firstPrint.get(1));

		assertThat(firstPrint).hasSize(2);
		assertThat(printedLabelIds()).hasSize(2 + 2 + 2 + 1).containsOnlyElementsOf(firstPrint);
	}

	/** the stop moved while its labels were rendered: the labels printed with the old position stay due, the dispatcher is told */
	@Test
	public void stopMovedDuringThePrint_labelStaysDue_andOutdatedNotice()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		Mockito.doAnswer(invocation -> {
			assign(planning1, tour, 5); // a tour_assigned committed while the label was rendered
			return null;
		}).when(printer).print(any());

		service.onPickingStarted(scheduleIds(planning1));

		assertThat(allLabels()).allSatisfy(label -> assertThat(label.getCT_LastPrintedAt()).isNull());
		Mockito.verify(notifier, Mockito.times(1)).notifyLabelsOutdated("SO-1", "T-4711", 50);
	}

	/** a rejected reprint (label number of another order) creates no labels that a later assignment would print */
	@Test
	public void reprintWithAWrongLabelNumber_createsNoLabels()
	{
		testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);

		assertThatThrownBy(() -> service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), "T999"))
				.hasMessageContaining(CTTourLabelService.MSG_LabelNotOfOrder.toAD_Message());

		assertThat(allLabels()).isEmpty();
	}

	/** a label printed before a later one fails stays printed, with its label ID; the next print prints only the rest */
	@Test
	public void printFailingOnTheSecondLabel_theFirstStaysPrinted()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "3", null);
		Mockito.doNothing().doThrow(new RuntimeException("printer offline")).when(printer).print(any());

		service.onPickingStarted(scheduleIds(planning1));

		final List<I_CT_TourLabel> labels = allLabels();
		assertThat(labels).hasSize(3);
		assertThat(labels).filteredOn(label -> label.getCT_LastPrintedAt() != null).hasSize(1);
		Mockito.verify(notifier).notifyLabelPrintFailed(Mockito.eq("SO-1"), Mockito.contains("printer offline"));

		Mockito.reset(printer);
		service.onPickingStarted(scheduleIds(planning1));
		assertThat(printedLabelIds()).hasSize(2);
		assertThat(allLabels()).extracting(I_CT_TourLabel::getDocumentNo).containsExactlyElementsOf(labels.stream().map(I_CT_TourLabel::getDocumentNo).collect(Collectors.toList()));
	}

	@Test
	public void secondTrigger_printsNoLabelTwice()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);

		service.onPickingStarted(scheduleIds(planning1));
		service.onPickingStarted(scheduleIds(planning1));
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, CTTourLabelService.StopPosition.of(planning1))));

		assertThat(printedLabelIds()).hasSize(4);
		assertThat(allLabels()).hasSize(4).allSatisfy(label -> assertThat(label.getCT_PrintCount()).isEqualTo(1));
	}

	/** labels due again (their planning left its tour and was assigned anew) print again, with their label IDs */
	@Test
	public void labelsDueAgain_printAgain_withTheSameIds()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		service.onPickingStarted(scheduleIds(planning1));
		final List<String> firstPrint = printedLabelIds();
		allLabels().forEach(label -> {
			label.setCT_LastPrintedAt(null); // what leaving the tour does
			saveRecord(label);
		});

		service.onPickingStarted(scheduleIds(planning1));

		assertThat(printedLabelIds()).containsExactlyElementsOf(ImmutableList.<String>builder().addAll(firstPrint).addAll(firstPrint).build());
		assertThat(allLabels()).allSatisfy(label -> assertThat(label.getCT_PrintCount()).isEqualTo(2));
	}

	@Test
	public void newerAssignmentMovingAPrintedStop_labelsOutdatedNotice()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		service.onPickingStarted(scheduleIds(planning1));
		CTTourLabelTestData.pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress, planning1);

		final CTTourLabelService.StopPosition before = CTTourLabelService.StopPosition.of(planning1);
		assign(planning1, tour, 5);
		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, before)));

		Mockito.verify(notifier).notifyLabelsOutdated("SO-1", "T-4711", 50);
		assertThat(printedLabelIds()).as("no automatic reprint").hasSize(4);
	}

	@Test
	public void newerAssignmentNotMovingThePrintedStop_noNotice()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		service.onPickingStarted(scheduleIds(planning1));

		service.onTourAssigned(ImmutableList.of(CTTourLabelService.TourAssignment.of(planning1, CTTourLabelService.StopPosition.of(planning1))));

		Mockito.verify(notifier, Mockito.never()).notifyLabelsOutdated(any(), any(), Mockito.anyInt());
	}

	@Test
	public void printTour_printsAllPiecesOfTheTour_alsoPrintedOnes()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		testData.planning(order2, 10, "20270118-N-0002", tour, 3, "P-200", "Felge", "1", null);
		testData.planning(testData.order("SO-3"), 10, "20270118-N-0003", CTTourLabelTestData.tour("T-0815"), 1, "P-300", "Ventil", "2", null);
		service.onPickingStarted(scheduleIds(planning1));

		service.printTour(CTTourId.ofRepoId(tour.getCT_Tour_ID()));

		assertThat(printedLabelIds()).hasSize(4 + 5);
		assertThat(allLabels()).hasSize(5);
	}

	@Test
	public void reprintOrder_sameLabelIds_printCountPlusOne()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		testData.planning(order2, 10, STOP_KEY, tour, 2, "P-200", "Felge", "1", null);
		service.onPickingStarted(scheduleIds(planning1));
		final List<String> firstPrint = printedLabelIds();

		service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), null);

		final List<String> all = printedLabelIds();
		assertThat(all.subList(firstPrint.size(), all.size())).hasSize(4).allMatch(firstPrint::contains);
		assertThat(allLabels()).hasSize(5).allSatisfy(label -> assertThat(label.getCT_PrintCount())
				.isEqualTo(label.getC_OrderLine_ID() == planning1.getC_OrderLine_ID() ? 2 : 1));
	}

	/** labels exist for orders whose stop has a tour assignment (also after a failed automatic print, which left no label rows) */
	@Test
	public void hasLabels_onceTheStopHasATourAssignment()
	{
		testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "1", null);
		testData.planning(order2, 10, "20270118-N-0002", null, 0, "P-200", "Felge", "1", null);

		assertThat(service.hasLabels(OrderId.ofRepoId(order1.getC_Order_ID()))).isTrue();
		assertThat(service.hasLabels(OrderId.ofRepoId(order2.getC_Order_ID()))).isFalse();
	}

	@Test
	public void reprintOrder_afterAFailedAutomaticPrint_printsTheLabels()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "2", null);
		Mockito.doThrow(new RuntimeException("printer config missing")).when(printer).print(any());
		service.onPickingStarted(scheduleIds(planning1));
		Mockito.reset(printer);

		service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), null);

		assertThat(printedLabelIds()).hasSize(2);
	}

	/** a planning whose quantity went down keeps the labels of its former pieces, they are not reprinted */
	@Test
	public void reprintOrder_onlyTheCurrentPieces()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		service.onPickingStarted(scheduleIds(planning1));
		CTTourLabelTestData.sent(planning1, "2");

		service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), null);

		assertThat(printedLabelIds()).hasSize(4 + 2);
	}

	@Test
	public void reprintOneLabel()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		service.onPickingStarted(scheduleIds(planning1));
		final String labelId = printedLabelIds().get(2);

		service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), labelId);

		final List<String> all = printedLabelIds();
		assertThat(all).hasSize(5);
		assertThat(all.get(4)).isEqualTo(labelId);
	}

	/** after a quantity cut, the label of a piece that is gone is no current label of the order */
	@Test
	public void reprintOneLabel_ofAPieceCutFromTheQuantity_fails()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		service.onPickingStarted(scheduleIds(planning1));
		final String labelOfPiece4 = printedLabelIds().get(3);
		CTTourLabelTestData.sent(planning1, "2");

		assertThatThrownBy(() -> service.reprintOrder(OrderId.ofRepoId(order1.getC_Order_ID()), labelOfPiece4))
				.hasMessageContaining(CTTourLabelService.MSG_LabelNotOfOrder.toAD_Message());
		assertThat(printedLabelIds()).hasSize(4);
	}

	@Test
	public void reprintOneLabel_ofAnotherOrder_fails()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "4", null);
		service.onPickingStarted(scheduleIds(planning1));
		final String labelId = printedLabelIds().get(0);

		assertThatThrownBy(() -> service.reprintOrder(OrderId.ofRepoId(order2.getC_Order_ID()), labelId))
				.hasMessageContaining(CTTourLabelService.MSG_LabelNotOfOrder.toAD_Message());
	}

	@Test
	public void printFailure_isNotified_andTheLabelStaysUnprinted()
	{
		final I_M_Delivery_Planning planning1 = testData.planning(order1, 10, STOP_KEY, tour, 2, "P-100", "Winterreifen", "1", null);
		Mockito.doThrow(new RuntimeException("printer config missing")).when(printer).print(any());

		service.onPickingStarted(scheduleIds(planning1));

		Mockito.verify(notifier).notifyLabelPrintFailed(Mockito.eq("SO-1"), Mockito.contains("printer config missing"));
		assertThat(allLabels()).allSatisfy(label -> assertThat(label.getCT_PrintCount()).isZero());
	}

	private static void completeAllPickingJobs()
	{
		Services.get(IQueryBL.class).createQueryBuilder(I_M_Picking_Job.class).create().list(I_M_Picking_Job.class).forEach(job -> {
			job.setDocStatus(X_M_Picking_Job.DOCSTATUS_Completed);
			saveRecord(job);
		});
	}

	private static void voidAllPickingJobs()
	{
		Services.get(IQueryBL.class).createQueryBuilder(I_M_Picking_Job.class).create().list(I_M_Picking_Job.class).forEach(job -> {
			job.setDocStatus(X_M_Picking_Job.DOCSTATUS_Voided);
			saveRecord(job);
		});
	}

	private static void assign(final I_M_Delivery_Planning planning, final I_CT_Tour tour, final int stopSeqNo)
	{
		planning.setCT_Tour_ID(tour.getCT_Tour_ID());
		planning.setCT_StopSeqNo(stopSeqNo);
		saveRecord(planning);
	}

	private static List<ShipmentScheduleId> scheduleIds(final I_M_Delivery_Planning... plannings)
	{
		return ImmutableList.copyOf(plannings).stream().map(p -> ShipmentScheduleId.ofRepoId(p.getM_ShipmentSchedule_ID())).collect(Collectors.toList());
	}

	private List<String> printedLabelIds()
	{
		final ArgumentCaptor<CTTourLabelData> printed = ArgumentCaptor.forClass(CTTourLabelData.class);
		Mockito.verify(printer, Mockito.atLeast(0)).print(printed.capture());
		return printed.getAllValues().stream().map(CTTourLabelData::getLabelId).collect(Collectors.toList());
	}

	private static List<I_CT_TourLabel> allLabels()
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_TourLabel.class).create().list(I_CT_TourLabel.class);
	}
}
