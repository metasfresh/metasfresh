package de.metas.invoicecandidate.modelvalidator;

/*
 * #%L
 * de.metas.swat.base
 * %%
 * Copyright (C) 2015 metas GmbH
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

import de.metas.adempiere.model.I_C_Invoice;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.detail.InvoiceWithDetailsService;
import de.metas.invoice.service.IInvoiceDAO;
import de.metas.invoicecandidate.api.IInvoiceCandBL;
import de.metas.invoicecandidate.vatid.InvoiceVATaxIdStamper;
import de.metas.logging.TableRecordMDC;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.modelvalidator.annotations.DocValidate;
import org.adempiere.ad.modelvalidator.annotations.Interceptor;
import org.adempiere.ad.modelvalidator.annotations.ModelChange;
import org.compiere.model.ModelValidator;
import org.slf4j.MDC.MDCCloseable;
import org.springframework.stereotype.Component;

@Interceptor(I_C_Invoice.class)
@Component
@RequiredArgsConstructor
public class C_Invoice
{
	@NonNull private final InvoiceWithDetailsService invoiceWithDetailsService;
	@NonNull private final InvoiceVATaxIdStamper invoiceVATaxIdStamper;

	/**
	 * Runs before {@link #handleCompleteForInvoice(I_C_Invoice)} creates the allocations of a manual invoice, so a manual invoice is still recognised as one.
	 * A completed invoice cannot be reactivated ({@code MInvoice.reActivateIt}), so it is never completed again with those allocations.
	 */
	@DocValidate(timings = ModelValidator.TIMING_BEFORE_COMPLETE)
	public void stampOrCheckVATaxIds(final I_C_Invoice invoice)
	{
		try (final MDCCloseable ignored = TableRecordMDC.putTableRecordReference(invoice))
		{
			invoiceVATaxIdStamper.stampOrCheck(invoice);
		}
	}

	/**
	 * A copy carries the VAT IDs of the invoice it was copied from; they do not apply to another bill partner or bill location (see {@link InvoiceVATaxIdStamper#dropCarriedVATaxIds}).
	 */
	@ModelChange(timings = ModelValidator.TYPE_BEFORE_CHANGE, ifColumnsChanged = { I_C_Invoice.COLUMNNAME_C_BPartner_ID, I_C_Invoice.COLUMNNAME_C_BPartner_Location_ID })
	public void dropCarriedVATaxIdsOnBillToChange(final I_C_Invoice invoice)
	{
		invoiceVATaxIdStamper.dropCarriedVATaxIds(invoice);
	}

	@DocValidate(timings = { ModelValidator.TIMING_AFTER_COMPLETE, ModelValidator.TIMING_AFTER_VOID, ModelValidator.TIMING_AFTER_CLOSE })
	public void handleCompleteForInvoice(final I_C_Invoice invoice)
	{
		try (final MDCCloseable ignored = TableRecordMDC.putTableRecordReference(invoice))
		{
			// FIXME 06162: Save invoice before processing (e.g DocStatus needs to be accurate)
			Services.get(IInvoiceDAO.class).save(invoice);

			Services.get(IInvoiceCandBL.class).handleCompleteForInvoice(invoice);
		}
	}

	@DocValidate(timings = { ModelValidator.TIMING_AFTER_REVERSECORRECT })
	public void handleReversalForInvoice(final I_C_Invoice invoice)
	{
		try (final MDCCloseable ignored = TableRecordMDC.putTableRecordReference(invoice))
		{
			Services.get(IInvoiceCandBL.class).handleReversalForInvoice(invoice);
		}
		if (invoice.getReversal_ID() > 0)
		{
			invoiceWithDetailsService.copyDetailsToReversal(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()), InvoiceId.ofRepoId(invoice.getReversal_ID()));
		}
	}
	
	@DocValidate(timings = { ModelValidator.TIMING_AFTER_VOID })
	public void handleVoidingForInvoice(final I_C_Invoice invoice)
	{
		try (final MDCCloseable ignored = TableRecordMDC.putTableRecordReference(invoice))
		{
			Services.get(IInvoiceCandBL.class).handleVoidingForInvoice(invoice);
		}
	}

	@DocValidate(timings = { ModelValidator.TIMING_AFTER_COMPLETE })
	public void closePartiallyInvoiced_InvoiceCandidates(final I_C_Invoice invoice)
	{
		try (final MDCCloseable ignored = TableRecordMDC.putTableRecordReference(invoice))
		{
			Services.get(IInvoiceCandBL.class).closePartiallyInvoiced_InvoiceCandidates(invoice);
		}
	}

	@DocValidate(timings = { ModelValidator.TIMING_BEFORE_REVERSECORRECT, ModelValidator.TIMING_BEFORE_REVERSEACCRUAL })
	public void candidatesUnProcess(final I_C_Invoice invoice)
	{
		try (final MDCCloseable ignored = TableRecordMDC.putTableRecordReference(invoice))
		{
			Services.get(IInvoiceCandBL.class).candidates_unProcess(invoice);
		}

	}
}
