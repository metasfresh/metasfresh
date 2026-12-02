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

import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSetMultimap;
import de.metas.adempiere.model.I_C_InvoiceLine;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.bpartner.service.IBPartnerDAO;
import de.metas.document.location.IDocumentLocationBL;
import de.metas.document.location.adapter.IDocumentLocationAdapter;
import de.metas.document.location.impl.DocumentLocationBL;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.IInOutDAO;
import de.metas.inout.InOutId;
import de.metas.inout.InOutLineId;
import de.metas.inout.location.adapter.InOutDocumentLocationAdapterFactory;
import de.metas.invoice.InvoiceAndLineId;
import de.metas.invoice.InvoiceId;
import de.metas.invoice.matchinv.service.MatchInvoiceService;
import de.metas.invoice.service.IInvoiceBL;
import de.metas.location.ILocationBL;
import de.metas.location.ILocationDAO;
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
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_Invoice;
import org.compiere.model.I_M_InOut;
import org.compiere.model.I_M_InOutLine;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Snapshots the buyer's own VAT ID and the final destination ({@code BuyerVATaxID}, {@code DeliverTo_Location_ID}, {@code DeliverToName},
 * {@code DeliverToAddress}) onto a sales invoice with tax-free intra-Community lines (EN 16931 category K). Recomputed on every completion:
 * <ul>
 *     <li>purchase invoice: left untouched;</li>
 *     <li>reversal: takes the original's snapshot, without the guard;</li>
 *     <li>no K line: cleared;</li>
 *     <li>K lines and a source invoice ({@code Ref_Invoice_ID}, e.g. a credit memo) whose snapshot has a buyer VAT ID: takes the source's snapshot,
 *     without the guard, whether or not the lines have shipments;</li>
 *     <li>otherwise the ship-to of each K line's shipment lines - the line's own {@code M_InOutLine_ID}, or, for a line that combines several shipment
 *     lines, its material matches ({@code M_MatchInv}). Only for organizations that switched it on ({@code AD_Org.IsBuyerVATaxIDRequiredOnDelivery}),
 *     completion is blocked when one of these ship-to locations has no VAT ID of its own. The snapshot is taken from the first ship-to, by line number,
 *     that has a VAT ID of its own; cleared when there is none, or when no K line has a shipment (e.g. a manual invoice).</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class InvoiceBuyerVATSnapshotService
{
	static final AdMessageKey MSG_BuyerVATaxIDMissing = AdMessageKey.of("C_Invoice_BuyerVATaxIDMissing");

	@NonNull private final IDocumentLocationBL documentLocationBL;
	@NonNull private final InvoiceBuyerVATRepository repository;
	@NonNull private final MatchInvoiceService matchInvoiceService;
	@NonNull private final IInvoiceBL invoiceBL = Services.get(IInvoiceBL.class);
	@NonNull private final IInOutDAO inOutDAO = Services.get(IInOutDAO.class);
	@NonNull private final IBPartnerDAO bpartnerDAO = Services.get(IBPartnerDAO.class);
	@NonNull private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	@NonNull private final ILocationDAO locationDAO = Services.get(ILocationDAO.class);
	@NonNull private final ILocationBL locationBL = Services.get(ILocationBL.class);

	public static InvoiceBuyerVATSnapshotService newInstanceForUnitTesting()
	{
		Adempiere.assertUnitTestMode();
		//noinspection DataFlowIssue
		return SpringContextHolder.getBeanOrSupply(
				InvoiceBuyerVATSnapshotService.class,
				() -> new InvoiceBuyerVATSnapshotService(DocumentLocationBL.newInstanceForUnitTesting(), new InvoiceBuyerVATRepository(), MatchInvoiceService.newInstanceForUnitTesting()));
	}

	/**
	 * Recomputed on every completion; see the class Javadoc for the rules.
	 */
	public void snapshotAndGuard(@NonNull final I_C_Invoice invoice)
	{
		if (!invoice.isSOTrx())
		{
			return;
		}

		if (invoiceBL.isReversal(invoice))
		{
			copySnapshot(invoiceBL.getById(InvoiceId.ofRepoId(invoice.getReversal_ID())), invoice);
			return;
		}

		final List<I_C_InvoiceLine> intraCommunityTaxFreeLines = getIntraCommunityTaxFreeLines(invoice);
		if (intraCommunityTaxFreeLines.isEmpty())
		{
			clearSnapshot(invoice);
			return;
		}

		final I_C_Invoice sourceInvoice = getSourceInvoiceWithBuyerVATaxIDOrNull(invoice);
		if (sourceInvoice != null)
		{
			copySnapshot(sourceInvoice, invoice);
			return;
		}

		final Map<BPartnerLocationId, I_C_InvoiceLine> firstLineByShipToLocationId = getFirstLineByShipToLocationId(intraCommunityTaxFreeLines);
		final Map<BPartnerLocationId, String> ownVATaxIDs = getOwnVATaxIDs(firstLineByShipToLocationId.keySet());
		if (!firstLineByShipToLocationId.isEmpty() && orgDAO.isBuyerVATaxIDRequiredOnDelivery(OrgId.ofRepoId(invoice.getAD_Org_ID())))
		{
			assertShipToLocationsHaveOwnVATaxID(firstLineByShipToLocationId, ownVATaxIDs);
		}

		// first ship-to (by line number) that has a VAT ID of its own; with the switch on, that is the first ship-to, as all have one
		final BPartnerLocationId snapshotLocationId = firstLineByShipToLocationId.keySet().stream()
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
	}

	@Nullable
	private I_C_Invoice getSourceInvoiceWithBuyerVATaxIDOrNull(@NonNull final I_C_Invoice invoice)
	{
		final InvoiceId sourceInvoiceId = InvoiceId.ofRepoIdOrNull(invoice.getRef_Invoice_ID());
		if (sourceInvoiceId == null)
		{
			return null;
		}
		final I_C_Invoice sourceInvoice = invoiceBL.getById(sourceInvoiceId);
		return StringUtils.trimBlankToNull(sourceInvoice.getBuyerVATaxID()) != null ? sourceInvoice : null;
	}

	private void assertShipToLocationsHaveOwnVATaxID(
			@NonNull final Map<BPartnerLocationId, I_C_InvoiceLine> firstLineByShipToLocationId,
			@NonNull final Map<BPartnerLocationId, String> ownVATaxIDs)
	{
		firstLineByShipToLocationId.forEach((shipToLocationId, line) -> {
			if (!ownVATaxIDs.containsKey(shipToLocationId))
			{
				final String address = documentLocationBL.getDocumentLocation(shipToLocationId).getBpartnerAddress();
				throw new AdempiereException(MSG_BuyerVATaxIDMissing, String.valueOf(line.getLine()), toSingleLine(address))
						.markAsUserValidationError();
			}
		});
	}

	@NonNull
	private static String toSingleLine(@Nullable final String address)
	{
		return Stream.of(StringUtils.trimBlankToOptional(address).orElse("").split("\\R"))
				.map(String::trim)
				.filter(part -> !part.isEmpty())
				.collect(Collectors.joining(", "));
	}

	/**
	 * @return each distinct ship-to location of the given K lines' shipments, mapped to the first line (by line number) shipped there, in that order
	 */
	@NonNull
	private Map<BPartnerLocationId, I_C_InvoiceLine> getFirstLineByShipToLocationId(@NonNull final List<I_C_InvoiceLine> lines)
	{
		final ImmutableListMultimap<I_C_InvoiceLine, InOutLineId> shipmentLineIdsByLine = getShipmentLineIdsByLine(lines);

		final Map<InOutLineId, I_M_InOutLine> shipmentLinesById = inOutDAO.getLinesByIds(ImmutableSet.copyOf(shipmentLineIdsByLine.values()), I_M_InOutLine.class)
				.stream()
				.collect(ImmutableMap.toImmutableMap(shipmentLine -> InOutLineId.ofRepoId(shipmentLine.getM_InOutLine_ID()), shipmentLine -> shipmentLine));
		final Set<InOutId> shipmentIds = shipmentLinesById.values().stream()
				.map(shipmentLine -> InOutId.ofRepoId(shipmentLine.getM_InOut_ID()))
				.collect(ImmutableSet.toImmutableSet());
		final Map<InOutId, I_M_InOut> shipmentsById = inOutDAO.getByIds(shipmentIds, I_M_InOut.class)
				.stream()
				.collect(ImmutableMap.toImmutableMap(shipment -> InOutId.ofRepoId(shipment.getM_InOut_ID()), shipment -> shipment));

		final Map<BPartnerLocationId, I_C_InvoiceLine> result = new LinkedHashMap<>();
		shipmentLineIdsByLine.forEach((line, shipmentLineId) -> {
			final I_M_InOutLine shipmentLine = shipmentLinesById.get(shipmentLineId);
			final I_M_InOut shipment = shipmentLine != null ? shipmentsById.get(InOutId.ofRepoId(shipmentLine.getM_InOut_ID())) : null;
			if (shipment == null)
			{
				return;
			}
			final IDocumentLocationAdapter shipToAdapter = InOutDocumentLocationAdapterFactory.locationAdapter(shipment);
			final BPartnerLocationId shipToLocationId = BPartnerLocationId.ofRepoIdOrNull(shipToAdapter.getC_BPartner_ID(), shipToAdapter.getC_BPartner_Location_ID());
			if (shipToLocationId != null)
			{
				result.putIfAbsent(shipToLocationId, line);
			}
		});
		return result;
	}

	/**
	 * A line created from exactly one shipment line carries it in {@code M_InOutLine_ID}; a line that combines several shipment lines
	 * (e.g. one order line delivered in two partial shipments) has none and is linked to them only by its material matches.
	 *
	 * @return the shipment lines per K line, in line-number order
	 */
	@NonNull
	private ImmutableListMultimap<I_C_InvoiceLine, InOutLineId> getShipmentLineIdsByLine(@NonNull final List<I_C_InvoiceLine> lines)
	{
		final Set<InvoiceAndLineId> linesWithoutOwnShipmentLine = lines.stream()
				.filter(line -> line.getM_InOutLine_ID() <= 0)
				.map(line -> InvoiceAndLineId.ofRepoId(line.getC_Invoice_ID(), line.getC_InvoiceLine_ID()))
				.collect(ImmutableSet.toImmutableSet());
		final ImmutableSetMultimap<InvoiceAndLineId, InOutLineId> matchedShipmentLineIds = matchInvoiceService.getMaterialInOutLineIdsByInvoiceLineId(linesWithoutOwnShipmentLine);

		final ImmutableListMultimap.Builder<I_C_InvoiceLine, InOutLineId> result = ImmutableListMultimap.builder();
		for (final I_C_InvoiceLine line : lines)
		{
			final InOutLineId ownShipmentLineId = InOutLineId.ofRepoIdOrNull(line.getM_InOutLine_ID());
			if (ownShipmentLineId != null)
			{
				result.put(line, ownShipmentLineId);
			}
			else
			{
				result.putAll(line, matchedShipmentLineIds.get(InvoiceAndLineId.ofRepoId(line.getC_Invoice_ID(), line.getC_InvoiceLine_ID())));
			}
		}
		return result.build();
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
		final I_C_BPartner partner = bpartnerDAO.getById(shipToLocationId.getBpartnerId());
		final I_C_BPartner_Location bpLocation = bpartnerDAO.getBPartnerLocationByIdEvenInactiveNotNull(shipToLocationId);
		final LocationId locationId = LocationId.ofRepoId(bpLocation.getC_Location_ID());
		invoice.setBuyerVATaxID(buyerVATaxID);
		invoice.setDeliverTo_Location_ID(locationId.getRepoId());
		invoice.setDeliverToName(toDeliverToName(partner, bpLocation));
		// location only, no partner block: the name is snapshotted separately in DeliverToName
		// (partner's language and org, as the full partner address uses)
		invoice.setDeliverToAddress(locationBL.mkAddress(locationDAO.getById(locationId), partner, null, null));
	}

	/**
	 * The delivery party's name, chosen like the address renderer's partner block for a company: the location's own name (and name 2)
	 * if set, else the partner's name (and name 2); name and name 2 joined by a blank. For a person with a greeting or a contact, the
	 * renderer prints the greeting and the contact's name instead; the destination keeps the party's name.
	 */
	@NonNull
	private static String toDeliverToName(@NonNull final I_C_BPartner partner, @NonNull final I_C_BPartner_Location location)
	{
		final boolean useLocationName = StringUtils.trimBlankToNull(location.getBPartnerName()) != null;
		final String name = useLocationName ? location.getBPartnerName() : partner.getName();
		final String name2 = useLocationName ? location.getBPartnerName2() : partner.getName2();
		return Stream.of(name, name2)
				.map(StringUtils::trimBlankToNull)
				.filter(Objects::nonNull)
				.collect(Collectors.joining(" "));
	}

	private static void copySnapshot(@NonNull final I_C_Invoice from, @NonNull final I_C_Invoice to)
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
