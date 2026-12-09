package de.metas.inoutcandidate.api.impl;

import com.google.common.collect.ImmutableList;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.ApplyShipmentScheduleChangesRequest;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.ShipmentScheduleUserChangeRequest;
import de.metas.inoutcandidate.api.ShipmentScheduleUserChangeRequestsList;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.X_M_ShipmentSchedule;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.order.OrderId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class ShipmentScheduleBLTest
{
	private ShipmentScheduleBL shipmentScheduleBL;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		// openShipmentSchedule flags the schedule for recompute; in the unit context the real
		// invalidation BL has no default constructor, so register a no-op mock.
		Services.registerService(IShipmentScheduleInvalidateBL.class, Mockito.mock(IShipmentScheduleInvalidateBL.class));
		shipmentScheduleBL = (ShipmentScheduleBL)Services.get(IShipmentScheduleBL.class);
	}

	@Test
	public void closeShipmentSchedule()
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setQtyOrdered_Override(new BigDecimal("23"));
		schedule.setQtyToDeliver_Override(new BigDecimal("24"));
		assertThat(schedule.isClosed()).isFalse();

		shipmentScheduleBL.closeShipmentSchedule(schedule);

		save(schedule);
		refresh(schedule);

		assertThat(schedule.isClosed()).isTrue();
		assertThat(schedule.getQtyOrdered_Override())
				.as("closing a shipment schedule may not fiddle with its QtyOrdered_Override value")
				.isEqualByComparingTo("23");
		assertThat(schedule.getQtyToDeliver_Override())
				.as("closing a shipment schedule may not fiddle with its QtyToDeliver_Override value")
				.isEqualByComparingTo("24");
	}

	@Test
	public void openShipmentSchedule_processedNotClosed_unprocessesWithoutError()
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setProcessed(true);
		schedule.setIsClosed(false);
		saveRecord(schedule);

		shipmentScheduleBL.openShipmentSchedule(schedule);

		refresh(schedule);
		assertThat(schedule.isProcessed()).as("reopening must un-process the schedule").isFalse();
		assertThat(schedule.isClosed()).as("an already-open schedule stays open").isFalse();
	}

	@Test
	public void closeShipmentSchedulesFor_processedNotClosed_closesInsteadOfThrowing()
	{
		// On order reactivation, a schedule that auto-processed from a 0-qty line (Processed=Y, IsClosed=N)
		// must be closed, not rejected with ShipmentScheduleAlreadyProcessed. The reactivation interceptor
		// passes C_OrderLine references, so mirror that here (matches ShipmentSchedulePA.getByReferences).
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		saveRecord(orderLine);
		final TableRecordReference sourceRef = TableRecordReference.of(I_C_OrderLine.Table_Name, orderLine.getC_OrderLine_ID());

		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setAD_Table_ID(sourceRef.getAD_Table_ID());
		schedule.setRecord_ID(sourceRef.getRecord_ID());
		schedule.setProcessed(true);
		schedule.setIsClosed(false);
		saveRecord(schedule);

		shipmentScheduleBL.closeShipmentSchedulesFor(ImmutableList.of(sourceRef));

		refresh(schedule);
		assertThat(schedule.isClosed()).as("a processed-but-not-closed schedule must be closed, not rejected").isTrue();
	}

	@Test
	public void updateQtyOrdered()
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setIsClosed(true);
		schedule.setQtyDelivered(BigDecimal.ONE);
		schedule.setQtyOrdered_Override(new BigDecimal("23"));
		schedule.setQtyOrdered_Calculated(new BigDecimal("24"));

		shipmentScheduleBL.updateQtyOrdered(schedule);

		assertThat(schedule.getQtyOrdered()).isEqualByComparingTo(BigDecimal.ONE);
	}

	@Test
	public void isConsolidateVetoedByOrderOfSchedule_C_Order_ID_zero()
	{
		final I_M_ShipmentSchedule shipmentSchedule = newInstance(I_M_ShipmentSchedule.class);
		shipmentSchedule.setC_Order_ID(0);

		assertThat(shipmentScheduleBL.isConsolidateVetoedByOrderOfSched(shipmentSchedule)).isFalse();
	}

	@Nested
	class assertSalesOrderCanBeReactivated
	{
		private OrderId salesOrderId;
		private I_M_ShipmentSchedule shipmentSchedule;

		@BeforeEach
		void beforeEach()
		{
			final I_C_Order salesOrder = newInstance(I_C_Order.class);
			salesOrder.setIsSOTrx(true);
			saveRecord(salesOrder);
			salesOrderId = OrderId.ofRepoId(salesOrder.getC_Order_ID());

			shipmentSchedule = newInstance(I_M_ShipmentSchedule.class);
			shipmentSchedule.setC_Order_ID(salesOrderId.getRepoId());
			saveRecord(shipmentSchedule);
		}

		@Test
		void nothingScheduledForPicking_nothingExported()
		{
			shipmentScheduleBL.assertSalesOrderCanBeReactivated(salesOrderId);
		}

		@Test
		void alreadyScheduledForPicking()
		{
			shipmentSchedule.setIsScheduledForPicking(true);
			saveRecord(shipmentSchedule);

			assertThatThrownBy(() -> shipmentScheduleBL.assertSalesOrderCanBeReactivated(salesOrderId))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_SCHEDULED_FOR_PICKING.toAD_Message());
		}

		@Test
		void lockedByCTFinalSend()
		{
			shipmentSchedule.setIsCT_Locked(true);
			saveRecord(shipmentSchedule);

			assertThatThrownBy(() -> shipmentScheduleBL.assertSalesOrderCanBeReactivated(salesOrderId))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
		}

		@Test
		void notLockedByCTFinalSend_otherOrderLockedDoesNotBlock()
		{
			final I_C_Order otherOrder = newInstance(I_C_Order.class);
			otherOrder.setIsSOTrx(true);
			saveRecord(otherOrder);
			final I_M_ShipmentSchedule otherSchedule = newInstance(I_M_ShipmentSchedule.class);
			otherSchedule.setC_Order_ID(otherOrder.getC_Order_ID());
			otherSchedule.setIsCT_Locked(true);
			saveRecord(otherSchedule);

			shipmentScheduleBL.assertSalesOrderCanBeReactivated(salesOrderId);
		}

		@Test
		void alreadyExported()
		{
			shipmentSchedule.setExportStatus(X_M_ShipmentSchedule.EXPORTSTATUS_EXPORTED);
			saveRecord(shipmentSchedule);

			assertThatThrownBy(() -> shipmentScheduleBL.assertSalesOrderCanBeReactivated(salesOrderId))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_ALREADY_EXPORTED.toAD_Message());
		}
	}

	/**
	 * The user-change paths that do not go through a window save (the WebUI shipment-candidates editor and the
	 * best-before process via {@code applyUserChangesInTrx}; the shipments REST API via {@code applyShipmentScheduleChanges})
	 * are refused on a schedule locked by the Connect-Transport final send, with the same message as a window edit.
	 */
	@Nested
	class userChangesWhileCTLocked
	{
		private I_M_ShipmentSchedule newSchedule(final boolean locked)
		{
			final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
			schedule.setIsCT_Locked(locked);
			saveRecord(schedule);
			return schedule;
		}

		private ShipmentScheduleId idOf(final I_M_ShipmentSchedule schedule)
		{
			return ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
		}

		private ApplyShipmentScheduleChangesRequest deliveryDateChange(final I_M_ShipmentSchedule schedule)
		{
			return ApplyShipmentScheduleChangesRequest.builder()
					.shipmentScheduleId(idOf(schedule))
					.deliveryDate(ZonedDateTime.of(2026, 11, 30, 0, 0, 0, 0, ZoneId.of("Europe/Berlin")))
					.build();
		}

		private ShipmentScheduleUserChangeRequestsList qtyToDeliverChange(final I_M_ShipmentSchedule schedule)
		{
			return ShipmentScheduleUserChangeRequestsList.of(ImmutableList.of(ShipmentScheduleUserChangeRequest.builder()
					.shipmentScheduleId(idOf(schedule))
					.qtyToDeliverStockOverride(new BigDecimal("3"))
					.build()));
		}

		@Test
		void apiChange_lockedSchedule_rejected()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(true);

			assertThatThrownBy(() -> shipmentScheduleBL.applyShipmentScheduleChanges(deliveryDateChange(schedule)))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
			refresh(schedule);
			assertThat(schedule.getDeliveryDate_Override()).as("the refused change is not saved").isNull();
		}

		@Test
		void apiChange_unlockedSchedule_applied()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(false);

			shipmentScheduleBL.applyShipmentScheduleChanges(deliveryDateChange(schedule));

			refresh(schedule);
			assertThat(schedule.getDeliveryDate_Override()).isNotNull();
		}

		@Test
		void userChange_lockedSchedule_rejected()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(true);

			assertThatThrownBy(() -> shipmentScheduleBL.applyUserChangesInTrx(qtyToDeliverChange(schedule)))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
		}

		@Test
		void userChange_lockedSchedule_unguardedColumnApplied()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(true);

			assertThatCode(() -> shipmentScheduleBL.applyUserChangesInTrx(ShipmentScheduleUserChangeRequestsList.of(ImmutableList.of(
					ShipmentScheduleUserChangeRequest.builder()
							.shipmentScheduleId(idOf(schedule))
							.qtyToDeliverCatchOverride(new BigDecimal("3"))
							.build()))))
					.as("the catch-weight qty is not one of the locked columns")
					.doesNotThrowAnyException();
		}

		@Test
		void userChange_unlockedSchedule_applied()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(false);

			shipmentScheduleBL.applyUserChangesInTrx(qtyToDeliverChange(schedule));

			refresh(schedule);
			assertThat(schedule.getQtyToDeliver_Override()).isEqualByComparingTo("3");
		}
	}
}
