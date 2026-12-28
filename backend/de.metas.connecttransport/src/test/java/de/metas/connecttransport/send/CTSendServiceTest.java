package de.metas.connecttransport.send;

import de.metas.connecttransport.tour.CTTourRepository;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.CTTourMasterTestHelper;
import de.metas.connecttransport.send.upload.CTLateAnswer;
import de.metas.connecttransport.send.upload.CTUploadResultService;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import com.google.common.collect.ImmutableList;
import de.metas.bpartner.BPartnerLocationId;
import org.adempiere.warehouse.WarehouseId;
import com.google.common.collect.ImmutableMap;
import de.metas.bpartner.BPartnerId;
import de.metas.connecttransport.model.I_CT_DepotTimeWindow;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_CT_Tour;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.reentry.CTReEntryReason;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.send.interceptor.CT_Send;
import de.metas.connecttransport.send.interceptor.M_Delivery_Planning_CTSendSnapshot;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.json.JsonCTStopItem;
import de.metas.deliveryplanning.DeliveryInstructionRepository;
import de.metas.deliveryplanning.DeliveryInstructionService;
import de.metas.deliveryplanning.DeliveryPlanningAllocRepository;
import de.metas.deliveryplanning.DeliveryPlanningId;
import de.metas.deliveryplanning.DeliveryPlanningRepository;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.deliveryplanning.MeansOfTransportationService;
import de.metas.deliveryplanning.interceptor.M_ShipmentSchedule;
import de.metas.document.dimension.DimensionService;
import de.metas.externalsystem.ExternalSystemInvocationContext;
import de.metas.externalsystem.ExternalSystemInvocationError;
import de.metas.externalsystem.HttpUploadFailure;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import de.metas.handlingunits.model.I_M_Picking_Job_Line;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.notification.INotificationBL;
import de.metas.organization.OrgId;
import de.metas.common.util.time.SystemTime;
import de.metas.lock.api.ILock;
import de.metas.process.PInstanceId;
import de.metas.shipping.MPackageRepository;
import de.metas.shipping.ShipperId;
import de.metas.shipping.ShipperRepository;
import de.metas.shipping.ShipperTransportationDocSubTypeGuard;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.modelvalidator.IModelInterceptorRegistry;
import org.adempiere.ad.wrapper.POJOWrapper;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import javax.annotation.Nullable;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Calendar;
import org.compiere.model.I_C_NonBusinessDay;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Product_Category;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.springframework.http.HttpStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentMatcher;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.Set;
import java.util.Map;
import java.util.function.Function;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CTSendServiceTest
{
	private static final ExternalSystemEndpointId UPLOAD_ENDPOINT_ID = ExternalSystemEndpointId.ofRepoId(4711);

	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");
	// 2026-11-23 is a Monday
	private static final LocalDate MON = LocalDate.of(2026, 11, 23);
	private static final LocalDate TUE = MON.plusDays(1);
	private static final LocalDate WED = MON.plusDays(2);
	private static final LocalDate THU = MON.plusDays(3);
	private static final LocalDate FRI = MON.plusDays(4);
	private static final LocalDate NEXT_MON = MON.plusDays(7);

	private OrgId orgId;
	private I_M_Shipper ctShipper;
	private I_M_Warehouse warehouse;
	private I_M_Product product;
	private I_C_BPartner bpartner;
	private I_M_Tour nightTour;
	private I_M_Tour dayTour;

	private StubInvoker invoker;
	private CTNotifier notifier;
	private CTRunLock runLock;
	private CTSendService service;
	private CTUploadResultService uploadResults;
	private CTSendRepository sendRepository;
	private DeliveryPlanningService deliveryPlanningService;
	private CTPlanningEnsurer planningEnsurer;

	private String stubbedInvoiceEmail;
	private final List<Set<BPartnerId>> invoiceEmailLookups = new ArrayList<>();
	private final CTInvoiceEmailSource invoiceEmailSource = bpartnerIds -> {
		invoiceEmailLookups.add(bpartnerIds);
		return stubbedInvoiceEmail == null || stubbedInvoiceEmail.trim().isEmpty()
				? ImmutableMap.of()
				: bpartnerIds.stream().collect(ImmutableMap.toImmutableMap(Function.identity(), id -> stubbedInvoiceEmail));
	};

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setLoggedUserId(Env.getCtx(), UserId.METASFRESH);
		Services.registerService(INotificationBL.class, Mockito.mock(INotificationBL.class));
		Services.get(ISysConfigBL.class).setValue("de.metas.connecttransport.SpaceExcludedProductCategoryNames", "Misc", ClientId.SYSTEM, OrgId.ANY);

		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);

		final DeliveryPlanningRepository deliveryPlanningRepository = new DeliveryPlanningRepository(Mockito.mock(DimensionService.class));
		final DeliveryPlanningAllocRepository allocRepository = new DeliveryPlanningAllocRepository();
		final DeliveryInstructionService instructionService = new DeliveryInstructionService(
				deliveryPlanningRepository, allocRepository, new DeliveryInstructionRepository(Mockito.mock(DimensionService.class)), new MPackageRepository());
		deliveryPlanningService = new DeliveryPlanningService(
				Mockito.mock(ShipperRepository.class),
				deliveryPlanningRepository,
				allocRepository,
				instructionService,
				Mockito.mock(DimensionService.class),
				Mockito.mock(MeansOfTransportationService.class),
				new ShipperTransportationDocSubTypeGuard());

		planningEnsurer = new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository());
		final CTScheduleSelector selector = new CTScheduleSelector(new CTShipperShippingTypeFilter(CTMasterDataLoader.newInstanceForUnitTesting()), new CTTourMasterDeliveryDayFilter(CTMasterDataLoader.newInstanceForUnitTesting(), new CTTourInstanceRepository()), planningEnsurer, CTMasterDataLoader.newInstanceForUnitTesting());
		invoker = new StubInvoker();
		notifier = Mockito.mock(CTNotifier.class);
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		sendRepository = new CTSendRepository();
		final CTSendTestServices services = testServices().selector(selector).planningEnsurer(planningEnsurer).sendRepository(sendRepository).build();
		uploadResults = services.newUploadResultService();
		service = services.newSendService(uploadResults);

		ctShipper = newInstance(I_M_Shipper.class);
		ctShipper.setAD_Org_ID(orgId.getRepoId());
		ctShipper.setName("CT shipper");
		ctShipper.setShipperGateway(CTShipperGateway.ID.toJson());
		ctShipper.setIsCreateDeliveryPlanning(false);
		saveRecord(ctShipper);
		Services.get(ISysConfigBL.class).setValue(CTStopJsonMapper.SYSCONFIG_DropOffPermissionText, "Wie vertraglich vereinbart", ClientId.SYSTEM, OrgId.ANY);

		nightTour = tour("Nachttour", X_CT_Send.CT_TOURTYPE_Night);
		dayTour = tour("Tagtour", X_CT_Send.CT_TOURTYPE_Day);

		final I_C_Location depotLocation = newCLocation("Depotweg 1", "55500", "Depotstadt");
		warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setValue("DEPOT");
		warehouse.setName("Depot Nord");
		warehouse.setCarrierPlaceId("0-90001");
		warehouse.setC_Location_ID(depotLocation.getC_Location_ID());
		saveRecord(warehouse);

		final I_C_UOM uom = newInstance(I_C_UOM.class);
		saveRecord(uom);

		final I_C_BPartner manufacturer = newInstance(I_C_BPartner.class);
		manufacturer.setValue("MAN-1");
		manufacturer.setName("Marke GmbH");
		saveRecord(manufacturer);

		final I_M_Product_Category category = newInstance(I_M_Product_Category.class);
		category.setName("Reifen");
		saveRecord(category);

		product = newInstance(I_M_Product.class);
		product.setValue("90000001");
		product.setName("Tyre 205/55R16");
		product.setC_UOM_ID(uom.getC_UOM_ID());
		product.setM_Product_Category_ID(category.getM_Product_Category_ID());
		product.setGrossWeight(new BigDecimal("9.80"));
		product.setGTIN("4000000000017");
		product.setManufacturer_ID(manufacturer.getC_BPartner_ID());
		saveRecord(product);

		bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue("10001");
		bpartner.setName("Muster Kunde");
		bpartner.setIsShipmentPricePrinted(true);
		saveRecord(bpartner);
	}

	// ---------------------------------------------------------------- stop lifecycle

	@Test
	public void keysWrittenWithRunDate_statusO_inSnapshot()
	{
		final ScheduleBuilder s = schedule();

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning planning = currentPlanning(s);
		assertThat(planning.getCT_StopKey()).isEqualTo("20261123-N-" + s.location.getC_BPartner_Location_ID() + "-D-0-90001");
		assertThat(TimeUtil.asLocalDate(planning.getCT_RunDate())).isEqualTo(MON);
		assertThat(TimeUtil.asLocalDate(planning.getCT_DeliveryDate())).isEqualTo(TUE); // the night tour delivers the next morning
		assertThat(planning.getCT_TourType()).isEqualTo(X_CT_Send.CT_TOURTYPE_Night);
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_O);
		assertThat(planning.getCT_Send_ID()).as("the planning remembers the send that keyed it").isEqualTo(result.getSendId().getRepoId());
		assertThat(snapshotRowsOf(planning.getM_Delivery_Planning_ID())).as("in the snapshot of the send: the order is Connect-Transport relevant").isEqualTo(1);
		assertThat(new CTSendRepository().existsInSnapshotByStopKey(planning.getCT_StopKey())).as("the snapshot keeps the key as issued").isTrue();

		final I_CT_Send send = InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getCT_StopCount()).isEqualTo(1);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		assertThat(send.isCT_Final()).isFalse();
		assertThat(TimeUtil.asLocalDate(send.getCT_RunDate())).isEqualTo(MON);
		assertThat(result.getSelection().getSelected()).hasSize(1);
	}

	/** the snapshot keeps the quantity of the file (what the tour labels count): picking lowers the schedule's quantity to deliver later */
	@Test
	public void snapshot_keepsTheQuantitySent()
	{
		final ScheduleBuilder s = schedule().qtyOrdered("4").qtyToDeliver("3");

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_CT_Send_Planning snapshotLine = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, result.getSendId().getRepoId())
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, currentPlanning(s).getM_Delivery_Planning_ID())
				.create()
				.firstOnly(I_CT_Send_Planning.class);
		assertThat(snapshotLine.getQty()).isEqualByComparingTo("3");
	}

	/** the file is built from the schedules at its export: the snapshot keeps the quantity of the file as built, not the one of the send */
	@Test
	public void snapshot_keepsTheQuantityOfTheFileAsBuilt()
	{
		final ScheduleBuilder s = schedule().qtyOrdered("4").qtyToDeliver("3");
		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		s.qtyToDeliver("2"); // a recompute between the send and the export of its file

		service.getFileStopsJson(result.getSendId());

		final I_CT_Send_Planning snapshotLine = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, result.getSendId().getRepoId())
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, currentPlanning(s).getM_Delivery_Planning_ID())
				.create()
				.firstOnly(I_CT_Send_Planning.class);
		assertThat(snapshotLine.getQty()).isEqualByComparingTo("2");
	}

	@Test
	public void sendId_followsTheLatestSendThatKeysThePlanning()
	{
		final ScheduleBuilder s = schedule();

		final CTSendResult hourly = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(currentPlanning(s).getCT_Send_ID()).isEqualTo(hourly.getSendId().getRepoId());

		final CTSendResult finalSend = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		assertThat(currentPlanning(s).getCT_Send_ID()).isEqualTo(finalSend.getSendId().getRepoId()).isNotEqualTo(hourly.getSendId().getRepoId());
	}

	/**
	 * Pins the re-check inside the send transaction: the scheduler decided an hourly slot is due just before "send final now" ran; the final
	 * send committed first, then the hourly send reaches its transaction. It must neither create a send nor take the planning away from
	 * the final send, otherwise the planning is in the final file but is not locked by its success.
	 * <p>
	 * It does <b>not</b> pin the row lock that makes this ordering hold for two truly concurrent transactions: the unit-test database is
	 * in-memory and single-threaded (no row locks, no isolation between transactions), so a two-thread test cannot go red there.
	 * The lock is pinned by {@link #send_locksTheTourInstance_beforeAnythingIsWritten_andBeforeTheFinalSendRecheck()} and
	 * {@link #markSendSuccess_locksTheTourInstance_beforeTheStatusChanges()}, and exercised against Postgres by the cucumber feature.
	 */
	@Test
	public void staleHourlySend_afterPendingFinalSend_isSkipped_planningKeepsTheFinalSendLink()
	{
		final ScheduleBuilder s = schedule();
		final CTSendResult finalSend = service.send(due(MON, TUE, CTTourType.NIGHT, true));

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(currentPlanning(s).getCT_Send_ID()).isEqualTo(finalSend.getSendId().getRepoId());
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).as("no hourly send after the final one").isEqualTo(1);
	}

	@Test
	public void send_locksTheTourInstance_beforeAnythingIsWritten_andBeforeTheFinalSendRecheck()
	{
		schedule();
		Mockito.doAnswer(invocation -> {
			assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).as("no send written yet").isZero();
			// a concurrent "send final now" commits while this transaction waits for the lock: the re-check after the lock must see it
			final I_CT_Send concurrentFinal = newInstance(I_CT_Send.class);
			concurrentFinal.setCT_RunDate(TimeUtil.asTimestamp(MON));
			concurrentFinal.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
			concurrentFinal.setIsCT_Final(true);
			concurrentFinal.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_P);
			saveRecord(concurrentFinal);
			return invocation.callRealMethod();
		}).when(runLock).lock(ArgumentMatchers.any());

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		Mockito.verify(runLock, Mockito.times(1)).lock(ArgumentMatchers.any());
		assertThat(result.isSuperseded()).as("the hourly send saw the final send that appeared while it waited for the lock").isTrue();
	}

	@Test
	public void markSendSuccess_locksTheTourInstance_beforeTheStatusChanges()
	{
		// same lock order as the send transaction, so two overlapping final sends of a run cannot deadlock
		final ScheduleBuilder s = schedule();
		final CTSendResult finalSend = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		Mockito.clearInvocations(runLock);
		Mockito.doAnswer(invocation -> {
			assertThat(InterfaceWrapperHelper.load(finalSend.getSendId().getRepoId(), I_CT_Send.class).getCT_SendStatus()).as("not yet written").isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
			assertThat(currentPlanning(s).isCT_FinalSent()).as("not yet locked").isFalse();
			return invocation.callRealMethod();
		}).when(runLock).lockById(ArgumentMatchers.any(TourInstanceId.class));

		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(finalSend.getSendId().getRepoId(), I_CT_Send.class));

		Mockito.verify(runLock, Mockito.times(1)).lockById(TourInstanceId.ofRepoId(InterfaceWrapperHelper.load(finalSend.getSendId().getRepoId(), I_CT_Send.class).getM_Tour_Instance_ID()));
		assertThat(currentPlanning(s).isCT_FinalSent()).isTrue();
	}

	@Test
	public void staleHourlySend_afterSucceededFinalSend_isSkipped()
	{
		final ScheduleBuilder s = schedule();
		final CTSendResult finalSend = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(finalSend.getSendId().getRepoId(), I_CT_Send.class));

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(currentPlanning(s).getCT_Send_ID()).isEqualTo(finalSend.getSendId().getRepoId());
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).isEqualTo(1);
	}

	@Test
	public void hourlySend_ofAnotherTourTypeOrRun_isNotSkippedByAFinalSend()
	{
		schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, true));

		final CTSendResult dayHourly = service.send(due(MON, TUE, CTTourType.DAY, false));
		final CTSendResult nextRunHourly = service.send(due(TUE, WED, CTTourType.NIGHT, false));

		assertThat(dayHourly.getSendId().getRepoId()).isPositive();
		assertThat(nextRunHourly.getSendId().getRepoId()).isPositive();
	}

	@Test
	public void partlyAvailableLine_isSentWithTheAvailableQty_weightAndSpaceFollow()
	{
		schedule().qtyOrdered("4").qtyToDeliver("2");

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final List<JsonCTStop> stops = service.getStopsJson(result.getSendId());
		assertThat(stops).hasSize(1);
		assertThat(stops.get(0).getItems()).extracting(JsonCTStopItem::getQty).usingElementComparator(BigDecimal::compareTo).containsExactly(new BigDecimal("2"));
		assertThat(stops.get(0).getWeightKg()).isEqualByComparingTo("19.60"); // 2 x 9.80 kg
		assertThat(stops.get(0).getSpace()).isEqualByComparingTo("2");
	}

	@Test
	public void lineWithNothingAvailable_isNotSent_andTheFinalSendDoesNotReportIt()
	{
		final ScheduleBuilder noStock = schedule().qtyToDeliver("0");

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, true));

		assertThat(result.getSelection().getSelected()).isEmpty();
		assertThat(currentPlanningOrNull(noStock)).as("no planning keyed").satisfiesAnyOf(
				planning -> assertThat(planning).isNull(),
				planning -> assertThat(planning.getCT_StopKey()).isNull());
		Mockito.verify(notifier, Mockito.never()).notifyOnToursOfBothTourTypes(Mockito.any(), Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyOnTourWithUnsupportedFrequency(Mockito.any(), Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyWarehouseWithoutPlaceId(Mockito.any(), Mockito.any());
		Mockito.verify(notifier, Mockito.never()).notifyWithoutTourType(Mockito.any(), Mockito.any());
	}

	@Test
	public void fileItems_areInShipmentScheduleOrder_notInPlanningCreationOrder()
	{
		final ScheduleBuilder first = schedule().orderNo("ORD-1");
		final ScheduleBuilder second = schedule().orderNo("ORD-2");
		// the planning of the later schedule exists first: planning ids reversed against schedule ids
		deliveryPlanningService.generateOutgoingDeliveryPlanning(InterfaceWrapperHelper.load(second.id(), I_M_ShipmentSchedule.class));
		deliveryPlanningService.generateOutgoingDeliveryPlanning(InterfaceWrapperHelper.load(first.id(), I_M_ShipmentSchedule.class));
		assertThat(currentPlanning(second).getM_Delivery_Planning_ID()).isLessThan(currentPlanning(first).getM_Delivery_Planning_ID());

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(service.getStopsJson(result.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-1", "ORD-2");
		assertThat(service.getStopsJson(result.getSendId())).flatExtracting(JsonCTStop::getItems).extracting(JsonCTStopItem::getShipmentScheduleId)
				.containsExactly(first.id().getRepoId(), second.id().getRepoId());
	}

	@Test
	public void droppedStop_isCleared_keptStopStays()
	{
		final ScheduleBuilder kept = schedule();
		final ScheduleBuilder dropped = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning droppedPlanning = currentPlanning(dropped);
		droppedPlanning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(droppedPlanning);
		dropped.closed(true);

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning cleared = currentPlanning(dropped);
		assertThat(cleared.getCT_StopKey()).isNull();
		assertThat(cleared.getCT_RunDate()).isNull();
		assertThat(cleared.getCT_DeliveryDate()).isNull();
		assertThat(cleared.getCT_TourType()).isNull();
		assertThat(cleared.getCT_Send_ID()).isLessThanOrEqualTo(0);
		assertThat(cleared.getCT_Status()).isNull();

		assertThat(currentPlanning(kept).getCT_StopKey()).isNotNull();
	}

	/** A dropped stop leaves the tour of its run as well: a tour left without a stop is deactivated, one that keeps another stop stays active. */
	@Test
	public void droppedStop_leavesItsTour_anEmptiedTourIsDeactivated()
	{
		final ScheduleBuilder kept = schedule();
		final ScheduleBuilder dropped = schedule();
		final ScheduleBuilder droppedToo = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		final I_CT_Tour sharedTour = onNewTour(currentPlanning(dropped));
		putOnTour(currentPlanning(kept), sharedTour);
		final I_CT_Tour emptiedTour = onNewTour(currentPlanning(droppedToo));
		dropped.closed(true);
		droppedToo.closed(true);

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertLeftItsTour(currentPlanning(dropped));
		assertLeftItsTour(currentPlanning(droppedToo));
		assertThat(currentPlanning(kept).getCT_Tour_ID()).isEqualTo(sharedTour.getCT_Tour_ID());
		assertThat(refreshed(sharedTour).isActive()).as("still has a stop").isTrue();
		assertThat(refreshed(emptiedTour).isActive()).as("no stop left").isFalse();
	}

	/** A stop keyed for another run leaves the tour of the run it was on; that tour is deactivated once no stop is left on it. */
	@Test
	public void reSentForNextRun_leavesTheTourOfTheOldRun()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		final I_CT_Tour oldTour = onNewTour(currentPlanning(s));

		s.deliveryDate(TUE);
		service.send(due(TUE, WED, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning resent = currentPlanning(s);
		assertThat(TimeUtil.asLocalDate(resent.getCT_RunDate())).isEqualTo(TUE);
		assertLeftItsTour(resent);
		assertThat(refreshed(oldTour).isActive()).isFalse();
	}

	/** The same stop sent again in its run keeps its tour. */
	@Test
	public void reSentInTheSameRun_keepsItsTour()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		final I_CT_Tour tour = onNewTour(currentPlanning(s));

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(currentPlanning(s).getCT_Tour_ID()).isEqualTo(tour.getCT_Tour_ID());
		assertThat(currentPlanning(s).getCT_StopSeqNo()).isEqualTo(3);
		assertThat(refreshed(tour).isActive()).isTrue();
	}

	@Test
	public void reSentForNextRun_startsWithoutTheOldStatus()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning planning = currentPlanning(s);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(planning);

		s.deliveryDate(TUE);
		service.send(due(TUE, WED, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning resent = currentPlanning(s);
		assertThat(TimeUtil.asLocalDate(resent.getCT_RunDate())).isEqualTo(TUE);
		assertThat(resent.getCT_StopKey()).startsWith("20261124-N-");
		assertThat(resent.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_O);
	}

	/** A stop a send moves to another run is a new stop of a new run: the picking gate applies again, so the manual release for picking goes. */
	@Test
	public void reSentForNextRun_losesTheManualReleaseForPicking()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		releaseForPicking(s);

		s.deliveryDate(TUE);
		service.send(due(TUE, WED, CTTourType.NIGHT, false));

		assertThat(currentPlanning(s).getCT_PickingReleasedAt()).isNull();
	}

	/** A stop a send drops leaves its run: keyed again later, it is a new stop of a new run, so the manual release for picking goes with the drop. */
	@Test
	public void droppedThenKeyedAgain_losesTheManualReleaseForPicking()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		releaseForPicking(s);
		s.closed(true);
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		s.closed(false);

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(currentPlanning(s).getCT_StopKey()).isNotNull();
		assertThat(currentPlanning(s).getCT_PickingReleasedAt()).isNull();
	}

	/** The same stop sent again in its run, and a planning released before its first send, keep the manual release for picking. */
	@Test
	public void manualReleaseForPicking_isKept_onFirstSendAndOnResendOfTheSameRun()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		releaseForPicking(s);
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(currentPlanning(s).getCT_PickingReleasedAt()).as("same run").isNotNull();

		final ScheduleBuilder releasedBeforeSend = schedule();
		// as the manual release does before any send: it creates the planning
		final I_M_Delivery_Planning unkeyed = planningEnsurer.ensureCurrentPlannings(ImmutableList.of(releasedBeforeSend.id())).get(releasedBeforeSend.id());
		assertThat(unkeyed.getCT_StopKey()).isNull();
		unkeyed.setCT_PickingReleasedAt(RELEASED_AT);
		saveRecord(unkeyed);
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(currentPlanning(releasedBeforeSend).getCT_StopKey()).isNotNull();
		assertThat(currentPlanning(releasedBeforeSend).getCT_PickingReleasedAt()).as("released before its first send").isNotNull();
	}

	private static final Timestamp RELEASED_AT = Timestamp.valueOf(MON.atTime(21, 0));

	private void releaseForPicking(final ScheduleBuilder s)
	{
		final I_M_Delivery_Planning planning = currentPlanning(s);
		planning.setCT_PickingReleasedAt(RELEASED_AT);
		saveRecord(planning);
	}

	@Test
	public void plannedStatusIsKept_onResendOfTheSameRun()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		final I_M_Delivery_Planning planning = currentPlanning(s);
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(planning);

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_M_Delivery_Planning after = currentPlanning(s);
		assertThat(after.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_P);
	}

	@Test
	public void tourInstanceCreatedOncePerRun_andPerTourType()
	{
		schedule();
		schedule().locationTourType(X_CT_Send.CT_TOURTYPE_Day);

		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(tourInstances(nightTour)).hasSize(1);
		assertThat(TimeUtil.asLocalDate(tourInstances(nightTour).get(0).getDeliveryDate())).as("the run's delivery date").isEqualTo(TUE);

		service.send(due(MON, TUE, CTTourType.DAY, false));
		assertThat(tourInstances(nightTour)).hasSize(1);
		assertThat(tourInstances(dayTour)).hasSize(1);

		final I_CT_Send daySend = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, X_CT_Send.CT_TOURTYPE_Day).create().firstOnly(I_CT_Send.class);
		assertThat(daySend.getM_Tour_Instance_ID()).isEqualTo(tourInstances(dayTour).get(0).getM_Tour_Instance_ID());
	}

	@Test
	public void dayTour_keyOnRunDate_deliveryDateIsNextWorkingDay()
	{
		final ScheduleBuilder s = schedule().locationTourType(X_CT_Send.CT_TOURTYPE_Day).deliveryDate(NEXT_MON);

		service.send(due(FRI, NEXT_MON, CTTourType.DAY, false));

		final I_M_Delivery_Planning planning = currentPlanning(s);
		assertThat(planning.getCT_StopKey()).isEqualTo("20261127-T-" + s.location.getC_BPartner_Location_ID() + "-D-0-90001");
		assertThat(TimeUtil.asLocalDate(planning.getCT_RunDate())).isEqualTo(FRI);
		assertThat(TimeUtil.asLocalDate(planning.getCT_DeliveryDate())).isEqualTo(NEXT_MON);
		assertThat(planning.getCT_TourType()).isEqualTo(X_CT_Send.CT_TOURTYPE_Day);
	}

	// ---------------------------------------------------------------- manual re-upload after the final send

	@Test
	public void reUpload_sendsFinallySentAndLateOrders()
	{
		final ScheduleBuilder first = schedule().orderNo("ORD-A");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));
		assertThat(currentPlanning(first).isCT_FinalSent()).isTrue();
		assertThat(tourInstances(nightTour).get(0).getCT_FinalSentAt()).isNotNull();

		final ScheduleBuilder later = schedule().orderNo("ORD-B"); // order entered after the final send, also after the cut-off

		final CTSendResult reUpload = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));

		assertThat(reUpload.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactlyInAnyOrder(first.id(), later.id());
		final I_CT_Send send = InterfaceWrapperHelper.load(reUpload.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getCT_StopCount()).as("one stop per address: A and B").isEqualTo(2);
		assertThat(send.isCT_Final()).isTrue();
		assertThat(currentPlanning(later).getCT_Send_ID()).isEqualTo(reUpload.getSendId().getRepoId());
		assertThat(currentPlanning(first).getCT_Send_ID()).isEqualTo(reUpload.getSendId().getRepoId());
		assertThat(currentPlanning(first).isCT_FinalSent()).as("stays finally sent").isTrue();
	}

	@Test
	public void reUpload_leavesOutReleasedDeliveredAndClosedOrders()
	{
		final ScheduleBuilder open = schedule().orderNo("ORD-OPEN");
		final ScheduleBuilder released = schedule().orderNo("ORD-RELEASED");
		final ScheduleBuilder delivered = schedule().orderNo("ORD-DELIVERED");
		final ScheduleBuilder closed = schedule().orderNo("ORD-CLOSED");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));

		new CTReEntryService(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), new CTDeliveryPlanningRepository(), new CTTourRepository()).reset(
				ImmutableList.of(DeliveryPlanningId.ofRepoId(currentPlanning(released).getM_Delivery_Planning_ID())), CTReEntryReason.BACKOFFICE_RELEASE);
		setStatus(delivered, CTPlanningStatus.DELIVERED);
		closed.closed(true);

		final CTSendResult reUpload = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));

		assertThat(reUpload.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(open.id());
		assertThat(currentPlanning(released).getCT_Send_ID()).as("the released order is not in the re-upload").isLessThanOrEqualTo(0);
		// the file itself: the delivered / closed orders keep their stop key of the run, but they are not in this send's file
		assertThat(service.getStopsJson(reUpload.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-OPEN");
	}

	@Test
	public void reUpload_leavesOutFullyShippedButNotYetProcessedOrder()
	{
		final ScheduleBuilder open = schedule().orderNo("ORD-OPEN");
		final ScheduleBuilder shipped = schedule().orderNo("ORD-SHIPPED");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));

		// fully shipped, but the schedule is not processed yet (Processed = N, IsClosed = N): nothing left to deliver
		shipped.qtyDelivered("4").qtyToDeliver("0");

		final CTSendResult reUpload = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));

		assertThat(reUpload.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(open.id());
		assertThat(service.getStopsJson(reUpload.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-OPEN");
	}

	@Test
	public void reUpload_sendsTheFinallySentOrderWithWhatIsAvailableNow_leavesOutOneWithNothingAvailable()
	{
		final ScheduleBuilder partly = schedule().orderNo("ORD-PARTLY");
		final ScheduleBuilder gone = schedule().orderNo("ORD-GONE");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));

		// the stock was given to other orders meanwhile
		partly.qtyToDeliver("1");
		gone.qtyToDeliver("0");

		final CTSendResult reUpload = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));

		assertThat(reUpload.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(partly.id());
		final List<JsonCTStop> stops = service.getStopsJson(reUpload.getSendId());
		assertThat(stops).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-PARTLY");
		assertThat(stops.get(0).getItems()).extracting(JsonCTStopItem::getQty).usingElementComparator(BigDecimal::compareTo).containsExactly(BigDecimal.ONE);
	}

	@Test
	public void reUpload_oncePickingStartedForAnOrderOfTheRun_isRefused_noSendCreated()
	{
		final ScheduleBuilder inPicking = schedule().orderNo("ORD-A");
		schedule().orderNo("ORD-B");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));
		final I_M_Picking_Job_Line jobLine = newInstance(I_M_Picking_Job_Line.class);
		jobLine.setM_ShipmentSchedule_ID(inPicking.id().getRepoId());
		saveRecord(jobLine);
		final int sendCountBefore = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count();

		assertThatThrownBy(() -> service.reUpload(due(MON, TUE, CTTourType.NIGHT, true)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTFinalSendNow.MSG_ReUploadPickingStarted.toAD_Message());
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).as("no send created").isEqualTo(sendCountBefore);
	}

	@Test
	public void reUpload_ofARunWithoutFinalSend_isRefused()
	{
		schedule();

		assertThatThrownBy(() -> service.reUpload(due(MON, TUE, CTTourType.NIGHT, true))).isInstanceOf(AdempiereException.class);
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).as("no send created").isZero();
	}

	@Test
	public void keyingAgain_clearsReEntryFromRunDate()
	{
		final ScheduleBuilder s = schedule();
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));
		new CTReEntryService(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), new CTDeliveryPlanningRepository(), new CTTourRepository()).reset(
				ImmutableList.of(DeliveryPlanningId.ofRepoId(currentPlanning(s).getM_Delivery_Planning_ID())), CTReEntryReason.BACKOFFICE_RELEASE);
		assertThat(TimeUtil.asLocalDate(currentPlanning(s).getCT_ReEntryFromRunDate())).isEqualTo(MON);

		service.send(due(TUE, WED, CTTourType.NIGHT, false));

		assertThat(TimeUtil.asLocalDate(currentPlanning(s).getCT_RunDate())).isEqualTo(TUE);
		assertThat(currentPlanning(s).getCT_ReEntryFromRunDate()).as("keyed again for the next run").isNull();
	}

	/**
	 * An hourly send keyed the order, then the back office released it before the final send: the release takes it off this run for good.
	 * No later send of the run (hourly, final) carries it, the final send's success does not lock it; the next run's send keys it again.
	 */
	@Test
	public void releasedBeforeTheFinalSend_staysOutOfTheRestOfTheRun_joinsTheNextRun()
	{
		final ScheduleBuilder released = schedule().orderNo("ORD-RELEASED");
		final ScheduleBuilder other = schedule().orderNo("ORD-OTHER");
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(TimeUtil.asLocalDate(currentPlanning(released).getCT_RunDate())).as("keyed by the hourly send").isEqualTo(MON);

		new CTReEntryService(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()), new CTDeliveryPlanningRepository(), new CTTourRepository()).reset(
				ImmutableList.of(DeliveryPlanningId.ofRepoId(currentPlanning(released).getM_Delivery_Planning_ID())), CTReEntryReason.BACKOFFICE_RELEASE);

		final CTSendResult laterHourly = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(laterHourly.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(other.id());

		final CTSendResult finalSend = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		assertThat(finalSend.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(other.id());
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(finalSend.getSendId().getRepoId(), I_CT_Send.class));

		assertThat(service.getStopsJson(finalSend.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-OTHER");
		assertThat(currentPlanning(released).isCT_FinalSent()).isFalse();
		assertThat(currentPlanning(released).getCT_StopKey()).isNull();
		assertThat(refreshed(released.record).isDeliveryDataLocked()).as("not locked by the run it left").isFalse();
		assertThat(refreshed(other.record).isDeliveryDataLocked()).isTrue();

		final CTSendResult nextRun = service.send(due(TUE, WED, CTTourType.NIGHT, false));
		assertThat(nextRun.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(released.id());
		assertThat(TimeUtil.asLocalDate(currentPlanning(released).getCT_RunDate())).isEqualTo(TUE);
		assertThat(currentPlanning(released).getCT_ReEntryFromRunDate()).isNull();
	}

	/**
	 * Two re-uploads of the run: the file of the first one is built (the export runs after its keying transaction committed) only after the
	 * second one re-keyed the plannings. The first file must still carry its own selection, not shrink to what is still keyed to it.
	 */
	@Test
	public void reUploadFile_isNotShrunkByALaterReUploadOfTheRun()
	{
		final ScheduleBuilder first = schedule().orderNo("ORD-A");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));
		schedule().orderNo("ORD-B");

		final CTSendResult reUpload1 = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));
		final CTSendResult reUpload2 = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));
		assertThat(currentPlanning(first).getCT_Send_ID()).as("re-keyed by the second re-upload").isEqualTo(reUpload2.getSendId().getRepoId());

		assertThat(service.getStopsJson(reUpload1.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactlyInAnyOrder("ORD-A", "ORD-B");
		assertThat(service.getStopsJson(reUpload2.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactlyInAnyOrder("ORD-A", "ORD-B");
	}

	/**
	 * Two final sends of the run pending at once (the automatic one and an early "send final now"): the second re-keys the plannings, then
	 * fails; the first succeeds. Connect-Transport has the first file, so every order in it is locked.
	 */
	@Test
	public void twoPendingFinalSends_secondFails_firstSucceeds_locksEveryPlanningOfTheFirstFile()
	{
		final ScheduleBuilder a = schedule().orderNo("ORD-A");
		final ScheduleBuilder b = schedule().orderNo("ORD-B");
		final CTSendResult first = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		final CTSendResult second = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		assertThat(second.isSuperseded()).as("the run is not finally sent yet: the second final send goes out").isFalse();

		uploadResults.markFileError(InterfaceWrapperHelper.load(second.getSendId().getRepoId(), I_CT_Send.class), "SFTP down");
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(first.getSendId().getRepoId(), I_CT_Send.class));

		assertThat(service.getStopsJson(first.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactlyInAnyOrder("ORD-A", "ORD-B");
		assertThat(currentPlanning(a).isCT_FinalSent()).isTrue();
		assertThat(currentPlanning(b).isCT_FinalSent()).isTrue();
		assertThat(refreshed(a.record).isDeliveryDataLocked()).isTrue();
		assertThat(refreshed(b.record).isDeliveryDataLocked()).isTrue();
	}

	// ---------------------------------------------------------------- deleting a planning that a send recorded

	@Test
	public void deletingAPlanningASendRecorded_removesItsSnapshotRows()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		final I_M_Delivery_Planning planning = currentPlanning(s);
		assertThat(snapshotRowsOf(planning.getM_Delivery_Planning_ID())).as("recorded by both sends").isEqualTo(2);
		registerSnapshotCleanupInterceptors();

		InterfaceWrapperHelper.delete(planning);

		assertThat(snapshotRowsOf(planning.getM_Delivery_Planning_ID())).as("no orphan snapshot rows").isZero();
	}

	/** The core shipment-schedule delete deletes the schedule's plannings (deliveryplanning interceptor M_ShipmentSchedule). */
	@Test
	public void deletingTheShipmentScheduleOfARecordedPlanning_removesPlanningAndSnapshotRows()
	{
		final ScheduleBuilder s = schedule();
		service.send(due(MON, TUE, CTTourType.NIGHT, false));
		final int planningId = currentPlanning(s).getM_Delivery_Planning_ID();
		assertThat(snapshotRowsOf(planningId)).isEqualTo(1);
		registerSnapshotCleanupInterceptors();
		Services.get(IModelInterceptorRegistry.class).addModelInterceptor(new M_ShipmentSchedule(deliveryPlanningService));

		InterfaceWrapperHelper.delete(s.record);

		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_M_Delivery_Planning.class)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID, planningId).create().count()).as("planning deleted").isZero();
		assertThat(snapshotRowsOf(planningId)).as("no orphan snapshot rows").isZero();
	}

	@Test
	public void deletingASend_removesItsSnapshotRows()
	{
		schedule();
		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		registerSnapshotCleanupInterceptors();

		InterfaceWrapperHelper.delete(InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class));

		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_CT_Send_ID, result.getSendId().getRepoId()).create().count()).isZero();
	}

	private static int snapshotRowsOf(final int planningId)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_Delivery_Planning_ID, planningId)
				.create()
				.count();
	}

	private static void registerSnapshotCleanupInterceptors()
	{
		final IModelInterceptorRegistry registry = Services.get(IModelInterceptorRegistry.class);
		registry.addModelInterceptor(new M_Delivery_Planning_CTSendSnapshot(new CTSendRepository()));
		registry.addModelInterceptor(new CT_Send(new CTSendRepository()));
	}

	// ---------------------------------------------------------------- final send re-checked under the run lock

	/**
	 * "Send final now" passed its check while the automatic final send was still pending; that one succeeds before this send gets the run's
	 * lock. Under the lock the run is finally sent: this final send must not go out (it would carry only the orders entered since).
	 */
	@Test
	public void finalSend_runFinallySentWhileWaitingForTheLock_isSuperseded()
	{
		schedule();
		Mockito.doAnswer(invocation -> {
			// the first final send's success commits while this transaction waits for the lock
			final I_M_Tour_Instance tourInstance = invocation.getArgument(0);
			final I_M_Tour_Instance committed = InterfaceWrapperHelper.load(tourInstance.getM_Tour_Instance_ID(), I_M_Tour_Instance.class);
			committed.setCT_FinalSentAt(new Timestamp(1));
			saveRecord(committed);
			return invocation.callRealMethod();
		}).when(runLock).lock(ArgumentMatchers.any());

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, true));

		assertThat(result.isSuperseded()).isTrue();
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).as("no send created").isZero();
	}

	private void setStatus(final ScheduleBuilder s, final CTPlanningStatus ctStatus)
	{
		final I_M_Delivery_Planning planning = currentPlanning(s);
		planning.setCT_Status(ctStatus.getCode());
		saveRecord(planning);
	}

	// ---------------------------------------------------------------- tour master notifications

	@Test
	public void finalSend_notifiesOrdersOnToursOfBothTourTypes()
	{
		final ScheduleBuilder ambiguous = schedule().orderNo("ORD-NS-1");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);
		final CTSendService serviceWithStubbedSelector = serviceSelecting(dueSend, new CTSelection(ImmutableList.of(), ImmutableList.of(ambiguous.id()), ImmutableList.of(), ImmutableList.of(), ImmutableList.of()));

		serviceWithStubbedSelector.send(dueSend);

		Mockito.verify(notifier, Mockito.times(1)).notifyOnToursOfBothTourTypes(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-NS-1")));
	}

	@Test
	public void hourlySend_doesNotNotifyOrdersOnToursOfBothTourTypes()
	{
		final ScheduleBuilder ambiguous = schedule().orderNo("ORD-NS-2");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, false);
		final CTSendService serviceWithStubbedSelector = serviceSelecting(dueSend, new CTSelection(ImmutableList.of(), ImmutableList.of(ambiguous.id()), ImmutableList.of(), ImmutableList.of(), ImmutableList.of()));

		serviceWithStubbedSelector.send(dueSend);

		Mockito.verify(notifier, Mockito.never()).notifyOnToursOfBothTourTypes(ArgumentMatchers.any(), ArgumentMatchers.any());
	}

	@Test
	public void finalSend_notifiesOrdersOnTourWithUnsupportedFrequency()
	{
		final ScheduleBuilder heldBack = schedule().orderNo("ORD-FQ-1");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);
		final CTSendService serviceWithStubbedSelector = serviceSelecting(dueSend, new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(heldBack.id())));

		serviceWithStubbedSelector.send(dueSend);

		Mockito.verify(notifier, Mockito.times(1)).notifyOnTourWithUnsupportedFrequency(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-FQ-1")));
	}

	@Test
	public void hourlySend_doesNotNotifyOrdersOnTourWithUnsupportedFrequency()
	{
		final ScheduleBuilder heldBack = schedule().orderNo("ORD-FQ-2");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, false);
		final CTSendService serviceWithStubbedSelector = serviceSelecting(dueSend, new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(heldBack.id())));

		serviceWithStubbedSelector.send(dueSend);

		Mockito.verify(notifier, Mockito.never()).notifyOnTourWithUnsupportedFrequency(ArgumentMatchers.any(), ArgumentMatchers.any());
	}

	@Test
	public void finalSend_notifiesOrdersWhoseWarehouseHasNoPlaceId()
	{
		warehouse.setCarrierPlaceId(null);
		saveRecord(warehouse);
		schedule().orderNo("ORD-NP-1");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);

		final CTSendResult result = service.send(dueSend);

		assertThat(result.getSelection().getSelected()).isEmpty();
		Mockito.verify(notifier, Mockito.times(1)).notifyWarehouseWithoutPlaceId(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-NP-1")));
	}

	@Test
	public void hourlySend_doesNotNotifyOrdersWhoseWarehouseHasNoPlaceId()
	{
		warehouse.setCarrierPlaceId(null);
		saveRecord(warehouse);
		schedule().orderNo("ORD-NP-2");

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		Mockito.verify(notifier, Mockito.never()).notifyWarehouseWithoutPlaceId(ArgumentMatchers.any(), ArgumentMatchers.any());
	}

	@Test
	public void reUpload_notifiesFinallySentOrdersWhoseWarehouseLostItsPlaceId()
	{
		schedule().orderNo("ORD-NP-3");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));
		warehouse.setCarrierPlaceId(null);
		saveRecord(warehouse);

		final CTDueSend reUploadDue = due(MON, TUE, CTTourType.NIGHT, true);
		service.reUpload(reUploadDue);

		Mockito.verify(notifier, Mockito.times(1)).notifyWarehouseWithoutPlaceId(
				ArgumentMatchers.eq(reUploadDue),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-NP-3")));
	}

	@Test
	public void finalSend_notifiesOrdersWithoutTourType()
	{
		final ScheduleBuilder noTourType = schedule().orderNo("ORD-TT-1");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);
		final CTSendService serviceWithStubbedSelector = serviceSelecting(dueSend, new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(noTourType.id()), ImmutableList.of()));

		serviceWithStubbedSelector.send(dueSend);

		Mockito.verify(notifier, Mockito.times(1)).notifyWithoutTourType(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-TT-1")));
	}

	@Test
	public void hourlySend_doesNotNotifyOrdersWithoutTourType()
	{
		final ScheduleBuilder noTourType = schedule().orderNo("ORD-TT-2");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, false);
		final CTSendService serviceWithStubbedSelector = serviceSelecting(dueSend, new CTSelection(ImmutableList.of(), ImmutableList.of(), ImmutableList.of(), ImmutableList.of(noTourType.id()), ImmutableList.of()));

		serviceWithStubbedSelector.send(dueSend);

		Mockito.verify(notifier, Mockito.never()).notifyWithoutTourType(ArgumentMatchers.any(), ArgumentMatchers.any());
	}

	@Test
	public void reUpload_notifiesOrdersWithoutTourType()
	{
		schedule().orderNo("ORD-TT-3");
		final CTSendResult firstFinal = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(firstFinal.getSendId().getRepoId(), I_CT_Send.class));
		schedule().orderNo("ORD-TT-4").locationTourType(null);

		final CTDueSend reUploadDue = due(MON, TUE, CTTourType.NIGHT, true);
		service.reUpload(reUploadDue);

		Mockito.verify(notifier, Mockito.times(1)).notifyWithoutTourType(
				ArgumentMatchers.eq(reUploadDue),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-TT-4")));
	}

	private CTSendService serviceSelecting(final CTDueSend dueSend, final CTSelection selection)
	{
		final CTScheduleSelector stubbedSelector = Mockito.mock(CTScheduleSelector.class);
		Mockito.when(stubbedSelector.select(dueSend)).thenReturn(selection);
		// the file is built (to check it has data rows) before the export: from the send's snapshot, empty here
		Mockito.when(stubbedSelector.getLines(ArgumentMatchers.any(), ArgumentMatchers.any())).thenReturn(ImmutableMap.of());
		return testServices().selector(stubbedSelector).planningEnsurer(new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository())).build().newSendService();
	}

	/** the collaborators every service of this test shares: the stub invoker, the notifier mock, the run lock spy and the invoice e-mail stub */
	private CTSendTestServices.CTSendTestServicesBuilder testServices()
	{
		return CTSendTestServices.builder().invoker(invoker).notifier(notifier).runLock(runLock).invoiceEmailSource(invoiceEmailSource);
	}

	// ---------------------------------------------------------------- Z_EMAIL fallback chain

	@Test
	public void email_shipToContactEmailWins()
	{
		stubbedInvoiceEmail = "invoice@example.com";
		final ScheduleBuilder s = schedule().shipToContactEmail("tour@example.com").email("location@example.com");
		assertThat(sentEmail(s)).isEqualTo("tour@example.com");
	}

	@Test
	public void email_locationEmailWhenShipToContactHasNoEmail()
	{
		stubbedInvoiceEmail = "invoice@example.com";
		final ScheduleBuilder s = schedule().shipToContactEmail("  ").email("location@example.com");
		assertThat(sentEmail(s)).isEqualTo("location@example.com");
	}

	@Test
	public void email_contactOfTheLocationThatIsNotItsShipToContact_isNotUsed()
	{
		stubbedInvoiceEmail = "invoice@example.com";
		final ScheduleBuilder s = schedule().otherContactEmail("sales@example.com").email("location@example.com");
		assertThat(sentEmail(s)).isEqualTo("location@example.com");
	}

	@Test
	public void email_inactiveShipToContact_isNotUsed()
	{
		stubbedInvoiceEmail = "invoice@example.com";
		final ScheduleBuilder s = schedule().shipToContactEmail("tour@example.com").shipToContactActive(false);
		assertThat(sentEmail(s)).isEqualTo("invoice@example.com");
	}

	@Test
	public void email_invoiceEmailWhenNoLocationEmails()
	{
		stubbedInvoiceEmail = "invoice@example.com";
		final ScheduleBuilder s = schedule();
		assertThat(sentEmail(s)).isEqualTo("invoice@example.com");
	}

	@Test
	public void email_emptyWhenNoSource()
	{
		stubbedInvoiceEmail = " ";
		final ScheduleBuilder s = schedule();
		assertThat(sentEmail(s)).isNull();
	}

	@Test
	public void email_invoiceEmailsAreReadOncePerSendForAllPartners()
	{
		stubbedInvoiceEmail = "invoice@example.com";
		schedule().orderNo("ORD-A");
		schedule().orderNo("ORD-B"); // second location of the same partner = second stop

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		invoiceEmailLookups.clear();
		final List<JsonCTStop> stops = service.getStopsJson(result.getSendId());

		assertThat(stops).hasSize(2);
		assertThat(invoiceEmailLookups).as("one lookup for the whole file").hasSize(1);
		assertThat(invoiceEmailLookups.get(0)).as("one entry per partner").containsExactly(BPartnerId.ofRepoId(bpartner.getC_BPartner_ID()));
		assertThat(stops).allMatch(st -> "invoice@example.com".equals(st.getEmail()));
	}

	private String sentEmail(final ScheduleBuilder s)
	{
		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		return service.getStopsJson(result.getSendId()).stream()
				.filter(st -> st.getStopKey().getAsString().contains("-" + s.location.getC_BPartner_Location_ID() + "-"))
				.findFirst().get().getEmail();
	}

	// ---------------------------------------------------------------- outbound JSON

	@Test
	public void json_containsEveryField()
	{
		final ScheduleBuilder s = schedule().endCustomerReference("Kommission: Muster").price("56.38").bpartnerName("Muster Reifen GmbH").email("kunde@example.com").deliveryInfo("Hintereingang");
		final I_CT_DepotTimeWindow window = newInstance(I_CT_DepotTimeWindow.class);
		window.setM_Warehouse_ID(warehouse.getM_Warehouse_ID());
		window.setM_Tour_ID(nightTour.getM_Tour_ID());
		window.setCT_TimeEarliest(Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, 7, 0)));
		window.setCT_TimeLatest(Timestamp.valueOf(LocalDateTime.of(1970, 1, 1, 8, 0)));
		saveRecord(window);
		final ScheduleBuilder second = schedule().orderNo("ORD-2").qtyOrdered("2").qtyToDeliver("2"); // same address, same stop

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final List<JsonCTStop> stops = service.getStopsJson(result.getSendId());
		assertThat(stops).hasSize(2); // two locations: s and second use different C_BPartner_Location records
		final JsonCTStop stop = stops.stream().filter(st -> st.getStopKey().getAsString().contains("-" + s.location.getC_BPartner_Location_ID() + "-")).findFirst().get();
		assertThat(stop.getRunDate()).isEqualTo("2026-11-23");
		assertThat(stop.getDeliveryDate()).isEqualTo("2026-11-24");
		assertThat(stop.getTourType()).isEqualTo("N");
		assertThat(stop.getDirection()).isEqualTo("D");
		assertThat(stop.getWeightKg()).isEqualByComparingTo("39.20");
		assertThat(stop.getSpace()).isEqualByComparingTo("4");
		assertThat(stop.getDepotName()).isEqualTo("Depot Nord");
		assertThat(stop.getDepotAddress1()).isEqualTo("Depotweg 1");
		assertThat(stop.getDepotPostal()).isEqualTo("55500");
		assertThat(stop.getDepotCity()).isEqualTo("Depotstadt");
		assertThat(stop.getDepotCountryCode()).isEqualTo("DE");
		assertThat(stop.getDepotPlaceId()).isEqualTo("0-90001");
		assertThat(stop.getDepotTimeEarliest()).isEqualTo("07:00");
		assertThat(stop.getDepotTimeLatest()).isEqualTo("08:00");
		assertThat(stop.getCustomerNo()).isEqualTo("10001");
		assertThat(stop.getCustomerName()).isEqualTo("Muster Reifen GmbH");
		assertThat(stop.getAddress1()).isEqualTo("Musterstrasse 5");
		assertThat(stop.getPostal()).isEqualTo("12345");
		assertThat(stop.getCity()).isEqualTo("Musterstadt");
		assertThat(stop.getCountryCode()).isEqualTo("DE");
		assertThat(stop.getLatitude()).isEqualByComparingTo("48.1");
		assertThat(stop.getLongitude()).isEqualByComparingTo("9.2");
		assertThat(stop.getEmail()).isEqualTo("kunde@example.com");
		assertThat(stop.getDeliveryInfo()).isEqualTo("Hintereingang");
		assertThat(stop.getDropOffPermission()).isEqualTo("Wie vertraglich vereinbart");
		assertThat(stop.getOrderNos()).containsExactly("ORD-1");
		assertThat(stop.isShipmentPricePrinted()).isTrue();
		assertThat(stop.getItems()).hasSize(1);
		final JsonCTStopItem item = stop.getItems().get(0);
		assertThat(item.getOrderNo()).isEqualTo("ORD-1");
		assertThat(item.getOrderReference()).as("no customer's order reference: the order no.").isEqualTo("ORD-1");
		assertThat(item.getQty()).isEqualByComparingTo("4");
		assertThat(item.getProductNo()).isEqualTo("90000001");
		assertThat(item.getProductName()).isEqualTo("Tyre 205/55R16");
		assertThat(item.getBrand()).isEqualTo("Marke GmbH");
		assertThat(item.getGtin()).isEqualTo("4000000000017");
		assertThat(item.getUnitGrossWeightKg()).isEqualByComparingTo("9.80");
		assertThat(item.getSpaceQty()).isEqualByComparingTo("4");
		assertThat(item.getPriceActual()).isEqualByComparingTo("56.38");
		assertThat(item.getEndCustomerReference()).isEqualTo("Kommission: Muster");
		assertThat(item.getShipmentScheduleId()).isEqualTo(s.id().getRepoId());

		// the other stop has no BPartnerName on its location: the partner name is used; no window of its own
		final JsonCTStop other = stops.stream().filter(st -> st != stop).findFirst().get();
		assertThat(other.getCustomerName()).isEqualTo("Muster Kunde");
		assertThat(other.getItems().get(0).getShipmentScheduleId()).isEqualTo(second.id().getRepoId());
		assertThat(other.getItems().get(0).getEndCustomerReference()).isNull();
	}

	@Test
	public void json_orderReference_isTheCustomersOrderReference_elseTheOrderNo()
	{
		final ScheduleBuilder withReference = schedule().orderNo("ORD-1").poReference("PO-4711");
		final ScheduleBuilder blankReference = schedule().orderNo("ORD-2").poReference("  ");

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final Map<Integer, JsonCTStopItem> itemsByScheduleId = service.getStopsJson(result.getSendId()).stream()
				.flatMap(stop -> stop.getItems().stream())
				.collect(ImmutableMap.toImmutableMap(JsonCTStopItem::getShipmentScheduleId, Function.identity()));
		assertThat(itemsByScheduleId.get(withReference.id().getRepoId()).getOrderReference()).isEqualTo("PO-4711");
		assertThat(itemsByScheduleId.get(withReference.id().getRepoId()).getOrderNo()).as("the order no. stays for ORDER_ERP_REF").isEqualTo("ORD-1");
		assertThat(itemsByScheduleId.get(blankReference.id().getRepoId()).getOrderReference()).isEqualTo("ORD-2");
	}

	@Test
	public void json_locationWithoutCoordinates_sendsNullNotZero()
	{
		// A delivery address with no coordinates must send empty lat/long, not 0 (0,0 is a real but wrong location).
		// The generated I_C_Location getter returns BigDecimal.ZERO for a NULL column, so toJson must null-check first.
		final ScheduleBuilder s = schedule().noCoordinates();

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final JsonCTStop stop = service.getStopsJson(result.getSendId()).stream()
				.filter(st -> st.getStopKey().getAsString().contains("-" + s.location.getC_BPartner_Location_ID() + "-"))
				.findFirst().get();
		assertThat(stop.getLatitude()).as("latitude").isNull();
		assertThat(stop.getLongitude()).as("longitude").isNull();
	}

	// ---------------------------------------------------------------- export invocation

	@Test
	public void exportInvoked_afterCommit_pendingRecordedBefore_pInstanceStored_statusStaysP()
	{
		schedule();
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(invoker.calls).containsExactly("pending:" + result.getSendId().getRepoId(), "export:" + result.getSendId().getRepoId());
		final I_CT_Send send = InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getAD_PInstance_ID()).isEqualTo(321);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		assertThat(send.getErrorMsg()).isNull();
		Mockito.verifyZeroInteractions(notifier);
	}

	@Test
	public void exportFailedWithoutProcess_sendIsError()
	{
		schedule();
		invoker.outcome = CTExportOutcome.failed(null, "Sysconfig not set");

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_CT_Send send = InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("Sysconfig not set");
		assertThat(send.getAD_PInstance_ID()).isZero();
		Mockito.verify(notifier).notifyUploadFailed(Mockito.argThat(n -> n.getCT_Send_ID() == result.getSendId().getRepoId()));
	}

	@Test
	public void exportFailedWithoutErrorText_sendIsError_withTheExportFailedMessage()
	{
		schedule();
		invoker.outcome = CTExportOutcome.failed(null, null);

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_CT_Send send = InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo(CTSendService.MSG_ExportFailed.toAD_Message()); // no AD_Message in unit tests: the key
	}

	@Test
	public void exportProcessError_sendIsError_andPInstanceStored()
	{
		schedule();
		invoker.outcome = CTExportOutcome.failed(PInstanceId.ofRepoId(555), "script failed");

		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));

		final I_CT_Send send = InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).isEqualTo("script failed");
		assertThat(send.getAD_PInstance_ID()).isEqualTo(555);
		Mockito.verify(notifier).notifyUploadFailed(Mockito.argThat(n -> n.getCT_Send_ID() == result.getSendId().getRepoId()));
	}

	/**
	 * The file is built at export time from the current schedules: a schedule whose quantity to deliver dropped to 0 since the send was
	 * created (e.g. by a recompute) is not in the file, like the selection would not have taken it.
	 */
	@Test
	public void stopsJson_aScheduleWithNothingToDeliverAnyMore_isNotInTheFile()
	{
		schedule().orderNo("ORD-A");
		final ScheduleBuilder droppedToZero = schedule().orderNo("ORD-B");
		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, false));
		assertThat(service.getStopsJson(result.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactlyInAnyOrder("ORD-A", "ORD-B");

		droppedToZero.qtyToDeliver("0");

		assertThat(service.getStopsJson(result.getSendId())).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-A");
	}

	/**
	 * The final send's success marks and locks exactly what was in its file: a schedule left out of the file because it had nothing to
	 * deliver when the file was built stays open and goes with a later run.
	 */
	@Test
	public void finalSendSuccess_aScheduleLeftOutOfTheFile_isNeitherFinallySentNorLocked_andGoesWithALaterRun()
	{
		final ScheduleBuilder inFile = schedule().orderNo("ORD-A");
		final ScheduleBuilder leftOut = schedule().orderNo("ORD-B");
		final List<String> fileOrderNos = new ArrayList<>();
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		invoker.onExport = sendId -> {
			leftOut.qtyToDeliver("0"); // e.g. a recompute between the send and the export
			service.getFileStopsJson(sendId).forEach(stop -> fileOrderNos.addAll(stop.getOrderNos()));
		};
		final CTSendResult finalSend = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		assertThat(fileOrderNos).containsExactly("ORD-A");
		assertThat(InterfaceWrapperHelper.load(finalSend.getSendId().getRepoId(), I_CT_Send.class).getCT_StopCount())
				.as("the stops actually in the file (A and B were two stops when the send was created)").isEqualTo(1);

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		assertThat(currentPlanning(inFile).isCT_FinalSent()).isTrue();
		assertThat(refreshed(inFile.record).isDeliveryDataLocked()).isTrue();
		assertThat(currentPlanning(leftOut).isCT_FinalSent()).as("not in the file").isFalse();
		assertThat(refreshed(leftOut.record).isDeliveryDataLocked()).as("not in the file").isFalse();

		invoker.onExport = sendId -> {};
		leftOut.qtyToDeliver("4");
		final CTSendResult nextRun = service.send(due(TUE, WED, CTTourType.NIGHT, false));
		assertThat(nextRun.getSelection().getSelected()).extracting(CTScheduleLine::getShipmentScheduleId).containsExactly(leftOut.id());
	}

	// ---------------------------------------------------------------- one upload file per time slot

	@Test
	public void sendInOneFile_runsOfTheSlotGoInOneFile_oneExport_eachSendKeepsItsRun()
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));

		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false), due(MON, TUE, CTTourType.DAY, false)));

		assertThat(result.getSendCount()).isEqualTo(2);
		assertThat(result.getFailedCount()).isZero();
		final List<I_CT_Send> sends = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID).create().list(I_CT_Send.class);
		assertThat(sends).extracting(I_CT_Send::getCT_TourType).containsExactly(X_CT_Send.CT_TOURTYPE_Night, X_CT_Send.CT_TOURTYPE_Day);
		final int fileSendId = sends.get(0).getCT_Send_ID();
		assertThat(invoker.calls).as("one export, of the file's first send").containsExactly("pending:" + fileSendId, "export:" + fileSendId);
		assertThat(sends).extracting(I_CT_Send::getCT_FileSend_ID).containsOnly(fileSendId);
		assertThat(sends).extracting(I_CT_Send::getAD_PInstance_ID).containsOnly(321);

		// the file: the stops of both runs, each with its own tour type; a send's own stops are those of its run
		final List<JsonCTStop> fileStops = service.getFileStopsJson(CTSendId.ofRepoId(sends.get(1).getCT_Send_ID()));
		assertThat(fileStops).extracting(JsonCTStop::getTourType).containsExactly("N", "T");
		assertThat(fileStops).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-N", "ORD-T");
		assertThat(service.getStopsJson(CTSendId.ofRepoId(fileSendId))).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-N");
	}

	@Test
	public void sendInOneFile_sameDueSendTwice_isSentOnce()
	{
		schedule();

		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false), due(MON, TUE, CTTourType.NIGHT, false)));

		assertThat(result.getSendCount()).isEqualTo(1);
		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().count()).isEqualTo(1);
	}

	/**
	 * Two Connect-Transport shippers whose slots start at different times (06:00 / 06:30) give two due sends of the same run that differ only in
	 * their slot start: the run is sent once, so the file carries each stop once.
	 */
	@Test
	public void sendInOneFile_sameRunOfTwoShippersWithDifferentSlotStarts_isSentOnce_eachStopOnceInTheFile()
	{
		schedule().orderNo("ORD-N");
		final CTDueSend ofFirstShipper = due(MON, TUE, CTTourType.NIGHT, false, Instant.parse("2026-11-23T05:00:00Z"));
		final CTDueSend ofSecondShipper = due(MON, TUE, CTTourType.NIGHT, false, Instant.parse("2026-11-23T05:30:00Z"));

		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(ofFirstShipper, ofSecondShipper));

		assertThat(result.getSendCount()).isEqualTo(1);
		final List<I_CT_Send> sends = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().list(I_CT_Send.class);
		assertThat(sends).hasSize(1);
		assertThat(service.getFileStopsJson(CTSendId.ofRepoId(sends.get(0).getCT_Send_ID()))).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-N");
	}

	/**
	 * Two shippers with different cut-offs: in the same slot one shipper's final send and the other's hourly send of the same run are due. The
	 * run is sent once, as the final send, whichever comes first.
	 */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	public void sendInOneFile_finalAndHourlyOfTheSameRun_onlyTheFinalIsSent(final boolean finalFirst)
	{
		schedule().orderNo("ORD-N");
		final CTDueSend hourly = due(MON, TUE, CTTourType.NIGHT, false);
		final CTDueSend fin = due(MON, TUE, CTTourType.NIGHT, true, Instant.parse("2026-11-23T05:00:00Z"));

		final CTFileSendResult result = service.sendInOneFile(finalFirst ? ImmutableList.of(fin, hourly) : ImmutableList.of(hourly, fin));

		assertThat(result.getSendCount()).isEqualTo(1);
		final List<I_CT_Send> sends = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().list(I_CT_Send.class);
		assertThat(sends).extracting(I_CT_Send::isCT_Final).containsExactly(true);
		assertThat(service.getFileStopsJson(CTSendId.ofRepoId(sends.get(0).getCT_Send_ID()))).flatExtracting(JsonCTStop::getOrderNos).containsExactly("ORD-N");
	}

	@Test
	public void sendInOneFile_aRunWhoseSendFails_isCounted_theOtherRunsStillGoOut()
	{
		schedule().orderNo("ORD-N");
		dayTour.setIsActive(false); // no active tour for the day tour type: its send cannot be created
		saveRecord(dayTour);

		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.DAY, false), due(MON, TUE, CTTourType.NIGHT, false)));

		assertThat(result.getSendCount()).isEqualTo(1);
		assertThat(result.getFailedCount()).isEqualTo(1);
		final I_CT_Send nightSend = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().firstOnly(I_CT_Send.class);
		assertThat(nightSend.getCT_FileSend_ID()).isEqualTo(nightSend.getCT_Send_ID());
		assertThat(invoker.calls).containsExactly("pending:" + nightSend.getCT_Send_ID(), "export:" + nightSend.getCT_Send_ID());
	}

	@Test
	public void sendInOneFile_exportFails_everySendOfTheFileIsError_oneNoticePerRun()
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.failed(PInstanceId.ofRepoId(555), "script failed");

		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));

		final List<I_CT_Send> sends = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID).create().list(I_CT_Send.class);
		assertThat(sends).extracting(I_CT_Send::getCT_SendStatus).containsOnly(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(sends).extracting(I_CT_Send::getErrorMsg).containsOnly("script failed");
		assertThat(sends).extracting(I_CT_Send::getAD_PInstance_ID).containsOnly(555);
		// each notice names the run(s) of the file: one notice per run, each naming its own send
		Mockito.verify(notifier, Mockito.times(2)).notifyUploadFailed(Mockito.any());
		Mockito.verify(notifier).notifyUploadFailed(Mockito.argThat(send -> send.getCT_Send_ID() == sends.get(0).getCT_Send_ID()));
		Mockito.verify(notifier).notifyUploadFailed(Mockito.argThat(send -> send.getCT_Send_ID() == sends.get(1).getCT_Send_ID()));
		assertThat(invoker.calls).as("one export").hasSize(2);
	}

	@Test
	public void uploadCallbacks_applyToEverySendOfTheFile_finalSendsLockTheirOwnRun()
	{
		final ScheduleBuilder night = schedule().orderNo("ORD-N");
		final ScheduleBuilder day = schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().list(I_CT_Send.class))
				.extracting(I_CT_Send::getCT_SendStatus).containsOnly(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(currentPlanning(night).isCT_FinalSent()).isTrue();
		assertThat(currentPlanning(day).isCT_FinalSent()).isTrue();
		assertThat(currentPlanning(night).getCT_TourType()).isEqualTo(X_CT_Send.CT_TOURTYPE_Night);
		assertThat(currentPlanning(day).getCT_TourType()).isEqualTo(X_CT_Send.CT_TOURTYPE_Day);
		assertThat(tourInstances(nightTour).get(0).getCT_FinalSentAt()).isNotNull();
		assertThat(tourInstances(dayTour).get(0).getCT_FinalSentAt()).isNotNull();
	}

	/**
	 * A file of a final send with stops and an empty final send of another run was imported partly: only the run with stops had anything in the file,
	 * so only it is named (the failing steps are its own); the empty run gets no "imported partly" notice.
	 */
	@Test
	public void partlyImportedFileWithAnEmptyFinalRun_theNoticeNamesOnlyTheRunWithStops()
	{
		schedule().orderNo("ORD-N");
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));
		final List<I_CT_Send> sends = sendsInIdOrder();
		assertThat(sends).extracting(I_CT_Send::getCT_StopCount).as("precondition: the day run is empty").containsExactly(1, 0);

		new CTSendErrorListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationError(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN,
						ExternalSystemInvocationError.builder().message("HTTP 500")
								.httpUploadFailure(HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(500)
										.responseBody("{\"reason\":\"Import failed\",\"result\":[{\"order_key\":\"A_K1\",\"returncode\":1302,\"error\":\"Unknown ORDER_KEY\"}]}").build())
								.build());

		Mockito.verify(notifier, Mockito.times(1)).notifyUploadPartlyImported(Mockito.any(), Mockito.any());
		Mockito.verify(notifier).notifyUploadPartlyImported(Mockito.argThat(send -> send.getCT_Send_ID() == sends.get(0).getCT_Send_ID()), Mockito.any());
	}

	/**
	 * "Send final now" and the re-upload are sends of their own: a rejection they get is noticed even if an earlier final send of the run was
	 * rejected with the same HTTP status (their notifier key starts over; the automatic retries of a final send still count as one send).
	 */
	@Test
	public void manualFinalSends_areSendsOfTheirOwn_forTheRejectionNotice()
	{
		schedule().orderNo("ORD-N");
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));

		final CTSendResult sendFinalNow = service.send(due(MON, TUE, CTTourType.NIGHT, true));
		Mockito.verify(notifier).forgetRetriedRejectionsOfFinalSend(Mockito.argThat(send -> send.getCT_Send_ID() == sendFinalNow.getSendId().getRepoId()));

		succeed(sendFinalNow);
		final CTSendResult reUpload = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));
		Mockito.verify(notifier).forgetRetriedRejectionsOfFinalSend(Mockito.argThat(send -> send.getCT_Send_ID() == reUpload.getSendId().getRepoId()));
	}

	/** The scheduler's own final send is not a manual send: it does not start the notifier key over (its retries are one send) */
	@Test
	public void scheduledFinalSend_doesNotStartTheRejectionNoticeOver()
	{
		schedule().orderNo("ORD-N");
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));

		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true)));

		Mockito.verify(notifier, Mockito.never()).forgetRetriedRejectionsOfFinalSend(Mockito.any());
	}

	/** A file with the final sends of two runs, both with stops, was imported: the "final send imported" notice names each run */
	@Test
	public void successOfAFileWithTwoFinalRuns_theImportedNoticeNamesEachRun()
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		Mockito.verify(notifier, Mockito.times(2)).notifyFinalImported(Mockito.any());
		sendsInIdOrder().forEach(send -> Mockito.verify(notifier).notifyFinalImported(Mockito.argThat(noticed -> noticed.getCT_Send_ID() == send.getCT_Send_ID())));
	}

	/** The late "imported" answer of a file with two runs, both with stops, names each run */
	@Test
	public void lateSuccessOfAFileWithTwoRuns_theLateAnswerNoticeNamesEachRun()
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, false)));
		final List<I_CT_Send> sends = sendsInIdOrder();
		sends.forEach(send -> {
			send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_U);
			saveRecord(send);
		});

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		Mockito.verify(notifier, Mockito.times(2)).notifyUploadLateAnswer(Mockito.any(), Mockito.eq(CTLateAnswer.IMPORTED), Mockito.any());
		sends.forEach(send -> Mockito.verify(notifier).notifyUploadLateAnswer(
				Mockito.argThat(noticed -> noticed.getCT_Send_ID() == send.getCT_Send_ID()), Mockito.eq(CTLateAnswer.IMPORTED), Mockito.any()));
	}

	@Test
	public void successOfAFile_aSendWhoseMarkingFails_doesNotStopTheOtherSends_theFailureIsRethrown()
	{
		final ScheduleBuilder night = schedule().orderNo("ORD-N");
		final ScheduleBuilder day = schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));
		final List<I_CT_Send> sends = sendsInIdOrder();
		// the first send of the file (night run) fails while it is marked: its run cannot be locked
		Mockito.doThrow(new RuntimeException("lock timeout")).when(runLock).lockById(TourInstanceId.ofRepoId(sends.get(0).getM_Tour_Instance_ID()));

		assertThatThrownBy(() -> uploadResults.markFileSuccess(sends.get(0))).hasMessageContaining("lock timeout");

		assertThat(refreshed(sends.get(0)).getCT_SendStatus()).as("the failing send stays pending").isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		assertThat(refreshed(sends.get(1)).getCT_SendStatus()).as("the other send of the file is still marked").isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(currentPlanning(day).isCT_FinalSent()).as("and its run locked").isTrue();
		assertThat(currentPlanning(night).isCT_FinalSent()).isFalse();
	}

	@Test
	public void errorOfAFile_aSendWhoseMarkingFails_doesNotStopTheOtherSends_theFailureIsRethrown()
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));
		final List<I_CT_Send> sends = sendsInIdOrder();
		Mockito.doThrow(new RuntimeException("lock timeout")).when(runLock).lockById(TourInstanceId.ofRepoId(sends.get(0).getM_Tour_Instance_ID()));

		assertThatThrownBy(() -> uploadResults.markFileError(sends.get(0), "SFTP connection refused")).hasMessageContaining("lock timeout");

		assertThat(refreshed(sends.get(0)).getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);
		assertThat(refreshed(sends.get(1)).getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadFailed(Mockito.argThat(send -> send.getCT_Send_ID() == sends.get(1).getCT_Send_ID()));
	}

	private static List<I_CT_Send> sendsInIdOrder()
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID).create().list(I_CT_Send.class);
	}

	@Test
	public void errorCallback_appliesToEverySendOfTheFile_oneNoticePerRun()
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));

		new CTSendErrorListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationError(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, ExternalSystemInvocationError.ofMessage("SFTP connection refused"));

		assertThat(Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().list(I_CT_Send.class))
				.extracting(I_CT_Send::getCT_SendStatus).containsOnly(X_CT_Send.CT_SENDSTATUS_E);
		// one notice per run of the file, each naming its own send
		Mockito.verify(notifier, Mockito.times(2)).notifyUploadFailed(Mockito.any());
		sendsInIdOrder().forEach(send -> Mockito.verify(notifier).notifyUploadFailed(Mockito.argThat(noticed -> noticed.getCT_Send_ID() == send.getCT_Send_ID())));
	}

	/**
	 * One file carries the runs of both tour types; each outcome notice names the run(s) of the file. The rejected, retried, partly
	 * imported and result-unknown notices are one per run, each naming its own send.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "REJECTED", "RETRIED", "PARTLY_IMPORTED", "UNKNOWN" })
	public void errorCallbackOfATwoRunFile_eachOutcomeNoticeNamesEveryRun(final String outcome)
	{
		schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));
		final List<I_CT_Send> sends = sendsInIdOrder();
		assertThat(sends).as("precondition: two runs in one file").hasSize(2);

		final HttpUploadFailure failure;
		switch (outcome)
		{
			case "REJECTED":
				failure = HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(400).responseBody("{\"reason\":\"Invalid token\"}").build();
				break;
			case "RETRIED":
				failure = HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(503).responseBody("{\"reason\":\"Service unavailable\"}").build();
				break;
			case "PARTLY_IMPORTED":
				failure = HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.HTTP_STATUS).httpStatus(500)
						.responseBody("{\"reason\":\"Import failed\",\"result\":[{\"order_key\":\"A_K1\",\"returncode\":1302,\"error\":\"Unknown ORDER_KEY\"}]}").build();
				break;
			default:
				failure = HttpUploadFailure.builder().kind(HttpUploadFailure.Kind.TIMEOUT).build();
		}
		new CTSendErrorListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationError(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN,
						ExternalSystemInvocationError.builder().message("upload failed").httpUploadFailure(failure).build());

		for (final I_CT_Send send : sends)
		{
			final ArgumentMatcher<I_CT_Send> isThisSend = noticed -> noticed.getCT_Send_ID() == send.getCT_Send_ID();
			switch (outcome)
			{
				case "REJECTED":
					Mockito.verify(notifier).notifyUploadRejected(Mockito.argThat(isThisSend), Mockito.any());
					break;
				case "RETRIED":
					Mockito.verify(notifier).notifyUploadRejectedRetried(Mockito.argThat(isThisSend), Mockito.any());
					break;
				case "PARTLY_IMPORTED":
					Mockito.verify(notifier).notifyUploadPartlyImported(Mockito.argThat(isThisSend), Mockito.any());
					break;
				default:
					Mockito.verify(notifier).notifyUploadResultUnknown(Mockito.argThat(isThisSend));
			}
		}
	}

	// ---------------------------------------------------------------- Connect-Transport limits

	/**
	 * CT does not truncate A_NAME / Z_NAME (200 characters): a longer name makes CT drop the stop, and as the import deletes an order before
	 * re-creating it, the version already in CT vanishes too. Such a stop is left out of the send, neither keyed nor locked, and the final send
	 * tells the dispatcher which orders and why.
	 */
	@Test
	public void finalSend_aStopWhoseNameIsLongerThan200Characters_isLeftOut_notKeyedNorLocked_andNotified()
	{
		final ScheduleBuilder ok = schedule().orderNo("ORD-OK").bpartnerName(repeat('a', 200));
		final ScheduleBuilder tooLong = schedule().orderNo("ORD-LONG").bpartnerName(repeat('b', 201));
		final List<String> fileOrderNos = new ArrayList<>();
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		invoker.onExport = sendId -> service.getFileStopsJson(sendId).forEach(stop -> fileOrderNos.addAll(stop.getOrderNos()));
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);

		final CTSendResult result = service.send(dueSend);

		assertThat(fileOrderNos).as("a name of exactly 200 characters is sent").containsExactly("ORD-OK");
		assertThat(InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class).getCT_StopCount()).isEqualTo(1);
		assertThat(currentPlanning(ok).getCT_StopKey()).isNotNull();
		assertThat(currentPlanningOrNull(tooLong)).as("not keyed").satisfiesAnyOf(
				planning -> assertThat(planning).isNull(),
				planning -> assertThat(planning.getCT_StopKey()).isNull());
		Mockito.verify(notifier, Mockito.times(1)).notifyNameTooLong(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-LONG")),
				ArgumentMatchers.eq(200));

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);
		assertThat(refreshed(ok.record).isDeliveryDataLocked()).isTrue();
		assertThat(refreshed(tooLong.record).isDeliveryDataLocked()).as("not in the file").isFalse();
	}

	@Test
	public void hourlySend_aStopWhoseNameIsTooLong_isLeftOut_butNotNotified()
	{
		final ScheduleBuilder tooLong = schedule().orderNo("ORD-LONG").bpartnerName(repeat('b', 201));

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(currentPlanningOrNull(tooLong)).as("not keyed").satisfiesAnyOf(
				planning -> assertThat(planning).isNull(),
				planning -> assertThat(planning.getCT_StopKey()).isNull());
		Mockito.verify(notifier, Mockito.never()).notifyNameTooLong(Mockito.any(), Mockito.any(), Mockito.anyInt());
	}

	/**
	 * A delivery address without postcode is not held back: the stop is in the file (its place ID is the customer number only), and the
	 * final send tells the dispatcher which address it is.
	 */
	@Test
	public void missingPostal_sentAndNotified()
	{
		final ScheduleBuilder withPostal = schedule().orderNo("ORD-OK");
		final ScheduleBuilder withoutPostal = schedule().orderNo("ORD-NOPOSTAL").address("Postfreie Strasse 7", null, "Ortlos", country("X4", "Land"));
		final List<String> fileOrderNos = new ArrayList<>();
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		invoker.onExport = sendId -> service.getFileStopsJson(sendId).forEach(stop -> fileOrderNos.addAll(stop.getOrderNos()));
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);

		final CTSendResult result = service.send(dueSend);

		assertThat(fileOrderNos).as("the stop without postcode is in the file").containsExactlyInAnyOrder("ORD-OK", "ORD-NOPOSTAL");
		assertThat(InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class).getCT_StopCount()).isEqualTo(2);
		assertThat(currentPlanning(withoutPostal).getCT_StopKey()).as("keyed").isNotNull();
		assertThat(currentPlanning(withPostal).getCT_StopKey()).isNotNull();
		Mockito.verify(notifier, Mockito.times(1)).notifyPostalMissing(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> addresses) -> addresses.size() == 1
						&& addresses.iterator().next().contains("Postfreie Strasse 7")
						&& addresses.iterator().next().contains("Ortlos")
						&& addresses.iterator().next().contains("ORD-NOPOSTAL")
						&& !addresses.iterator().next().contains("ORD-OK")));
	}

	/** A whitespace-only postcode is no postcode: reported like a missing one (the script trims it as well). */
	@Test
	public void missingPostal_blankPostcode_isNotified()
	{
		schedule().orderNo("ORD-OK");
		schedule().orderNo("ORD-BLANK").address("Leerzeichen Strasse 3", "  ", "Blankstadt", country("X6", "Land"));
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(322));
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);

		service.send(dueSend);

		Mockito.verify(notifier, Mockito.times(1)).notifyPostalMissing(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> addresses) -> addresses.size() == 1
						&& addresses.iterator().next().contains("Leerzeichen Strasse 3")
						&& addresses.iterator().next().contains("ORD-BLANK")
						&& !addresses.iterator().next().contains("ORD-OK")));
	}

	/** One text per ADDRESS: an address with a delivery and a pickup stop is listed once, with the order numbers of both stops. */
	@Test
	public void describeStopsWithoutPostal_oneTextPerAddress_notPerStop()
	{
		final ScheduleBuilder withoutPostal = schedule().orderNo("ORD-DELIVERY").address("Postfreie Strasse 7", null, "Ortlos", country("X7", "Land"));
		final ScheduleBuilder otherWithoutPostal = schedule().orderNo("ORD-OTHER").address("Andere Strasse 9", null, "Andernorts", country("X8", "Land"));
		final BPartnerLocationId locationId = BPartnerLocationId.ofRepoId(bpartner.getC_BPartner_ID(), withoutPostal.location.getC_BPartner_Location_ID());
		final BPartnerLocationId otherLocationId = BPartnerLocationId.ofRepoId(bpartner.getC_BPartner_ID(), otherWithoutPostal.location.getC_BPartner_Location_ID());

		final List<String> texts = new CTStopJsonMapper(CTMasterDataLoader.newInstanceForUnitTesting(), invoiceEmailSource).checkStops(ImmutableList.of(
				stopOf(locationId, CTDirection.DELIVERY, "ORD-DELIVERY"),
				stopOf(otherLocationId, CTDirection.DELIVERY, "ORD-OTHER"),
				stopOf(locationId, CTDirection.PICKUP, "ORD-RETURN"))).getAddressesWithoutPostal();

		assertThat(texts).hasSize(2);
		assertThat(texts.get(0)).endsWith(", Postfreie Strasse 7, Ortlos: ORD-DELIVERY, ORD-RETURN");
		assertThat(texts.get(1)).as("no untranslated word: the address, then its order numbers").endsWith(", Andere Strasse 9, Andernorts: ORD-OTHER");
	}

	private CTStop stopOf(final BPartnerLocationId locationId, final CTDirection direction, final String orderNo)
	{
		return new CTStop(CTStopKey.ofString("key-" + orderNo), MON, MON, CTTourType.NIGHT, direction, locationId, WarehouseId.ofRepoId(warehouse.getM_Warehouse_ID()),
				ImmutableList.of(new CTStopItem(ShipmentScheduleId.ofRepoId(1), orderNo, orderNo, "P1", "Product", BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE)),
				BigDecimal.ONE, BigDecimal.ONE);
	}

	@Test
	public void hourlySend_aStopWithoutPostal_isSent_butNotNotified()
	{
		final ScheduleBuilder withoutPostal = schedule().orderNo("ORD-NOPOSTAL").address("Postfreie Strasse 7", "  ", "Ortlos", country("X5", "Land"));

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		assertThat(currentPlanning(withoutPostal).getCT_StopKey()).isNotNull();
		Mockito.verify(notifier, Mockito.never()).notifyPostalMissing(Mockito.any(), Mockito.any());
	}

	// ---------------------------------------------------------------- a file without data rows / a run that becomes empty

	/**
	 * CT rejects a file without data rows: nothing is uploaded. The final send still counts as the run's final send (status S, the run is
	 * finally sent), so the deadline monitor does not report it and no later final send is due.
	 */
	@Test
	public void finalSend_withNothingToSend_isNotUploaded_butCountsAsTheRunsFinalSend()
	{
		final CTSendResult result = service.send(due(MON, TUE, CTTourType.NIGHT, true));

		final int sendId = result.getSendId().getRepoId();
		assertThat(invoker.calls).as("no upload of a file without data rows").containsExactly("pending:" + sendId, "notExported:" + sendId);
		final I_CT_Send send = InterfaceWrapperHelper.load(sendId, I_CT_Send.class);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(send.getCT_StopCount()).isZero();
		assertThat(tourInstances(nightTour).get(0).getCT_FinalSentAt()).as("the run is finally sent").isNotNull();
		assertThat(new CTTourInstanceRepository().hasInstanceWithoutFinalSend(CTRun.of(MON, CTTourType.NIGHT, TUE))).isFalse();
		Mockito.verify(notifier, Mockito.never()).notifyUploadFailed(Mockito.any());
		Mockito.verify(notifier, Mockito.never().description("nothing was uploaded, so nothing was imported")).notifyFinalImported(Mockito.any());
	}

	/**
	 * A file of two final sends where only one run has stops: CT imports the stops of that run only, so the "final send imported" notice names that
	 * run, not the empty one, even if the empty one is the first send of the file.
	 */
	@Test
	public void sendInOneFile_finalSendsWhereOneRunIsEmpty_theImportedNoticeNamesTheRunWithStops()
	{
		schedule().orderNo("ORD-N");
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.DAY, true), due(MON, TUE, CTTourType.NIGHT, true)));

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		Mockito.verify(notifier, Mockito.times(1)).notifyFinalImported(Mockito.any());
		Mockito.verify(notifier).notifyFinalImported(Mockito.argThat(send -> X_CT_Send.CT_TOURTYPE_Night.equals(send.getCT_TourType())));
	}

	/**
	 * The same file, but its upload got no answer in time (both sends result unknown, as {@link CTUploadResultService#markExpiredUploadsResultUnknown}
	 * leaves them): the late "imported" answer names the run with stops, not the empty one that is the first send of the file.
	 */
	@Test
	public void sendInOneFile_finalSendsWhereOneRunIsEmpty_theLateAnswerNoticeNamesTheRunWithStops()
	{
		schedule().orderNo("ORD-N");
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.DAY, true), due(MON, TUE, CTTourType.NIGHT, true)));
		final List<I_CT_Send> sends = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().list(I_CT_Send.class);
		sends.forEach(send -> {
			send.setCT_SendStatus(X_CT_Send.CT_SENDSTATUS_U);
			saveRecord(send);
		});

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);

		Mockito.verify(notifier, Mockito.times(1)).notifyUploadLateAnswer(Mockito.any(), Mockito.eq(CTLateAnswer.IMPORTED), Mockito.any());
		Mockito.verify(notifier).notifyUploadLateAnswer(
				Mockito.argThat(send -> X_CT_Send.CT_TOURTYPE_Night.equals(send.getCT_TourType())),
				Mockito.eq(CTLateAnswer.IMPORTED),
				Mockito.any());
	}

	@Test
	public void sendInOneFile_noRunHasAnythingToSend_nothingIsUploaded()
	{
		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false), due(MON, TUE, CTTourType.DAY, false)));

		assertThat(result.getSendCount()).isEqualTo(2);
		final List<I_CT_Send> sends = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID).create().list(I_CT_Send.class);
		final int fileSendId = sends.get(0).getCT_Send_ID();
		assertThat(invoker.calls).containsExactly("pending:" + fileSendId, "notExported:" + fileSendId);
		assertThat(sends).extracting(I_CT_Send::getCT_SendStatus).containsOnly(X_CT_Send.CT_SENDSTATUS_S);
	}

	/**
	 * A run whose orders were all cancelled between two sends has no stop any more: its tour is not in the next file, so CT does not remove
	 * the orders of the last file it received for the run. The dispatcher is told which orders to remove by hand; the plannings are still
	 * cleared (they left the run).
	 */
	@Test
	public void runThatBecomesEmpty_notifiesTheOrdersThatRemainInCT_andClearsThePlannings()
	{
		final ScheduleBuilder cancelled = schedule().orderNo("ORD-GONE");
		succeed(service.send(due(MON, TUE, CTTourType.NIGHT, false)));
		assertThat(currentPlanning(cancelled).getCT_StopKey()).isNotNull();

		cancelled.closed(true);
		final CTDueSend secondSend = due(MON, TUE, CTTourType.NIGHT, false);
		service.send(secondSend);

		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(
				ArgumentMatchers.eq(secondSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-GONE")));
		assertThat(currentPlanning(cancelled).getCT_StopKey()).as("left the run").isNull();

		// the next empty send has nothing left in CT to report
		service.send(due(MON, TUE, CTTourType.NIGHT, true));
		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(Mockito.any(), Mockito.any());
	}

	/** One file per slot: the night run still has a stop, so the file is uploaded; the day run became empty and its tour is not in it. */
	@Test
	public void sendInOneFile_oneRunBecomesEmpty_theFileIsUploaded_andTheEmptyRunsOrdersAreNotified()
	{
		schedule().orderNo("ORD-N");
		final ScheduleBuilder day = schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false), due(MON, TUE, CTTourType.DAY, false)));
		succeedAllSends();

		day.closed(true);
		invoker.calls.clear();
		final CTDueSend daySend = due(MON, TUE, CTTourType.DAY, false);
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false), daySend));

		assertThat(invoker.calls).as("the file has the night run's stop").anyMatch(call -> call.startsWith("export:"));
		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(
				ArgumentMatchers.eq(daySend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-T")));
	}

	@Test
	public void runWithStops_doesNotNotifyOrdersRemainingInCT()
	{
		schedule().orderNo("ORD-1");
		final ScheduleBuilder cancelled = schedule().orderNo("ORD-2");
		succeed(service.send(due(MON, TUE, CTTourType.NIGHT, false)));

		cancelled.closed(true);
		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		Mockito.verify(notifier, Mockito.never()).notifyOrdersRemainInCT(Mockito.any(), Mockito.any());
	}

	/** An order CT reported delivered needs no removal by hand: it is not in the notice. */
	@Test
	public void runThatBecomesEmpty_ordersCTReportedDelivered_areNotInTheNotice()
	{
		final ScheduleBuilder delivered = schedule().orderNo("ORD-D");
		final ScheduleBuilder open = schedule().orderNo("ORD-O");
		succeed(service.send(due(MON, TUE, CTTourType.NIGHT, false)));
		setStatus(delivered, CTPlanningStatus.DELIVERED);
		delivered.closed(true);
		open.closed(true);

		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(
				Mockito.any(),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-O")));
	}

	/** Orders whose only send never reached CT (upload failed) are not in CT: nothing to remove by hand. */
	@Test
	public void runThatBecomesEmpty_ordersThatNeverReachedCT_areNotNotified()
	{
		final ScheduleBuilder s = schedule().orderNo("ORD-NEVER");
		invoker.outcome = CTExportOutcome.failed(null, "SFTP connection refused");
		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		invoker.outcome = CTExportOutcome.ok(null);
		s.closed(true);
		service.send(due(MON, TUE, CTTourType.NIGHT, false));

		Mockito.verify(notifier, Mockito.never()).notifyOrdersRemainInCT(Mockito.any(), Mockito.any());
	}

	/**
	 * The run's only order drops to nothing to deliver after its final send was created but before the file was built (one file per slot,
	 * the day run's send is created in between): the night run is empty in the file, so CT keeps the order it received before. The dispatcher
	 * is told; the final send's success neither marks nor locks the order, and leaves no stop key and no tour on it.
	 */
	@Test
	public void runEmptiedBetweenSendAndExport_notifiesTheOrdersThatRemainInCT_andLeavesNoStaleKey()
	{
		final ScheduleBuilder night = schedule().orderNo("ORD-N");
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		succeed(service.send(due(MON, TUE, CTTourType.NIGHT, false)));
		final I_CT_Tour tour = onNewTour(currentPlanning(night)); // assigned by CT before the final send

		Mockito.doAnswer(invocation -> {
			final I_M_Tour_Instance tourInstance = invocation.getArgument(0);
			final boolean nightFinalSendCreated = Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class)
					.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, X_CT_Send.CT_TOURTYPE_Night)
					.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
					.create().anyMatch();
			if (tourInstance.getM_Tour_ID() == dayTour.getM_Tour_ID() && nightFinalSendCreated)
			{
				night.qtyToDeliver("0"); // e.g. a recompute, after the night run's final send was created
			}
			return invocation.callRealMethod();
		}).when(runLock).lock(ArgumentMatchers.any());
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true), due(MON, TUE, CTTourType.DAY, true)));

		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(
				ArgumentMatchers.argThat((CTDueSend run) -> run.getTourType() == CTTourType.NIGHT && run.getRunDate().equals(MON)),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-N")));

		new CTSendSuccessListener(new CTSendLookup(new CTSendRepository()), uploadResults)
				.onInvocationSuccess(PInstanceId.ofRepoId(321), ExternalSystemInvocationContext.UNKNOWN, HttpStatus.OK);
		final I_M_Delivery_Planning planning = currentPlanning(night);
		assertThat(planning.isCT_FinalSent()).isFalse();
		assertThat(planning.getCT_StopKey()).as("no stale key of the finally sent run").isNull();
		assertLeftItsTour(planning);
		assertThat(refreshed(tour).isActive()).as("no stop left").isFalse();
		assertThat(refreshed(night.record).isDeliveryDataLocked()).isFalse();
	}

	/**
	 * The empty day run shares its slot file with the night run, and that file's upload keeps failing: CT still holds the day run's orders,
	 * but the dispatcher was told so with the first empty send; the next empty sends do not repeat it.
	 */
	@Test
	public void emptyRunInAFailingSharedFile_isNotifiedOncePerRun()
	{
		schedule().orderNo("ORD-N");
		final ScheduleBuilder day = schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false), due(MON, TUE, CTTourType.DAY, false)));
		succeedAllSends();

		day.closed(true);
		invoker.outcome = CTExportOutcome.failed(null, "SFTP connection refused");
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false, Instant.parse("2026-11-23T06:30:00Z")), due(MON, TUE, CTTourType.DAY, false, Instant.parse("2026-11-23T06:30:00Z"))));
		service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false, Instant.parse("2026-11-23T07:30:00Z")), due(MON, TUE, CTTourType.DAY, false, Instant.parse("2026-11-23T07:30:00Z"))));

		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(
				Mockito.any(),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-T")));
	}

	/** A re-upload with nothing left to send is not uploaded; the run stays finally sent at the same time, and CT's orders are notified. */
	@Test
	public void reUpload_withNothingToSend_isNotUploaded_keepsTheFinalSentTime_andNotifiesTheOrdersThatRemainInCT()
	{
		final ScheduleBuilder s = schedule().orderNo("ORD-RU");
		succeed(service.send(due(MON, TUE, CTTourType.NIGHT, true)));
		final Timestamp finalSentAt = tourInstances(nightTour).get(0).getCT_FinalSentAt();
		assertThat(finalSentAt).isNotNull();

		s.closed(true);
		invoker.calls.clear();
		final CTSendResult reUpload = service.reUpload(due(MON, TUE, CTTourType.NIGHT, true));

		final int sendId = reUpload.getSendId().getRepoId();
		assertThat(invoker.calls).containsExactly("pending:" + sendId, "notExported:" + sendId);
		assertThat(InterfaceWrapperHelper.load(sendId, I_CT_Send.class).getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_S);
		assertThat(tourInstances(nightTour).get(0).getCT_FinalSentAt()).isEqualTo(finalSentAt);
		Mockito.verify(notifier, Mockito.times(1).description("only the first final send was imported; the empty re-upload uploaded nothing")).notifyFinalImported(Mockito.any());
		Mockito.verify(notifier, Mockito.times(1)).notifyOrdersRemainInCT(
				Mockito.any(),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-RU")));
	}

	/** Building the file before the export fails like the export itself: the send is errored and the failure notified, nothing is thrown. */
	@Test
	public void buildingTheFileFails_theSendIsErrored_andNotified()
	{
		final ScheduleBuilder s = schedule().orderNo("ORD-X");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);
		final CTScheduleSelector failingSelector = Mockito.spy(new CTScheduleSelector(new CTShipperShippingTypeFilter(CTMasterDataLoader.newInstanceForUnitTesting()), new CTTourMasterDeliveryDayFilter(CTMasterDataLoader.newInstanceForUnitTesting(), new CTTourInstanceRepository()), new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository()), CTMasterDataLoader.newInstanceForUnitTesting()));
		Mockito.doThrow(new AdempiereException("master data gone")).when(failingSelector).getLines(ArgumentMatchers.any(), ArgumentMatchers.any());
		final CTSendService failingService = testServices().selector(failingSelector).planningEnsurer(new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository())).build().newSendService();

		final CTSendResult result = failingService.send(dueSend);

		final I_CT_Send send = InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
		assertThat(send.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_E);
		assertThat(send.getErrorMsg()).contains("master data gone");
		Mockito.verify(notifier, Mockito.times(1)).notifyUploadFailed(Mockito.any());
		assertThat(invoker.calls).noneMatch(call -> call.startsWith("export:"));
		assertThat(invoker.calls).as("the export-status row is closed as failed, not left pending").contains("exportFailed:" + send.getCT_Send_ID());
		assertThat(currentPlanning(s).getCT_StopKey()).isNotNull();
	}

	// ---------------------------------------------------------------- delivery date of another run (a non-business day removed after a send)

	@Test
	public void dayRunWhoseDeliveryDateBelongsToAFinallySentRun_isDueAndRefused()
	{
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		final CTRunCalendar runCalendar = runCalendar();
		final ShipperId shipperId = ShipperId.ofRepoId(ctShipper.getM_Shipper_ID());
		final I_C_NonBusinessDay thursdayOff = nonBusinessDay(THU);
		final CTDueSend wednesdayRun = runCalendar.getDueSend(at(WED, 14, 40), shipperId, CTTourType.DAY).orElseThrow(AssertionError::new);
		assertThat(wednesdayRun.getDeliveryDate()).isEqualTo(FRI);
		succeed(service.send(wednesdayRun)); // finally sent
		thursdayOff.setIsActive(false);
		saveRecord(thursdayOff);

		final CTDueSend thursdayRun = runCalendar.getDueSend(at(THU, 7, 35), shipperId, CTTourType.DAY).orElseThrow(AssertionError::new);
		assertThat(thursdayRun.getDeliveryDate()).isEqualTo(FRI);
		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(thursdayRun));

		assertThat(result.getSendCount()).isZero();
		assertThat(result.getFailedCount()).isEqualTo(1);
		assertThat(sendRunDates()).containsExactly(WED);
		Mockito.verify(notifier, Mockito.times(1)).notifyRunDeliveryDateTaken(
				ArgumentMatchers.argThat((CTRun run) -> run.getRunDate().equals(THU)),
				ArgumentMatchers.argThat((CTRun run) -> run.getRunDate().equals(WED)),
				ArgumentMatchers.eq(thursdayRun.getSlotStart()));
	}

	@Test
	public void dayRunWhoseDeliveryDateBelongsToAnotherRun_isRefusedNotMerged()
	{
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		service.send(due(WED, FRI, CTTourType.DAY, false));

		assertThatThrownBy(() -> service.send(due(THU, FRI, CTTourType.DAY, false))).isInstanceOf(CTRunDeliveryDateTakenException.class);

		assertThat(sendRunDates()).containsExactly(WED);
		Mockito.verify(notifier, Mockito.times(1)).notifyRunDeliveryDateTaken(Mockito.any(), Mockito.any(), Mockito.any());
	}

	@Test
	public void refusedRun_inSlotFile_otherRunsAreStillSent()
	{
		schedule().orderNo("ORD-T").locationTourType(X_CT_Send.CT_TOURTYPE_Day);
		service.send(due(WED, FRI, CTTourType.DAY, false));

		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(THU, FRI, CTTourType.DAY, false), due(THU, FRI, CTTourType.NIGHT, false)));

		assertThat(result.getSendCount()).isEqualTo(1);
		assertThat(result.getFailedCount()).isEqualTo(1);
		assertThat(sendRunDates()).containsExactly(WED, THU);
	}

	// ---------------------------------------------------------------- address limit (street, postcode, city and country name together, 200 characters)

	@Test
	public void finalSend_aStopWhoseAddressIsLongerThan200Characters_isLeftOut_notKeyed_andNotified()
	{
		// CT's address string: "<street>, <postcode> <city>, <country name>" = 100 + 2 + 5 + 1 + 60 + 2 + country name
		final ScheduleBuilder ok = schedule().orderNo("ORD-OK").address(repeat('s', 100), "12345", repeat('c', 60), country("X1", repeat('n', 30)));
		final ScheduleBuilder tooLong = schedule().orderNo("ORD-LONG").address(repeat('s', 100), "12345", repeat('c', 60), country("X2", repeat('n', 31)));
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);

		final CTSendResult result = service.send(dueSend);

		assertThat(InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class).getCT_StopCount()).as("200 characters are sent").isEqualTo(1);
		assertThat(currentPlanning(ok).getCT_StopKey()).isNotNull();
		assertThat(currentPlanningOrNull(tooLong)).as("not keyed").satisfiesAnyOf(
				planning -> assertThat(planning).isNull(),
				planning -> assertThat(planning.getCT_StopKey()).isNull());
		Mockito.verify(notifier, Mockito.times(1)).notifyAddressTooLong(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.size() == 1 && nos.contains("ORD-LONG")),
				ArgumentMatchers.eq(200));
	}

	@Test
	public void finalSend_aDepotAddressLongerThan200Characters_leavesOutTheStop()
	{
		final I_C_Location depotLocation = InterfaceWrapperHelper.load(warehouse.getC_Location_ID(), I_C_Location.class);
		depotLocation.setAddress1(repeat('s', 100));
		depotLocation.setCity(repeat('c', 60));
		depotLocation.setPostal("12345");
		depotLocation.setC_Country_ID(country("X3", repeat('n', 31)).getC_Country_ID());
		saveRecord(depotLocation);
		schedule().orderNo("ORD-DEPOT");
		final CTDueSend dueSend = due(MON, TUE, CTTourType.NIGHT, true);

		final CTSendResult result = service.send(dueSend);

		assertThat(InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class).getCT_StopCount()).isZero();
		Mockito.verify(notifier, Mockito.times(1)).notifyAddressTooLong(
				ArgumentMatchers.eq(dueSend),
				ArgumentMatchers.argThat((Collection<String> nos) -> nos.contains("ORD-DEPOT")),
				ArgumentMatchers.eq(200));
	}

	// ---------------------------------------------------------------- one upload at a time

	private static final Instant UPLOAD_TIME = Instant.parse("2026-11-23T14:00:00Z");
	/**
	 * The fixed clock takes the JVM's zone: a date is written with the clock's zone and read back with the JVM's ({@code TimeUtil}), so a clock in
	 * another zone would shift the run dates of the sends.
	 */
	private static final ZoneId JVM_ZONE = ZoneId.systemDefault();

	/** Sends the run as the scheduler does and leaves the upload awaiting its answer (status P, export invoked at {@link #UPLOAD_TIME}). */
	private I_CT_Send uploadAwaitingResponse()
	{
		SystemTime.setFixedTimeSource(UPLOAD_TIME.atZone(JVM_ZONE));
		invoker.outcome = CTExportOutcome.ok(PInstanceId.ofRepoId(321));
		final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false)));
		assertThat(result.getSendCount()).isEqualTo(1);
		final I_CT_Send send = sendsInIdOrder().get(0);
		assertThat(send.getCT_ExportedAt()).as("the export time is set with the clock of the system").isEqualTo(Timestamp.from(UPLOAD_TIME));
		return send;
	}

	@Test
	public void noSecondUploadWhileFirstAwaitsResponse()
	{
		try
		{
			schedule();
			uploadAwaitingResponse();
			invoker.calls.clear();

			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(5 * 60).atZone(JVM_ZONE));
			final CTFileSendResult result = service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, true)));

			assertThat(result.getSendCount()).as("the due send is skipped").isZero();
			assertThat(sendsInIdOrder()).as("no second send").hasSize(1);
			assertThat(invoker.calls).as("nothing uploaded").isEmpty();
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	@Test
	public void skippedFinalSendRunsOnNextTick()
	{
		try
		{
			schedule();
			final I_CT_Send awaiting = uploadAwaitingResponse();
			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(5 * 60).atZone(JVM_ZONE));
			final CTDueSend finalSend = due(MON, TUE, CTTourType.NIGHT, true);
			assertThat(service.sendInOneFile(ImmutableList.of(finalSend)).getSendCount()).isZero();

			// the answer of the first upload arrived: the next tick sends the skipped final send
			uploadResults.markFileSuccess(awaiting);
			final CTFileSendResult next = service.sendInOneFile(ImmutableList.of(finalSend));

			assertThat(next.getSendCount()).isEqualTo(1);
			assertThat(sendsInIdOrder()).hasSize(2);
			assertThat(sendsInIdOrder().get(1).isCT_Final()).isTrue();
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	/** The client waits at most 900 s for the answer: after 16 minutes without one the upload is a result-unknown (U) send and no longer holds back the next one. */
	@Test
	public void uploadWithoutAnswer_after16Minutes_becomesResultUnknown_andNoLongerHoldsBackTheNextOne()
	{
		try
		{
			schedule();
			final I_CT_Send awaiting = uploadAwaitingResponse();
			final CTDueSend finalSend = due(MON, TUE, CTTourType.NIGHT, true);

			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(15 * 60).atZone(JVM_ZONE));
			assertThat(service.sendInOneFile(ImmutableList.of(finalSend)).getSendCount()).as("after 15 minutes").isZero();
			refresh(awaiting);
			assertThat(awaiting.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_P);

			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(17 * 60).atZone(JVM_ZONE));
			assertThat(service.sendInOneFile(ImmutableList.of(finalSend)).getSendCount()).as("after 17 minutes").isEqualTo(1);
			refresh(awaiting);
			assertThat(awaiting.getCT_SendStatus()).as("treated as outcome U").isEqualTo(X_CT_Send.CT_SENDSTATUS_U);
			Mockito.verify(notifier).notifyUploadResultUnknown(ArgumentMatchers.argThat(send -> send.getCT_Send_ID() == awaiting.getCT_Send_ID()));
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	/** The scheduler resolves an expired upload on every tick, also when nothing is due. */
	@Test
	public void expiredUpload_isResolvedByTheTick_evenWithNothingDue()
	{
		try
		{
			schedule();
			final I_CT_Send awaiting = uploadAwaitingResponse();

			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(17 * 60).atZone(JVM_ZONE));
			uploadResults.markExpiredUploadsResultUnknown();

			refresh(awaiting);
			assertThat(awaiting.getCT_SendStatus()).isEqualTo(X_CT_Send.CT_SENDSTATUS_U);
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	/** The window follows the endpoint's read timeout (+ 60 s), not a fixed 16 minutes. */
	@Test
	public void awaitingWindow_followsTheEndpointsReadTimeout()
	{
		try
		{
			schedule();
			invoker.responseTimeout = Duration.ofMinutes(30);
			uploadAwaitingResponse();
			final CTDueSend finalSend = due(MON, TUE, CTTourType.NIGHT, true);

			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(20 * 60).atZone(JVM_ZONE));
			assertThat(service.sendInOneFile(ImmutableList.of(finalSend)).getSendCount()).as("after 20 minutes, read timeout 30 minutes").isZero();

			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(31 * 60 + 1).atZone(JVM_ZONE));
			assertThat(service.sendInOneFile(ImmutableList.of(finalSend)).getSendCount()).as("after the read timeout plus the margin").isEqualTo(1);
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	/** Check and upload are one step: a concurrent caller (scheduler, manual action, other node) that meets the upload lock is refused. */
	@Test
	public void concurrentUpload_isRefused_whileAnotherHoldsTheUploadLock()
	{
		schedule();
		final ILock otherUpload = new CTUploadLock().tryLock(UPLOAD_ENDPOINT_ID).orElseThrow(() -> new AssertionError("the upload lock is free"));
		try
		{
			assertThat(service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false))).getSendCount()).as("scheduler tick").isZero();
			assertThatThrownBy(() -> service.send(due(MON, TUE, CTTourType.NIGHT, true)))
					.as("send final now")
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(CTSendService.MSG_UploadAwaitsResponse.toAD_Message());
			assertThat(sendsInIdOrder()).isEmpty();
		}
		finally
		{
			otherUpload.unlockAll();
		}

		assertThat(service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false))).getSendCount()).as("lock released").isEqualTo(1);
		assertThat(new CTUploadLock().tryLock(UPLOAD_ENDPOINT_ID)).as("the service released its lock").isPresent();
	}

	/** The lock is the endpoint's: Connect-Transport takes one file at a time per endpoint, an upload to another endpoint does not block. */
	@Test
	public void uploadLockOfAnotherEndpoint_doesNotBlock()
	{
		schedule();
		final ILock otherEndpointUpload = new CTUploadLock().tryLock(ExternalSystemEndpointId.ofRepoId(UPLOAD_ENDPOINT_ID.getRepoId() + 1))
				.orElseThrow(() -> new AssertionError("the upload lock is free"));
		try
		{
			assertThat(service.sendInOneFile(ImmutableList.of(due(MON, TUE, CTTourType.NIGHT, false))).getSendCount()).isEqualTo(1);
		}
		finally
		{
			otherEndpointUpload.unlockAll();
		}
	}

	@Test
	public void guardCoversReUploadAndSendFinalNow()
	{
		try
		{
			schedule();
			uploadAwaitingResponse();
			SystemTime.setFixedTimeSource(UPLOAD_TIME.plusSeconds(60).atZone(JVM_ZONE));
			final I_M_Tour_Instance tourInstance = tourInstances(nightTour).get(0);
			final CTRunCalendar runCalendar = Mockito.mock(CTRunCalendar.class);
			Mockito.when(runCalendar.getDeliveryDate(ArgumentMatchers.any(), ArgumentMatchers.any())).thenReturn(TUE);
			final CTFinalSendNow finalSendNow = new CTFinalSendNow(service, runCalendar, new CTTourInstanceRepository());

			assertThatThrownBy(() -> finalSendNow.sendNow(tourInstance))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(CTSendService.MSG_UploadAwaitsResponse.toAD_Message());
			assertThatThrownBy(() -> service.reUpload(due(MON, TUE, CTTourType.NIGHT, true)))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(CTSendService.MSG_UploadAwaitsResponse.toAD_Message());
			assertThat(sendsInIdOrder()).as("no further send").hasSize(1);
		}
		finally
		{
			SystemTime.resetTimeSource();
		}
	}

	// ---------------------------------------------------------------- helpers

	private CTRunCalendar runCalendar()
	{
		ctShipper.setOrderTransmissionStartTime(Timestamp.valueOf("1970-01-01 06:30:00"));
		ctShipper.setOrderCutOffTime(Timestamp.valueOf("1970-01-01 14:30:00"));
		saveRecord(ctShipper);
		return new CTRunCalendar(new CTFinalSends(new CTTourInstanceRepository(), new CTSendRepository()), new CTSendRepository(), CTMasterDataLoader.newInstanceForUnitTesting());
	}

	private static Instant at(final LocalDate date, final int hour, final int minute)
	{
		return date.atTime(hour, minute).atZone(ORG_ZONE).toInstant();
	}

	private static I_C_NonBusinessDay nonBusinessDay(final LocalDate date)
	{
		final I_C_Calendar calendar = newInstance(I_C_Calendar.class);
		saveRecord(calendar);
		final I_C_NonBusinessDay nonBusinessDay = newInstance(I_C_NonBusinessDay.class);
		nonBusinessDay.setC_Calendar_ID(calendar.getC_Calendar_ID());
		nonBusinessDay.setDate1(TimeUtil.asTimestamp(date));
		nonBusinessDay.setName("holiday");
		saveRecord(nonBusinessDay);
		return nonBusinessDay;
	}

	/** the run dates of the sends, in the order the sends were created */
	private static List<LocalDate> sendRunDates()
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.stream()
				.map(send -> TimeUtil.asLocalDate(send.getCT_RunDate()))
				.collect(ImmutableList.toImmutableList());
	}

	private void succeed(final CTSendResult result)
	{
		uploadResults.markFileSuccess(InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class));
	}

	private void succeedAllSends()
	{
		Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send.class).create().list(I_CT_Send.class).forEach(uploadResults::markFileSuccess);
	}

	private static I_C_Country country(final String countryCode, final String name)
	{
		final I_C_Country country = newInstance(I_C_Country.class);
		country.setCountryCode(countryCode);
		country.setName(name);
		saveRecord(country);
		return country;
	}

	private static String repeat(final char c, final int count)
	{
		final StringBuilder sb = new StringBuilder();
		for (int i = 0; i < count; i++)
		{
			sb.append(c);
		}
		return sb.toString();
	}

	private static class StubInvoker implements CTExportInvoker
	{
		final List<String> calls = new ArrayList<>();
		CTExportOutcome outcome = CTExportOutcome.ok(null);
		/** the read timeout of the endpoint; {@code null}: none configured */
		Duration responseTimeout;
		/** what the export does with the file, e.g. build it as the real export's outbound-data process does */
		Consumer<CTSendId> onExport = sendId -> {};

		@Override
		public Optional<Duration> getUploadResponseTimeout()
		{
			return Optional.ofNullable(responseTimeout);
		}

		@Override
		public Optional<ExternalSystemEndpointId> getUploadEndpointId()
		{
			return Optional.of(UPLOAD_ENDPOINT_ID);
		}

		@Override
		public void recordPending(final CTSendId ctSendId)
		{
			calls.add("pending:" + ctSendId.getRepoId());
		}

		@Override
		public void recordNotExported(final CTSendId ctSendId)
		{
			calls.add("notExported:" + ctSendId.getRepoId());
		}

		@Override
		public void recordExportFailed(final CTSendId ctSendId, final String errorMsg)
		{
			calls.add("exportFailed:" + ctSendId.getRepoId());
		}

		@Override
		public CTExportOutcome export(final CTSendId ctSendId)
		{
			calls.add("export:" + ctSendId.getRepoId());
			onExport.accept(ctSendId);
			return outcome;
		}
	}

	private CTDueSend due(final LocalDate runDate, final LocalDate deliveryDate, final CTTourType tourType, final boolean isFinal)
	{
		return due(runDate, deliveryDate, tourType, isFinal, Instant.parse("2026-11-23T05:30:00Z"));
	}

	private CTDueSend due(final LocalDate runDate, final LocalDate deliveryDate, final CTTourType tourType, final boolean isFinal, final Instant slotStart)
	{
		return CTDueSend.builder()
				.runDate(runDate)
				.deliveryDate(deliveryDate)
				.tourType(tourType)
				.isFinal(isFinal)
				.slotStart(slotStart)
				.build();
	}

	private I_M_Tour tour(final String name, final String tourType)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName(name);
		tour.setTourType(tourType);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.ofCode(tourType), tour);
		return tour;
	}

	private List<I_M_Tour_Instance> tourInstances(final I_M_Tour tour)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_M_Tour_Instance.class)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, tour.getM_Tour_ID())
				.create()
				.list(I_M_Tour_Instance.class);
	}

	/** The planning is on a new active CT tour, as a {@code tour_assigned} puts it (position 3, ETAs, time received). */
	private static I_CT_Tour onNewTour(final I_M_Delivery_Planning planning)
	{
		final I_CT_Tour tour = newInstance(I_CT_Tour.class);
		tour.setIsActive(true);
		saveRecord(tour);
		putOnTour(planning, tour);
		return tour;
	}

	private static void putOnTour(final I_M_Delivery_Planning planning, final I_CT_Tour tour)
	{
		planning.setCT_Tour_ID(tour.getCT_Tour_ID());
		planning.setCT_StopSeqNo(3);
		planning.setCT_ETA_Arrived(TimeUtil.asTimestamp(TUE));
		planning.setCT_ETA_Done(TimeUtil.asTimestamp(TUE));
		planning.setCT_AssignedReceivedAt(TimeUtil.asTimestamp(MON));
		planning.setCT_Status(X_M_Delivery_Planning.CT_STATUS_P);
		saveRecord(planning);
	}

	private static void assertLeftItsTour(final I_M_Delivery_Planning planning)
	{
		assertThat(planning.getCT_Tour_ID()).isLessThanOrEqualTo(0);
		assertThat(planning.getCT_StopSeqNo()).isZero();
		assertThat(planning.getCT_ETA_Arrived()).isNull();
		assertThat(planning.getCT_ETA_Done()).isNull();
		assertThat(planning.getCT_AssignedReceivedAt()).isNull();
	}

	private I_M_Delivery_Planning currentPlanning(final ScheduleBuilder s)
	{
		final I_M_Delivery_Planning planning = currentPlanningOrNull(s);
		assertThat(planning).isNotNull();
		return planning;
	}

	private I_M_Delivery_Planning currentPlanningOrNull(final ScheduleBuilder s)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_M_Delivery_Planning.class)
				.addEqualsFilter(I_M_Delivery_Planning.COLUMNNAME_M_ShipmentSchedule_ID, s.id())
				.orderByDescending(I_M_Delivery_Planning.COLUMNNAME_M_Delivery_Planning_ID)
				.create()
				.first(I_M_Delivery_Planning.class);
	}

	private static <T> T refreshed(final T record)
	{
		refresh(record);
		return record;
	}

	private static I_C_Location newCLocation(final String address1, final String postal, final String city)
	{
		final I_C_Country country = Services.get(IQueryBL.class).createQueryBuilder(I_C_Country.class)
				.addEqualsFilter(I_C_Country.COLUMNNAME_CountryCode, "DE").create().first(I_C_Country.class);
		final I_C_Country de;
		if (country == null)
		{
			de = newInstance(I_C_Country.class);
			de.setCountryCode("DE");
			saveRecord(de);
		}
		else
		{
			de = country;
		}
		final I_C_Location cLocation = newInstance(I_C_Location.class);
		cLocation.setC_Country_ID(de.getC_Country_ID());
		cLocation.setAddress1(address1);
		cLocation.setPostal(postal);
		cLocation.setCity(city);
		cLocation.setLatitude(new BigDecimal("48.1"));
		cLocation.setLongitude(new BigDecimal("9.2"));
		saveRecord(cLocation);
		return cLocation;
	}

	private ScheduleBuilder schedule()
	{
		return new ScheduleBuilder();
	}

	private class ScheduleBuilder
	{
		private final I_M_ShipmentSchedule record = newInstance(I_M_ShipmentSchedule.class);
		private final I_C_BPartner_Location location = newInstance(I_C_BPartner_Location.class);
		private final I_C_Order order = newInstance(I_C_Order.class);
		private final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		private final I_C_Location cLocation = newCLocation("Musterstrasse 5", "12345", "Musterstadt");
		/** the tour type of the every-day customer tour the address is on; {@code null}: on no tour */
		private String locationTourType = X_CT_Send.CT_TOURTYPE_Night;
		private final List<I_M_TourVersionLine> tourLines = new ArrayList<>();
		private LocalDate deliveryDate = MON;
		private String orderNo = "ORD-1";
		private String poReference;
		private BigDecimal qtyOrdered = new BigDecimal("4");
		private BigDecimal qtyDelivered = BigDecimal.ZERO;
		/** what the shipment schedule updater computed as available for delivery; by default the whole default order quantity */
		private BigDecimal qtyToDeliver = new BigDecimal("4");
		private boolean closed;
		private String endCustomerReference;
		private BigDecimal price;
		private String bpartnerName;
		private String email;
		private String shipToContactEmail;
		private boolean shipToContactActive = true;
		private I_AD_User shipToContact;
		private String otherContactEmail;
		private I_AD_User otherContact;
		private String deliveryInfo;

		ScheduleBuilder()
		{
			saveAll();
		}

		ScheduleBuilder locationTourType(final String v) { locationTourType = v; return saveAll(); }
		ScheduleBuilder deliveryDate(final LocalDate v) { deliveryDate = v; return saveAll(); }
		ScheduleBuilder orderNo(final String v) { orderNo = v; return saveAll(); }
		ScheduleBuilder poReference(final String v) { poReference = v; return saveAll(); }
		ScheduleBuilder qtyOrdered(final String v) { qtyOrdered = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyDelivered(final String v) { qtyDelivered = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder qtyToDeliver(final String v) { qtyToDeliver = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder closed(final boolean v) { closed = v; return saveAll(); }
		ScheduleBuilder endCustomerReference(final String v) { endCustomerReference = v; return saveAll(); }
		ScheduleBuilder price(final String v) { price = new BigDecimal(v); return saveAll(); }
		ScheduleBuilder bpartnerName(final String v) { bpartnerName = v; return saveAll(); }
		ScheduleBuilder email(final String v) { email = v; return saveAll(); }
		ScheduleBuilder shipToContactEmail(final String v) { shipToContactEmail = v; return saveAll(); }
		ScheduleBuilder shipToContactActive(final boolean v) { shipToContactActive = v; return saveAll(); }
		ScheduleBuilder otherContactEmail(final String v) { otherContactEmail = v; return saveAll(); }
		ScheduleBuilder deliveryInfo(final String v) { deliveryInfo = v; return saveAll(); }

		ScheduleBuilder address(final String address1, final String postal, final String city, final I_C_Country country)
		{
			cLocation.setAddress1(address1);
			cLocation.setPostal(postal);
			cLocation.setCity(city);
			cLocation.setC_Country_ID(country.getC_Country_ID());
			saveRecord(cLocation);
			return this;
		}

		/** Clears the delivery address coordinates (NULL columns) — a location metasfresh has no lat/long for. */
		ScheduleBuilder noCoordinates()
		{
			cLocation.setLatitude(null);
			cLocation.setLongitude(null);
			saveRecord(cLocation);
			return this;
		}

		/** a contact of the partner at this location */
		private I_AD_User saveContact(@Nullable final I_AD_User existing, final String email, final boolean shipToDefault, final boolean active)
		{
			final I_AD_User contact = existing != null ? existing : newInstance(I_AD_User.class);
			contact.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			contact.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			contact.setName("Contact " + email);
			contact.setEMail(email);
			contact.setIsShipToContact_Default(shipToDefault);
			contact.setIsActive(active);
			saveRecord(contact);
			return contact;
		}

		ShipmentScheduleId id()
		{
			return ShipmentScheduleId.ofRepoId(record.getM_ShipmentSchedule_ID());
		}

		private ScheduleBuilder saveAll()
		{
			location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			location.setC_Location_ID(cLocation.getC_Location_ID());
			location.setBPartnerName(bpartnerName);
			location.setEMail(email);
			location.setDeliveryInfo(deliveryInfo);
			saveRecord(location);
			CTTourMasterTestHelper.replaceEveryDayTour(tourLines, location, locationTourType);
			if (shipToContactEmail != null)
			{
				shipToContact = saveContact(shipToContact, shipToContactEmail, true, shipToContactActive);
			}
			if (otherContactEmail != null)
			{
				otherContact = saveContact(otherContact, otherContactEmail, false, true);
			}

			order.setAD_Org_ID(orgId.getRepoId());
			order.setDocumentNo(orderNo);
			order.setPOReference(poReference);
			order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			order.setC_BPartner_Location_Value_ID(cLocation.getC_Location_ID());
			saveRecord(order);

			orderLine.setC_Order_ID(order.getC_Order_ID());
			orderLine.setPriceActual(price == null ? BigDecimal.ZERO : price);
			// custom column without a generated getter: the POJO wrapper only accepts it set directly
			POJOWrapper.getWrapper(orderLine).setValue(CTStopJsonMapper.COLUMNNAME_C_OrderLine_EndCustomerReference, endCustomerReference);
			saveRecord(orderLine);

			record.setAD_Org_ID(orgId.getRepoId());
			record.setC_Order_ID(order.getC_Order_ID());
			record.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
			record.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			record.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			record.setM_Warehouse_ID(warehouse.getM_Warehouse_ID());
			record.setM_Product_ID(product.getM_Product_ID());
			record.setM_Shipper_ID(ctShipper.getM_Shipper_ID());
			record.setDeliveryDate(TimeUtil.asTimestamp(deliveryDate.atTime(8, 0).atZone(ORG_ZONE)));
			record.setQtyOrdered_Calculated(qtyOrdered);
			record.setQtyDelivered(qtyDelivered);
			record.setQtyToDeliver(qtyToDeliver);
			record.setIsClosed(closed);
			saveRecord(record);
			return this;
		}
	}
}
