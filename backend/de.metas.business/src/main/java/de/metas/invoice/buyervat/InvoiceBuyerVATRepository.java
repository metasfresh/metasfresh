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

import com.google.common.collect.ImmutableSet;
import de.metas.tax.api.TaxId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.I_C_Tax;
import org.compiere.model.X_C_Tax;
import org.springframework.stereotype.Repository;

import java.util.Set;

/**
 * Repository Tables: C_Tax (read-only; EN16931VATCategory only)
 * Repository Cluster: TaxDAO
 */
@Repository
public class InvoiceBuyerVATRepository
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/**
	 * @return those of the given taxes whose EN 16931 VAT category is K (intra-Community supply)
	 */
	@NonNull
	public ImmutableSet<TaxId> getIntraCommunityTaxFreeTaxIds(@NonNull final Set<TaxId> taxIds)
	{
		if (taxIds.isEmpty())
		{
			return ImmutableSet.of();
		}

		return queryBL.createQueryBuilder(I_C_Tax.class)
				.addInArrayFilter(I_C_Tax.COLUMNNAME_C_Tax_ID, taxIds)
				.addEqualsFilter(I_C_Tax.COLUMNNAME_EN16931VATCategory, X_C_Tax.EN16931VATCATEGORY_K)
				.create()
				.listIds(TaxId::ofRepoId)
				.stream()
				.collect(ImmutableSet.toImmutableSet());
	}
}
