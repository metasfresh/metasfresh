package de.metas.connecttransport.rest;

import com.google.common.collect.ImmutableList;
import de.metas.attachments.AttachmentEntryService;
import de.metas.common.util.time.SystemTime;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import de.metas.organization.OrgId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.service.ClientId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.X_C_Order;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.portal.CTPortalLookupService;
import de.metas.connecttransport.portal.CTPortalRepository;
import de.metas.connecttransport.portal.json.JsonCTPortalLookupResponse;
import de.metas.connecttransport.portal.json.JsonCTPortalOrder;
import de.metas.connecttransport.portal.json.JsonCTPortalProduct;
import de.metas.connecttransport.portal.json.JsonCTPortalStop;
import de.metas.connecttransport.portal.json.JsonCTPortalStopStatus;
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
import org.adempiere.model.InterfaceWrapperHelper;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The portal lookup: an order looked up by its number, by the customer's reference or by a stop key gives every stop of the order with its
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
	/** a stop of the day tour of {@link #RUN_DATE} */
	private static final String DAY_KEY = "20261201-T-" + LOCATION_1 + "-D-0-12345";
	private static final String TOUR_REF = "2026_12_01_Nachttour";
	private static final long T_ASSIGNED = 1796100000000L;
	private static final long T_FINISHED = 1796152215069L;
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 20, 0, 0);
	private static final byte[] PDF_BYTES = "%PDF-1.4 pod".getBytes(StandardCharsets.ISO_8859_1);

	private CTEventApplierImpl applier;
	private CTPodAttacherImpl attacher;
	private CTPortalRestController controller;
	private I_C_UOM uom;
	private I_C_BPartner customer;
	private final Map<String, I_M_Product> products = new HashMap<>();

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setContext(Env.getCtx(), Env.CTXNAME_AD_User_ID, 100); // the creator of an attachment entry
		SystemTime.setFixedTimeSource(NOW.atZone(SystemTime.zoneId()));
		CTShipmentTestHelper.registerNoteLanguage("de_DE");
		// no legacy attachments to migrate, as on a running server after its startup check: the attachments are read in batches
		Services.get(ISysConfigBL.class).setValue("de.metas.attachments.migration.ExistRecordsToMigrate", false, ClientId.SYSTEM, OrgId.ANY);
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
		customer = newInstance(I_C_BPartner.class);
		customer.setValue("K-100");
		saveRecord(customer);
		sentRun();
	}

	@AfterEach
	public void resetTime()
	{
		SystemTime.resetTimeSource();
	}

	/** The lookup by the metasfresh order no. */
	@Nested
	class ByDocumentNo
	{
		/** A delivered stop: tour, position, expected times, result code and text, result time, delivery note, PoD, products. */
		@Test
		public void byDocumentNo_deliveredStop_everything()
		{
			final I_C_Order order = order("1001", "PO-4711");
			planning(order, "P-100", "4", KEY_1, RUN_DATE);
			deliver(KEY_1, "Vor der Garage abgestellt");

			final ResponseEntity<JsonCTPortalLookupResponse> response = byDocumentNo("1001");

			assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
			final JsonCTPortalOrder jsonOrder = onlyOrder(response);
			assertThat(jsonOrder.getDocumentNo()).isEqualTo("1001");
			assertThat(jsonOrder.getPoReference()).isEqualTo("PO-4711");
			assertThat(jsonOrder.getBpartnerNo()).isEqualTo("K-100");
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
			assertThat(stop.getResultAt()).isEqualTo(Instant.ofEpochMilli(T_FINISHED));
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

			final JsonCTPortalOrder jsonOrder = onlyOrder(byDocumentNo("1002"));

			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly(KEY_1, KEY_2);
			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getStatus).containsExactly(JsonCTPortalStopStatus.DELIVERED, JsonCTPortalStopStatus.PLANNED);
			assertThat(jsonOrder.getStops().get(1).getProducts()).extracting(JsonCTPortalProduct::getQty).containsExactly(new BigDecimal("1"));
			assertThat(jsonOrder.getStops().get(1).isProofOfDeliveryAvailable()).isFalse();
			assertThat(jsonOrder.getStops().get(1).getDeliveryNote()).isNull();
		}
	}

	/** The lookup by the customer's own references: POReference or ExternalId. */
	@Nested
	class ByCustomerReference
	{
		@Test
		public void byCustomerReference_POReference()
		{
			final I_C_Order order = order("1006", "PO-0815");
			planning(order, "P-100", "4", KEY_1, RUN_DATE);

			assertThat(onlyOrder(byCustomerReference("PO-0815")).getDocumentNo()).isEqualTo("1006");
		}

		/** The customer's supplier order reference arrives as the order candidate's external header id: it is found too, and is in the answer. */
		@Test
		public void byCustomerReference_externalId()
		{
			final I_C_Order order = order("1022", "PO-OTHER");
			order.setExternalId("SOR-4711");
			saveRecord(order);
			planning(order, "P-100", "1", KEY_1, RUN_DATE);

			final JsonCTPortalOrder jsonOrder = onlyOrder(byCustomerReference("SOR-4711"));

			assertThat(jsonOrder.getDocumentNo()).isEqualTo("1022");
			assertThat(jsonOrder.getPoReference()).isEqualTo("PO-OTHER");
			assertThat(jsonOrder.getExternalId()).isEqualTo("SOR-4711");
		}

		/** One reference that is the POReference of one order and the external id of another: both, once each. */
		@Test
		public void byCustomerReference_POReferenceAndExternalId_bothOnce()
		{
			order("1023", "REF-1");
			final I_C_Order byExternalId = order("1024", "OTHER");
			byExternalId.setExternalId("REF-1");
			saveRecord(byExternalId);

			assertThat(byCustomerReference("REF-1").getBody().getOrders()).extracting(JsonCTPortalOrder::getDocumentNo).containsExactly("1023", "1024");
		}

		/** A reference the customer used on two orders: both. */
		@Test
		public void byCustomerReference_twoOrders_both()
		{
			order("1007", "PO-SAME");
			order("1008", "PO-SAME");

			final ResponseEntity<JsonCTPortalLookupResponse> response = byCustomerReference("PO-SAME");

			assertThat(response.getBody().getOrders()).extracting(JsonCTPortalOrder::getDocumentNo).containsExactly("1007", "1008");
		}

		/** A reference with a slash is an ordinary value. */
		@Test
		public void byCustomerReference_withSlash()
		{
			order("1019", "2026/123");

			assertThat(onlyOrder(byCustomerReference("2026/123")).getDocumentNo()).isEqualTo("1019");
		}
	
	}

	/** The lookup by the stop key. */
	@Nested
	class ByOrderKey
	{
		/** The key as in the file ({@code Z_} prefix, any case): every order on that stop, with all its stops. */
		@Test
		public void byOrderKey_withSidePrefixAnyCase_ordersOfTheStopWithAllTheirStops()
		{
			final I_C_Order order = order("1009", null);
			planning(order, "P-100", "3", KEY_1, RUN_DATE);
			planning(order, "P-100", "1", KEY_2, LATER_RUN_DATE);
			order("1010", null); // not on the stop

			final JsonCTPortalOrder jsonOrder = onlyOrder(byOrderKey("z_" + KEY_2.toLowerCase()));

			assertThat(jsonOrder.getDocumentNo()).isEqualTo("1009");
			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly(KEY_1, KEY_2);
		}

		/** Two orders on the stop: the key finds both. */
		@Test
		public void byOrderKey_twoOrdersOnTheStop_both()
		{
			planning(order("1014", null), "P-100", "1", KEY_1, RUN_DATE);
			planning(order("1015", null), "P-200", "1", KEY_1, RUN_DATE);

			assertThat(byOrderKey(KEY_1).getBody().getOrders()).extracting(JsonCTPortalOrder::getDocumentNo).containsExactly("1014", "1015");
		}
	}

	/** What every lookup answers, whatever it was looked up by. */
	@Nested
	class Lookup
	{
		/** A stop carries the goods of all orders of the address: the lookup of one order shows only its own products. */
		@Test
		public void stopWithTwoOrders_onlyTheOrdersOwnProducts()
		{
			final I_C_Order order = order("1003", null);
			final I_C_Order otherOrder = order("1004", null);
			planning(order, "P-100", "2", KEY_1, RUN_DATE);
			planning(otherOrder, "P-200", "7", KEY_1, RUN_DATE);

			final JsonCTPortalOrder jsonOrder = onlyOrder(byDocumentNo("1003"));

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

			final JsonCTPortalStop stop = onlyOrder(byDocumentNo("1005")).getStops().get(0);

			assertThat(stop.getOrderKey()).isNull();
			assertThat(stop.getStatus()).isEqualTo(JsonCTPortalStopStatus.WAITING_FOR_TOUR);
			assertThat(stop.getResultCode()).isEqualTo(1220);
			assertThat(stop.getResultCodeText()).isEqualTo("Abbruch (roter Stopp): Notiz");
			assertThat(stop.getProducts()).extracting(JsonCTPortalProduct::getProductNo).containsExactly("P-100");
		}

		@Test
		public void unknown_404()
		{
			order("1011", "PO-1");

			assertThat(byDocumentNo("9999").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(byCustomerReference("PO-unknown").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(byOrderKey(KEY_2).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(byOrderKey("not-a-key").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}

		/** A purchase order is no customer order of the portal. */
		@Test
		public void purchaseOrder_notFound()
		{
			final I_C_Order order = order("1012", "PO-P");
			order.setIsSOTrx(false);
			saveRecord(order);

			assertThat(byDocumentNo("1012").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(byCustomerReference("PO-P").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}

		/**
		 * A red stop: the order left it and is sent again on a later stop. The red stop stays listed (not delivered, its note and time), the later stop is
		 * planned without the old result, and the key of the red stop still finds the order.
		 */
		@Test
		public void redStop_thenSentAgain_bothStops_oldResultOnlyOnTheRedStop()
		{
			final I_C_Order order = order("1013", null);
			final I_M_Delivery_Planning planning = planning(order, "P-100", "2", KEY_1, RUN_DATE);
			cancel(KEY_1, "Kunde nicht angetroffen");

			final JsonCTPortalOrder afterTheCancel = onlyOrder(byDocumentNo("1013"));
			assertThat(afterTheCancel.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly(KEY_1, null);
			final JsonCTPortalStop redStop = afterTheCancel.getStops().get(0);
			assertThat(redStop.getStatus()).isEqualTo(JsonCTPortalStopStatus.FAILED);
			assertThat(redStop.getDeliveryNote()).contains("Kunde nicht angetroffen");
			assertThat(redStop.getResultAt()).isEqualTo(Instant.ofEpochMilli(T_FINISHED));
			final JsonCTPortalStop waiting = afterTheCancel.getStops().get(1);
			assertThat(waiting.getStatus()).isEqualTo(JsonCTPortalStopStatus.WAITING_FOR_TOUR);
			assertThat(waiting.getResultCode()).isEqualTo(1220);

			// the next run sends it again
			refresh(planning);
			planning.setCT_StopKey(KEY_2);
			planning.setCT_RunDate(TimeUtil.asTimestamp(LATER_RUN_DATE));
			planning.setCT_DeliveryDate(TimeUtil.asTimestamp(LATER_RUN_DATE.plusDays(1)));
			planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
			saveRecord(planning);
			sentInTheFinalSend(planning, LATER_RUN_DATE);

			final JsonCTPortalOrder sentAgain = onlyOrder(byDocumentNo("1013"));
			assertThat(sentAgain.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly(KEY_1, KEY_2);
			assertThat(sentAgain.getStops().get(0).getStatus()).isEqualTo(JsonCTPortalStopStatus.FAILED);
			final JsonCTPortalStop laterStop = sentAgain.getStops().get(1);
			assertThat(laterStop.getStatus()).isEqualTo(JsonCTPortalStopStatus.PLANNED);
			assertThat(laterStop.getResultCode()).isNull();
			assertThat(laterStop.getResultAt()).isNull();
			assertThat(onlyOrder(byOrderKey(KEY_1)).getDocumentNo()).isEqualTo("1013");
		}

		/** A key that never reached Connect-Transport (failed final send), or that the order left before its run was driven, is no delivery. */
		@Test
		public void leftKeys_notDrivenOrNeverSent_notListed()
		{
			final I_C_Order order = order("1020", null);
			final I_M_Delivery_Planning failedSend = planningOnNoStop(order);
			failedSend.setCT_StopKey(KEY_1);
			saveRecord(failedSend);
			inAFailedFinalSend(failedSend, RUN_DATE);
			final I_M_Delivery_Planning notDriven = planning(order, "P-200", "1", KEY_2, LATER_RUN_DATE); // the run of today, not driven yet

			// both leave their keys: re-entered / re-uploaded under another key
			for (final I_M_Delivery_Planning planning : ImmutableList.of(failedSend, notDriven))
			{
				planning.setCT_StopKey(null);
				planning.setCT_RunDate(null);
				planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
				saveRecord(planning);
			}

			final JsonCTPortalOrder jsonOrder = onlyOrder(byDocumentNo("1020"));

			assertThat(jsonOrder.getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly((String)null);
		}

		/**
		 * Two orders in one answer, on the same stop: order A left the stop before its tour day was over, order B stayed and was delivered. A does not get
		 * B's stop (with B's note and PDF) as a past stop of its own: attachments count only for the order whose plannings they are on.
		 */
		@Test
		public void twoOrdersInOneAnswer_attachmentsOfTheOtherOrderDoNotCount()
		{
			final I_C_Order orderA = order("1025", "REF-SHARED");
			final I_C_Order orderB = order("1026", "REF-SHARED");
			final I_M_Delivery_Planning planningA = planning(orderA, "P-100", "1", KEY_2, LATER_RUN_DATE); // the run of today: not driven yet
			planning(orderB, "P-200", "2", KEY_2, LATER_RUN_DATE);
			planningA.setCT_StopKey(null);
			planningA.setCT_RunDate(null);
			planningA.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
			saveRecord(planningA);
			deliver(KEY_2, "Beim Nachbarn abgegeben");

			final List<JsonCTPortalOrder> orders = byCustomerReference("REF-SHARED").getBody().getOrders();

			assertThat(orders).extracting(JsonCTPortalOrder::getDocumentNo).containsExactly("1025", "1026");
			assertThat(orders.get(0).getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly((String)null);
			final JsonCTPortalStop stopOfB = orders.get(1).getStops().get(0);
			assertThat(stopOfB.getOrderKey()).isEqualTo(KEY_2);
			assertThat(stopOfB.getDeliveryNote()).contains("Beim Nachbarn abgegeben");
			assertThat(stopOfB.isProofOfDeliveryAvailable()).isTrue();
		}

		/** A day tour drives on its delivery date: a key it left before that day is no delivery yet, though its run date is over. */
		@Test
		public void leftKeyOfADayTour_beforeItsDeliveryDate_notListed()
		{
			final I_C_Order order = order("1021", null);
			final I_M_Delivery_Planning planning = planningOnNoStop(order);
			planning.setCT_StopKey(DAY_KEY);
			saveRecord(planning);
			inADayTourFinalSend(planning, RUN_DATE, NOW.toLocalDate().plusDays(1));
			planning.setCT_StopKey(null);
			planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_O);
			saveRecord(planning);

			assertThat(onlyOrder(byDocumentNo("1021")).getStops()).extracting(JsonCTPortalStop::getOrderKey).containsExactly((String)null);
		}

		/** Two lines of one product on the stop: one product line with the sum. An inactive planning does not count. */
		@Test
		public void sameProductTwice_summed_inactivePlanningIgnored()
		{
			final I_C_Order order = order("1016", null);
			planning(order, "P-100", "2", KEY_1, RUN_DATE);
			planning(order, "P-100", "3", KEY_1, RUN_DATE);
			final I_M_Delivery_Planning inactive = planning(order, "P-100", "7", KEY_1, RUN_DATE);
			inactive.setIsActive(false);
			saveRecord(inactive);

			final JsonCTPortalStop stop = onlyOrder(byDocumentNo("1016")).getStops().get(0);

			assertThat(stop.getProducts()).extracting(JsonCTPortalProduct::getQty).containsExactly(new BigDecimal("5"));
		}

		/** An order of another client, or not completed: not found. */
		@Test
		public void otherClientOrDraft_notFound()
		{
			final I_C_Order otherClient = order("1017", "PO-X");
			InterfaceWrapperHelper.setValue(otherClient, I_C_Order.COLUMNNAME_AD_Client_ID, Env.getAD_Client_ID() + 1);
			saveRecord(otherClient);
			final I_C_Order draft = order("1018", "PO-D");
			draft.setDocStatus(X_C_Order.DOCSTATUS_Drafted);
			saveRecord(draft);

			assertThat(byDocumentNo("1017").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(byCustomerReference("PO-X").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
			assertThat(byDocumentNo("1018").getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}

		/** Exactly one of the parameters. */
		@Test
		public void notExactlyOneParameter_400()
		{
			assertThat(controller.getOrders(null, null, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
			assertThat(controller.getOrders(null, null, null).getBody())
					.isInstanceOfSatisfying(JsonError.class, error -> assertThat(error.getErrors().get(0).getMessage()).contains("documentNo, customerReference, orderKey"));
			assertThat(controller.getOrders(" ", null, null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
			assertThat(controller.getOrders("1", "PO", null).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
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

		/** The PDF of an order the portal cannot look up (voided here) is not handed out either. */
		@Test
		public void orderVoided_404()
		{
			final I_C_Order order = order("2003", null);
			planning(order, "P-100", "4", KEY_1, RUN_DATE);
			deliver(KEY_1, "");
			order.setDocStatus(X_C_Order.DOCSTATUS_Voided);
			saveRecord(order);

			assertThat(controller.getProofOfDelivery(KEY_1).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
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

	private ResponseEntity<JsonCTPortalLookupResponse> byDocumentNo(final String documentNo)
	{
		return lookup(documentNo, null, null);
	}

	private ResponseEntity<JsonCTPortalLookupResponse> byCustomerReference(final String customerReference)
	{
		return lookup(null, customerReference, null);
	}

	private ResponseEntity<JsonCTPortalLookupResponse> byOrderKey(final String orderKey)
	{
		return lookup(null, null, orderKey);
	}

	/** the answer of a lookup; its body is a {@link JsonCTPortalLookupResponse} except for a 400 */
	@SuppressWarnings("unchecked")
	private ResponseEntity<JsonCTPortalLookupResponse> lookup(final String documentNo, final String customerReference, final String orderKey)
	{
		return (ResponseEntity<JsonCTPortalLookupResponse>)controller.getOrders(documentNo, customerReference, orderKey);
	}

	private static JsonCTPortalOrder onlyOrder(final ResponseEntity<JsonCTPortalLookupResponse> response)
	{
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getBody().getOrders()).hasSize(1);
		return response.getBody().getOrders().get(0);
	}

	/** {@code tour_assigned}, then {@code order_cancelled} (red stop) with the driver's text */
	private void cancel(final String key, final String driverText)
	{
		applier.applyAll(ImmutableList.of(tourAssigned(key)));
		applier.applyAll(ImmutableList.of(JsonCTEvent.builder()
				.eventType("order_cancelled").eventTimestamp(T_FINISHED).orderKey(key).side("Z")
				.resultCode("1220").resultText(driverText).resultSignee("").pdfFileName("")
				.build()));
	}

	private static JsonCTEvent tourAssigned(final String key)
	{
		return JsonCTEvent.builder()
				.eventType("tour_assigned").eventTimestamp(T_ASSIGNED).orderKey(key).side("Z").stopPosition(5).tourRef(TOUR_REF)
				.driverName("driver.one").driverEMail("").tourStart("").etaArrived("17:28").etaDone("17:33")
				.resultCode("3050").resultText("").pdfFileName("")
				.build();
	}

	/** {@code tour_assigned}, then {@code order_finished} with its PDF */
	private void deliver(final String key, final String driverText)
	{
		applier.applyAll(ImmutableList.of(tourAssigned(key)));
		attacher.attach("Z_" + key + ".pdf", PDF_BYTES);
		applier.applyAll(ImmutableList.of(JsonCTEvent.builder()
				.eventType("order_finished").eventTimestamp(T_FINISHED).orderKey(key).side("Z")
				.resultCode("29999").resultText(driverText).resultSignee("").pdfFileName("Z_" + key + ".pdf")
				.build()));
	}

	private I_C_Order order(final String documentNo, final String poReference)
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(customer.getC_BPartner_ID());
		order.setDocStatus(X_C_Order.DOCSTATUS_Completed);
		order.setDocumentNo(documentNo);
		order.setPOReference(poReference);
		order.setIsSOTrx(true);
		saveRecord(order);
		return order;
	}

	private I_M_Delivery_Planning planning(final I_C_Order order, final String productNo, final String qty, final String stopKey, final LocalDate runDate)
	{
		final I_M_Product product = products.computeIfAbsent(productNo, value -> {
			final I_M_Product newProduct = newInstance(I_M_Product.class);
			newProduct.setValue(value);
			newProduct.setC_UOM_ID(uom.getC_UOM_ID());
			saveRecord(newProduct);
			return newProduct;
		});

		final I_M_Delivery_Planning planning = stopKey != null
				? CTShipmentTestHelper.stopPlanning(stopKey, runDate, runDate.plusDays(1))
				: newPlanningOfOwnSchedule();
		planning.setC_Order_ID(order.getC_Order_ID());
		planning.setM_Product_ID(product.getM_Product_ID());
		planning.setPlannedLoadedQuantity(new BigDecimal(qty));
		planning.setC_UOM_ID(uom.getC_UOM_ID());
		saveRecord(planning);
		if (stopKey != null)
		{
			sentInTheFinalSend(planning, runDate);
		}
		return planning;
	}

	/** the planning went out under its key in the final send of its run */
	private static void sentInTheFinalSend(final I_M_Delivery_Planning planning, final LocalDate runDate)
	{
		final I_CT_Send send = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, X_CT_Send.CT_SENDSTATUS_S)
				.create()
				.firstOnlyNotNull(I_CT_Send.class);
		snapshot(send, planning);
	}

	/** the planning is in the file of a final send of the run that failed: the file never reached Connect-Transport */
	private static void inAFailedFinalSend(final I_M_Delivery_Planning planning, final LocalDate runDate)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		send.setDeliveryDate(TimeUtil.asTimestamp(runDate.plusDays(1)));
		send.setIsCT_Final(true);
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_E);
		saveRecord(send);
		snapshot(send, planning);
	}

	/** the planning went out under its key in the final send of a day tour of the run, which drives on the delivery date */
	private static void inADayTourFinalSend(final I_M_Delivery_Planning planning, final LocalDate runDate, final LocalDate deliveryDate)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		send.setCT_TourType(X_CT_Send.CT_TOURTYPE_Day);
		send.setDeliveryDate(TimeUtil.asTimestamp(deliveryDate));
		send.setIsCT_Final(true);
		send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_S);
		saveRecord(send);
		snapshot(send, planning);
	}

	private static void snapshot(final I_CT_Send send, final I_M_Delivery_Planning planning)
	{
		final I_CT_Send_Planning sendPlanning = newInstance(I_CT_Send_Planning.class);
		sendPlanning.setCT_Send_ID(send.getCT_Send_ID());
		sendPlanning.setM_Delivery_Planning_ID(planning.getM_Delivery_Planning_ID());
		sendPlanning.setCT_StopKey(planning.getCT_StopKey());
		saveRecord(sendPlanning);
	}

	private I_M_Delivery_Planning planningOnNoStop(final I_C_Order order)
	{
		return planning(order, "P-100", "1", null, null);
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
			send.setIsCT_Final(true);
			send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_S);
			saveRecord(send);
		}
	}
}
