package de.metas.connecttransport.pickup.process;

import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.connecttransport.pickup.ReturnPickupConstants;
import de.metas.connecttransport.pickup.ReturnPickupFinalSendRule;
import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.connecttransport.pickup.ReturnPickupReceiptService;
import de.metas.connecttransport.pickup.ReturnPickupRepository;
import de.metas.connecttransport.pickup.ReturnPickupStatus;
import de.metas.connecttransport.send.CTDeliveryPlanningRepository;
import de.metas.connecttransport.send.CTFinalSends;
import de.metas.connecttransport.send.CTRun;
import de.metas.connecttransport.send.CTRunLock;
import de.metas.connecttransport.send.CTTourInstanceRepository;
import de.metas.connecttransport.send.CTTourType;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.inout.returns.ReturnsServiceFacade;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnInOutRecordFactory;
import de.metas.handlingunits.inout.returns.customer.CustomerReturnsWithoutHUsProducer;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.model.I_M_InOutLine;
import de.metas.handlingunits.model.I_M_Warehouse;
import de.metas.handlingunits.trace.HUAccessService;
import de.metas.handlingunits.trace.HUTraceEventsService;
import de.metas.handlingunits.trace.HUTraceRepository;
import de.metas.i18n.AdMessageKey;
import de.metas.organization.OrgId;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.ProcessPreconditionsResolution;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_DocType;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_Product;
import org.compiere.model.X_C_DocType;
import org.compiere.model.X_C_UOM;
import org.compiere.model.X_M_InOut;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * "Ware erhalten" of a return pickup: allowed when picked up, or when it went with the final send and its delivery date passed (no result came, the goods are
 * at the depot); creates and completes the customer return into the quality-return warehouse and marks the pickup received.
 */
