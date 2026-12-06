package de.metas.connecttransport.lock;

import com.google.common.collect.ImmutableList;
import de.metas.comments.CommentsRepository;
import de.metas.common.util.time.SystemTime;
import de.metas.connecttransport.reentry.CTReEntryService;
import de.metas.connecttransport.send.CTPlanningEnsurer;
import de.metas.deliveryplanning.DeliveryPlanningService;
import de.metas.deliveryplanning.interceptor.M_Delivery_Planning;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.order.OrderId;
import de.metas.shipping.TransportDirection;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.model.I_M_Product;
import org.compiere.model.X_M_Delivery_Planning;
import org.compiere.util.Env;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;

/**
 * Back-office release of the Connect-Transport lock, per schedule case (D36): (i) not delivered, (ii) delivered with a partially
 * shipped remainder, (iii) delivered, nothing shipped, (iv) delivered with a draft shipment.
 */
public class CTLockServiceTest
{
	private CommentsRepository commentsRepository;
	private DeliveryPlanningService deliveryPlanningService;
	private CTLockService service;

	private I_C_Order order;
	private I_M_Product product;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		SystemTime.setFixedTimeSource(ZonedDateTime.of(2026, 12, 7, 9, 30, 0, 0, ZoneId.of("Europe/Berlin")));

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

