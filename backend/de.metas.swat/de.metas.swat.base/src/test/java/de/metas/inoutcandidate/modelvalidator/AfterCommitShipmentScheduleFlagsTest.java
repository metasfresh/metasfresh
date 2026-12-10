package de.metas.inoutcandidate.modelvalidator;

import de.metas.inout.model.I_M_InOut;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.invalidation.IShipmentScheduleInvalidateBL;
import de.metas.inoutcandidate.qty_reservation.qty_delivered_update.UpdateQtyDeliveredDispatcher;
import de.metas.util.Services;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.trx.api.OnTrxMissingPolicy;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_Order;
import org.compiere.model.I_C_OrderLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2026 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

/**
 * The after-commit listeners of {@link M_InOut_Shipment} and {@link C_OrderLine_ShipmentSchedule} only flag schedules; they write nothing
 * else. Their trigger is committed, so any unclaimed marker of a schedule suffices and the flag must run out of transaction. In the committed
 * transaction object, the flag would start a new database transaction which has no markers of its own yet, so it would always insert a
 * further marker and enqueue a further recompute, even when the committed transaction's marker is still unclaimed.
 */
class AfterCommitShipmentScheduleFlagsTest
{
	private ITrxManager trxManager;
	private IShipmentScheduleInvalidateBL invalidateBL;

	/**
	 * For each call of the recording {@link IShipmentScheduleInvalidateBL}: the method name and whether it ran in a transaction.
	 */
	private final List<String> calls = new ArrayList<>();

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		trxManager = Services.get(ITrxManager.class);

		invalidateBL = mock(IShipmentScheduleInvalidateBL.class);
		doAnswer(invocation -> record("invalidateJustForLines")).when(invalidateBL).invalidateJustForLines(any());
		doAnswer(invocation -> record("invalidateJustForOrderLine")).when(invalidateBL).invalidateJustForOrderLine(any());
		doAnswer(invocation -> record("notifySegmentChangedForOrderLine")).when(invalidateBL).notifySegmentChangedForOrderLine(any());
		Services.registerService(IShipmentScheduleInvalidateBL.class, invalidateBL);
	}

	private Object record(final String method)
	{
		final boolean inTrx = !trxManager.isNull(trxManager.getThreadInheritedTrx(OnTrxMissingPolicy.ReturnTrxNone));
		calls.add(method + (inTrx ? " in trx" : " out of trx"));
		return null;
	}

	@Test
	void shipmentCompleted_flagsItsSchedulesOutOfTrxAfterCommit()
	{
		final I_M_InOut shipment = newInstance(I_M_InOut.class);
		shipment.setIsSOTrx(true);
		saveRecord(shipment);

		final M_InOut_Shipment interceptor = new M_InOut_Shipment(mock(IShipmentScheduleBL.class), invalidateBL, mock(UpdateQtyDeliveredDispatcher.class));

		trxManager.runInNewTrx(() -> {
			interceptor.invalidateShipmentSchedulesForLines(shipment);
			assertThat(calls).as("nothing is flagged before the commit").isEmpty();
		});

		assertThat(calls).containsExactly("invalidateJustForLines out of trx");
	}

	/**
	 * The segment notification keeps running in the committed transaction object: there it is collected and flagged on its next commit,
	 * synchronously in this thread. Out of transaction it would be handed to a background thread instead.
	 */
	@Test
	void processedSalesOrderLineChanged_flagsItsScheduleOutOfTrxAfterCommit()
	{
		final I_C_Order order = newInstance(I_C_Order.class);
		order.setIsSOTrx(true);
		saveRecord(order);
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		orderLine.setC_Order_ID(order.getC_Order_ID());
		orderLine.setProcessed(true);
		saveRecord(orderLine);

		final C_OrderLine_ShipmentSchedule interceptor = new C_OrderLine_ShipmentSchedule();

		trxManager.runInNewTrx(() -> {
			interceptor.invalidateShipmentSchedules(orderLine);
			assertThat(calls).as("nothing is flagged before the commit").isEmpty();
		});

		assertThat(calls).containsExactly("invalidateJustForOrderLine out of trx", "notifySegmentChangedForOrderLine in trx");
	}
}
