/*
 * #%L
 * de.metas.business
 * %%
 * Copyright (C) 2021 metas GmbH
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

package de.metas.costing.impl;

import de.metas.costing.ChargeId;

import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.tax.api.TaxCategoryId;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_Charge;
import org.springframework.stereotype.Repository;

import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.loadOutOfTrx;

/**
 * Repository Tables: C_Charge
 * Repository Cluster: ChargeRepository
 */
@Repository
public class ChargeRepository
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	public I_C_Charge getById(@NonNull final ChargeId chargeId)
	{
		final I_C_Charge chargeRecord = loadOutOfTrx(chargeId.getRepoId(), I_C_Charge.class);

		if (chargeRecord == null)
		{
			throw new AdempiereException("@NotFound@ @C_Charge_ID@: " + chargeId);
		}

		return chargeRecord;
	}

	/**
	 * Looks up a charge by its name within the given client ({@code C_Charge} is unique per {@code AD_Client_ID} and {@code Name}).
	 *
	 * @return the charge's ID, or empty if the client has no charge of that name
	 */
	public Optional<ChargeId> getIdByName(@NonNull final ClientId clientId, @NonNull final String name)
	{
		return queryBL.createQueryBuilder(I_C_Charge.class)
				.addEqualsFilter(I_C_Charge.COLUMNNAME_AD_Client_ID, clientId)
				.addEqualsFilter(I_C_Charge.COLUMNNAME_Name, name)
				.create()
				.firstIdOnlyOptional(ChargeId::ofRepoIdOrNull);
	}

	/**
	 * Creates a charge for the given client and org; its {@code C_Charge_Acct} rows are created by {@code MCharge.afterSave}.
	 *
	 * @return the ID of the new charge
	 */
	public ChargeId create(@NonNull final ClientAndOrgId clientAndOrgId, @NonNull final String name, @NonNull final TaxCategoryId taxCategoryId)
	{
		final I_C_Charge charge = InterfaceWrapperHelper.newInstance(I_C_Charge.class);
		final ClientId clientId = clientAndOrgId.getClientId();
		final OrgId orgId = clientAndOrgId.getOrgId();
		InterfaceWrapperHelper.setValue(charge, I_C_Charge.COLUMNNAME_AD_Client_ID, clientId.getRepoId());
		charge.setAD_Org_ID(orgId.getRepoId());
		charge.setName(name);
		charge.setC_TaxCategory_ID(taxCategoryId.getRepoId());
		InterfaceWrapperHelper.saveRecord(charge);
		return ChargeId.ofRepoId(charge.getC_Charge_ID());
	}
}
