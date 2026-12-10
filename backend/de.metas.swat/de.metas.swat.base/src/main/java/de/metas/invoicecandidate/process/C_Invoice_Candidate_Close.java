package de.metas.invoicecandidate.process;

import java.util.Iterator;

import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.IQueryFilter;
import org.adempiere.exceptions.AdempiereException;

import de.metas.inoutcandidate.api.IShipmentSchedulePA;
import de.metas.inoutcandidate.api.impl.ShipmentScheduleCTLockGuard;
import de.metas.invoicecandidate.api.IInvoiceCandBL;
import de.metas.invoicecandidate.model.I_C_Invoice_Candidate;
import de.metas.process.IProcessPrecondition;
import de.metas.process.IProcessPreconditionsContext;
import de.metas.process.JavaProcess;
import de.metas.process.ProcessInfo;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.util.Services;
import lombok.NonNull;

/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2016 metas GmbH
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

public class C_Invoice_Candidate_Close extends JavaProcess implements IProcessPrecondition
{
	private final transient IQueryBL queryBL = Services.get(IQueryBL.class);
	private final transient IInvoiceCandBL invoiceCandBL = Services.get(IInvoiceCandBL.class);
	@NonNull private final transient IShipmentSchedulePA shipmentSchedulePA = Services.get(IShipmentSchedulePA.class);

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable(@NonNull final IProcessPreconditionsContext context)
	{
		if (context.isNoSelection())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}
		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt() throws Exception
	{
		final IQueryBuilder<I_C_Invoice_Candidate> selectedCandidatesQuery = createSelectedCandidatesQuery();
		final Iterator<I_C_Invoice_Candidate> selectedCandidates = selectedCandidatesQuery.create().iterate(I_C_Invoice_Candidate.class);
		if (!selectedCandidates.hasNext())
		{
			throw new AdempiereException("@NoSelection@");
		}

		// closing a sales candidate closes its shipment schedules: a user must not close one locked by the Connect-Transport final send
		if (!shipmentSchedulePA.retrieveOrderLineIdsWithCTLockedOpenSchedule(selectedCandidatesQuery).isEmpty())
		{
			throw new AdempiereException(ShipmentScheduleCTLockGuard.MSG_CT_LOCKED_BY_FINAL_SEND);
		}

		invoiceCandBL.closeInvoiceCandidates(selectedCandidates);

		return MSG_OK;
	}

	private IQueryBuilder<I_C_Invoice_Candidate> createSelectedCandidatesQuery()
	{
		final ProcessInfo processInfo = getProcessInfo();
		final IQueryFilter<I_C_Invoice_Candidate> userSelectionFilter = processInfo.getQueryFilterOrElseFalse();

		// don't make any "processed" filtering here, unless you really know what the "close"-BL does
		return queryBL
				.createQueryBuilder(I_C_Invoice_Candidate.class)
				.filter(userSelectionFilter) // Apply the user selection filter
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClient();
	}

}