public class M_ReturnPickup_GoodsReceivedTest
{
	private static final ZoneId ORG_ZONE = ZoneId.of("Europe/Berlin");
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private static final CTRun RUN = CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1));

	private OrgId orgId;
	private ReturnPickupRepository repository;
	private CTRunLock runLock;
	private CTFinalSends finalSends;
	private ReturnPickupReceiptService service;
	private I_C_UOM pieceUom;
	private I_M_Product tyre;
	private I_C_BPartner customer;
	private I_C_BPartner_Location shipTo;

	@BeforeEach
	public void init()
	{
		HUTestHelper.newInstanceOutOfTrx();
		SpringContextHolder.registerJUnitBean(new HUTraceEventsService(new HUTraceRepository(), new HUAccessService(), InventoryService.newInstanceForUnitTesting()));
		orgId = AdempiereTestHelper.createOrgWithTimeZone(ORG_ZONE);
		repository = Mockito.spy(new ReturnPickupRepository());
		runLock = Mockito.spy(new CTRunLock(new CTTourInstanceRepository(), new CTDeliveryPlanningRepository()));
		finalSends = Mockito.mock(CTFinalSends.class);
		service = new ReturnPickupReceiptService(
				repository,
				runLock,
				new ReturnPickupFinalSendRule(finalSends),
				new ReturnsServiceFacade(new CustomerReturnsWithoutHUsProducer(new CustomerReturnInOutRecordFactory())));
		SpringContextHolder.registerJUnitBean(service);

		pieceUom = newInstance(I_C_UOM.class);
		pieceUom.setName("Stück");
		pieceUom.setX12DE355("PCE");
		pieceUom.setUOMSymbol("Stk");
		pieceUom.setUOMType(X_C_UOM.UOMTYPE_Other);
		pieceUom.setStdPrecision(0);
		saveRecord(pieceUom);
		tyre = newInstance(I_M_Product.class);
		tyre.setValue("TYRE-205-55-R16");
		tyre.setName("Tyre 205/55 R16");
		tyre.setC_UOM_ID(pieceUom.getC_UOM_ID());
		tyre.setIsStocked(true);
		saveRecord(tyre);
		customer = newInstance(I_C_BPartner.class);
		customer.setValue("10001");
		customer.setName("Customer");
		customer.setIsCustomer(true);
		saveRecord(customer);
		shipTo = newInstance(I_C_BPartner_Location.class);
		shipTo.setC_BPartner_ID(customer.getC_BPartner_ID());
		shipTo.setIsShipTo(true);
		saveRecord(shipTo);
		final I_C_DocType docType = newInstance(I_C_DocType.class);
		docType.setName("Kundenwarenrückgabe");
		docType.setDocBaseType(X_C_DocType.DOCBASETYPE_MaterialReceipt);
		docType.setIsSOTrx(true);
		docType.setAD_Org_ID(0);
		saveRecord(docType);
		warehouse("Normal", false);

		today(RUN_DATE);
	}

	@AfterEach
	public void reset()
	{
		SystemTime.resetTimeSource();
	}

	@Test
	public void pickedUp_completedReturnIntoQualityReturnWarehouse_received()
	{
		final I_M_Warehouse qualityReturn = warehouse("Return", true);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.PICKED_UP, true);

		service.receive(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.RECEIVED.getCode());
		final I_M_InOut customerReturn = load(pickup.getReturn_InOut_ID(), I_M_InOut.class);
		assertThat(customerReturn.getDocStatus()).isEqualTo(X_M_InOut.DOCSTATUS_Completed);
		assertThat(customerReturn.getMovementType()).isEqualTo(X_M_InOut.MOVEMENTTYPE_CustomerReturns);
		assertThat(customerReturn.getM_Warehouse_ID()).isEqualTo(qualityReturn.getM_Warehouse_ID());
		assertThat(customerReturn.getC_BPartner_Location_ID()).isEqualTo(shipTo.getC_BPartner_Location_ID());
		final List<I_M_InOutLine> lines = linesOf(customerReturn);
		assertThat(lines).hasSize(1);
		assertThat(lines.get(0).getM_Product_ID()).isEqualTo(tyre.getM_Product_ID());
		assertThat(lines.get(0).getMovementQty()).isEqualByComparingTo("3");
		assertThat(customerReturn.getDateReceived()).as("the goods arrived now").isEqualTo(TimeUtil.asTimestamp(SystemTime.asZonedDateTime(ORG_ZONE)));
	}

	@Test
	public void finallySentNoResult_afterDeliveryDate_allowed()
	{
		warehouse("Return", true);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.SENT, true);
		today(RUN.getDeliveryDate().plusDays(1));

		service.receive(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.RECEIVED.getCode());
		assertThat(pickup.getReturn_InOut_ID()).isGreaterThan(0);
	}

	/** the final send was rejected for good: the pickup is never finally sent, but CT may have had it; received like a finally sent one */
	@Test
	public void sentWithFinalSendThatEndedTheRun_afterDeliveryDate_allowed()
	{
		warehouse("Return", true);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.SENT, true);
		pickup.setIsCT_FinalSent(false);
		saveRecord(pickup);
		Mockito.when(finalSends.exists(RUN)).thenReturn(true);
		today(RUN.getDeliveryDate().plusDays(1));

		service.receive(idOf(pickup));

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.RECEIVED.getCode());
	}

	@Test
	public void finallySent_beforeDeliveryDate_refused()
	{
		warehouse("Return", true);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.SENT, true);
		today(RUN.getDeliveryDate());

		assertRefused(pickup, ReturnPickupConstants.MSG_ReturnPickupNotReceivable);
	}

	@Test
	public void open_refused()
	{
		warehouse("Return", true);
		assertRefused(pickup(ReturnPickupStatus.OPEN, false), ReturnPickupConstants.MSG_ReturnPickupNotReceivable);
		// sent before the final send: the tour has not even started
		today(RUN.getDeliveryDate().plusDays(1));
		final I_M_ReturnPickup sentNotFinal = pickup(ReturnPickupStatus.SENT, true);
		sentNotFinal.setIsCT_FinalSent(false);
		saveRecord(sentNotFinal);
		assertRefused(sentNotFinal, ReturnPickupConstants.MSG_ReturnPickupNotReceivable);
	}

	@Test
	public void receivedOrCancelled_refused()
	{
		warehouse("Return", true);
		assertRefused(pickup(ReturnPickupStatus.RECEIVED, true), ReturnPickupConstants.MSG_ReturnPickupNotReceivable);
		assertRefused(pickup(ReturnPickupStatus.CANCELLED, false), ReturnPickupConstants.MSG_ReturnPickupNotReceivable);
	}

	@Test
	public void withShipmentLine_returnLinksOriginalLineAndOrder()
	{
		warehouse("Return", true);
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(customer.getC_BPartner_ID());
		order.setIsSOTrx(true);
		saveRecord(order);
		final I_M_InOutLine shipmentLine = shipmentLine(order.getC_Order_ID());
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.PICKED_UP, true);
		pickup.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		saveRecord(pickup);

		service.receive(idOf(pickup));

		refresh(pickup);
		final I_M_InOut customerReturn = load(pickup.getReturn_InOut_ID(), I_M_InOut.class);
		assertThat(customerReturn.getC_Order_ID()).isEqualTo(order.getC_Order_ID());
		assertThat(linesOf(customerReturn).get(0).getReturn_Origin_InOutLine_ID()).isEqualTo(shipmentLine.getM_InOutLine_ID());
	}

	/** a consolidated shipment has no order on its header: the order comes from the shipment line */
	@Test
	public void shipmentWithoutHeaderOrder_orderOfTheLine()
	{
		warehouse("Return", true);
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(customer.getC_BPartner_ID());
		order.setIsSOTrx(true);
		saveRecord(order);
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		orderLine.setC_Order_ID(order.getC_Order_ID());
		orderLine.setM_Product_ID(tyre.getM_Product_ID());
		saveRecord(orderLine);
		final I_M_InOutLine shipmentLine = shipmentLine(-1);
		shipmentLine.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		saveRecord(shipmentLine);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.PICKED_UP, true);
		pickup.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		saveRecord(pickup);

		service.receive(idOf(pickup));

		refresh(pickup);
		assertThat(load(pickup.getReturn_InOut_ID(), I_M_InOut.class).getC_Order_ID()).isEqualTo(order.getC_Order_ID());
	}

	/** written without the window, the shipment line may be of another product: the return then does not point at it */
	@Test
	public void shipmentLineOfAnotherProduct_notLinked()
	{
		warehouse("Return", true);
		final I_M_Product rim = newInstance(I_M_Product.class);
		rim.setValue("RIM");
		rim.setName("Rim");
		rim.setC_UOM_ID(pieceUom.getC_UOM_ID());
		saveRecord(rim);
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setC_BPartner_ID(customer.getC_BPartner_ID());
		order.setIsSOTrx(true);
		saveRecord(order);
		final I_M_InOutLine shipmentLine = shipmentLine(order.getC_Order_ID());
		shipmentLine.setM_Product_ID(rim.getM_Product_ID());
		saveRecord(shipmentLine);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.PICKED_UP, true);
		pickup.setM_InOutLine_ID(shipmentLine.getM_InOutLine_ID());
		saveRecord(pickup);

		service.receive(idOf(pickup));

		refresh(pickup);
		final I_M_InOut customerReturn = load(pickup.getReturn_InOut_ID(), I_M_InOut.class);
		assertThat(linesOf(customerReturn).get(0).getM_Product_ID()).isEqualTo(tyre.getM_Product_ID());
		assertThat(linesOf(customerReturn).get(0).getReturn_Origin_InOutLine_ID()).isLessThanOrEqualTo(0);
		assertThat(customerReturn.getC_Order_ID()).as("nor at the order of that line").isLessThanOrEqualTo(0);
	}

	/** a send of a later-delivering run re-keyed the pickup between the decision and the write: refused, the send's state stays */
	@Test
	public void reKeyedMeanwhile_refusedNotOverwritten()
	{
		warehouse("Return", true);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.SENT, true);
		pickup.setIsCT_FinalSent(false);
		saveRecord(pickup);
		Mockito.when(finalSends.exists(RUN)).thenReturn(true);
		today(RUN.getDeliveryDate().plusDays(1));
		final String laterKey = "20261125-N-" + shipTo.getC_BPartner_Location_ID() + "-P-0-55500";
		Mockito.doAnswer(invocation -> {
			final I_M_ReturnPickup stored = repository.getById(idOf(pickup));
			stored.setCT_StopKey(laterKey);
			stored.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(2)));
			stored.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(3)));
			saveRecord(stored);
			return invocation.callRealMethod();
		}).when(repository).markReceived(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());

		assertThatThrownBy(() -> service.receive(idOf(pickup)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ReturnPickupConstants.MSG_ReturnPickupNotReceivable.toAD_Message());

		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(ReturnPickupStatus.SENT.getCode());
		assertThat(pickup.getCT_StopKey()).isEqualTo(laterKey);
		assertThat(pickup.getReturn_InOut_ID()).isLessThanOrEqualTo(0);
	}

	@Test
	public void noReturnWarehouse_userErrorNothingWritten()
	{
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.PICKED_UP, true);

		assertRefused(pickup, ReturnPickupConstants.MSG_ReturnPickupNoReturnWarehouse);

		assertThat(POJOLookupMap.get().getRecords(I_M_InOut.class)).isEmpty();
		assertThat(pickup.getReturn_InOut_ID()).isLessThanOrEqualTo(0);
	}

	@Test
	public void takesRunLockOfKeyedPickup()
	{
		warehouse("Return", true);
		final I_M_ReturnPickup pickup = pickup(ReturnPickupStatus.PICKED_UP, true);

		service.receive(idOf(pickup));

		@SuppressWarnings("unchecked") final ArgumentCaptor<Supplier<I_M_ReturnPickup>> reader = ArgumentCaptor.forClass(Supplier.class);
		@SuppressWarnings("unchecked") final ArgumentCaptor<Function<I_M_ReturnPickup, Collection<CTRun>>> runsOf = ArgumentCaptor.forClass(Function.class);
		Mockito.verify(runLock).readUnderRunLocksOfRuns(reader.capture(), runsOf.capture());
		assertThat(runsOf.getValue().apply(reader.getValue().get())).containsExactly(RUN);
		// the write is the compare-and-set on the stored row
		Mockito.verify(repository).markReceived(Mockito.eq(idOf(pickup)), Mockito.eq(ReturnPickupStatus.PICKED_UP), Mockito.eq(RUN), Mockito.any());
	}

	@Test
	public void precondition_offeredForPickedUpAndSentOnly()
	{
		assertThat(preconditionFor(pickup(ReturnPickupStatus.PICKED_UP, true)).isAccepted()).isTrue();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.SENT, true)).isAccepted()).isTrue();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.OPEN, false)).isAccepted()).isFalse();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.RECEIVED, true)).isAccepted()).isFalse();
		assertThat(preconditionFor(pickup(ReturnPickupStatus.CANCELLED, false)).isAccepted()).isFalse();
	}

	private static ProcessPreconditionsResolution preconditionFor(final I_M_ReturnPickup pickup)
	{
		final IProcessPreconditionsContext context = Mockito.mock(IProcessPreconditionsContext.class);
		Mockito.when(context.isNoSelection()).thenReturn(false);
		Mockito.when(context.isSingleSelection()).thenReturn(true);
		Mockito.when(context.getSelectedModel(I_M_ReturnPickup.class)).thenReturn(pickup);
		return new M_ReturnPickup_GoodsReceived().checkPreconditionsApplicable(context);
	}

	// ------------------------------------------------------------------ helpers

	private void assertRefused(final I_M_ReturnPickup pickup, final AdMessageKey expectedMessage)
	{
		final String statusBefore = pickup.getReturnPickupStatus();
		assertThatThrownBy(() -> service.receive(idOf(pickup)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(expectedMessage.toAD_Message());
		refresh(pickup);
		assertThat(pickup.getReturnPickupStatus()).isEqualTo(statusBefore);
	}

	private I_M_ReturnPickup pickup(final ReturnPickupStatus status, final boolean keyed)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setAD_Org_ID(orgId.getRepoId());
		pickup.setC_BPartner_ID(customer.getC_BPartner_ID());
		pickup.setC_BPartner_Location_ID(shipTo.getC_BPartner_Location_ID());
		pickup.setM_Product_ID(tyre.getM_Product_ID());
		pickup.setC_UOM_ID(pieceUom.getC_UOM_ID());
		pickup.setQty(new BigDecimal("3"));
		pickup.setReturnPickupStatus(status.getCode());
		if (keyed)
		{
			pickup.setCT_StopKey("20261123-N-" + shipTo.getC_BPartner_Location_ID() + "-P-0-55500");
			pickup.setCT_RunDate(TimeUtil.asTimestamp(RUN.getRunDate()));
			pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN.getDeliveryDate()));
			pickup.setCT_TourType(RUN.getTourType().getCode());
			pickup.setIsCT_FinalSent(true);
		}
		saveRecord(pickup);
		return pickup;
	}

	/** a line of 4 tyres of a completed shipment to the customer; {@code orderRepoId} -1: a shipment without order on its header */
	private I_M_InOutLine shipmentLine(final int orderRepoId)
	{
		final I_M_InOut shipment = newInstance(I_M_InOut.class);
		shipment.setC_BPartner_ID(customer.getC_BPartner_ID());
		shipment.setC_BPartner_Location_ID(shipTo.getC_BPartner_Location_ID());
		shipment.setC_Order_ID(orderRepoId);
		shipment.setIsSOTrx(true);
		shipment.setDocStatus(X_M_InOut.DOCSTATUS_Completed);
		saveRecord(shipment);
		final I_M_InOutLine shipmentLine = newInstance(I_M_InOutLine.class);
		shipmentLine.setM_InOut_ID(shipment.getM_InOut_ID());
		shipmentLine.setM_Product_ID(tyre.getM_Product_ID());
		shipmentLine.setMovementQty(new BigDecimal("4"));
		saveRecord(shipmentLine);
		return shipmentLine;
	}

	private static I_M_Warehouse warehouse(final String value, final boolean isQualityReturnWarehouse)
	{
		final I_M_Warehouse warehouse = newInstance(I_M_Warehouse.class);
		warehouse.setValue(value);
		warehouse.setName(value);
		warehouse.setIsQualityReturnWarehouse(isQualityReturnWarehouse);
		saveRecord(warehouse);
		return warehouse;
	}

	private static List<I_M_InOutLine> linesOf(final I_M_InOut inOut)
	{
		return POJOLookupMap.get().getRecords(I_M_InOutLine.class, line -> line.getM_InOut_ID() == inOut.getM_InOut_ID());
	}

	private static void today(final LocalDate date)
	{
		SystemTime.setFixedTimeSource(date.atTime(10, 0).atZone(ORG_ZONE));
	}

	private static ReturnPickupId idOf(final I_M_ReturnPickup pickup)
	{
		return ReturnPickupId.ofRepoId(pickup.getM_ReturnPickup_ID());
	}
}
