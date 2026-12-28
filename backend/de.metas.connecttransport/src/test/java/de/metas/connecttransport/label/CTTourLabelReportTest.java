package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.handlingunits.model.I_M_Picking_Job;
import de.metas.handlingunits.model.I_M_Picking_Job_Step;
import de.metas.handlingunits.model.X_M_Picking_Job;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Warehouse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.TimeZone;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The tour label: one label per piece of the stop, with every field the label shows. A neutral stop of 2 orders, one line 4x and
 * one line 1x, gives 5 labels.
 */
public class CTTourLabelReportTest
{
	private static final String STOP_KEY = "20270118-N-0001";
	private static final Instant PRINT_TIME = Instant.parse("2027-01-18T05:30:00Z");

	private TimeZone jvmTimeZoneBackup;
	private CTTourLabelService service;
	private CTTourLabelTestData testData;
	private I_CT_Tour tour;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		jvmTimeZoneBackup = TimeZone.getDefault();
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin")); // the organization's time zone falls back to the JVM's here
		testData = new CTTourLabelTestData();
		service = CTTourLabelServiceTest.newService(Mockito.mock(CTTourLabelPrinter.class), Mockito.mock(CTNotifier.class));
		tour = CTTourLabelTestData.tour("T-4711");
	}

	@AfterEach
	public void restoreTimeZone()
	{
		TimeZone.setDefault(jvmTimeZoneBackup);
	}

	@Test
	public void stopOfTwoOrders_givesOneLabelPerPiece_withEveryField()
	{
		final I_M_Locator locatorA = locator("A-01-02");
		final I_M_Delivery_Planning planningA = planning("SO-1", 10, "P-100", "Winterreifen 205/55 R16", "4", "Kommission: Muster");
		final I_M_Picking_Job job = pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress);
		pickingStep(job, planningA, "3", locatorA);
		pickingStep(job, planningA, "1", locator("A-01-03"));
		final I_M_Delivery_Planning planningB = planning("SO-2", 10, "P-200", "Felge 16 Zoll", "1", null);

		final List<I_CT_TourLabel> labels = service.ensureLabels(ImmutableList.of(planningA, planningB));
		final List<CTTourLabelData> data = service.getPrintData(labels, PRINT_TIME);

		assertThat(data).hasSize(5);
		assertThat(data).extracting(CTTourLabelData::getLabelId).doesNotHaveDuplicates().allMatch(id -> id.startsWith("T"));
		assertThat(data).extracting(CTTourLabelData::getPositionNo).containsExactly(1, 1, 1, 1, 2);
		assertThat(data).extracting(CTTourLabelData::getPieceNo).containsExactly(1, 2, 3, 4, 1);
		assertThat(data).extracting(CTTourLabelData::getStoragePlace).containsExactly("A-01-02", "A-01-02", "A-01-02", "A-01-03", null);
		assertThat(data).extracting(CTTourLabelData::getOrderNo).containsExactly("SO-1", "SO-1", "SO-1", "SO-1", "SO-2");
		assertThat(data).extracting(CTTourLabelData::getProductNo).containsExactly("P-100", "P-100", "P-100", "P-100", "P-200");
		assertThat(data).extracting(CTTourLabelData::getProductName).containsExactly("Winterreifen 205/55 R16", "Winterreifen 205/55 R16", "Winterreifen 205/55 R16", "Winterreifen 205/55 R16", "Felge 16 Zoll");
		assertThat(data).extracting(d -> d.getQty().toPlainString()).containsExactly("4", "4", "4", "4", "1");
		assertThat(data).extracting(CTTourLabelData::getCommission).containsExactly("Kommission: Muster", "Kommission: Muster", "Kommission: Muster", "Kommission: Muster", null);
		for (final CTTourLabelData label : data)
		{
			assertThat(label.getTourRef()).isEqualTo("T-4711");
			assertThat(label.getStopNo()).isEqualTo(20);
			assertThat(label.getCustomerNo()).isEqualTo("10045");
			assertThat(label.getCustomerName()).isEqualTo("Autohaus Muster Filiale Nord");
			assertThat(label.getDeliveryAddress()).isEqualTo("Hauptstr. 1\n79100 Freiburg");
			assertThat(label.getTourType()).isEqualTo("N");
			assertThat(label.getPrintedAt()).as("05:30 UTC in Berlin").isEqualTo(LocalDateTime.of(2027, 1, 18, 6, 30));
		}
	}

	/** ordered 4, only 2 in stock: the file sent 2, so 2 labels, each saying 2; also once the 2 are picked (the quantity to deliver is 0 then) */
	@Test
	public void partialStock_labelsOfTheQuantitySent()
	{
		final I_M_Delivery_Planning planning = planning("SO-1", 10, "P-100", "Winterreifen", "4", null);
		CTTourLabelTestData.sent(planning, "2");
		CTTourLabelTestData.picked(planning, "2");

		final List<CTTourLabelData> data = service.getPrintData(service.ensureLabels(ImmutableList.of(planning)), PRINT_TIME);

		assertThat(data).hasSize(2);
		assertThat(data).extracting(d -> d.getQty().toPlainString()).containsExactly("2", "2");
	}

	/**
	 * the remainder of a partial delivery: the delivered planning keeps its labels, the remainder gets a new planning of the schedule (lock
	 * release) and, sent with the open quantity, labels of its own (new label IDs)
	 */
	@Test
	public void remainderOfAPartialDelivery_labelsOfItsOwn()
	{
		final I_M_Delivery_Planning planning = planning("SO-1", 10, "P-100", "Winterreifen", "4", null);
		CTTourLabelTestData.sent(planning, "3");
		final List<I_CT_TourLabel> first = service.ensureLabels(ImmutableList.of(planning));

		final I_M_Delivery_Planning remainder = InterfaceWrapperHelper.copy().setFrom(planning).copyToNew(I_M_Delivery_Planning.class);
		remainder.setPlannedLoadedQuantity(BigDecimal.ONE);
		saveRecord(remainder);
		CTTourLabelTestData.sent(remainder, "1");

		final List<I_CT_TourLabel> remainderLabels = service.ensureLabels(ImmutableList.of(remainder));

		assertThat(first).extracting(I_CT_TourLabel::getCT_PieceNo).containsExactly(1, 2, 3);
		assertThat(remainderLabels).hasSize(1);
		assertThat(remainderLabels.get(0).getDocumentNo()).isNotIn(first.stream().map(I_CT_TourLabel::getDocumentNo).collect(Collectors.toList()));
		assertThat(service.getPrintData(remainderLabels, PRINT_TIME)).extracting(d -> d.getQty().toPlainString()).containsExactly("1");
		assertThat(service.ensureLabels(ImmutableList.of(planning))).as("the delivered planning is no current one").isEmpty();
	}

	/** a snapshot line from before the quantity was kept: the planning's quantity counts */
	@Test
	public void snapshotWithoutQty_planningQtyCounts()
	{
		final I_M_Delivery_Planning planning = planning("SO-1", 10, "P-100", "Winterreifen", "3", null);
		CTTourLabelTestData.sent(planning, null);

		final List<CTTourLabelData> data = service.getPrintData(service.ensureLabels(ImmutableList.of(planning)), PRINT_TIME);

		assertThat(data).extracting(d -> d.getQty().toPlainString()).containsExactly("3", "3", "3");
	}

	/** the position counts products within the stop: one product on two orders is one position */
	@Test
	public void sameProductOnTwoOrders_onePosition()
	{
		final I_M_Delivery_Planning planningA = planning("SO-1", 10, "P-100", "Winterreifen", "2", null);
		final I_M_Delivery_Planning planningB = planning("SO-2", 10, "P-100", "Winterreifen", "1", null);
		final I_M_Delivery_Planning planningC = planning("SO-2", 20, "P-200", "Felge", "1", null);

		final List<CTTourLabelData> data = service.getPrintData(service.ensureLabels(ImmutableList.of(planningA, planningB, planningC)), PRINT_TIME);

		assertThat(data).extracting(CTTourLabelData::getOrderNo).containsExactly("SO-1", "SO-1", "SO-2", "SO-2");
		assertThat(data).extracting(CTTourLabelData::getPositionNo).containsExactly(1, 1, 1, 2);
	}

	/** a schedule with another partner / location than its order line: the label shows the ones Connect-Transport is sent */
	@Test
	public void overriddenPartnerAndLocation_shownAsSent()
	{
		final I_M_Delivery_Planning planning = planning("SO-1", 10, "P-100", "Winterreifen", "1", null);
		final I_C_BPartner otherCustomer = newInstance(I_C_BPartner.class);
		otherCustomer.setValue("20077");
		otherCustomer.setName("Reifen Beispiel AG");
		saveRecord(otherCustomer);
		final I_C_BPartner_Location otherShipTo = newInstance(I_C_BPartner_Location.class);
		otherShipTo.setC_BPartner_ID(otherCustomer.getC_BPartner_ID());
		otherShipTo.setBPartnerName("Reifen Beispiel Lager");
		otherShipTo.setAddress("Industriestr. 9\n68159 Mannheim");
		saveRecord(otherShipTo);
		final I_M_ShipmentSchedule schedule = CTTourLabelTestData.schedule(planning);
		schedule.setC_BPartner_Override_ID(otherCustomer.getC_BPartner_ID());
		schedule.setC_BP_Location_Override_ID(otherShipTo.getC_BPartner_Location_ID());
		saveRecord(schedule);

		final CTTourLabelData data = service.getPrintData(service.ensureLabels(ImmutableList.of(planning)), PRINT_TIME).get(0);

		assertThat(data.getCustomerNo()).isEqualTo("20077");
		assertThat(data.getCustomerName()).isEqualTo("Reifen Beispiel Lager");
		assertThat(data.getDeliveryAddress()).isEqualTo("Industriestr. 9\n68159 Mannheim");
	}

	/** the report reads these names (fields of {@code de/metas/docs/label/ct_tour_label/report.jrxml}) */
	@Test
	public void reportData_json()
	{
		final CTTourLabelData label = CTTourLabelData.builder()
				.labelId("T1000000").tourRef("T-4711").stopNo(20).positionNo(1).pieceNo(2).storagePlace("A-01-02")
				.customerNo("10045").customerName("Autohaus Muster").deliveryAddress("Hauptstr. 1\n79100 Freiburg")
				.orderNo("SO-1").productNo("P-100").productName("Winterreifen").qty(new BigDecimal("40")).commission("Kommission: Muster")
				.tourType("N").printedAt(LocalDateTime.of(2027, 1, 18, 6, 30))
				.build();

		assertThat(CTTourLabelReportData.toJsonString(ImmutableList.of(label))).isEqualTo("{\"labels\":[{"
				+ "\"labelId\":\"T1000000\",\"tourRef\":\"T-4711\",\"stopNo\":20,\"positionNo\":1,\"pieceNo\":2,\"storagePlace\":\"A-01-02\","
				+ "\"customerNo\":\"10045\",\"customerName\":\"Autohaus Muster\",\"deliveryAddress\":\"Hauptstr. 1\\n79100 Freiburg\","
				+ "\"orderNo\":\"SO-1\",\"productNo\":\"P-100\",\"productName\":\"Winterreifen\",\"qty\":40,\"commission\":\"Kommission: Muster\","
				+ "\"tourType\":\"N\",\"printedAt\":\"2027-01-18T06:30:00\"}]}");
	}

	@Test
	public void ensureLabels_secondCall_keepsTheLabelIds()
	{
		final I_M_Delivery_Planning planning = planning("SO-1", 10, "P-100", "Winterreifen", "4", null);

		final List<I_CT_TourLabel> first = service.ensureLabels(ImmutableList.of(planning));
		final List<I_CT_TourLabel> second = service.ensureLabels(ImmutableList.of(planning));

		assertThat(first).hasSize(4);
		assertThat(second).extracting(I_CT_TourLabel::getDocumentNo).containsExactlyElementsOf(first.stream().map(I_CT_TourLabel::getDocumentNo).collect(Collectors.toList()));
		assertThat(second).extracting(I_CT_TourLabel::getCT_TourLabel_ID).containsExactlyElementsOf(first.stream().map(I_CT_TourLabel::getCT_TourLabel_ID).collect(Collectors.toList()));
	}

	private I_M_Delivery_Planning planning(final String orderNo, final int line, final String productNo, final String productName, final String qty, final String commission)
	{
		return testData.planning(testData.order(orderNo), line, STOP_KEY, tour, 2, productNo, productName, qty, commission);
	}

	/** an aborted picking job keeps its steps: they do not say where the pieces are picked from now */
	@Test
	public void storagePlace_fromTheNewestPickingJobThatIsNotVoided()
	{
		final I_M_Delivery_Planning planning = planning("SO-1", 10, "P-100", "Winterreifen", "1", null);
		pickingStep(pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress), planning, "1", locator("OLD-1"));
		pickingStep(pickingJob(X_M_Picking_Job.DOCSTATUS_Voided), planning, "1", locator("VOIDED-1"));
		pickingStep(pickingJob(X_M_Picking_Job.DOCSTATUS_InProgress), planning, "1", locator("NEW-1"));
		pickingStep(pickingJob(X_M_Picking_Job.DOCSTATUS_Voided), planning, "1", locator("VOIDED-2"));

		final List<CTTourLabelData> data = service.getPrintData(service.ensureLabels(ImmutableList.of(planning)), PRINT_TIME);

		assertThat(data).extracting(CTTourLabelData::getStoragePlace).containsExactly("NEW-1");
	}

	private static I_M_Locator locator(final String value)
	{
		final I_M_Warehouse warehouse = newInstance(I_M_Warehouse.class);
		saveRecord(warehouse);
		final I_M_Locator locator = newInstance(I_M_Locator.class);
		locator.setM_Warehouse_ID(warehouse.getM_Warehouse_ID());
		locator.setValue(value);
		saveRecord(locator);
		return locator;
	}

	private static I_M_Picking_Job pickingJob(final String docStatus)
	{
		final I_M_Picking_Job job = newInstance(I_M_Picking_Job.class);
		job.setDocStatus(docStatus);
		saveRecord(job);
		return job;
	}

	private static void pickingStep(final I_M_Picking_Job job, final I_M_Delivery_Planning planning, final String qtyToPick, final I_M_Locator locator)
	{
		final I_M_Picking_Job_Step step = newInstance(I_M_Picking_Job_Step.class);
		step.setM_Picking_Job_ID(job.getM_Picking_Job_ID());
		step.setM_ShipmentSchedule_ID(planning.getM_ShipmentSchedule_ID());
		step.setQtyToPick(new BigDecimal(qtyToPick));
		step.setPickFrom_Locator_ID(locator.getM_Locator_ID());
		saveRecord(step);
	}
}
