/*
 * #%L
 * de.metas.business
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

package de.metas.invoice.buyervat;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.adempiere.model.I_C_Invoice;
import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.document.location.DocumentLocation;
import de.metas.document.location.IDocumentLocationBL;
import de.metas.document.location.adapter.IDocumentLocationAdapter;
import de.metas.document.location.impl.DocumentLocationBL;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.inout.location.adapter.InOutDocumentLocationAdapterFactory;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.invoice.service.IInvoiceDAO;
import de.metas.location.LocationId;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Snapshots the buyer's own VAT ID and the final destination onto a sales invoice with tax-free intra-Community
 * lines (EN 16931 category K), and - only for organizations that switched it on (AD_Org.IsBuyerVATaxIDRequiredOnDelivery) -
 * blocks completion when such a line is shipped to a location without a VAT ID of its own.
 */
@Service
@RequiredArgsConstructor
public class InvoiceBuyerVATSnapshotService
{
	static final AdMessageKey MSG_BuyerVATaxIDMissing = AdMessageKey.of("C_Invoice_BuyerVATaxIDMissing");

	@NonNull private final IDocumentLocationBL documentLocationBL;
	@NonNull private final InvoiceBuyerVATRepository repository;
	@NonNull private final IInvoiceBL invoiceBL = Services.get(IInvoiceBL.class);
	@NonNull private final IInvoiceDAO invoiceDAO = Services.get(IInvoiceDAO.class);
	@NonNull private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	@NonNull private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);

	public static InvoiceBuyerVATSnapshotService newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(
				InvoiceBuyerVATSnapshotService.class,
				() -> new InvoiceBuyerVATSnapshotService(DocumentLocationBL.newInstanceForUnitTesting(), new InvoiceBuyerVATRepository()));
	}

	/**
	 * Recomputed on every completion, so values copied from another invoice never survive.
	 */
	public void snapshotAndGuard(@NonNull final I_C_Invoice invoice)
	{
		if (!invoice.isSOTrx())
		{
			return;
		}

		if (invoiceBL.isReversal(invoice))
		{
			copySnapshot(invoiceDAO.getByIdInTrx(InvoiceId.ofRepoId(invoice.getReversal_ID())), invoice);
			return;
		}

		final List<I_C_InvoiceLine> intraCommunityTaxFreeLines = getIntraCommunityTaxFreeLines(invoice);
		final Map<I_C_InvoiceLine, BPartnerLocationId> shipToLocationIdsByLine = getShipToLocationIds(intraCommunityTaxFreeLines);

		if (!shipToLocationIdsByLine.isEmpty())
		{
			final Map<BPartnerLocationId, String> ownVATaxIDs = getOwnVATaxIDs(shipToLocationIdsByLine.values());
			if (orgDAO.isBuyerVATaxIDRequiredOnDelivery(OrgId.ofRepoId(invoice.getAD_Org_ID())))
			{
				assertShipToLocationsHaveOwnVATaxID(shipToLocationIdsByLine, ownVATaxIDs);
			}

			// first ship-to (by line number) that has a VAT ID of its own; with the switch on, that is the first ship-to, as all have one
			final BPartnerLocationId snapshotLocationId = shipToLocationIdsByLine.values().stream()
					.filter(ownVATaxIDs::containsKey)
					.findFirst()
					.orElse(null);
			if (snapshotLocationId != null)
			{
				setSnapshot(invoice, snapshotLocationId, ownVATaxIDs.get(snapshotLocationId));
			}
			else
			{
				clearSnapshot(invoice);
			}
			return;
		}

		final InvoiceId sourceInvoiceId = InvoiceId.ofRepoIdOrNull(invoice.getRef_Invoice_ID());
		if (sourceInvoiceId != null && !intraCommunityTaxFreeLines.isEmpty())
		{
			copySnapshot(invoiceDAO.getByIdInTrx(sourceInvoiceId), invoice);
		}
		else
		{
			clearSnapshot(invoice);
		}
	}

	private void assertShipToLocationsHaveOwnVATaxID(
			@NonNull final Map<I_C_InvoiceLine, BPartnerLocationId> shipToLocationIdsByLine,
			@NonNull final Map<BPartnerLocationId, String> ownVATaxIDs)
	{
		final Set<BPartnerLocationId> checked = new HashSet<>();
		shipToLocationIdsByLine.forEach((line, shipToLocationId) -> {
			if (checked.add(shipToLocationId) && ownVATaxIDs.get(shipToLocationId) == null)
			{
				throw new AdempiereException(MSG_BuyerVATaxIDMissing, line.getLine() + ": " + documentLocationBL.getDocumentLocation(shipToLocationId).getBpartnerAddress())
						.markAsUserValidationError();
			}
		});
	}

	/**
	 * @return the K lines that resolve a shipment ship-to location, in line-number order
	 */
	@NonNull
	private Map<I_C_InvoiceLine, BPartnerLocationId> getShipToLocationIds(@NonNull final List<I_C_InvoiceLine> lines)
	{
		final Set<InOutLineId> shipmentLineIds = lines.stream()
				.map(line -> InOutLineId.ofRepoIdOrNull(line.getM_InOutLine_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
		final Map<InOutLineId, I_M_InOutLine> shipmentLinesById = inOutDAO.getLinesByIds(shipmentLineIds, I_M_InOutLine.class)
				.stream()
				.collect(ImmutableMap.toImmutableMap(shipmentLine -> InOutLineId.ofRepoId(shipmentLine.getM_InOutLine_ID()), shipmentLine -> shipmentLine));
		final Set<InOutId> shipmentIds = shipmentLinesById.values().stream()
				.map(shipmentLine -> InOutId.ofRepoId(shipmentLine.getM_InOut_ID()))
				.collect(ImmutableSet.toImmutableSet());
		final Map<InOutId, I_M_InOut> shipmentsById = inOutDAO.getByIds(shipmentIds, I_M_InOut.class)
				.stream()
				.collect(ImmutableMap.toImmutableMap(shipment -> InOutId.ofRepoId(shipment.getM_InOut_ID()), shipment -> shipment));

		final Map<I_C_InvoiceLine, BPartnerLocationId> result = new LinkedHashMap<>();
		for (final I_C_InvoiceLine line : lines)
		{
			final I_M_InOutLine shipmentLine = shipmentLinesById.get(InOutLineId.ofRepoIdOrNull(line.getM_InOutLine_ID()));
			final I_M_InOut shipment = shipmentLine != null ? shipmentsById.get(InOutId.ofRepoId(shipmentLine.getM_InOut_ID())) : null;
			if (shipment == null)
			{
				continue;
			}
			final IDocumentLocationAdapter shipToAdapter = InOutDocumentLocationAdapterFactory.locationAdapter(shipment);
			final BPartnerLocationId shipToLocationId = BPartnerLocationId.ofRepoIdOrNull(shipToAdapter.getC_BPartner_ID(), shipToAdapter.getC_BPartner_Location_ID());
			if (shipToLocationId != null)
			{
				result.put(line, shipToLocationId);
			}
		}
		return result;
	}

	@NonNull
	private List<I_C_InvoiceLine> getIntraCommunityTaxFreeLines(@NonNull final I_C_Invoice invoice)
	{
		final List<I_C_InvoiceLine> lines = invoiceBL.getLines(InvoiceId.ofRepoId(invoice.getC_Invoice_ID()));

		final Set<TaxId> taxIds = lines.stream()
				.map(line -> TaxId.ofRepoIdOrNull(line.getC_Tax_ID()))
				.filter(Objects::nonNull)
				.collect(Collectors.toSet());
		final Set<TaxId> intraCommunityTaxFreeTaxIds = repository.getIntraCommunityTaxFreeTaxIds(taxIds);

		return lines.stream()
				.filter(line -> intraCommunityTaxFreeTaxIds.contains(TaxId.ofRepoIdOrNull(line.getC_Tax_ID())))
				.sorted(Comparator.comparingInt(I_C_InvoiceLine::getLine))
				.collect(Collectors.toList());
	}

	/**
	 * The location records' own VAT IDs only: the partner header's VAT ID may be another country's or another party's.
	 * Locations without a VAT ID of their own are absent from the result.
	 */
	@NonNull
	private Map<BPartnerLocationId, String> getOwnVATaxIDs(@NonNull final Collection<BPartnerLocationId> locationIds)
	{
		final Map<BPartnerLocationId, String> result = new HashMap<>();
		for (final BPartnerLocationId locationId : locationIds)
		{
			final String vatId = StringUtils.trimBlankToNull(bpartnerDAO.getBPartnerLocationByIdEvenInactive(locationId).getVATaxID());
			if (vatId != null)
			{
				result.put(locationId, vatId);
			}
		}
		return result;
	}

	private void setSnapshot(@NonNull final I_C_Invoice invoice, @NonNull final BPartnerLocationId shipToLocationId, @NonNull final String buyerVATaxID)
	{
		final DocumentLocation deliverTo = documentLocationBL.getDocumentLocation(shipToLocationId);
		invoice.setBuyerVATaxID(buyerVATaxID);
		invoice.setDeliverTo_Location_ID(LocationId.toRepoId(deliverTo.getLocationId()));
		invoice.setDeliverToName(bpartnerDAO.getById(shipToLocationId.getBpartnerId()).getName());
		invoice.setDeliverToAddress(deliverTo.getBpartnerAddress());
	}

	private static void copySnapshot(@NonNull final org.compiere.model.I_C_Invoice from, @NonNull final I_C_Invoice to)
	{
		to.setBuyerVATaxID(from.getBuyerVATaxID());
		to.setDeliverTo_Location_ID(from.getDeliverTo_Location_ID());
		to.setDeliverToName(from.getDeliverToName());
		to.setDeliverToAddress(from.getDeliverToAddress());
	}

	private static void clearSnapshot(@NonNull final I_C_Invoice invoice)
	{
		invoice.setBuyerVATaxID(null);
		invoice.setDeliverTo_Location_ID(-1);
		invoice.setDeliverToName(null);
		invoice.setDeliverToAddress(null);
	}
}
