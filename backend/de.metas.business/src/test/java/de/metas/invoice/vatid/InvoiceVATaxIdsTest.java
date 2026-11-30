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
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The VAT IDs are held in one normalised form, so the same VAT ID written differently gives equal values (grouping, the mixed-VAT-ID check, stored values).
 */
class InvoiceVATaxIdsTest
{
	@Test
	void vatTaxIds_areNormalised()
	{
		final InvoiceVATaxIds vatTaxIds = new InvoiceVATaxIds(" nl 8277 64364 b01 ", "el 094259216", FiscalRepresentationId.ofRepoId(540001));

		assertThat(vatTaxIds.getBuyerVATaxId()).isEqualTo("NL827764364B01");
		assertThat(vatTaxIds.getSellerVATaxId()).isEqualTo("EL094259216");
	}

	@Test
	void sameVATaxIdWrittenDifferently_isEqual()
	{
		assertThat(new InvoiceVATaxIds("NL 827764364 B01", null, null))
				.isEqualTo(new InvoiceVATaxIds("NL827764364B01", null, null))
				.hasSameHashCodeAs(new InvoiceVATaxIds("NL827764364B01", null, null));
	}

	@Test
	void blankVATaxIds_areNone()
	{
		assertThat(new InvoiceVATaxIds(" ", "", null).isNone()).isTrue();
		assertThat(new InvoiceVATaxIds(" ", "", null)).isEqualTo(InvoiceVATaxIds.NONE);
	}
}
