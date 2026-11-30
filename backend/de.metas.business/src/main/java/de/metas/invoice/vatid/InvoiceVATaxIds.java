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

package de.metas.invoice.vatid;

import de.metas.organization.FiscalRepresentationId;
import lombok.Value;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The VAT IDs of an invoice. A {@code null} seller VAT ID means the organization's main VAT ID;
 * the fiscal representation may be set while the seller VAT ID is {@code null}
 * (a registration that has no VAT ID of its own and no representative VAT ID).
 * <p>
 * The VAT IDs are held normalised (see {@link #normalizeVATaxId}), so the same VAT ID written differently gives equal values:
 * the invoice grouping, the check that all lines of an invoice resolve the same values and the stored values all use this one form.
 */
@Value
public class InvoiceVATaxIds
{
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	/**
	 * No values: the invoice's outputs show the bill partner's and the organization's main VAT ID.
	 */
	public static final InvoiceVATaxIds NONE = new InvoiceVATaxIds(null, null, null);

	@Nullable String buyerVATaxId;
	@Nullable String sellerVATaxId;
	@Nullable FiscalRepresentationId fiscalRepresentationId;

	public InvoiceVATaxIds(
			@Nullable final String buyerVATaxId,
			@Nullable final String sellerVATaxId,
			@Nullable final FiscalRepresentationId fiscalRepresentationId)
	{
		this.buyerVATaxId = normalizeVATaxId(buyerVATaxId);
		this.sellerVATaxId = normalizeVATaxId(sellerVATaxId);
		this.fiscalRepresentationId = fiscalRepresentationId;
	}

	/**
	 * @return the given VAT ID upper-cased and without whitespace (e.g. {@code de 123 456 788} gives {@code DE123456788}); {@code null} for a blank one
	 */
	@Nullable
	public static String normalizeVATaxId(@Nullable final String vatTaxId)
	{
		if (vatTaxId == null)
		{
			return null;
		}
		final String normalized = WHITESPACE.matcher(vatTaxId).replaceAll("").toUpperCase(Locale.ROOT);
		return normalized.isEmpty() ? null : normalized;
	}

	public boolean isNone()
	{
		return buyerVATaxId == null && sellerVATaxId == null && fiscalRepresentationId == null;
	}
}
