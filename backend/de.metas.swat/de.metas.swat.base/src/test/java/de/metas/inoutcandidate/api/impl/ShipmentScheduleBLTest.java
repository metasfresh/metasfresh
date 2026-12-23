package de.metas.inoutcandidate.api.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.api.ApplyShipmentScheduleChangesRequest;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.api.IShipmentScheduleUpdater;
import de.metas.inoutcandidate.api.ShipmentScheduleUserChangeRequest;
import de.metas.inoutcandidate.api.ShipmentScheduleUserChangeRequestsList;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.inoutcandidate.model.X_M_ShipmentSchedule;
import de.metas.inoutcandidate.modelvalidator.M_ShipmentSchedule_DeliveryDataLock;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.order.OrderId;
import de.metas.order.OrderLineId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;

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
	public void retrieveActiveByOrderId_delegates()
	{
		final OrderId orderId = OrderId.ofRepoId(1000001);
		final ShipmentScheduleId scheduleId1 = newScheduleOfOrder(orderId, true);
		newScheduleOfOrder(orderId, false);
		final ShipmentScheduleId scheduleId2 = newScheduleOfOrder(orderId, true);
		newScheduleOfOrder(OrderId.ofRepoId(1000002), true);

		assertThat(shipmentScheduleBL.retrieveActiveByOrderId(orderId))
				.extracting(schedule -> ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID()))
				.containsExactly(scheduleId1, scheduleId2);
	}

	private static ShipmentScheduleId newScheduleOfOrder(final OrderId orderId, final boolean isActive)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_Order_ID(orderId.getRepoId());
		schedule.setIsActive(isActive);
		saveRecord(schedule);
		return ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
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
		void lockedDeliveryData()
		{
			shipmentSchedule.setIsDeliveryDataLocked(true);
			saveRecord(shipmentSchedule);

			assertThatThrownBy(() -> shipmentScheduleBL.assertSalesOrderCanBeReactivated(salesOrderId))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(IShipmentScheduleBL.MSG_DeliveryDataLocked.toAD_Message());
		}

		@Test
		void deliveryDataNotLocked_otherOrderLockedDoesNotBlock()
		{
			final I_C_Order otherOrder = newInstance(I_C_Order.class);
			otherOrder.setIsSOTrx(true);
			saveRecord(otherOrder);
			final I_M_ShipmentSchedule otherSchedule = newInstance(I_M_ShipmentSchedule.class);
			otherSchedule.setC_Order_ID(otherOrder.getC_Order_ID());
			otherSchedule.setIsDeliveryDataLocked(true);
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
	 * User change requests ({@code applyUserChangesInTrx}) are refused on a schedule with locked delivery data, with
	 * the same message as a window edit; shipping the order ({@code applyShipmentScheduleChanges}) and system closes pass.
	 */
	@Nested
	class userChangesWhileDeliveryDataLocked
	{
		private I_M_ShipmentSchedule newSchedule(final boolean locked)
		{
			final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
			schedule.setIsDeliveryDataLocked(locked);
			saveRecord(schedule);
			return schedule;
		}

		private void registerDeliveryDataLockInterceptor()
		{
			POJOLookupMap.get().addModelValidator(new M_ShipmentSchedule_DeliveryDataLock(Mockito.mock(IShipmentScheduleUpdater.class)));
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

		/**
		 * Creating a shipment over REST writes the shipment's movement date as {@code DeliveryDate_Override}: that is shipping the
		 * order (the goods leave at the loading scan, after the final send), so the lock must not block it.
		 */
		@Test
		void shipmentCreationChange_lockedSchedule_applied()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(true);
			registerDeliveryDataLockInterceptor();

			shipmentScheduleBL.applyShipmentScheduleChanges(deliveryDateChange(schedule));

			refresh(schedule);
			assertThat(schedule.getDeliveryDate_Override()).isNotNull();
		}

		@Test
		void shipmentCreationChange_unlockedSchedule_applied()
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
					.hasMessageContaining(IShipmentScheduleBL.MSG_DeliveryDataLocked.toAD_Message());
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

		/**
		 * A system close (e.g. the REST out-of-stock notice) of a locked schedule passes, and is logged at INFO with the schedule id.
		 */
		@Test
		void systemClose_lockedSchedule_closedAndLogged()
		{
			final I_M_ShipmentSchedule schedule = newSchedule(true);
			registerDeliveryDataLockInterceptor();

			final Logger logger = (Logger)LoggerFactory.getLogger(ShipmentScheduleBL.class);
			final Level previousLevel = logger.getLevel();
			final ListAppender<ILoggingEvent> appender = new ListAppender<>();
			appender.start();
			logger.addAppender(appender);
			logger.setLevel(Level.INFO);
			try
			{
				shipmentScheduleBL.closeShipmentSchedule(idOf(schedule));
			}
			finally
			{
				logger.detachAppender(appender);
				logger.setLevel(previousLevel);
			}

			refresh(schedule);
			assertThat(schedule.isClosed()).isTrue();
			assertThat(appender.list)
					.filteredOn(event -> event.getLevel() == Level.INFO)
					.extracting(ILoggingEvent::getFormattedMessage)
					.anySatisfy(message -> assertThat(message)
							.contains("delivery-data-locked")
							.contains(String.valueOf(schedule.getM_ShipmentSchedule_ID())));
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

	/**
	 * User closes over a selection: closing sales invoice candidates (which closes the shipment schedules behind them) and the
	 * schedule processes. A schedule with locked delivery data blocks them only while it is open for delivery.
	 */
	@Nested
	class userClosesWhileDeliveryDataLocked
	{
		private final IQueryBL queryBL = Services.get(IQueryBL.class);

		private I_M_ShipmentSchedule newSchedule(final boolean locked, final boolean processed, final boolean closed)
		{
			final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
			saveRecord(orderLine);

			final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
			schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
			schedule.setIsDeliveryDataLocked(locked);
			schedule.setProcessed(processed);
			schedule.setIsClosed(closed);
			saveRecord(schedule);
			return schedule;
		}

		private void newInvoiceCandidateOf(final I_M_ShipmentSchedule schedule, final boolean isSOTrx)
		{
			final I_C_Invoice_Candidate candidate = newInstance(I_C_Invoice_Candidate.class);
			candidate.setIsSOTrx(isSOTrx);
			candidate.setAD_Table_ID(InterfaceWrapperHelper.getTableId(I_C_OrderLine.class));
			candidate.setRecord_ID(schedule.getC_OrderLine_ID());
			candidate.setC_OrderLine_ID(schedule.getC_OrderLine_ID());
			saveRecord(candidate);
		}

		private ImmutableSet<OrderLineId> lockedOpenOrderLinesOfAllCandidates()
		{
			return Services.get(IShipmentSchedulePA.class).retrieveOrderLineIdsWithDeliveryDataLockedOpenSchedule(queryBL.createQueryBuilder(I_C_Invoice_Candidate.class));
		}

		@Test
		void invoiceCandidateOfLockedOpenSchedule_found()
		{
			final I_M_ShipmentSchedule locked = newSchedule(true, false, false);
			newInvoiceCandidateOf(locked, true);
			newInvoiceCandidateOf(newSchedule(false, false, false), true);

			assertThat(lockedOpenOrderLinesOfAllCandidates()).containsExactly(OrderLineId.ofRepoId(locked.getC_OrderLine_ID()));
		}

		@Test
		void invoiceCandidateOfFullyShippedLockedSchedule_notFound()
		{
			// fully shipped: Processed=Y, still IsClosed=N and IsDeliveryDataLocked=Y (shipping does not release the lock)
			newInvoiceCandidateOf(newSchedule(true, true, false), true);

			assertThat(lockedOpenOrderLinesOfAllCandidates()).isEmpty();
		}

		@Test
		void invoiceCandidateOfClosedLockedSchedule_notFound()
		{
			newInvoiceCandidateOf(newSchedule(true, false, true), true);

			assertThat(lockedOpenOrderLinesOfAllCandidates()).isEmpty();
		}

		@Test
		void purchaseInvoiceCandidate_notFound()
		{
			newInvoiceCandidateOf(newSchedule(true, false, false), false);

			assertThat(lockedOpenOrderLinesOfAllCandidates()).isEmpty();
		}

		@Test
		void selectionWithLockedSchedule_refused()
		{
			newSchedule(false, false, false);
			newSchedule(true, false, false);

			assertThatThrownBy(() -> Services.get(IShipmentSchedulePA.class).assertNoneDeliveryDataLocked(queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining(IShipmentScheduleBL.MSG_DeliveryDataLocked.toAD_Message());
		}

		@Test
		void selectionWithoutLockedSchedule_allowed()
		{
			newSchedule(false, false, false);

			assertThatCode(() -> Services.get(IShipmentSchedulePA.class).assertNoneDeliveryDataLocked(queryBL.createQueryBuilder(I_M_ShipmentSchedule.class)))
					.doesNotThrowAnyException();
		}
	}
}
