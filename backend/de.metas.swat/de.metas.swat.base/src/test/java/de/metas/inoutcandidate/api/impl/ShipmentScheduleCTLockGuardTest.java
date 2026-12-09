package de.metas.inoutcandidate.api.impl;

import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.interfaces.I_C_OrderLine;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The user-close checks of the Connect-Transport final-send lock: closing the invoice candidate of a locked order (which closes
 * its shipment schedule) and a user process over a selection that contains a locked schedule are refused.
 */
class ShipmentScheduleCTLockGuardTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
	}

	private static I_M_ShipmentSchedule newSchedule(final boolean locked, final boolean closed)
	{
		final I_C_OrderLine orderLine = newInstance(I_C_OrderLine.class);
		saveRecord(orderLine);

		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		schedule.setC_OrderLine_ID(orderLine.getC_OrderLine_ID());
		schedule.setAD_Table_ID(InterfaceWrapperHelper.getTableId(I_C_OrderLine.class));
		schedule.setRecord_ID(orderLine.getC_OrderLine_ID());
		schedule.setIsCT_Locked(locked);
		schedule.setIsClosed(closed);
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
		saveRecord(candidate);
		return candidate;
	}

	@Test
	void closingInvoiceCandidateOfLockedOpenSchedule_refused()
	{
		final I_C_Invoice_Candidate candidate = newSalesInvoiceCandidateOf(newSchedule(true, false));

		assertThatThrownBy(() -> ShipmentScheduleCTLockGuard.assertUserMayCloseShipmentSchedulesOf(candidate))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
	}

	@Test
	void closingInvoiceCandidateOfUnlockedSchedule_allowed()
	{
		final I_C_Invoice_Candidate candidate = newSalesInvoiceCandidateOf(newSchedule(false, false));

		assertThatCode(() -> ShipmentScheduleCTLockGuard.assertUserMayCloseShipmentSchedulesOf(candidate)).doesNotThrowAnyException();
	}

	@Test
	void closingInvoiceCandidateOfAlreadyClosedLockedSchedule_allowed()
	{
		// nothing to close on the schedule side: the invoice-candidate close does not touch it
		final I_C_Invoice_Candidate candidate = newSalesInvoiceCandidateOf(newSchedule(true, true));

		assertThatCode(() -> ShipmentScheduleCTLockGuard.assertUserMayCloseShipmentSchedulesOf(candidate)).doesNotThrowAnyException();
	}

	@Test
	void selectionWithLockedSchedule_refused()
	{
		newSchedule(false, false);
		newSchedule(true, false);

		assertThatThrownBy(() -> ShipmentScheduleCTLockGuard.assertNoneLocked(Services.get(IQueryBL.class).createQueryBuilder(I_M_ShipmentSchedule.class)))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(ShipmentScheduleBL.MSG_REACTIVATION_VOID_NOT_ALLOWED_BECAUSE_CT_LOCKED.toAD_Message());
	}

	@Test
	void selectionWithoutLockedSchedule_allowed()
	{
		newSchedule(false, false);

		assertThatCode(() -> ShipmentScheduleCTLockGuard.assertNoneLocked(Services.get(IQueryBL.class).createQueryBuilder(I_M_ShipmentSchedule.class)))
				.doesNotThrowAnyException();
	}
}
