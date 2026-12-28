package de.metas.connecttransport.rest;

import com.google.common.collect.ImmutableList;
import de.metas.attachments.AttachmentEntryService;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.portal.CTPortalLookupService;
import de.metas.connecttransport.portal.CTPortalRepository;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.result.CTEventApplierImpl;
import de.metas.connecttransport.result.CTIssueReporter;
import de.metas.connecttransport.result.CTPendingResultRepository;
import de.metas.connecttransport.result.CTPendingResultService;
import de.metas.connecttransport.result.CTPodAttacherImpl;
import de.metas.connecttransport.result.CTPodAttachments;
import de.metas.connecttransport.result.CTShipmentAttachmentService;
import de.metas.connecttransport.result.CTShipmentTestHelper;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTPickingStartedChecker;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTRunTours;
import de.metas.connecttransport.send.CTSendRepository;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The portal lookup (AC28): an order looked up by its number, by the customer's reference or by a stop key gives every stop of the order with its
 * products, status, tour, times, result and delivery note; the proof of delivery of a stop is downloaded by its key.
 */
public class CTPortalRestControllerTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 1);
	private static final LocalDate LATER_RUN_DATE = LocalDate.of(2026, 12, 2);
	private static final int LOCATION_1 = 1000101;
	private static final String KEY_1 = "20261201-N-" + LOCATION_1 + "-D-0-12345";
	/** the stop of the remainder, one run later */
	private static final String KEY_2 = "20261202-N-" + LOCATION_1 + "-D-0-12345";
	private static final String TOUR_REF = "2026_12_01_Nachttour";
	private static final long T_ASSIGNED = 1796100000000L;
	private static final long T_FINISHED = 1796152215069L;
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 20, 0, 0);
	private static final byte[] PDF_BYTES = "%PDF-1.4 pod".getBytes(StandardCharsets.ISO_8859_1);

	private CTEventApplierImpl applier;
	private CTPodAttacherImpl attacher;
	private CTPortalRestController controller;
	private I_C_UOM uom;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the creator of an attachment entry
		SystemTime.setFixedTimeSource(NOW.atZone(SystemTime.zoneId()));
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		final AttachmentEntryService attachmentService = AttachmentEntryService.createInstanceForUnitTesting();
		final CTDeliveryPlanningRepository planningRepository = new CTDeliveryPlanningRepository();
		final CTRunLock runLock = new CTRunLock(new CTTourInstanceRepository(), planningRepository);
		final CTPendingResultRepository pendingResultRepository = new CTPendingResultRepository();
		final CTPodAttachments podAttachments = new CTPodAttachments(attachmentService);
		final CTShipmentAttachmentService shipmentAttachmentService = new CTShipmentAttachmentService(attachmentService, podAttachments, planningRepository, runLock, new CTIssueReporter());
		applier = new CTEventApplierImpl(
				planningRepository,
				new CTReEntryService(runLock, planningRepository, new CTRunTours(planningRepository, new CTTourRepository())),
				runLock,
				Mockito.mock(CTNotifier.class),
				new CTTourRepository(),
				new CTTourInstanceRepository(),
				pendingResultRepository,
				podAttachments,
				new CTIssueReporter(),
				shipmentAttachmentService,
				new CTPickingStartedChecker(PickingJobRepository.newInstanceForUnitTesting()),
				new CTSendRepository());
		attacher = new CTPodAttacherImpl(runLock, podAttachments, new CTPendingResultService(pendingResultRepository, applier), new CTIssueReporter(), shipmentAttachmentService);
		controller = new CTPortalRestController(new CTPortalLookupService(new CTPortalRepository(), podAttachments, attachmentService, new CTTourRepository()));

		uom = newInstance(I_C_UOM.class);
		uom.setX12DE355("PCE");
		uom.setUOMSymbol("Stk");
		saveRecord(uom);
		sentRun();
	}

	@AfterEach
	public void resetTime()
	{
		SystemTime.resetTimeSource();
	}

	@Nested
	class Lookup
	{
		/** A delivered stop: tour, position, expected times, result code and text, result time, delivery note, PoD, products. */
		@Test
		public void byDocumentNo_deliveredStop_everything()
		{
			final I_C_Order order = order("1001", "PO-4711");
			planning(order, "P-100", "4", KEY_1, RUN_DATE);
			deliver(KEY_1, "Vor der Garage abgestellt");

			final ResponseEntity<JsonCTPortalLookupResponse> response = controller.getByDocumentNo("1001");

			assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
			final JsonCTPortalOrder jsonOrder = onlyOrder(response);
			assertThat(jsonOrder.getDocumentNo()).isEqualTo("1001");
			assertThat(jsonOrder.getPoReference()).isEqualTo("PO-4711");
			assertThat(jsonOrder.getStops()).hasSize(1);
			final JsonCTPortalStop stop = jsonOrder.getStops().get(0);
			assertThat(stop.getOrderKey()).isEqualTo(KEY_1);
			assertThat(stop.getRunDate()).isEqualTo(RUN_DATE);
			assertThat(stop.getDeliveryDate()).isEqualTo(RUN_DATE.plusDays(1));
			assertThat(stop.getStatus()).isEqualTo(JsonCTPortalStopStatus.DELIVERED);
			assertThat(stop.getTourRef()).isEqualTo(TOUR_REF);
			assertThat(stop.getStopNo()).isEqualTo(5);
			assertThat(stop.getExpectedArrival()).isNotNull();
			assertThat(stop.getExpectedDone()).isNotNull();
			assertThat(stop.getResultCode()).isEqualTo(29999);
			assertThat(stop.getResultCodeText()).isEqualTo("Abschluss (grüner Stopp): Abstellgenehmigung");
			assertThat(stop.getResultAt()).isEqualTo(java.time.Instant.ofEpochMilli(T_FINISHED));
			assertThat(stop.getDeliveryNote()).contains("Vor der Garage abgestellt");
			assertThat(stop.isProofOfDeliveryAvailable()).isTrue();
			assertThat(stop.getProducts()).containsExactly(JsonCTPortalProduct.builder().productNo("P-100").qty(new BigDecimal("4")).uomCode("PCE").build());
		}

		/** The remainder of an order went out on a later stop: both stops, each with its own quantity. */
		@Test
		public void byDocumentNo_remainderOnALaterStop_bothStops()
		{
			final I_C_Order order = order("1002", null);
			planning(order, "P-100", "3", KEY_1, RUN_DATE);
			deliver(KEY_1, "");
			planning(order, "P-100", "1", KEY_2, LATER_RUN_DATE);

			final JsonCTPortalOrder jsonOrder = onlyOrder(controller.getByDocumentNo("1002"));

			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly(KEY_1, KEY_2);
			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getStatus).containsExactly(JsonCTPortalStopStatus.DELIVERED, JsonCTPortalStopStatus.PLANNED);
			assertThat(jsonOrder.getStops().get(1).getProducts()).extracting(JsonCTPortalProduct::getQty).containsExactly(new BigDecimal("1"));
			assertThat(jsonOrder.getStops().get(1).isProofOfDeliveryAvailable()).isFalse();
			assertThat(jsonOrder.getStops().get(1).getDeliveryNote()).isNull();
		}

		/** A stop carries the goods of all orders of the address: the lookup of one order shows only its own products. */
		@Test
		public void stopWithTwoOrders_onlyTheOrdersOwnProducts()
		{
			final I_C_Order order = order("1003", null);
			final I_C_Order otherOrder = order("1004", null);
			planning(order, "P-100", "2", KEY_1, RUN_DATE);
			planning(otherOrder, "P-200", "7", KEY_1, RUN_DATE);

			final JsonCTPortalOrder jsonOrder = onlyOrder(controller.getByDocumentNo("1003"));

			assertThat(jsonOrder.getStops()).hasSize(1);
			assertThat(jsonOrder.getStops().get(0).getProducts()).extracting(JsonCTPortalProduct::getProductNo).containsExactly("P-100");
		}

		/** An order that was not sent yet (or re-entered after a red stop): one entry without a key, with what is known. */
		@Test
		public void notOnAStop_oneEntryWithoutKey()
		{
			final I_C_Order order = order("1005", null);
			final I_M_Delivery_Planning planning = planning(order, "P-100", "2", null, null);
			planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
			planning.setCT_ResultCode(1220);
			saveRecord(planning);

			final JsonCTPortalStop stop = onlyOrder(controller.getByDocumentNo("1005")).getStops().get(0);

			assertThat(stop.getOrderKey()).isNull();
			assertThat(stop.getStatus()).isEqualTo(JsonCTPortalStopStatus.WAITING_FOR_TOUR);
			assertThat(stop.getResultCode()).isEqualTo(1220);
			assertThat(stop.getResultCodeText()).isEqualTo("Abbruch (roter Stopp): Notiz");
			assertThat(stop.getProducts()).extracting(JsonCTPortalProduct::getProductNo).containsExactly("P-100");
		}

		@Test
		public void byCustomerReference_POReference()
		{
			final I_C_Order order = order("1006", "PO-0815");
			planning(order, "P-100", "4", KEY_1, RUN_DATE);

			assertThat(onlyOrder(controller.getByCustomerReference("PO-0815")).getDocumentNo()).isEqualTo("1006");
		}

		/** A reference the customer used on two orders: both. */
		@Test
		public void byCustomerReference_twoOrders_both()
		{
			order("1007", "PO-SAME");
			order("1008", "PO-SAME");

			final ResponseEntity<JsonCTPortalLookupResponse> response = controller.getByCustomerReference("PO-SAME");

			assertThat(response.getBody().getOrders()).extracting(JsonCTPortalOrder::getDocumentNo).containsExactly("1007", "1008");
		}

		/** The key as in the file ({@code Z_} prefix, any case): every order on that stop, with all its stops. */
		@Test
		public void byOrderKey_withSidePrefixAnyCase_ordersOfTheStopWithAllTheirStops()
		{
			final I_C_Order order = order("1009", null);
			planning(order, "P-100", "3", KEY_1, RUN_DATE);
			planning(order, "P-100", "1", KEY_2, LATER_RUN_DATE);
			order("1010", null); // not on the stop

			final JsonCTPortalOrder jsonOrder = onlyOrder(controller.getByOrderKey("z_" + KEY_2.toLowerCase()));

			assertThat(jsonOrder.getDocumentNo()).isEqualTo("1009");
			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly(KEY_1, KEY_2);
		}

		@Test
		public void unknown_404()
		{
			order("1011", "PO-1");

			assertThat(controller.getByDocumentNo("9999").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(controller.getByCustomerReference("PO-unknown").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(controller.getByOrderKey(KEY_2).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(controller.getByOrderKey("not-a-key").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}

		/** A purchase order is no customer order of the portal. */
		@Test
		public void purchaseOrder_notFound()
		{
			final I_C_Order order = order("1012", "PO-P");
			order.setIsSOTrx(false);
			saveRecord(order);

			assertThat(controller.getByDocumentNo("1012").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(controller.getByCustomerReference("PO-P").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}
	}

	@Nested
	class ProofOfDelivery
	{
		@Test
		public void pdf_theBytesReceived()
		{
			final I_C_Order order = order("2001", null);
			planning(order, "P-100", "4", KEY_1, RUN_DATE);
			deliver(KEY_1, "");

			final ResponseEntity<byte[]> response = controller.getProofOfDelivery("Z_" + KEY_1);

			assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
			assertThat(response.getBody()).isEqualTo(PDF_BYTES);
			assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
			assertThat(response.getHeaders().getContentDisposition().getFilename()).isEqualTo("Z_" + KEY_1 + ".pdf");
		}

		@Test
		public void noPdfYet_404()
		{
			final I_C_Order order = order("2002", null);
			planning(order, "P-100", "4", KEY_1, RUN_DATE);

			assertThat(controller.getProofOfDelivery(KEY_1).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(controller.getProofOfDelivery(KEY_2).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(controller.getProofOfDelivery("not-a-key").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}
	}

	private static JsonCTPortalOrder onlyOrder(final ResponseEntity<JsonCTPortalLookupResponse> response)
	{
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getOrders()).hasSize(1);
		return response.getBody().getOrders().get(0);
	}

	/** {@code tour_assigned}, then {@code order_finished} with its PDF */
	private void deliver(final String key, final String driverText)
	{
		applier.applyAll(ImmutableList.of(JsonCTEvent.builder()
				.eventType("tour_assigned").eventTimestamp(T_ASSIGNED).orderKey(key).side("Z").stopPosition(5).tourRef(TOUR_REF)
				.driverName("driver.one").driverEMail("").tourStart("").etaArrived("17:28").etaDone("17:33")
				.resultCode("3050").resultText("").pdfFileName("")
				.build()));
		attacher.attach("Z_" + key + ".pdf", PDF_BYTES);
		applier.applyAll(ImmutableList.of(JsonCTEvent.builder()
				.eventType("order_finished").eventTimestamp(T_FINISHED).orderKey(key).side("Z")
				.resultCode("29999").resultText(driverText).resultSignee("").pdfFileName("Z_" + key + ".pdf")
				.build()));
	}

	private static I_C_Order order(final String documentNo, final String poReference)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setDocumentNo(documentNo);
		order.setPOReference(poReference);
		order.setIsSOTrx(true);
		saveRecord(order);
		return order;
	}

	private I_M_Delivery_Planning planning(final I_C_Order order, final String productNo, final String qty, final String stopKey, final LocalDate runDate)
	{
		final I_M_Product product = newInstance(I_M_Product.class);
		product.setValue(productNo);
		product.setC_UOM_ID(uom.getC_UOM_ID());
		saveRecord(product);

		final I_M_Delivery_Planning planning = stopKey != null
				? CTShipmentTestHelper.stopPlanning(stopKey, runDate, runDate.plusDays(1))
				: newPlanningOfOwnSchedule();
		planning.setC_Order_ID(order.getC_Order_ID());
		planning.setM_Product_ID(product.getM_Product_ID());
		planning.setPlannedLoadedQuantity(new BigDecimal(qty));
		planning.setC_UOM_ID(uom.getC_UOM_ID());
		saveRecord(planning);
		return planning;
	}

	/** an outgoing planning that is on no stop */
	private static I_M_Delivery_Planning newPlanningOfOwnSchedule()
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		saveRecord(schedule);
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		return planning;
	}

	/** The night runs of {@link #RUN_DATE} and {@link #LATER_RUN_DATE}: their tour instances and first sends, through which a {@code tour_assigned} finds the run */
	private static void sentRun()
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setTourType(X_CT_Send.CT_TOURTYPE_Night);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);
		for (final LocalDate runDate : ImmutableList.of(RUN_DATE, LATER_RUN_DATE))
		{
			final I_M_Tour_Instance instance = new CTTourInstanceRepository().getOrCreateByRun(CTRun.of(runDate, CTTourType.NIGHT, runDate.plusDays(1)));
			instance.setAD_Org_ID(AdempiereTestHelper.createOrgWithTimeZone(ZoneId.of("Europe/Berlin")).getRepoId());
			saveRecord(instance);

			final I_CT_Send send = newInstance(I_CT_Send.class);
			send.setCT_RunDate(TimeUtil.asTimestamp(runDate));
			send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
			send.setDeliveryDate(TimeUtil.asTimestamp(runDate.plusDays(1)));
			send.setM_Tour_Instance_ID(instance.getM_Tour_Instance_ID());
			saveRecord(send);
		}
	}
}