		final CTPlanningEnsurer planningEnsurer = new CTPlanningEnsurer(deliveryPlanningService);
		service = new CTLockService(planningEnsurer, deliveryPlanningService, new CTReEntryService(Optional.empty()), commentsRepository);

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
	}

	// ---------------------------------------------------------------- (i)

	@Test
	public void caseI_notDelivered_resetsPlanning_unlocks_writesExactlyOneComment()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true, true);
		final I_M_Delivery_Planning planning = newPlanning(schedule, X_M_Delivery_Planning.CT_STATUS_P);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "customer called");

		refresh(planning);
		refresh(schedule);
		assertThat(planning.getCT_StopKey()).isNull();
		assertThat(planning.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_O);
		assertThat(schedule.isCT_Locked()).isFalse();
		assertThat(schedule.isCT_ReadyForPicking()).isFalse();

		final ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(text.capture(), any());
		assertThat(text.getValue())
				.startsWith("Connect-Transport-Sperre aufgehoben von ")
				.contains(" am 07.12.2026 09:30")
				.endsWith(": customer called");
	}

	// ---------------------------------------------------------------- (ii)

	@Test
	public void caseII_deliveredWithShippedPart_newCurrentPlanningForTheRemainder()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 2, true, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, X_M_Delivery_Planning.CT_STATUS_D);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "remainder");

		// the delivered planning stays untouched
		refresh(delivered);
		assertThat(delivered.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(delivered.getCT_StopKey()).isEqualTo("KEY-1");

		final List<I_M_Delivery_Planning> all = plannings(schedule);
		assertThat(all).hasSize(2);
		final I_M_Delivery_Planning current = all.get(1);
		assertThat(current.getM_Delivery_Planning_ID()).isGreaterThan(delivered.getM_Delivery_Planning_ID());
		assertThat(current.getPlannedLoadedQuantity()).isEqualByComparingTo("2");
		assertThat(current.getPlannedDischargeQuantity()).isEqualByComparingTo("2");

		refresh(schedule);
		assertThat(schedule.isCT_Locked()).isFalse();
		assertThat(schedule.isCT_ReadyForPicking()).isFalse();
		Mockito.verify(commentsRepository, Mockito.times(1)).createCommentEntry(anyString(), any());
	}

	// ---------------------------------------------------------------- (iii)

	@Test
	public void caseIII_deliveredNothingShipped_refused_nothingChanged()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, X_M_Delivery_Planning.CT_STATUS_D);

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTLockService.MSG_DeliveredCompleteShipmentFirst.toAD_Message());

		assertNothingChanged(schedule, delivered);
	}

	// ---------------------------------------------------------------- (iv)

	@Test
	public void caseIV_shippedOnCompletedAndDraftShipment_refusedWithDraftMessage_noNewPlanning()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 2, true, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, X_M_Delivery_Planning.CT_STATUS_D);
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
		final I_M_ShipmentSchedule schedule = newSchedule(4, 0, true, true); // nothing shipped (iii) ...
		newPlanning(schedule, X_M_Delivery_Planning.CT_STATUS_D);
		newAlloc(schedule, 4, false); // ... but a draft shipment (iv)

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.hasMessageContaining(CTLockService.MSG_DeliveredShipmentInDraft.toAD_Message());
	}

	@Test
	public void refusalOfOneSchedule_refusesTheWholeRelease_noCommentAndNoPartialReset()
	{
		final I_M_ShipmentSchedule fine = newSchedule(4, 0, true, true);
		final I_M_Delivery_Planning finePlanning = newPlanning(fine, X_M_Delivery_Planning.CT_STATUS_P);
		final I_M_ShipmentSchedule blocked = newSchedule(4, 0, true, true);
		newPlanning(blocked, X_M_Delivery_Planning.CT_STATUS_D);

		assertThatThrownBy(() -> service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x"))
				.isInstanceOf(AdempiereException.class);

		assertNothingChanged(fine, finePlanning);
		Mockito.verifyZeroInteractions(commentsRepository);
	}

	// ---------------------------------------------------------------- others

	@Test
	public void deliveredWithNothingOpen_doesNothingForThatSchedule()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(4, 4, true, true);
		final I_M_Delivery_Planning delivered = newPlanning(schedule, X_M_Delivery_Planning.CT_STATUS_D);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x");

		refresh(delivered);
		assertThat(delivered.getCT_Status()).isEqualTo(X_M_Delivery_Planning.CT_STATUS_D);
		assertThat(plannings(schedule)).hasSize(1);
		Mockito.verify(commentsRepository, Mockito.never()).createCommentEntry(anyString(), any()); // nothing released, no comment
	}

	@Test
	public void scheduleOfAnotherOrder_isLeftAlone()
	{
		final I_C_Order other = newInstance(I_C_Order.class);
		saveRecord(other);
		final I_M_ShipmentSchedule otherSchedule = newSchedule(4, 0, true, true);
		otherSchedule.setC_Order_ID(other.getC_Order_ID());
		saveRecord(otherSchedule);
		final I_M_Delivery_Planning otherPlanning = newPlanning(otherSchedule, X_M_Delivery_Planning.CT_STATUS_P);
		newPlanning(newSchedule(4, 0, true, true), X_M_Delivery_Planning.CT_STATUS_P);

		service.releaseByBackOffice(OrderId.ofRepoId(order.getC_Order_ID()), "x");

		refresh(otherSchedule);
		refresh(otherPlanning);
		assertThat(otherSchedule.isCT_Locked()).isTrue();
		assertThat(otherPlanning.getCT_StopKey()).isEqualTo("KEY-1");
	}

	// ---------------------------------------------------------------- helpers

	private void assertNothingChanged(final I_M_ShipmentSchedule schedule, final I_M_Delivery_Planning planning)
	{
		refresh(schedule);
		refresh(planning);
		assertThat(schedule.isCT_Locked()).isTrue();
		assertThat(schedule.isCT_ReadyForPicking()).isTrue();
		assertThat(planning.getCT_StopKey()).isEqualTo("KEY-1");
		assertThat(plannings(schedule)).hasSize(1);
		Mockito.verify(commentsRepository, Mockito.never()).createCommentEntry(anyString(), any());
	}

	private I_M_ShipmentSchedule newSchedule(final int qtyOrdered, final int qtyDelivered, final boolean locked, final boolean ready)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(order.getC_Order_ID());
		schedule.setM_Product_ID(product.getM_Product_ID());
		schedule.setQtyOrdered_Calculated(BigDecimal.valueOf(qtyOrdered));
		schedule.setQtyDelivered(BigDecimal.valueOf(qtyDelivered));
		schedule.setIsCT_Locked(locked);
		schedule.setIsCT_ReadyForPicking(ready);
		saveRecord(schedule);
		return schedule;
	}

	private static I_M_Delivery_Planning newPlanning(final I_M_ShipmentSchedule schedule, final String ctStatus)
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setM_ShipmentSchedule_ID(schedule.getM_ShipmentSchedule_ID());
		planning.setTransportDirection(TransportDirection.Outgoing.getCode());
		planning.setCT_StopKey("KEY-1");
		planning.setCT_Status(ctStatus);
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
				.sorted(java.util.Comparator.comparingInt(I_M_Delivery_Planning::getM_Delivery_Planning_ID))
				.collect(Collectors.toList());
	}
}
