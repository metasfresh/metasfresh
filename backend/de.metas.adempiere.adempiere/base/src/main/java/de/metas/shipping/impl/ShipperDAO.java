package de.metas.shipping.impl;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Maps;
import de.metas.bpartner.BPartnerId;
import de.metas.i18n.ExplainedOptional;
import de.metas.i18n.ITranslatableString;
import de.metas.organization.OrgId;
import de.metas.shipping.IShipperDAO;
import de.metas.shipping.ShipperGatewayId;
import de.metas.shipping.ShipperId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.compiere.model.I_M_Shipper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.adempiere.model.InterfaceWrapperHelper.loadOutOfTrx;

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

public class ShipperDAO implements IShipperDAO
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@Override
	public I_M_Shipper getById(@NonNull final ShipperId id)
	{
		return loadOutOfTrx(id, I_M_Shipper.class);
	}

	@Override
	public I_M_Shipper getByIdInTrx(@NonNull final ShipperId id)
	{
		return InterfaceWrapperHelper.load(id, I_M_Shipper.class);
	}

	@Override
	public List<I_M_Shipper> getByIdsInTrxIncludingInactive(@NonNull final Set<ShipperId> shipperIds)
	{
		return InterfaceWrapperHelper.loadByRepoIdAwares(shipperIds, I_M_Shipper.class);
	}

	@Override
	@NonNull
	public Optional<ShipperId> getShipperIdByShipperPartnerId(@NonNull final BPartnerId shipperPartnerId)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_C_BPartner_ID, shipperPartnerId)
				.orderByDescending(I_M_Shipper.COLUMNNAME_IsDefault)
				.create()
				.firstIdOptional(ShipperId::ofRepoIdOrNull);
	}

	@Override
	public ShipperId getDefault(final ClientId clientId)
	{
		return queryBL
				.createQueryBuilderOutOfTrx(I_M_Shipper.class)
				.addInArrayFilter(I_M_Shipper.COLUMNNAME_AD_Client_ID, clientId, ClientId.SYSTEM)
				.addEqualsFilter(I_M_Shipper.COLUMN_IsDefault, true)
				.orderBy(I_M_Shipper.COLUMNNAME_AD_Client_ID)
				.create()
				.firstIdOnly(ShipperId::ofRepoIdOrNull);
	}

	@Override
	public ITranslatableString getShipperName(@NonNull final ShipperId shipperId)
	{
		final I_M_Shipper shipper = getById(shipperId);
		return InterfaceWrapperHelper.getModelTranslationMap(shipper)
				.getColumnTrl(I_M_Shipper.COLUMNNAME_Name, shipper.getName());
	}

	@Override
	public Optional<ShipperId> getShipperIdByValue(final String value, final OrgId orgId)
	{
		final ShipperId shipperId = queryBL.createQueryBuilderOutOfTrx(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_Value, value)
				.addInArrayFilter(I_M_Shipper.COLUMNNAME_AD_Org_ID, orgId, OrgId.ANY)
				.orderByDescending(I_M_Shipper.COLUMNNAME_AD_Org_ID)
				.create()
				.firstIdOnly(ShipperId::ofRepoIdOrNull);

		return Optional.ofNullable(shipperId);
	}

	@Override
	public Optional<I_M_Shipper> getByName(@NonNull final String name)
	{
		return queryBL.createQueryBuilder(I_M_Shipper.class)
				.addEqualsFilter(I_M_Shipper.COLUMNNAME_Name, name)
				.create()
				.firstOnlyOptional(I_M_Shipper.class);
	}

	@NonNull
	public Map<ShipperId, I_M_Shipper> getByIds(@NonNull final Set<ShipperId> shipperIds)
	{
		if (Check.isEmpty(shipperIds))
		{
			return ImmutableMap.of();
		}

		final List<I_M_Shipper> shipperList = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Shipper.COLUMNNAME_M_Shipper_ID, shipperIds)
				.create()
				.list();

		return Maps.uniqueIndex(shipperList, (shipper) -> ShipperId.ofRepoId(shipper.getM_Shipper_ID()));
	}

	@NonNull
	public ImmutableMap<String, I_M_Shipper> getByInternalName(@NonNull final Set<String> internalNameSet)
	{
		if (Check.isEmpty(internalNameSet))
		{
			return ImmutableMap.of();
		}

		final List<I_M_Shipper> shipperList = queryBL.createQueryBuilder(I_M_Shipper.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_Shipper.COLUMNNAME_InternalName, internalNameSet)
				.create()
				.list();

		return Maps.uniqueIndex(shipperList, I_M_Shipper::getInternalName);
	}

	@Override
	public ExplainedOptional<ShipperGatewayId> getShipperGatewayId(@NonNull final ShipperId shipperId)
	{
		final I_M_Shipper shipper = getById(shipperId);
		final ShipperGatewayId shipperGatewayId = ShipperGatewayId.ofNullableString(shipper.getShipperGateway());
		return shipperGatewayId != null
				? ExplainedOptional.of(shipperGatewayId)
				: ExplainedOptional.emptyBecause("Shipper " + shipper.getName() + " has no gateway configured");
	}
}
