package de.metas.rest_api.invoicecandidates.impl;

import com.google.common.collect.ImmutableList;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleCTLockGuard;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.invoicecandidate.api.IInvoiceCandidateListeners;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.invoicecandidate.spi.impl.OrderAndInOutInvoiceCandidateListener;
import de.metas.rest_api.invoicecandidates.response.JsonCloseInvoiceCandidatesResponseItem;
import de.metas.rest_api.invoicecandidates.response.JsonCloseInvoiceCandidatesResponseItem.CloseInvoiceCandidateStatus;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * An external close request must not close a sales invoice candidate whose shipment schedule is locked by the Connect-Transport
 * final send and still open for delivery: that would close the schedule.
 */
class CloseInvoiceCandidatesServiceTest
{
	private CloseInvoiceCandidatesService service;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		service = new CloseInvoiceCandidatesService(Mockito.mock(InvoiceJsonConverters.class));
		// registered by SwatValidator at start-up: closing a sales candidate closes its shipment schedules
		Services.get(IInvoiceCandidateListeners.class).addListener(OrderAndInOutInvoiceCandidateListener.instance);
	}

	private static I_M_ShipmentSchedule newSchedule(final boolean locked)
	{
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		saveRecord(orderLine);

		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		schedule.setAD_Table_ID(InterfaceWrapperHelper.getTableId(I_C_OrderLine.class));
		schedule.setRecord_ID(orderLine.getC_OrderLine_ID());
		schedule.setIsCT_Locked(locked);
		saveRecord(schedule);
		return schedule;
	}

	private static I_C_Invoice_Candidate newSalesInvoiceCandidateOf(final I_M_ShipmentSchedule schedule)
	{
		final I_C_Invoice_Candidate candidate = newInstance(I_C_Invoice_Candidate.class);
		candidate.setIsSOTrx(true);
		candidate.setAD_Table_ID(InterfaceWrapperHelper.getTableId(I_C_OrderLine.class));
		candidate.setRecord_ID(schedule.getC_OrderLine_ID());
		candidate.setC_OrderLine_ID(schedule.getC_OrderLine_ID());
		// the response item carries the candidate's external ids
		candidate.setExternalHeaderId("header-" + schedule.getC_OrderLine_ID());
		candidate.setExternalLineId("line-" + schedule.getC_OrderLine_ID());
		saveRecord(candidate);
		return candidate;
	}

	/**
	 * Per item: the candidate of the locked schedule is refused, the other one of the same request is closed.
	 */
	@Test
	void candidateOfLockedOpenSchedule_refused_otherCandidateClosed()
	{
		final I_M_ShipmentSchedule lockedSchedule = newSchedule(true);
		final I_C_Invoice_Candidate lockedCandidate = newSalesInvoiceCandidateOf(lockedSchedule);
		final I_M_ShipmentSchedule unlockedSchedule = newSchedule(false);
		final I_C_Invoice_Candidate unlockedCandidate = newSalesInvoiceCandidateOf(unlockedSchedule);

		final List<JsonCloseInvoiceCandidatesResponseItem> items = service.closeInvoiceCandidateRecords(ImmutableList.of(lockedCandidate, unlockedCandidate));

		assertThat(items).hasSize(2);
		assertThat(items.get(0).getStatus()).isEqualTo(CloseInvoiceCandidateStatus.Error);
		assertThat(items.get(0).getError().getMessage()).contains(ShipmentScheduleCTLockGuard.MSG_CT_LOCKED_BY_FINAL_SEND.toAD_Message());
		assertThat(items.get(1).getStatus()).isEqualTo(CloseInvoiceCandidateStatus.Closed);

		refresh(lockedSchedule);
		assertThat(lockedSchedule.isClosed()).as("the locked schedule stays open").isFalse();
		refresh(lockedCandidate);
		assertThat(lockedCandidate.getProcessed_Override()).as("the candidate of the locked schedule is not closed").isNotEqualTo("Y");

		refresh(unlockedSchedule);
		assertThat(unlockedSchedule.isClosed()).as("closing the other candidate closes its schedule").isTrue();
		refresh(unlockedCandidate);
		assertThat(unlockedCandidate.getProcessed_Override()).isEqualTo("Y");
	}
}
