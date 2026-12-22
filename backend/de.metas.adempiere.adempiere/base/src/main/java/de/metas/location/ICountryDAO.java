/**
 *
 */
package de.metas.location;

/*
 * #%L
 * de.metas.adempiere.adempiere.base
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

import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

import lombok.NonNull;
import org.compiere.model.I_C_Country;
import org.compiere.model.I_C_Region;
import org.compiere.util.Env;

import de.metas.i18n.ITranslatableString;
import de.metas.money.CurrencyId;
import de.metas.organization.OrgId;
import de.metas.util.ISingletonService;

/**
 * @author cg
 *
 */
public interface ICountryDAO extends ISingletonService
{
	I_C_Country getById(CountryId id);

	/** Reads from the database in the current transaction, not from the cache of {@link #getById}. Inactive countries are returned too. */
	List<I_C_Country> getByIdsInTrxIncludingInactive(@NonNull Set<CountryId> countryIds);

	/**
	 * retrieve custom user info
	 *
	 */
	CountryCustomInfo retriveCountryCustomInfo(Properties ctx, String trxName);

	/**
	 * Get Default Country
	 *
	 * @param ctx
	 *            context
	 * @return Country
	 */
	I_C_Country getDefault(Properties ctx);

	default CountryId getDefaultCountryId()
	{
		return CountryId.ofRepoId(getDefault(Env.getCtx()).getC_Country_ID());
	}

	@Deprecated
	I_C_Country get(Properties ctx, int C_Country_ID);

	/**
	 * Return Countries as Array
	 *
	 * @param ctx
	 *            context
	 * @return countries
	 */
	List<I_C_Country> getCountries(Properties ctx);

	List<I_C_Region> retrieveRegions(Properties ctx, int countryId);

	Optional<CountrySequences> getCountrySequences(CountryId countryId, OrgId orgId, String adLanguage);

	I_C_Country retrieveCountryByCountryCode(String countryCode);

	CountryId getCountryIdByCountryCode(String countryCode);

	CountryId getCountryIdByCountryCode(@NonNull CountryCode countryCode);

	CountryId getCountryIdByCountryCodeOrNull(String countryCode);

	String retrieveCountryCode2ByCountryId(CountryId countryId);

	String retrieveCountryCode3ByCountryId(CountryId countryId);

	ITranslatableString getCountryNameById(CountryId countryId);

	Optional<CurrencyId> getCountryCurrencyId(CountryId countryId);

	String getCountryCode(@NonNull CountryId countryId);
}
