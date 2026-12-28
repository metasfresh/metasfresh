package de.metas.connecttransport.label;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.I_CT_TourLabel;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTStopJsonMapper;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.document.sequence.IDocumentNoBuilderFactory;
import de.metas.handlingunits.model.I_M_Picking_Job_Step;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.util.Services;
import org.adempiere.ad.wrapper.POJOWrapper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Locator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The tour label (AC27): one label per piece of the stop, with every field the label shows. A neutral stop of 2 orders, one line 4x and
 * one line 1x, gives 5 labels.
 */
public class CTTourLabelReportTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2027, 1, 18);
	private static final String STOP_KEY = "20270118-N-0001";
	private static final Instant PRINT_TIME = Instant.parse("2027-01-18T05:30:00Z");

	private CTTourLabelService service;
	private I_CT_Tour tour;
	private I_C_BPartner customer;
	private I_C_BPartner_Location shipTo;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// the label ID comes from the document sequence DocumentNo_CT_TourLabel (prefix T); its database function is not available here
		final AtomicInteger nextLabelNo = new AtomicInteger(1000000);
		final IDocumentNoBuilderFactory documentNoBuilderFactory = Mockito.mock(IDocumentNoBuilderFactory.class, Mockito.RETURNS_DEEP_STUBS);
		Mockito.when(documentNoBuilderFactory.forTableName(Mockito.eq(I_CT_TourLabel.Table_Name), Mockito.anyInt(), Mockito.anyInt()).setFailOnError(true).build())
				.thenAnswer(invocation -> "T" + nextLabelNo.getAndIncrement());
		Services.registerService(IDocumentNoBuilderFactory.class, documentNoBuilderFactory);

		service = new CTTourLabelService(new CTTourLabelRepository(), new CTDeliveryPlanningRepository(), new CTTourRepository());

		tour = newInstance(I_CT_Tour.class);
		tour.setTourRef("T-4711");
		saveRecord(tour);

		customer = newInstance(I_C_BPartner.class);
		customer.setValue("10045");
		customer.setName("Autohaus Muster GmbH");
		saveRecord(customer);

		shipTo = newInstance(I_C_BPartner_Location.class);
		shipTo.setC_BPartner_ID(customer.getC_BPartner_ID());
		shipTo.setBPartnerName("Autohaus Muster Filiale Nord");
		shipTo.setAddress("Hauptstr. 1\n79100 Freiburg");
		saveRecord(shipTo);
	}

	@Test
	public void stopOfTwoOrders_givesOneLabelPerPiece_withEveryField()
	{
		final I_M_Locator locatorA = locator("15/3/22/2");
		final I_M_Delivery_Planning planningA = planning("SO-1", 10, "P-100", "Winterreifen 205/55 R16", "4", "Kommission: Muster");
		pickingStep(planningA, "3", locatorA);
		pickingStep(planningA, "1", locator("15/3/22/3"));
		final I_M_Delivery_Planning planningB = planning("SO-2", 10, "P-200", "Felge 16 Zoll", "1", null);

		final List<I_CT_TourLabel> labels = service.ensureLabels(ImmutableList.of(planningA, planningB));
		final List<CTTourLabelData> data = service.getPrintData(labels, PRINT_TIME);

		assertThat(data).hasSize(5);
		assertThat(data).extracting(CTTourLabelData::getLabelId).doesNotHaveDuplicates().allMatch(id -> id.startsWith("T"));
		assertThat(data).extracting(CTTourLabelData::getPositionNo).containsExactly(1, 1, 1, 1, 2);
		assertThat(data).extracting(CTTourLabelData::getPieceNo).containsExactly(1, 2, 3, 4, 1);
		assertThat(data).extracting(CTTourLabelData::getStoragePlace).containsExactly("15/3/22/2", "15/3/22/2", "15/3/22/2", "15/3/22/3", null);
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
			assertThat(label.getPrintedAt()).isEqualTo(LocalDateTime.ofInstant(PRINT_TIME, Services.get(IOrgDAO.class).getTimeZone(OrgId.ANY)));
		}
	}

	/** the report reads these names (fields of {@code de/metas/docs/label/ct_tour_label/report.jrxml}) */
	@Test
	public void reportData_json()
	{
		final CTTourLabelData label = CTTourLabelData.builder()
				.labelId("T1000000").tourRef("T-4711").stopNo(20).positionNo(1).pieceNo(2).storagePlace("15/3/22/2")
				.customerNo("10045").customerName("Autohaus Muster").deliveryAddress("Hauptstr. 1\n79100 Freiburg")
				.orderNo("SO-1").productNo("P-100").productName("Winterreifen").qty(new BigDecimal("40")).commission("Kommission: Muster")
				.tourType("N").printedAt(LocalDateTime.of(2027, 1, 18, 6, 30))
				.build();

		assertThat(CTTourLabelReportData.toJsonString(ImmutableList.of(label))).isEqualTo("{\"labels\":[{"
				+ "\"labelId\":\"T1000000\",\"tourRef\":\"T-4711\",\"stopNo\":20,\"positionNo\":1,\"pieceNo\":2,\"storagePlace\":\"15/3/22/2\","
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
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setDocumentNo(orderNo);
		order.setC_BPartner_ID(customer.getC_BPartner_ID());
		saveRecord(order);

		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		orderLine.setC_Order_ID(order.getC_Order_ID());
		orderLine.setLine(line);
		// custom column without a generated getter: the POJO wrapper only accepts it set directly
		POJOWrapper.getWrapper(orderLine).setValue(CTStopJsonMapper.COLUMNNAME_C_OrderLine_EndCustomerReference, commission);
		saveRecord(orderLine);

		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		saveRecord(schedule);

		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setC_Order_ID(order.getC_Order_ID());
		planning.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		planning.setOrderDocumentNo(orderNo);
		planning.setProductValue(productNo);
		planning.setProductName(productName);
		planning.setPlannedLoadedQuantity(new BigDecimal(qty));
		planning.setC_BPartner_ID(customer.getC_BPartner_ID());
		planning.setC_BPartner_Location_ID(shipTo.getC_BPartner_Location_ID());
		planning.setCT_RunDate(Timestamp.valueOf(RUN_DATE.atStartOfDay()));
		planning.setCT_StopKey(STOP_KEY);
		planning.setCT_Tour_ID(tour.getCT_Tour_ID());
		planning.setCT_StopSeqNo(2);
		planning.setCT_TourType("N");
		saveRecord(planning);
		return planning;
	}

	private static I_M_Locator locator(final String value)
	{
		final I_M_Locator locator = newInstance(I_M_Locator.class);
		locator.setValue(value);
		saveRecord(locator);
		return locator;
	}

	private static void pickingStep(final I_M_Delivery_Planning planning, final String qtyToPick, final I_M_Locator locator)
	{
		final I_M_Picking_Job_Step step = newInstance(I_M_Picking_Job_Step.class);
		step.setM_ShipmentSchedule_ID(planning.getM_ShipmentSchedule_ID());
		step.setQtyToPick(new BigDecimal(qtyToPick));
		step.setPickFrom_Locator_ID(locator.getM_Locator_ID());
		saveRecord(step);
	}
}
