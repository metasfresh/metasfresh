package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.CTTourMasterTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_CT_Send_Planning;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.connecttransport.notify.CTNotifier;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.connecttransport.send.json.JsonCTStop;
import de.metas.connecttransport.send.json.JsonCTStopItem;
import de.metas.deliveryplanning.DeliveryInstructionRepository;
import de.metas.deliveryplanning.DeliveryInstructionService;
import de.metas.deliveryplanning.DeliveryPlanningAllocRepository;
import de.metas.deliveryplanning.DeliveryPlanningRepository;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.deliveryplanning.MeansOfTransportationService;
import de.metas.document.dimension.DimensionService;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.notification.INotificationBL;
import de.metas.organization.OrgId;
import de.metas.shipping.MPackageRepository;
import de.metas.shipping.ShipperRepository;
import de.metas.shipping.ShipperTransportationDocSubTypeGuard;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_TourVersionLine;
import de.metas.user.UserId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Location;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Shipper;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Return pickups in the sends of a run (decisions 8 and 9 of the pickup plan, without the final lock and the re-upload): a pickup goes with a delivery to its
 * address into the send, its snapshot and its file.
 */
public class CTSendServicePickupTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");
	private static final LocalDate MON = LocalDate.of(2026, 11, 23);
	private static final LocalDate TUE = MON.plusDays(1);

	private OrgId orgId;
	private I_M_Shipper ctShipper;
	private I_M_Warehouse warehouse;
	private I_M_Product product;
	private I_C_BPartner bpartner;
	private DeliveryPlanningService deliveryPlanningService;
	private ReturnPickupRepository returnPickupRepository;
	private CTSendService service;
	private CTSendTestServices services;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Env.setLoggedUserId(Env.getCtx(), UserId.METASFRESH);
		Services.registerService(INotificationBL.class, Mockito.mock(INotificationBL.class));
		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);

		final DeliveryPlanningRepository deliveryPlanningRepository = new DeliveryPlanningRepository(Mockito.mock(DimensionService.class));
		final DeliveryPlanningAllocRepository allocRepository = new DeliveryPlanningAllocRepository();
		deliveryPlanningService = new DeliveryPlanningService(
				Mockito.mock(ShipperRepository.class),
				deliveryPlanningRepository,
				allocRepository,
				new DeliveryInstructionService(deliveryPlanningRepository, allocRepository, new DeliveryInstructionRepository(Mockito.mock(DimensionService.class)), new MPackageRepository()),
				Mockito.mock(DimensionService.class),
				Mockito.mock(MeansOfTransportationService.class),
				new ShipperTransportationDocSubTypeGuard());
		returnPickupRepository = Mockito.spy(new ReturnPickupRepository());
		service = newService();

		ctShipper = newInstance(I_M_Shipper.class);
		ctShipper.setAD_Org_ID(orgId.getRepoId());
		ctShipper.setName("CT shipper");
		ctShipper.setShipperGateway(CTShipperGateway.ID.toJson());
		saveRecord(ctShipper);
		Services.get(ISysConfigBL.class).setValue(CTStopJsonMapper.SYSCONFIG_DropOffPermissionText, "Wie vertraglich vereinbart", ClientId.SYSTEM, OrgId.ANY);

		tour("Nachttour", X_CT_Send.CT_TOURTYPE_Night);
		tour("Tagtour", X_CT_Send.CT_TOURTYPE_Day);

		warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setValue("DEPOT");
		warehouse.setName("Depot Nord");
		warehouse.setCarrierPlaceId("0-90001");
		warehouse.setC_Location_ID(newCLocation("Depotweg 1", "55500").getC_Location_ID());
		saveRecord(warehouse);

		final I_C_UOM uom = newInstance(I_C_UOM.class);
		saveRecord(uom);
		product = newInstance(I_M_Product.class);
		product.setValue("90000001");
		product.setName("Tyre 205/55R16");
		product.setC_UOM_ID(uom.getC_UOM_ID());
		product.setGrossWeight(new BigDecimal("9.80"));
		saveRecord(product);

		bpartner = newInstance(I_C_BPartner.class);
		bpartner.setValue("10001");
		bpartner.setName("Muster Kunde");
		saveRecord(bpartner);
	}

	private CTSendService newService()
	{
		final CTPlanningEnsurer planningEnsurer = new CTPlanningEnsurer(deliveryPlanningService, new CTDeliveryPlanningRepository());
		final CTScheduleSelector selector = new CTScheduleSelector(
				new CTShipperShippingTypeFilter(CTMasterDataLoader.newInstanceForUnitTesting()),
				new CTTourMasterDeliveryDayFilter(CTMasterDataLoader.newInstanceForUnitTesting(), new CTTourInstanceRepository()),
				planningEnsurer,
				CTMasterDataLoader.newInstanceForUnitTesting());
		final CTExportInvoker invoker = Mockito.mock(CTExportInvoker.class);
		Mockito.when(invoker.export(ArgumentMatchers.any())).thenReturn(CTExportOutcome.ok(null));
		Mockito.when(invoker.getUploadResponseTimeout()).thenReturn(java.util.Optional.empty());
		services = CTSendTestServices.builder()
				.notifier(Mockito.mock(CTNotifier.class))
				.invoker(invoker)
				.selector(selector)
				.planningEnsurer(planningEnsurer)
				.returnPickupRepository(returnPickupRepository)
				.build();
		return services.newSendService();
	}

	@Test
	public void snapshotRow_carriesStopKey()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = pickup(delivery.location, "2");

		final CTSendResult result = service.send(due(false));

		refresh(pickup);
		final String pickupKey = "20261123-N-" + delivery.location.getC_BPartner_Location_ID() + "-P-0-90001";
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_StopKey()).isEqualTo(pickupKey);
		assertThat(pickup.getCT_Send_ID()).as("the pickup remembers the send that keyed it").isEqualTo(result.getSendId().getRepoId());
		assertThat(snapshotRowsOf(pickup))
				.extracting(I_CT_Send_Planning::getCT_Send_ID, I_CT_Send_Planning::getCT_StopKey, I_CT_Send_Planning::getM_Delivery_Planning_ID)
				.containsExactly(tuple(result.getSendId().getRepoId(), pickupKey, 0));
		assertThat(new CTSendRepository().existsInSnapshotByStopKey(pickupKey)).as("a result for the pickup key is one metasfresh issued").isTrue();
		assertThat(sendOf(result).getCT_StopCount()).as("the delivery stop and the pickup stop").isEqualTo(2);

		final List<JsonCTStop> stops = service.getStopsJson(result.getSendId());
		assertThat(stops).extracting(stop -> stop.getStopKey().getAsString(), JsonCTStop::getDirection)
				.containsExactly(
						tuple("20261123-N-" + delivery.location.getC_BPartner_Location_ID() + "-D-0-90001", "D"),
						tuple(pickupKey, "P"));
		assertThat(stops.get(1).getItems()).extracting(JsonCTStopItem::getReturnPickupId).containsExactly(pickup.getM_ReturnPickup_ID());
	}

	@Test
	public void cancelledBetweenSends_notInNextFile()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = pickup(delivery.location, "2");
		final CTSendResult first = service.send(due(false));
		assertThat(pickupIdsInFile(first)).containsExactly(pickup.getM_ReturnPickup_ID());

		assertThat(returnPickupRepository.markCancelled(idOf(pickup), ReturnPickupStatus.SENT, null)).isTrue();
		services.newUploadResultService().markFileSuccess(sendOf(first));
		final CTSendResult second = service.send(due(false));

		assertThat(pickupIdsInFile(second)).isEmpty();
		assertThat(sendOf(second).getCT_StopCount()).as("the delivery stop only").isEqualTo(1);
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).as("a cancelled pickup stays cancelled").isEqualTo(ReturnPickupStatus.CANCELLED.getCode());
	}

	@Test
	public void markSentFailed_pickupNotInFileNotInSnapshot_stopCountExcludesIt()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = pickup(delivery.location, "2");
		// the pickup was changed after the selection read it (or its status is no longer sendable)
		Mockito.doReturn(false).when(returnPickupRepository).markSent(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

		final CTSendResult result = service.send(due(false));

		assertThat(sendOf(result).getCT_StopCount()).as("the delivery stop only").isEqualTo(1);
		assertThat(pickupIdsInFile(result)).isEmpty();
		assertThat(snapshotRowsOf(pickup)).isEmpty();
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(pickup.getCT_StopKey()).isNull();
		assertThat(pickup.getCT_Send_ID()).isLessThanOrEqualTo(0);
	}

	@Test
	public void fileRebuild_deliveryQtyZero_pickupLeftOutOfFile()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = pickup(delivery.location, "2");
		final CTSendResult result = service.send(due(false));

		// before the export builds the file, the delivery has nothing to deliver any more (e.g. a recompute)
		delivery.schedule.setQtyToDeliver(BigDecimal.ZERO);
		saveRecord(delivery.schedule);

		assertThat(service.getStopsJson(result.getSendId())).as("neither the delivery nor the pickup that goes with it").isEmpty();
		assertThat(snapshotRowsOf(pickup)).as("the JSON view writes nothing").hasSize(1);

		// the export builds the file: the left-out pickup leaves the snapshot and the run
		assertThat(service.getFileStopsJson(result.getSendId())).isEmpty();
		assertThat(snapshotRowsOf(pickup)).isEmpty();
		assertLeftTheRun(pickup);
		assertThat(sendOf(result).getCT_StopCount()).isZero();
	}

	@Test
	public void fileRebuild_oneOfTwoAddressesQtyZero_onlyItsPickupLeavesTheFile()
	{
		final Delivery zeroed = new Delivery();
		final Delivery other = new Delivery();
		final I_M_ReturnPickup pickupOfZeroed = pickup(zeroed.location, "2");
		final I_M_ReturnPickup pickupOfOther = pickup(other.location, "1");
		final CTSendResult result = service.send(due(false));
		assertThat(sendOf(result).getCT_StopCount()).isEqualTo(4);

		zeroed.schedule.setQtyToDeliver(BigDecimal.ZERO);
		saveRecord(zeroed.schedule);

		assertThat(service.getFileStopsJson(result.getSendId()).stream().flatMap(stop -> stop.getItems().stream()).map(JsonCTStopItem::getReturnPickupId).filter(Objects::nonNull))
				.containsExactly(pickupOfOther.getM_ReturnPickup_ID());
		assertThat(sendOf(result).getCT_StopCount()).as("the other address's delivery and pickup").isEqualTo(2);
		assertLeftTheRun(pickupOfZeroed);
		assertThat(snapshotRowsOf(pickupOfOther)).hasSize(1);
		refresh(pickupOfOther);
		assertThat(pickupOfOther.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
	}

	/**
	 * The pickup was keyed with the depot of the lowest warehouse of its address; if that delivery has nothing to deliver at the export, the pickup
	 * is not put under the other depot's key (a key metasfresh never stored, so CT's result would match nothing): it leaves the file and the run.
	 */
	@Test
	public void fileRebuild_twoDepots_keyedDepotLeft_pickupNotMovedToOtherDepot()
	{
		final I_M_Warehouse secondDepot = newInstance(I_M_Warehouse.class);
		secondDepot.setValue("DEPOT2");
		secondDepot.setName("Depot Sued");
		secondDepot.setCarrierPlaceId("0-90002");
		secondDepot.setC_Location_ID(newCLocation("Depotweg 2", "55501").getC_Location_ID());
		saveRecord(secondDepot);
		final Delivery fromFirstDepot = new Delivery();
		new Delivery(fromFirstDepot, secondDepot);
		final I_M_ReturnPickup pickup = pickup(fromFirstDepot.location, "2");
		final CTSendResult result = service.send(due(false));
		refresh(pickup);
		assertThat(pickup.getCT_StopKey()).endsWith("-P-0-90001");

		fromFirstDepot.schedule.setQtyToDeliver(BigDecimal.ZERO);
		saveRecord(fromFirstDepot.schedule);

		assertThat(service.getFileStopsJson(result.getSendId())).extracting(JsonCTStop::getDirection).containsExactly("D");
		assertLeftTheRun(pickup);
	}

	/** Only the sent, not finally sent pickups of the send's run leave it when their address has no delivery in the send. */
	@Test
	public void droppedPickups_onlySentNotFinalOfThisRun_backToOpen()
	{
		new Delivery();
		final I_C_BPartner_Location noDeliveryAddress = new Delivery().location;
		InterfaceWrapperHelper.delete(Services.get(IQueryBL.class).createQueryBuilder(I_M_ShipmentSchedule.class)
				.addEqualsFilter(I_M_ShipmentSchedule.COLUMNNAME_C_BPartner_Location_ID, noDeliveryAddress.getC_BPartner_Location_ID())
				.create().firstOnly(I_M_ShipmentSchedule.class));
		final I_M_ReturnPickup sameRun = sentWith(pickup(noDeliveryAddress, "1"), MON, false);
		final I_M_ReturnPickup sameRunFinal = sentWith(pickup(noDeliveryAddress, "1"), MON, true);
		final I_M_ReturnPickup otherRun = sentWith(pickup(noDeliveryAddress, "1"), TUE, false);
		final I_M_ReturnPickup sameRunDeactivated = sentWith(pickup(noDeliveryAddress, "1"), MON, false);
		sameRunDeactivated.setIsActive(false);
		saveRecord(sameRunDeactivated);

		service.send(due(false));

		assertLeftTheRun(sameRun);
		assertLeftTheRun(sameRunDeactivated);
		refresh(sameRunFinal);
		assertThat(sameRunFinal.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(sameRunFinal.getCT_StopKey()).isEqualTo("key");
		refresh(otherRun);
		assertThat(otherRun.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(TimeUtil.asLocalDate(otherRun.getCT_RunDate())).isEqualTo(TUE);
	}

	private static I_M_ReturnPickup sentWith(final I_M_ReturnPickup pickup, final LocalDate runDate, final boolean finallySent)
	{
		pickup.setReturnPickupStatus(ReturnPickupStatus.SENT.getCode());
		pickup.setCT_StopKey("key");
		pickup.setCT_RunDate(TimeUtil.asTimestamp(runDate));
		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(runDate.plusDays(1)));
		pickup.setCT_TourType(X_CT_Send.CT_TOURTYPE_Night);
		pickup.setIsCT_FinalSent(finallySent);
		saveRecord(pickup);
		return pickup;
	}

	private static void assertLeftTheRun(final I_M_ReturnPickup pickup)
	{
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(pickup.getCT_StopKey()).isNull();
		assertThat(pickup.getCT_RunDate()).isNull();
		assertThat(pickup.getCT_DeliveryDate()).isNull();
		assertThat(pickup.getCT_TourType()).isNull();
		assertThat(pickup.getCT_Send_ID()).isLessThanOrEqualTo(0);
		assertThat(pickup.isCT_FinalSent()).isFalse();
	}

	// ---------------------------------------------------------------- final send and re-upload

	@Test
	public void finalSendSucceeded_pickupFinallySent()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = pickup(delivery.location, "2");
		final CTSendResult finalSend = service.send(due(true));
		refresh(pickup);
		assertThat(pickup.isCT_FinalSent()).as("not before the upload succeeded").isFalse();

		services.newUploadResultService().markFileSuccess(sendOf(finalSend));

		refresh(pickup);
		assertThat(pickup.isCT_FinalSent()).isTrue();
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
	}

	@Test
	public void reUpload_pickupWhoseDeliveryLeft_leftOutBackToOpen()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = finallySentWith(delivery);
		delivery.schedule.setQtyToDeliver(BigDecimal.ZERO);
		saveRecord(delivery.schedule);

		final CTSendResult reUpload = service.reUpload(due(true));

		assertThat(pickupIdsInFile(reUpload)).isEmpty();
		assertLeftTheRun(pickup);

		// a later run with a delivery to its address takes it
		new Delivery(delivery, warehouse);
		service.send(due(TUE, false));
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(TimeUtil.asLocalDate(pickup.getCT_RunDate())).isEqualTo(TUE);
	}

	@Test
	public void reUpload_openPickupWithDeliveryInFile_carried()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup finallySent = finallySentWith(delivery);
		final I_M_ReturnPickup enteredAfterTheFinalSend = pickup(delivery.location, "1");

		final CTSendResult reUpload = service.reUpload(due(true));

		assertThat(pickupIdsInFile(reUpload)).containsExactly(finallySent.getM_ReturnPickup_ID(), enteredAfterTheFinalSend.getM_ReturnPickup_ID());
		refresh(finallySent);
		assertThat(finallySent.isCT_FinalSent()).as("still finally sent while the re-upload is pending").isTrue();
		refresh(enteredAfterTheFinalSend);
		assertThat(enteredAfterTheFinalSend.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(enteredAfterTheFinalSend.getCT_StopKey()).isEqualTo(finallySent.getCT_StopKey());
		assertThat(enteredAfterTheFinalSend.isCT_FinalSent()).isFalse();

		services.newUploadResultService().markFileSuccess(sendOf(reUpload));
		refresh(enteredAfterTheFinalSend);
		assertThat(enteredAfterTheFinalSend.isCT_FinalSent()).isTrue();
	}

	@Test
	public void reUpload_pickupCancelledByCT_notCarried()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = finallySentWith(delivery);
		// CT reported it not done in this run (order_cancelled): open again, re-entry guard on the run date
		pickup.setReturnPickupStatus(ReturnPickupStatus.OPEN.getCode());
		pickup.setCT_StopKey(null);
		pickup.setCT_RunDate(null);
		pickup.setCT_DeliveryDate(null);
		pickup.setCT_TourType(null);
		pickup.setCT_Send_ID(-1);
		pickup.setIsCT_FinalSent(false);
		pickup.setCT_ReEntryFromRunDate(TimeUtil.asTimestamp(MON));
		saveRecord(pickup);

		final CTSendResult reUpload = service.reUpload(due(true));

		assertThat(pickupIdsInFile(reUpload)).isEmpty();
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());
		assertThat(pickup.getCT_StopKey()).isNull();
	}

	@Test
	public void finalSendSucceeded_onlyPickupsOfTheFileLocked()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup inFile = pickup(delivery.location, "2");
		final I_M_ReturnPickup notInFile = pickup(delivery.location, "1");
		final CTSendResult finalSend = service.send(due(true));
		// as if another send of the run had carried it: not in this final send's snapshot
		Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_ReturnPickup_ID, notInFile.getM_ReturnPickup_ID())
				.create().deleteDirectly();

		services.newUploadResultService().markFileSuccess(sendOf(finalSend));

		refresh(inFile);
		assertThat(inFile.isCT_FinalSent()).isTrue();
		refresh(notInFile);
		assertThat(notInFile.isCT_FinalSent()).isFalse();
	}

	/** the re-upload carried the finally sent pickup; at its export the delivery has nothing to deliver any more */
	@Test
	public void reUpload_deliveryGoneAtExport_pickupBackToOpen()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = finallySentWith(delivery);
		final CTSendResult reUpload = service.reUpload(due(true));
		assertThat(pickupIdsInFile(reUpload)).containsExactly(pickup.getM_ReturnPickup_ID());

		delivery.schedule.setQtyToDeliver(BigDecimal.ZERO);
		saveRecord(delivery.schedule);
		assertThat(service.getFileStopsJson(reUpload.getSendId())).isEmpty();

		assertLeftTheRun(pickup);
	}

	@Test
	public void reUpload_deactivatedFinallySentPickup_released()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = finallySentWith(delivery);
		pickup.setIsActive(false);
		saveRecord(pickup);

		final CTSendResult reUpload = service.reUpload(due(true));

		assertThat(pickupIdsInFile(reUpload)).isEmpty();
		assertLeftTheRun(pickup);
	}

	/** the address is delivered from another depot at the re-upload: the pickup goes with that depot, still finally sent */
	@Test
	public void reUpload_depotSwitched_carriedWithNewDepotKey()
	{
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup pickup = finallySentWith(delivery);
		final I_M_Warehouse secondDepot = newDepot("DEPOT2", "0-90002");
		delivery.schedule.setM_Warehouse_ID(secondDepot.getM_Warehouse_ID());
		saveRecord(delivery.schedule);

		final CTSendResult reUpload = service.reUpload(due(true));

		final String newKey = "20261123-N-" + delivery.location.getC_BPartner_Location_ID() + "-P-0-90002";
		assertThat(service.getStopsJson(reUpload.getSendId())).extracting(stop -> stop.getStopKey().getAsString()).contains(newKey);
		refresh(pickup);
		assertThat(pickup.getCT_StopKey()).isEqualTo(newKey);
		assertThat(pickup.isCT_FinalSent()).isTrue();
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
	}

	/** the open pickup has the lower id but rides along only now: the file (built at the export) lists the pickups in id order */
	@Test
	public void reUpload_pickupsInIdOrder()
	{
		final Delivery laterAddress = new Delivery();
		laterAddress.schedule.setQtyToDeliver(BigDecimal.ZERO);
		saveRecord(laterAddress.schedule);
		final I_M_ReturnPickup openWithLowerId = pickup(laterAddress.location, "1");
		final Delivery delivery = new Delivery();
		final I_M_ReturnPickup finallySent = finallySentWith(delivery);
		refresh(openWithLowerId);
		assertThat(openWithLowerId.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.OPEN.getCode());

		laterAddress.schedule.setQtyToDeliver(new BigDecimal("4"));
		saveRecord(laterAddress.schedule);
		final CTSendResult reUpload = service.reUpload(due(true));

		assertThat(pickupIdsInFile(reUpload)).containsExactly(openWithLowerId.getM_ReturnPickup_ID(), finallySent.getM_ReturnPickup_ID());
	}

	private I_M_Warehouse newDepot(final String value, final String placeId)
	{
		final I_M_Warehouse depot = newInstance(I_M_Warehouse.class);
		depot.setValue(value);
		depot.setName(value);
		depot.setCarrierPlaceId(placeId);
		depot.setC_Location_ID(newCLocation("Depotweg 2", "55501").getC_Location_ID());
		saveRecord(depot);
		return depot;
	}

	/** the delivery and the pickup went with the run's final send, whose upload succeeded */
	private I_M_ReturnPickup finallySentWith(final Delivery delivery)
	{
		final I_M_ReturnPickup pickup = pickup(delivery.location, "2");
		services.newUploadResultService().markFileSuccess(sendOf(service.send(due(true))));
		refresh(pickup);
		assertThat(pickup.isCT_FinalSent()).isTrue();
		return pickup;
	}

	// ---------------------------------------------------------------- helpers

	private CTDueSend due(final boolean isFinal)
	{
		return due(MON, isFinal);
	}

	private CTDueSend due(final LocalDate runDate, final boolean isFinal)
	{
		return CTDueSend.builder()
				.runDate(runDate)
				.deliveryDate(runDate.plusDays(1))
				.tourType(CTTourType.NIGHT)
				.isFinal(isFinal)
				.slotStart(Instant.parse("2026-11-23T05:30:00Z"))
				.build();
	}

	private List<Integer> pickupIdsInFile(final CTSendResult result)
	{
		return service.getStopsJson(result.getSendId()).stream()
				.flatMap(stop -> stop.getItems().stream())
				.map(JsonCTStopItem::getReturnPickupId)
				.filter(Objects::nonNull)
				.collect(Collectors.toList());
	}

	private static I_CT_Send sendOf(final CTSendResult result)
	{
		return InterfaceWrapperHelper.load(result.getSendId().getRepoId(), I_CT_Send.class);
	}

	private static List<I_CT_Send_Planning> snapshotRowsOf(final I_M_ReturnPickup pickup)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(I_CT_Send_Planning.class)
				.addEqualsFilter(I_CT_Send_Planning.COLUMNNAME_M_ReturnPickup_ID, pickup.getM_ReturnPickup_ID())
				.create()
				.list(I_CT_Send_Planning.class);
	}

	private static ReturnPickupId idOf(final I_M_ReturnPickup pickup)
	{
		return ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID());
	}

	private I_M_ReturnPickup pickup(final I_C_BPartner_Location location, final String qty)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setAD_Org_ID(orgId.getRepoId());
		pickup.setC_BPartner_ID(bpartner.getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
		pickup.setM_Product_ID(product.getM_Product_ID());
		pickup.setQty(new BigDecimal(qty));
		pickup.setReturnPickupStatus(ReturnPickupStatus.OPEN.getCode());
		saveRecord(pickup);
		return pickup;
	}

	private void tour(final String name, final String tourType)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName(name);
		tour.setTourType(tourType);
		saveRecord(tour);
		CTRunTourTestHelper.configureRunTour(CTTourType.ofCode(tourType), tour);
	}

	private static I_C_Location newCLocation(final String address1, final String postal)
	{
		I_C_Country de = Services.get(IQueryBL.class).createQueryBuilder(I_C_Country.class)
				.addEqualsFilter(I_C_Country.COLUMNNAME_CountryCode, "DE").create().first(I_C_Country.class);
		if (de == null)
		{
			de = newInstance(I_C_Country.class);
			de.setCountryCode("DE");
			saveRecord(de);
		}
		final I_C_Location cLocation = newInstance(I_C_Location.class);
		cLocation.setC_Country_ID(de.getC_Country_ID());
		cLocation.setAddress1(address1);
		cLocation.setPostal(postal);
		cLocation.setCity("Musterstadt");
		cLocation.setLatitude(new BigDecimal("48.1"));
		cLocation.setLongitude(new BigDecimal("9.2"));
		saveRecord(cLocation);
		return cLocation;
	}

	/** an open order line of 4 tyres for today's Nachttour, to an address on an every-day customer Nachttour */
	private class Delivery
	{
		final I_C_BPartner_Location location;
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);

		Delivery()
		{
			this(null, warehouse);
		}

		/** @param sameAddressAs a delivery to the same address, from another depot; {@code null}: a new address */
		Delivery(@Nullable final Delivery sameAddressAs, final I_M_Warehouse depot)
		{
			final I_C_Location cLocation;
			if (sameAddressAs == null)
			{
				cLocation = newCLocation("Musterstrasse 5", "12345");
				location = newInstance(I_C_BPartner_Location.class);
				location.setC_BPartner_ID(bpartner.getC_BPartner_ID());
				location.setC_Location_ID(cLocation.getC_Location_ID());
				saveRecord(location);
				CTTourMasterTestHelper.replaceEveryDayTour(new ArrayList<I_M_TourVersionLine>(), location, X_CT_Send.CT_TOURTYPE_Night);
			}
			else
			{
				location = sameAddressAs.location;
				cLocation = InterfaceWrapperHelper.load(location.getC_Location_ID(), I_C_Location.class);
			}

			final I_C_Order order = newInstance(I_C_Order.class);
			order.setAD_Org_ID(orgId.getRepoId());
			order.setDocumentNo("ORD-1");
			order.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			order.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			order.setC_BPartner_Location_Value_ID(cLocation.getC_Location_ID());
			saveRecord(order);
			final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
			orderLine.setC_Order_ID(order.getC_Order_ID());
			saveRecord(orderLine);

			schedule.setAD_Org_ID(orgId.getRepoId());
			schedule.setC_Order_ID(order.getC_Order_ID());
			schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
			schedule.setC_BPartner_ID(bpartner.getC_BPartner_ID());
			schedule.setC_BPartner_Location_ID(location.getC_BPartner_Location_ID());
			schedule.setM_Warehouse_ID(depot.getM_Warehouse_ID());
			schedule.setM_Product_ID(product.getM_Product_ID());
			schedule.setM_Shipper_ID(ctShipper.getM_Shipper_ID());
			schedule.setDeliveryDate(TimeUtil.asTimestamp(MON.atTime(8, 0).atZone(ORG_ZONE)));
			schedule.setQtyOrdered_Calculated(new BigDecimal("4"));
			schedule.setQtyToDeliver(new BigDecimal("4"));
			saveRecord(schedule);
		}
	}
}
