package de.metas.rest_api.invoicecandidates.impl;

import com.google.common.collect.ImmutableList;
import de.metas.inoutcandidate.api.IShipmentScheduleBL;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.rest_api.invoicecandidates.response.JsonCloseInvoiceCandidatesResponseItem;
import de.metas.rest_api.invoicecandidates.response.JsonCloseInvoiceCandidatesResponseItem.CloseInvoiceCandidateStatus;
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
	}

	private static I_M_ShipmentSchedule newSchedule(final boolean locked)
	{
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		saveRecord(orderLine);

		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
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
		candidate.setExternalHeaderId("header-1"); // the REST request selects the candidates by their external ids
		candidate.setExternalLineId("line-1");
		saveRecord(candidate);
		return candidate;
	}

	@Test
	void candidateOfLockedOpenSchedule_refused()
	{
		final I_M_ShipmentSchedule schedule = newSchedule(true);
		final I_C_Invoice_Candidate candidate = newSalesInvoiceCandidateOf(schedule);

		final List<JsonCloseInvoiceCandidatesResponseItem> items = service.closeInvoiceCandidateRecords(ImmutableList.of(candidate));

		assertThat(items).hasSize(1);
		assertThat(items.get(0).getStatus()).isEqualTo(CloseInvoiceCandidateStatus.Error);
		assertThat(items.get(0).getError().getMessage()).contains(IShipmentScheduleBL.MSG_CT_LOCKED_BY_FINAL_SEND.toAD_Message());

		refresh(schedule);
		assertThat(schedule.isClosed()).as("the locked schedule stays open").isFalse();
		refresh(candidate);
		assertThat(candidate.getProcessed_Override()).as("the candidate is not closed").isNotEqualTo("Y");
	}
}
