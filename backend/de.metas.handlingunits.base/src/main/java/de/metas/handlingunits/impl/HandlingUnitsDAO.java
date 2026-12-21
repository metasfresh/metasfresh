/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2020 metas GmbH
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

package de.metas.handlingunits.impl;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.cache.annotation.CacheCtx;
import de.metas.cache.annotation.CacheTrx;
import de.metas.common.util.pair.IPair;
import de.metas.common.util.pair.ImmutablePair;
import de.metas.distribution.ddorder.movement.schedule.DDOrderMoveScheduleRepository;
import de.metas.handlingunits.HUItemType;
import de.metas.handlingunits.HUIteratorListenerAdapter;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.product.ProductId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuItemId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.HuPackingInstructionsIdAndCaption;
import de.metas.handlingunits.HuPackingInstructionsItemId;
import de.metas.handlingunits.ParentLUPIsQuery;
import de.metas.handlingunits.HuPackingInstructionsVersionId;
import de.metas.handlingunits.HuPackingMaterialId;
import de.metas.handlingunits.HuUnitType;
import de.metas.handlingunits.IHUAndItemsDAO;
import de.metas.handlingunits.IHUBuilder;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.IHUQueryBuilder;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.age.AgeAttributesService;
import de.metas.handlingunits.exceptions.HUException;
import de.metas.handlingunits.inout.IHUPackingMaterialDAO;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_Item_Storage;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_PI_Version;
import de.metas.handlingunits.model.I_M_HU_PackingMaterial;
import de.metas.handlingunits.model.I_M_HU_Storage;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_Item;
import de.metas.handlingunits.model.X_M_HU_PI_Item;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.reservation.HUReservationRepository;
import de.metas.i18n.AdMessageKey;
import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.process.PInstanceId;
import de.metas.product.ProductId;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.dao.IQueryOrderBy.Direction;
import org.adempiere.ad.dao.IQueryOrderBy.Nulls;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.IContextAware;
import org.adempiere.util.lang.IMutable;
import org.adempiere.util.proxy.Cached;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseDAO;
import org.compiere.Adempiere;
import org.compiere.SpringContextHolder;
import org.compiere.model.IQuery;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.compiere.util.Util.ArrayKey;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.loadByRepoIdAwares;
import static org.adempiere.model.InterfaceWrapperHelper.loadByRepoIdAwaresOutOfTrx;
import static org.adempiere.model.InterfaceWrapperHelper.loadOutOfTrx;

public class HandlingUnitsDAO implements IHandlingUnitsDAO
{
	private static final AdMessageKey ERR_NoCurrentVersionFound = AdMessageKey.of("de.metas.handlingunits.HUPI.NoCurrentVersionFound");

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);

	private final IHUAndItemsDAO defaultHUAndItemsDAO;

	public HandlingUnitsDAO()
	{
		defaultHUAndItemsDAO = new CachedIfInTransactionHUAndItemsDAO();
	}

	private IHUAndItemsDAO getHUAndItemsDAO()
	{
		return defaultHUAndItemsDAO;
	}

	@Override
	public I_M_HU getByIdOutOfTrx(@NonNull final HuId huId)
	{
		return loadOutOfTrx(huId, I_M_HU.class);
	}

	@Override
	public I_M_HU getById(@NonNull final HuId huId)
	{
		return load(huId, I_M_HU.class);
	}

	@Override
	public void lockTopLevelHU(@NonNull final HuId huId)
	{
		trxManager.assertThreadInheritedTrxExists();

		HuId topLevelHUId = retrieveTopLevelHUIdNoCache(huId);
		while (true)
		{
			queryById(topLevelHUId)
					.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
					.firstOnlyNotNull(I_M_HU.class);

			// the HU might have been moved to another parent while we were waiting for the lock
			final HuId currentTopLevelHUId = retrieveTopLevelHUIdNoCache(huId);
			if (HuId.equals(currentTopLevelHUId, topLevelHUId))
			{
				return;
			}
			topLevelHUId = currentTopLevelHUId;
		}
	}

	/**
	 * Bypasses the in-transaction HU caches, because they might hold the hierarchy as it was before another transaction changed it.
	 */
	private HuId retrieveTopLevelHUIdNoCache(@NonNull final HuId huId)
	{
		HuId topLevelHUId = huId;
		while (true)
		{
			final HuId parentHUId = HUAndItemsDAO.instance.retrieveParentId(queryById(topLevelHUId).firstOnlyNotNull(I_M_HU.class));
			if (parentHUId == null)
			{
				return topLevelHUId;
			}
			topLevelHUId = parentHUId;
		}
	}

	private IQuery<I_M_HU> queryById(@NonNull final HuId huId)
	{
		return queryBL.createQueryBuilder(I_M_HU.class)
				.addEqualsFilter(I_M_HU.COLUMNNAME_M_HU_ID, huId)
				.create();
	}

	@Override
	public boolean existsById(@NonNull final HuId huId)
	{
		return queryBL.createQueryBuilder(I_M_HU.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_HU.COLUMNNAME_M_HU_ID, huId)
				.create()
				.anyMatch();
	}

	@Override
	public List<I_M_HU> getBySelectionId(@NonNull final PInstanceId selectionId)
	{
		return queryBL.createQueryBuilder(I_M_HU.class)
				.setOnlySelection(selectionId)
				.create()
				.list();
	}

	@Override
	public Set<HuId> getHuIdsBySelectionId(@NonNull final PInstanceId selectionId)
	{
		return queryBL.createQueryBuilder(I_M_HU.class)
				.setOnlySelection(selectionId)
				.orderBy(I_M_HU.COLUMNNAME_M_HU_ID)
				.create()
				.idsAsSet(HuId::ofRepoId);
	}

	@Override
	public ClientAndOrgId getClientAndOrgId(@NonNull final HuId huId)
	{
		final I_M_HU hu = load(huId, I_M_HU.class);
		return ClientAndOrgId.ofClientAndOrg(hu.getAD_Client_ID(), hu.getAD_Org_ID());
	}

	@Override
	public List<I_M_HU> getByIds(@NonNull final Collection<HuId> huIds)
	{
		return loadByRepoIdAwares(ImmutableSet.copyOf(huIds), I_M_HU.class);
	}

	@Override
	public List<I_M_HU> getByIdsOutOfTrx(@NonNull final Collection<HuId> huIds)
	{
		return loadByRepoIdAwaresOutOfTrx(ImmutableSet.copyOf(huIds), I_M_HU.class);
	}

	@Override
	public I_M_HU_PI retrieveVirtualPI(final Properties ctx)
	{
		return retrievePI(ctx, HuPackingInstructionsId.VIRTUAL);
	}

	@Override
	@Cached
	public I_M_HU_PI_Item retrieveVirtualPIItem(final @CacheCtx Properties ctx)
	{
		final I_M_HU_PI_Item virtualPIItem = InterfaceWrapperHelper.create(ctx, HuPackingInstructionsItemId.VIRTUAL.getRepoId(), I_M_HU_PI_Item.class, ITrx.TRXNAME_None);
		if (virtualPIItem == null)
		{
			throw new AdempiereException("@NotFound@ @M_HU_PI_Item_ID@ virtual (ID=" + HuPackingInstructionsItemId.VIRTUAL + ")");
		}

		return virtualPIItem;
	}

	@Override
	public I_M_HU_PI getPackingInstructionById(@NonNull final HuPackingInstructionsId id)
	{
		return retrievePI(Env.getCtx(), id);
	}

	@Cached(cacheName = I_M_HU_PI.Table_Name + "#by#" + I_M_HU_PI.COLUMNNAME_M_HU_PI_ID)
		// NOTE: for caching to work, don't make it final
		/* package */I_M_HU_PI retrievePI(final @CacheCtx Properties ctx, @NonNull final HuPackingInstructionsId piId)
	{
		final I_M_HU_PI pi = queryBL.createQueryBuilder(I_M_HU_PI.class, ctx, ITrx.TRXNAME_None)
				.addEqualsFilter(I_M_HU_PI.COLUMNNAME_M_HU_PI_ID, piId)
				.create()
				.firstOnly(I_M_HU_PI.class);
		if (pi == null)
		{
			throw new AdempiereException("@NotFound@ @M_HU_PI_ID@: " + piId);
		}
		return pi;
	}

	@Override
	public I_M_HU_PI_Item getPackingInstructionItemById(@NonNull final HuPackingInstructionsItemId piItemId)
	{
		return loadOutOfTrx(piItemId, I_M_HU_PI_Item.class);
	}

	@Override
	public List<I_M_HU_PI_Item> getPackingInstructionItemsByIds(@NonNull final Set<HuPackingInstructionsItemId> piItemIds)
	{
		return loadByRepoIdAwaresOutOfTrx(piItemIds, I_M_HU_PI_Item.class);
	}

	@Override
	public IHUBuilder createHUBuilder(final IHUContext huContext)
	{
		final IHUBuilder huBuilder = new HUBuilder(huContext);
		huBuilder.setDate(huContext.getDate());
		return huBuilder;
	}

	@Override
	public void saveHU(final I_M_HU hu)
	{
		getHUAndItemsDAO().saveHU(hu);
	}

	@Override
	public void saveHUItem(@NonNull final I_M_HU_Item huItem)
	{
		getHUAndItemsDAO().saveHUItem(huItem);
		InterfaceWrapperHelper.save(huItem);
	}

	@Override
	public void delete(final I_M_HU hu)
	{
		getHUAndItemsDAO().delete(hu);
	}

	@Override
	public I_M_HU retrieveParent(final I_M_HU hu)
	{
		return getHUAndItemsDAO().retrieveParent(hu);
	}

	@Override
	public HuId retrieveParentId(final @NonNull I_M_HU hu)
	{
		return getHUAndItemsDAO().retrieveParentId(hu);
	}

	@Override
	public I_M_HU_Item retrieveParentItem(final I_M_HU hu)
	{
		return getHUAndItemsDAO().retrieveParentItem(hu);
	}

	@Override
	public void setParentItem(final I_M_HU hu, @Nullable final I_M_HU_Item parentItem)
	{
		getHUAndItemsDAO().setParentItem(hu, parentItem);
	}

	@Override
	public List<I_M_HU> retrieveIncludedHUs(final I_M_HU_Item item)
	{
		return getHUAndItemsDAO().retrieveIncludedHUs(item);
	}

	@Override
	public List<I_M_HU> retrieveIncludedHUs(@NonNull final I_M_HU hu)
	{
		final List<I_M_HU> result = new ArrayList<>();

		final Set<Integer> seenHUIds = new HashSet<>();
		for (final I_M_HU_Item huItem : retrieveItems(hu))
		{
			final List<I_M_HU> includedHUs = retrieveIncludedHUs(huItem);
			for (final I_M_HU includedHU : includedHUs)
			{
				final int huId = includedHU.getM_HU_ID();
				if (!seenHUIds.add(huId))
				{
					continue;
				}
				result.add(includedHU);
			}
		}

		return result;
	}

	@NonNull
	public List<I_M_HU> retrieveIncludedHUs(@NonNull final HuId huId)
	{
		return retrieveIncludedHUs(getById(huId));
	}

	@Override
	public I_M_HU_Item createHUItem(final I_M_HU hu, final I_M_HU_PI_Item piItem)
	{
		return getHUAndItemsDAO().createHUItem(hu, piItem);
	}

	@Override
	public IPair<I_M_HU_Item, Boolean> createHUItemIfNotExists(final I_M_HU hu, final I_M_HU_PI_Item piItem)
	{
		final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class); // FIXME

		final I_M_HU_Item existingItem = getHUAndItemsDAO()
				.retrieveItem(
						Preconditions.checkNotNull(hu, "Param 'hu' may not be null"),
						Preconditions.checkNotNull(piItem, "Param 'piItem' may not be nulll"))
				.orElse(null);

		if (existingItem != null && X_M_HU_Item.ITEMTYPE_HandlingUnit.equals(handlingUnitsBL.getItemType(existingItem)))
		{
			// item existed
			return ImmutablePair.of(existingItem, false);
		}

		return ImmutablePair.of(createHUItem(hu, piItem), true);
	}

	@Override
	public I_M_HU_Item createAggregateHUItem(@NonNull final I_M_HU hu)
	{
		return getHUAndItemsDAO().createAggregateHUItem(hu);
	}

	@Override
	public I_M_HU_Item createChildHUItem(@NonNull final I_M_HU hu)
	{
		return getHUAndItemsDAO().createChildHUItem(hu);
	}

	@Override
	public List<I_M_HU_Item> retrieveItems(final I_M_HU hu)
	{
		return getHUAndItemsDAO().retrieveItems(hu);
	}

	@Override
	public List<I_M_HU_Item> retrieveItems(@NonNull final I_M_HU hu, @NonNull final HUItemType type)
	{
		return getHUAndItemsDAO().retrieveItems(hu) /*loads&caches all items in one go*/
				.stream()
				.filter(item -> type.getCode().equals(item.getItemType()))
				.collect(ImmutableList.toImmutableList());
	}

	@Override
	public @NonNull I_M_HU_Item retrieveItem(final I_M_HU hu, final I_M_HU_PI_Item piItem)
	{
		return retrieveItemIfExists(hu, piItem)
				.orElseThrow(() -> new AdempiereException("No HU Item found for " + hu + " and " + piItem));
	}

	@Override
	public Optional<I_M_HU_Item> retrieveItemIfExists(final I_M_HU hu, final I_M_HU_PI_Item piItem)
	{
		return getHUAndItemsDAO().retrieveItem(hu, piItem);
	}

	@Override
	public I_M_HU_Item retrieveAggregatedItem(final I_M_HU hu)
	{
		final I_M_HU_Item huItem = retrieveAggregatedItemOrNull(hu);
		if (huItem == null)
		{
			throw new AdempiereException("No aggregated HU item found for " + hu);
		}
		return huItem;
	}

	@Override
	public I_M_HU_Item retrieveAggregatedItemOrNull(final I_M_HU hu)
	{
		return getHUAndItemsDAO().retrieveAggregatedItemOrNull(hu);
	}

	@Override
	public List<I_M_HU_Item> retrieveAllItemsNoCache(final Collection<HuId> huIds)
	{
		if (huIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL.createQueryBuilder(I_M_HU_Item.class)
				.addInArrayFilter(I_M_HU_Item.COLUMN_M_HU_ID, huIds)
				//.addOnlyActiveRecordsFilter() // all, including not active
				.create()
				.list();
	}

	@Override
	public List<I_M_HU> retrieveAllIncludedHUsNoCache(final Set<HuItemId> huItemIds)
	{
		if (huItemIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL.createQueryBuilder(I_M_HU.class)
				.addInArrayFilter(I_M_HU.COLUMNNAME_M_HU_Item_Parent_ID, huItemIds)
				//.addOnlyActiveRecordsFilter() // all, including not active
				.create()
				.list();
	}

	@Override
	public List<I_M_HU_Item_Storage> retrieveAllItemStoragesNoCache(final Set<HuItemId> huItemIds)
	{
		if (huItemIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL.createQueryBuilder(I_M_HU_Item_Storage.class)
				.addInArrayFilter(I_M_HU_Item_Storage.COLUMNNAME_M_HU_Item_ID, huItemIds)
				//.addOnlyActiveRecordsFilter() // all, including not active
				.create()
				.list();
	}

	@Override
	public List<I_M_HU_Storage> retrieveAllStoragesNoCache(final Set<HuId> huIds)
	{
		if (huIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL.createQueryBuilder(I_M_HU_Storage.class)
				.addInArrayFilter(I_M_HU_Storage.COLUMNNAME_M_HU_ID, huIds)
				//.addOnlyActiveRecordsFilter() // all, including not active
				.create()
				.list();
	}

	@Override
	public List<IPair<I_M_HU_PackingMaterial, Integer>> retrievePackingMaterialAndQtys(final I_M_HU hu)
	{
		final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class); // FIXME
		final IHUPackingMaterialDAO packingMaterialDAO = Services.get(IHUPackingMaterialDAO.class);

		final List<IPair<I_M_HU_PackingMaterial, Integer>> packingMaterials = new ArrayList<>();
		final List<I_M_HU_Item> huItems = retrieveItems(hu);
		for (final I_M_HU_Item huItem : huItems)
		{
			final String itemType = handlingUnitsBL.getItemType(huItem);
			if (!X_M_HU_PI_Item.ITEMTYPE_PackingMaterial.equals(itemType))
			{
				continue; // 'hu' has to have at least one item with type "PackingMaterial"
			}

			// if 'hu'is an aggregate VHU, then it represents not one, but as many HU as its parent item's Qty sais.
			final BigDecimal qty;
			if (handlingUnitsBL.isAggregateHU(hu))
			{
				qty = hu.getM_HU_Item_Parent().getQty();
				if (qty.signum() <= 0)
				{
					// this is an "empty" or "stub" aggregate HU. no packing material
					continue;
				}
			}
			else
			{
				qty = BigDecimal.ONE;
			}

			final I_M_HU_PackingMaterial packingMaterial = packingMaterialDAO.retrieveHUPackingMaterialOrNull(huItem);

			packingMaterials.add(ImmutablePair.of(packingMaterial, qty.intValueExact()));
		}
		return packingMaterials;
	}

	@Override
	public Optional<I_M_HU_PI_Item> retrieveFirstPIItem(
			@NonNull final HuPackingInstructionsId piId,
			@Nullable final String itemType,
			@Nullable final BPartnerId bpartnerId)
	{
		final I_M_HU_PI_Version version = retrievePICurrentVersion(piId);
		final List<I_M_HU_PI_Item> piItems = retrievePIItems(version, itemType, bpartnerId, null, null);
		return !piItems.isEmpty() ? Optional.of(piItems.get(0)) : Optional.empty();
	}

	@Override
	public Optional<I_M_HU_PI_Item> retrieveFirstPIItem(
			@NonNull final I_M_HU_PI_Version version,
			@Nullable final HUItemType itemType,
			@Nullable final BPartnerId bpartnerId)
	{
		final List<I_M_HU_PI_Item> piItems = retrievePIItems(version, itemType != null ? itemType.getCode() : null, bpartnerId, null, null);
		return !piItems.isEmpty() ? Optional.of(piItems.get(0)) : Optional.empty();
	}

	@Override
	public Optional<I_M_HU_PI_Item> retrieveFirstPIItem(
			@NonNull final HuPackingInstructionsId piId,
			@NonNull final HuPackingInstructionsId includedPIId,
			@Nullable final BPartnerId bpartnerId)
	{
		return retrieveFirstPIItem(piId, includedPIId, bpartnerId, null);
	}

	@Override
	public Optional<I_M_HU_PI_Item> retrieveFirstPIItem(
			@NonNull final HuPackingInstructionsId piId,
			@NonNull final HuPackingInstructionsId includedPIId,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId)
	{
		final I_M_HU_PI_Version version = retrievePICurrentVersion(piId);
		final List<I_M_HU_PI_Item> piItems = retrievePIItems(version, X_M_HU_PI_Item.ITEMTYPE_HandlingUnit, bpartnerId, includedPIId, productId);
		return !piItems.isEmpty() ? Optional.of(piItems.get(0)) : Optional.empty();
	}

	@Override
	public List<I_M_HU_PI_Item> retrievePIItems(
			@NonNull final I_M_HU_PI handlingUnit,
			@Nullable final BPartnerId bpartnerId)
	{
		final I_M_HU_PI_Version version = retrievePICurrentVersion(handlingUnit);
		return retrievePIItems(version, bpartnerId);
	}

	@Override
	public ImmutableSet<HuPackingMaterialId> retrievePackingMaterialIds(@NonNull final HuPackingInstructionsId huPIId, @Nullable final BPartnerId bpartnerId)
	{
		return retrievePIItems(getPackingInstructionById(huPIId), bpartnerId)
				.stream()
				.map(piItem -> HuPackingMaterialId.ofRepoIdOrNull(piItem.getM_HU_PackingMaterial_ID()))
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
	}

	@Override
	public List<I_M_HU_PI_Item> retrievePIItems(
			@NonNull final I_M_HU_PI_Version version,
			@Nullable final BPartnerId bpartnerId)
	{
		return retrievePIItems(version, null, bpartnerId, null, null);
	}

	@Override
	public I_M_HU_PI_Item retrievePIItemMaterial(@NonNull final I_M_HU_PI_Version version)
	{
		final List<I_M_HU_PI_Item> materialItems = retrievePIItems(version, X_M_HU_PI_Item.ITEMTYPE_Material, null, null, null);
		if (materialItems.isEmpty())
		{
			throw new AdempiereException("No material items found for " + version);
		}
		else if (materialItems.size() == 1)
		{
			return materialItems.get(0);
		}
		else
		{
			throw new AdempiereException("More than one material item found for " + version + ": " + materialItems);
		}
	}

	private List<I_M_HU_PI_Item> retrievePIItems(
			@NonNull final I_M_HU_PI_Version version,
			@Nullable final String expectedItemType,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final HuPackingInstructionsId includedPIId,
			@Nullable final ProductId productId)
	{
		final Properties ctx = InterfaceWrapperHelper.getCtx(version);
		final String trxName = InterfaceWrapperHelper.getTrxName(version);
		final int huPIVersionId = version.getM_HU_PI_Version_ID();

		final List<I_M_HU_PI_Item> piItemsAll = retrieveAllPIItems(ctx, huPIVersionId, trxName);

		final List<I_M_HU_PI_Item> piItems = new ArrayList<>();
		for (final I_M_HU_PI_Item piItem : piItemsAll)
		{
			// Skip inactive lines
			if (!piItem.isActive())
			{
				continue;
			}

			// Skip if item type does not match
			final String itemType = piItem.getItemType();
			if (expectedItemType != null && !expectedItemType.equals(itemType))
			{
				continue;
			}

			//
			// In case item is of type HandlingUnit, we need to filter by BPartner
			// NOTE: we do this checking only in case of HU itemType to preserve the old logic (maybe it would be good to do it in case of any PI Item, not sure)
			if (X_M_HU_PI_Item.ITEMTYPE_HandlingUnit.equals(itemType))
			{
				final BPartnerId itemBPartnerId = BPartnerId.ofRepoIdOrNull(piItem.getC_BPartner_ID());

				//
				// Item is for a specific BPartner
				if (itemBPartnerId != null)
				{
					// ... we were asked for a specific partner
					if (bpartnerId != null)
					{
						// ... skip item if BPartners does not match
						if (!BPartnerId.equals(itemBPartnerId, bpartnerId))
						{
							continue;
						}
					}
					// ... we were not asked for a specific partner
					else
					{
						// don't accept it
						continue;
					}
				}
				//
				// Item is not for a specific BPartner
				else
				{
					// accept it
					// does not matter if we were asked for a specific partner because this is a generic item
				}

				// an item carrying a product is eligible only for that very product (never for a product-less caller)
				final ProductId itemProductId = ProductId.ofRepoIdOrNull(piItem.getM_Product_ID());
				if (itemProductId != null && !ProductId.equals(itemProductId, productId))
				{
					continue;
				}

				if (includedPIId != null)
				{
					final HuPackingInstructionsId itemIncludedPIId = HuPackingInstructionsId.ofRepoIdOrNull(piItem.getIncluded_HU_PI_ID());
					if (!HuPackingInstructionsId.equals(includedPIId, itemIncludedPIId))
					{
						// don't accept it
						continue;
					}
				}
			}

			piItems.add(piItem);
		}

		// product-specific HU items first; the sort is stable, so the existing order is kept within each group
		piItems.sort(Comparator.comparing((I_M_HU_PI_Item item) -> X_M_HU_PI_Item.ITEMTYPE_HandlingUnit.equals(item.getItemType()) && item.getM_Product_ID() > 0 ? 0 : 1));

		return Collections.unmodifiableList(piItems);
	}

	@Override
	public List<I_M_HU_PI_Item> retrieveAllPIItems(final I_M_HU_PI_Version piVersion)
	{
		Check.assumeNotNull(piVersion, "version not null");
		final Properties ctx = InterfaceWrapperHelper.getCtx(piVersion);
		final String trxName = InterfaceWrapperHelper.getTrxName(piVersion);
		final int huPIVersionId = piVersion.getM_HU_PI_Version_ID();
		return retrieveAllPIItems(ctx, huPIVersionId, trxName);
	}

	/**
	 * Retrieve all {@link I_M_HU_PI_Item}s (active or inactive) for given M_HU_PI_Version_ID.
	 */
	@Cached(cacheName = I_M_HU_Item.Table_Name + "#by"
			+ "#" + I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Version_ID)
	/* package */List<I_M_HU_PI_Item> retrieveAllPIItems(
			final @CacheCtx Properties ctx,
			final int huPIVersionId,
			final @CacheTrx String trxName)
	{
		final List<I_M_HU_PI_Item> piItems = queryBL.createQueryBuilder(I_M_HU_PI_Item.class, ctx, trxName)
				.addEqualsFilter(I_M_HU_PI_Item.COLUMN_M_HU_PI_Version_ID, huPIVersionId)
				.create()
				// .setOnlyActiveRecords(true) // retrieve all records, not only the active ones
				.list(I_M_HU_PI_Item.class);

		return Collections.unmodifiableList(piItems);
	}

	@Override
	@Nullable
	public I_M_HU_PI retrievePIDefaultForPicking()
	{
		return queryBL.createQueryBuilder(I_M_HU_PI.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_HU_PI.COLUMNNAME_IsDefaultForPicking, true)
				.orderBy(I_M_HU_PI.COLUMNNAME_M_HU_PI_ID)
				.create()
				.first();
	}

	@Override
	public List<I_M_HU_PI_Version> retrieveAllPIVersions(final I_M_HU_PI pi)
	{
		final int piId = pi.getM_HU_PI_ID();
		final Properties ctx = InterfaceWrapperHelper.getCtx(pi);
		final String trxName = InterfaceWrapperHelper.getTrxName(pi);
		return retrieveAllPIVersions(ctx, piId, trxName);
	}

	// NOTE: no need to cache because it's used only in one place
	// @Cached(cacheName = I_M_HU_PI_Version.Table_Name
	// + "#by"
	// + "#" + I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_ID)
	private List<I_M_HU_PI_Version> retrieveAllPIVersions(
			@CacheCtx final Properties ctx,
			final int piId,
			@CacheTrx final String trxName)
	{
		return queryBL.createQueryBuilder(I_M_HU_PI_Version.class, ctx, trxName)
				.addEqualsFilter(I_M_HU_PI_Version.COLUMN_M_HU_PI_ID, piId)
				.create()
				.setOnlyActiveRecords(false) // return non-active also
				.list(I_M_HU_PI_Version.class);
	}

	@Override
	public HuPackingInstructionsVersionId retrievePICurrentVersionId(@NonNull final HuPackingInstructionsId piId)
	{
		final I_M_HU_PI pi = getPackingInstructionById(piId);
		return retrievePICurrentVersionId(pi);
	}

	@Override
	public HuPackingInstructionsVersionId retrievePICurrentVersionId(final I_M_HU_PI pi)
	{
		final I_M_HU_PI_Version piVersion = retrievePICurrentVersion(pi);
		return HuPackingInstructionsVersionId.ofRepoId(piVersion.getM_HU_PI_Version_ID());
	}

	@Override
	public I_M_HU_PI_Version retrievePICurrentVersion(final I_M_HU_PI pi)
	{
		final I_M_HU_PI_Version piVersion = retrievePICurrentVersionOrNull(pi);
		if (piVersion == null)
		{
			throw new HUException(ERR_NoCurrentVersionFound, pi)
					.markAsUserValidationError();
		}
		return piVersion;
	}

	@Override
	@NonNull
	public I_M_HU_PI_Version retrievePICurrentVersion(@NonNull final HuPackingInstructionsId piId)
	{
		final I_M_HU_PI_Version piVersion = retrievePICurrentVersionOrNull(Env.getCtx(), piId, ITrx.TRXNAME_None);
		if (piVersion == null)
		{
			throw new HUException(ERR_NoCurrentVersionFound, piId)
					.markAsUserValidationError();
		}
		return piVersion;
	}

	@Override
	public I_M_HU_PI_Version retrievePICurrentVersionOrNull(@NonNull final I_M_HU_PI pi)
	{
		final Properties ctx = InterfaceWrapperHelper.getCtx(pi);
		final String trxName = InterfaceWrapperHelper.getTrxName(pi);
		final HuPackingInstructionsId piId = HuPackingInstructionsId.ofRepoId(pi.getM_HU_PI_ID());

		return retrievePICurrentVersionOrNull(ctx, piId, trxName);
	}

	@Override
	public I_M_HU_PI_Version retrievePICurrentVersionOrNull(@NonNull final HuPackingInstructionsId piId)
	{
		return retrievePICurrentVersionOrNull(Env.getCtx(), piId, ITrx.TRXNAME_None);
	}

	@Override
	public I_M_HU_PI_Version retrievePIVersionById(@NonNull final HuPackingInstructionsVersionId id)
	{
		return loadOutOfTrx(id, I_M_HU_PI_Version.class);
	}

	@Cached(cacheName = I_M_HU_PI_Version.Table_Name
			+ "#by"
			+ "#" + I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_ID
			+ "#" + I_M_HU_PI_Version.COLUMNNAME_IsCurrent)
	@Nullable
	I_M_HU_PI_Version retrievePICurrentVersionOrNull(
			final @CacheCtx Properties ctx,
			final HuPackingInstructionsId piId,
			@Nullable final @CacheTrx String trxName)
	{
		return queryBL.createQueryBuilder(I_M_HU_PI_Version.class, ctx, trxName)
				.addEqualsFilter(I_M_HU_PI_Version.COLUMN_M_HU_PI_ID, piId)
				.addEqualsFilter(I_M_HU_PI_Version.COLUMN_IsCurrent, true)
				.addOnlyActiveRecordsFilter()
				.create()
				.firstOnly(I_M_HU_PI_Version.class);
	}

	@Override
	public Iterator<I_M_HU> retrieveTopLevelHUsForLocator(@NonNull final LocatorId locatorId)
	{
		return queryBL.createQueryBuilder(I_M_HU.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_HU.COLUMNNAME_M_Locator_ID, locatorId)
				.addEqualsFilter(I_M_HU.COLUMN_M_HU_Item_Parent_ID, null) // top level HU
				.orderBy(I_M_HU.COLUMN_M_HU_ID)
				.create()
				.iterate(I_M_HU.class);
	}

	@Override
	public List<I_M_HU> retrieveChildHUsForItem(final I_M_HU_Item parentItem)
	{
		final IQueryBuilder<I_M_HU> queryBuilder = queryBL.createQueryBuilder(I_M_HU.class, parentItem);

		return queryBuilder
				.addEqualsFilter(I_M_HU.COLUMNNAME_M_HU_Item_Parent_ID, parentItem.getM_HU_Item_ID())
				.create()
				.list();
	}

	@Override
	public List<I_M_HU_PI_Item> retrieveParentPIItemsForParentPI(
			@NonNull final I_M_HU_PI huPI,
			@Nullable final HuUnitType huUnitType,
			@Nullable final BPartnerId bpartnerId)
	{
		return retrieveParentPIItemsForParentPI(huPI, huUnitType, bpartnerId, null);
	}

	@Override
	public List<I_M_HU_PI_Item> retrieveParentPIItemsForParentPI(
			@NonNull final I_M_HU_PI huPI,
			@Nullable final HuUnitType huUnitType,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId)
	{
		final Properties ctx = InterfaceWrapperHelper.getCtx(huPI);
		final String trxName = InterfaceWrapperHelper.getTrxName(huPI);
		final HuPackingInstructionsId packingInstructionsId = HuPackingInstructionsId.ofRepoId(huPI.getM_HU_PI_ID());

		return retrieveParentPIItemsForParentPI(ctx, packingInstructionsId, huUnitType, bpartnerId, productId, trxName);
	}

	@Override
	public List<I_M_HU_PI_Item> retrieveParentPIItemsForParentPI(
			@NonNull final HuPackingInstructionsId packingInstructionsId,
			@Nullable final HuUnitType huUnitType,
			@Nullable final BPartnerId bpartnerId)
	{
		return retrieveParentPIItemsForParentPI(packingInstructionsId, huUnitType, bpartnerId, null);
	}

	@Override
	public List<I_M_HU_PI_Item> retrieveParentPIItemsForParentPI(
			@NonNull final HuPackingInstructionsId packingInstructionsId,
			@Nullable final HuUnitType huUnitType,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId)
	{
		return retrieveParentPIItemsForParentPI(Env.getCtx(), packingInstructionsId, huUnitType, bpartnerId, productId, ITrx.TRXNAME_None);
	}

	List<I_M_HU_PI_Item> retrieveParentPIItemsForParentPI(
			@CacheCtx final Properties ctx,
			@NonNull final HuPackingInstructionsId packingInstructionsId,
			@Nullable final HuUnitType huUnitType,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId,
			@CacheTrx final String trxName)
	{
		final IQueryBuilder<I_M_HU_PI_Item> piItemsQueryBuilder = queryBL.createQueryBuilder(I_M_HU_PI_Item.class, ctx, trxName)
				.addOnlyActiveRecordsFilter();

		//
		// Fetch only those PI Items which have our given huPI included
		// 08254: if Template-PI, don't add included HU filter
		if (!packingInstructionsId.isTemplate())
		{
			piItemsQueryBuilder.addEqualsFilter(I_M_HU_PI_Item.COLUMN_Included_HU_PI_ID, packingInstructionsId);
		}

		//
		// Fetch only those PI Items which have set our BPartner or who don't have set a BPartner at all
		// ... and put first those with specific partner
		piItemsQueryBuilder.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, null, bpartnerId);

		//
		// Fetch only those PI Items which have set our product or who don't have set a product at all.
		// Without a product, only the product-less items are eligible.
		addProductFilter(piItemsQueryBuilder, productId);

		piItemsQueryBuilder.orderBy()
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_M_Product_ID, Direction.Descending, Nulls.Last) // lines with product set, first
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, Direction.Descending, Nulls.Last) // lines with BPartner set, first
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Item_ID, Direction.Ascending, Nulls.Last) // just to have a predictable order
		;

		//
		// Retrieve matching parent PI Items
		final List<I_M_HU_PI_Item> parentItems = piItemsQueryBuilder
				.create()
				.list(I_M_HU_PI_Item.class);

		final List<I_M_HU_PI_Item> parentPIItems = new ArrayList<>();
		final Set<ArrayKey> seen = new HashSet<>();
		for (final I_M_HU_PI_Item parentItem : parentItems)
		{
			// Make sure we are not evaluating again this PI version
			final int parentVersionId = parentItem.getM_HU_PI_Version_ID();
			if (!seen.add(Util.mkKey(I_M_HU_PI_Version.Table_Name, parentVersionId)))
			{
				// already evaluated
				continue;
			}

			// Make sure the PI version is Active and it's the current one
			final I_M_HU_PI_Version parentVersion = parentItem.getM_HU_PI_Version();
			if (!parentVersion.isActive())
			{
				continue;
			}
			if (!parentVersion.isCurrent())
			{
				continue;
			}

			//
			// Make sure the HU UnitType is matching
			if (huUnitType != null && !huUnitType.getCode().equals(parentVersion.getHU_UnitType()))
			{
				// required unit type not matched
				continue;
			}

			//
			// If we are reaching this point, our Parent PI Item is eligible, so we are collecting it
			parentPIItems.add(parentItem);
		}

		return parentPIItems;
	}

	/**
	 * Note: a parent built from a product-specific PI item keeps that item for any further child of the given PI (also if it holds aggregated TUs),
	 * whatever the child's product is (different products on the same parent are allowed).
	 */
	@Override
	public I_M_HU_PI_Item retrieveParentPIItemForChildHUOrNull(final I_M_HU parentHU, final I_M_HU_PI piOfChildHU, final IContextAware ctx)
	{
		// a parent that was built from a product-specific PI item keeps that item for the child PI
		// (the query below has no product context, so it would never return it)
		// (an LU holding aggregated TUs has them under an aggregate item; that item also carries the PI item)
		for (final I_M_HU_Item existingItem : retrieveItems(parentHU))
		{
			if (!HUItemType.HandlingUnit.getCode().equals(existingItem.getItemType())
					&& !HUItemType.HUAggregate.getCode().equals(existingItem.getItemType()))
			{
				continue;
			}

			final I_M_HU_PI_Item existingPIItem = existingItem.getM_HU_PI_Item();
			if (existingPIItem != null
					&& existingPIItem.isActive()
					&& existingPIItem.getM_Product_ID() > 0
					&& existingPIItem.getIncluded_HU_PI_ID() == piOfChildHU.getM_HU_PI_ID())
			{
				return existingPIItem;
			}
		}

		final IQueryBuilder<I_M_HU_PI_Item> queryBuilder = createParentPIItemsForChildHUQuery(parentHU, piOfChildHU, ctx);

		// no product in context: product-specific items are not eligible
		addProductFilter(queryBuilder, null);

		return orderParentPIItemsForChildHU(queryBuilder)
				.create()
				.first();
	}

	@Override
	@Nullable
	public I_M_HU_PI_Item retrieveProductSpecificParentPIItemForChildHUOrNull(
			final I_M_HU parentHU,
			final I_M_HU_PI piOfChildHU,
			@Nullable final ProductId childProductId,
			final IContextAware ctx)
	{
		final List<I_M_HU_PI_Item> productSpecificItems = orderParentPIItemsForChildHU(
				createParentPIItemsForChildHUQuery(parentHU, piOfChildHU, ctx)
						.addNotNull(I_M_HU_PI_Item.COLUMNNAME_M_Product_ID))
				.create()
				.list();

		return productSpecificItems.stream()
				.filter(productSpecificItem -> ProductId.equals(ProductId.ofRepoIdOrNull(productSpecificItem.getM_Product_ID()), childProductId))
				.findFirst()
				.orElseGet(() -> productSpecificItems.isEmpty() ? null : productSpecificItems.get(0));
	}

	private IQueryBuilder<I_M_HU_PI_Item> createParentPIItemsForChildHUQuery(final I_M_HU parentHU, final I_M_HU_PI piOfChildHU, final IContextAware ctx)
	{
		return queryBL.createQueryBuilder(I_M_HU_PI_Item.class, ctx)
				.addOnlyActiveRecordsFilter()

				// it's an PI-item of the the parent's PI
				.addEqualsFilter(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Version_ID, parentHU.getM_HU_PI_Version_ID())

				// it includes the childs's HU PI as one of its "child" PI
				.addEqualsFilter(I_M_HU_PI_Item.COLUMNNAME_Included_HU_PI_ID, piOfChildHU.getM_HU_PI_ID())

				// it either has no C_BPartner_ID or a matching one
				.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, null, parentHU.getC_BPartner_ID());
	}

	private static IQueryBuilder<I_M_HU_PI_Item> orderParentPIItemsForChildHU(final IQueryBuilder<I_M_HU_PI_Item> queryBuilder)
	{
		return queryBuilder
				.orderBy()
				// NULLS FIRST is what orderByDescending(C_BPartner_ID) always did, so the order is unchanged
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, Direction.Descending, Nulls.First)
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Item_ID)
				.endOrderBy();
	}

	@Override
	public ImmutableSet<HuPackingInstructionsIdAndCaption> retrieveParentLUPIs(
			@NonNull final Set<HuPackingInstructionsItemId> piItemIds,
			@Nullable final BPartnerId bpartnerId)
	{
		return retrieveParentLUPIs(piItemIds, bpartnerId, false, null);
	}

	@Override
	public ImmutableSet<HuPackingInstructionsIdAndCaption> retrieveParentLUPIsForProduct(
			@NonNull final Set<HuPackingInstructionsItemId> piItemIds,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId)
	{
		return retrieveParentLUPIs(piItemIds, bpartnerId, true, productId);
	}

	@Override
	public ImmutableSet<HuPackingInstructionsIdAndCaption> retrieveParentLUPIsForProducts(
			@NonNull final Collection<ParentLUPIsQuery> queries,
			@Nullable final BPartnerId bpartnerId)
	{
		final ImmutableSet<ParentLUPIsQuery> distinctQueries = ImmutableSet.copyOf(queries);
		if (distinctQueries.isEmpty())
		{
			return ImmutableSet.of();
		}
		else if (distinctQueries.size() == 1)
		{
			final ParentLUPIsQuery query = distinctQueries.iterator().next();
			return retrieveParentLUPIsForProduct(query.getPiItemIds(), bpartnerId, query.getProductId());
		}

		final ImmutableSet<HuPackingInstructionsItemId> allPIItemIds = distinctQueries.stream()
				.flatMap(query -> query.getPiItemIds().stream())
				.collect(ImmutableSet.toImmutableSet());

		// One walk without product filter. If it passes no product-specific item, every product filter is a no-op, so its result is the union.
		final AtomicBoolean productSpecificItemFound = new AtomicBoolean(false);
		final ImmutableSet<HuPackingInstructionsIdAndCaption> luPIsOfAnyProduct = retrieveParentLUPIs(allPIItemIds, bpartnerId, false, null, productSpecificItemFound);
		if (!productSpecificItemFound.get())
		{
			return luPIsOfAnyProduct;
		}

		return distinctQueries.stream()
				.flatMap(query -> retrieveParentLUPIsForProduct(query.getPiItemIds(), bpartnerId, query.getProductId()).stream())
				.collect(ImmutableSet.toImmutableSet());
	}

	private ImmutableSet<HuPackingInstructionsIdAndCaption> retrieveParentLUPIs(
			@NonNull final Set<HuPackingInstructionsItemId> piItemIds,
			@Nullable final BPartnerId bpartnerId,
			final boolean isFilterByProduct,
			@Nullable final ProductId productId)
	{
		return retrieveParentLUPIs(piItemIds, bpartnerId, isFilterByProduct, productId, null);
	}

	/**
	 * @param isFilterByProduct        if {@code true}, every level only follows items without product and items for {@code productId} (see {@link #addProductFilter(IQueryBuilder, ProductId)})
	 * @param productSpecificItemFound if not {@code null}, set to {@code true} when a followed parent item is product-specific (one extra query per level)
	 */
	private ImmutableSet<HuPackingInstructionsIdAndCaption> retrieveParentLUPIs(
			@NonNull final Set<HuPackingInstructionsItemId> piItemIds,
			@Nullable final BPartnerId bpartnerId,
			final boolean isFilterByProduct,
			@Nullable final ProductId productId,
			@Nullable final AtomicBoolean productSpecificItemFound)
	{
		if (piItemIds.isEmpty())
		{
			return ImmutableSet.of();
		}

		final HashSet<HuPackingInstructionsVersionId> luPIVersionIds = new HashSet<>();

		//
		// Iterate PIs, level by level, up to the top and collect LU PI Versions
		Set<HuPackingInstructionsId> piIdsToCheck = retrievePIIdsByPIItemIds(piItemIds);
		while (!piIdsToCheck.isEmpty())
		{
			final HashSet<HuPackingInstructionsVersionId> parentPIVersionIdsToCheck = new HashSet<>();

			final IQueryBuilder<I_M_HU_PI_Item> parentItemsQueryBuilder = queryBL.createQueryBuilder(I_M_HU_PI_Item.class)
					.addOnlyActiveRecordsFilter()
					.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_Included_HU_PI_ID, piIdsToCheck)
					.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, null, bpartnerId);
			if (isFilterByProduct)
			{
				addProductFilter(parentItemsQueryBuilder, productId);
			}
			if (productSpecificItemFound != null
					&& !productSpecificItemFound.get()
					&& parentItemsQueryBuilder.copy().addNotNull(I_M_HU_PI_Item.COLUMNNAME_M_Product_ID).create().anyMatch())
			{
				productSpecificItemFound.set(true);
			}

			parentItemsQueryBuilder
					.andCollect(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Version_ID, I_M_HU_PI_Version.class)
					.addOnlyActiveRecordsFilter()
					.create()
					.stream()
					.forEach(piVersion -> {
						final HuPackingInstructionsVersionId piVersionId = HuPackingInstructionsVersionId.ofRepoId(piVersion.getM_HU_PI_Version_ID());

						if (X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit.equals(piVersion.getHU_UnitType()))
						{
							luPIVersionIds.add(piVersionId);
						}
						else
						{
							parentPIVersionIdsToCheck.add(piVersionId);
						}
					});

			if (!parentPIVersionIdsToCheck.isEmpty())
			{
				piIdsToCheck = queryBL.createQueryBuilder(I_M_HU_PI_Version.class)
						.addOnlyActiveRecordsFilter()
						.addInArrayFilter(I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_Version_ID, parentPIVersionIdsToCheck)
						.create()
						.idsAsSet(HuPackingInstructionsId::ofRepoId);
			}
			else
			{
				piIdsToCheck = ImmutableSet.of();
			}
		}

		if (luPIVersionIds.isEmpty())
		{
			return ImmutableSet.of();
		}

		//
		// Get all identified LU PIs and their caption
		return queryBL.createQueryBuilder(I_M_HU_PI_Version.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_HU_PI_Version.COLUMN_M_HU_PI_Version_ID, luPIVersionIds)
				.addEqualsFilter(I_M_HU_PI_Version.COLUMN_HU_UnitType, X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit)
				.andCollect(I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_ID, I_M_HU_PI.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.stream()
				.map(HandlingUnitsDAO::extractHuPackingInstructionsIdAndCaption)
				.collect(ImmutableSet.toImmutableSet());
	}

	@NonNull
	@Override
	public ImmutableSet<HuPackingInstructionsIdAndCaption> retrievePIInfo(@NonNull final Collection<HuPackingInstructionsItemId> piItemIds)
	{
		return retrievePIIdsByPIItemIds(piItemIds)
				.stream()
				.map(this::getPackingInstructionById)
				.map(huPi -> HuPackingInstructionsIdAndCaption.of(
						HuPackingInstructionsId.ofRepoId(huPi.getM_HU_PI_ID()),
						huPi.getName()))
				.collect(ImmutableSet.toImmutableSet());
	}

	private Set<HuPackingInstructionsId> retrievePIIdsByPIItemIds(final Collection<HuPackingInstructionsItemId> piItemIds)
	{
		if (piItemIds.isEmpty())
		{
			return ImmutableSet.of();
		}

		return queryBL.createQueryBuilder(I_M_HU_PI_Item.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_HU_PI_Item.COLUMN_M_HU_PI_Item_ID, piItemIds)
				.andCollect(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Version_ID, I_M_HU_PI_Version.class)
				.addOnlyActiveRecordsFilter()
				.andCollect(I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_ID, I_M_HU_PI.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.idsAsSet(HuPackingInstructionsId::ofRepoId);

	}

	private static HuPackingInstructionsIdAndCaption extractHuPackingInstructionsIdAndCaption(final I_M_HU_PI huPI)
	{
		return HuPackingInstructionsIdAndCaption.of(
				HuPackingInstructionsId.ofRepoId(huPI.getM_HU_PI_ID()),
				huPI.getName());
	}

	@NonNull
	@Override
	public I_M_HU_PI getIncludedPI(@NonNull final I_M_HU_PI_Item piItem)
	{
		final HuPackingInstructionsId includedPIId = HuPackingInstructionsId.ofRepoId(piItem.getIncluded_HU_PI_ID());
		return getPackingInstructionById(includedPIId);
	}

	@Override
	public void save(@NonNull final I_M_HU_PI huPi)
	{
		InterfaceWrapperHelper.save(huPi);
	}

	@Override
	public void save(@NonNull final I_M_HU_PI_Item piItem)
	{
		InterfaceWrapperHelper.save(piItem);
	}

	@Override
	public void save(@NonNull final I_M_HU hu)
	{
		InterfaceWrapperHelper.save(hu);
	}

	@Override
	public I_M_HU_PackingMaterial retrievePackingMaterial(final I_M_HU_PI_Version piVersion,
														  @Nullable final BPartnerId bpartnerId)
	{
		I_M_HU_PI_Item itemPM = null;
		for (final I_M_HU_PI_Item item : retrievePIItems(piVersion, bpartnerId))
		{
			final String itemType = item.getItemType();
			if (X_M_HU_PI_Item.ITEMTYPE_PackingMaterial.equals(itemType))
			{
				Check.assumeNull(itemPM,
						"There shall be only one packing material line for {} but we found: {}, {}",
						piVersion, itemPM, item);
				itemPM = item;
			}
		}

		// No Packing Material Line
		if (itemPM == null)
		{
			return null;
		}

		return itemPM.getM_HU_PackingMaterial();
	}

	@Override
	public I_M_HU_PackingMaterial retrievePackingMaterialByPIVersionID(@NonNull final HuPackingInstructionsVersionId versionId, @Nullable final BPartnerId bpartnerId)
	{
		final I_M_HU_PI_Version version = retrievePIVersionById(versionId);
		return retrievePackingMaterial(version, bpartnerId);
	}

	@Override
	public List<I_M_HU> retrieveVirtualHUs(final I_M_HU_Item itemMaterial)
	{
		return retrieveIncludedHUs(itemMaterial);
	}

	@Override
	public IHUQueryBuilder createHUQueryBuilder()
	{
		return new HUQueryBuilder(getHUReservationRepository(),
				getAgeAttributeService(),
				getDDOrderMoveScheduleRepository());
	}

	@Override
	public int countActiveHUsByProductId(@NonNull final ProductId productId)
	{
		return createHUQueryBuilder()
				.addOnlyWithProductId(productId)
				.setOnlyTopLevelHUs(false) // LUs and their included TUs/VHUs all count
				.setAllowEmptyStorage()
				.createQuery()
				.count();
	}

	private HUReservationRepository getHUReservationRepository()
	{
		if (Adempiere.isUnitTestMode())
		{
			// avoid having to annotate each test that uses HUQueryBuilder with "@RunWith(SpringRunner.class) @SpringBootTest.."
			return new HUReservationRepository();
		}
		return SpringContextHolder.instance.getBean(HUReservationRepository.class);
	}

	private AgeAttributesService getAgeAttributeService()
	{
		if (Adempiere.isUnitTestMode())
		{
			// avoid having to annotate each test that uses HUQueryBuilder with "@RunWith(SpringRunner.class) @SpringBootTest.."
			return new AgeAttributesService();
		}
		return SpringContextHolder.instance.getBean(AgeAttributesService.class);
	}

	private DDOrderMoveScheduleRepository getDDOrderMoveScheduleRepository()
	{
		if (Adempiere.isUnitTestMode())
		{
			// avoid having to annotate each test that uses HUQueryBuilder with "@RunWith(SpringRunner.class) @SpringBootTest.."
			return new DDOrderMoveScheduleRepository();
		}
		return SpringContextHolder.instance.getBean(DDOrderMoveScheduleRepository.class);
	}

	@Override
	@Nullable
	public I_M_HU_PI_Item retrieveDefaultParentPIItem(
			@NonNull final I_M_HU_PI huPI,
			@Nullable final String huUnitType,
			@Nullable final BPartnerId bpartnerId)
	{
		return retrieveDefaultParentPIItem(huPI, huUnitType, bpartnerId, null);
	}

	@Override
	@Nullable
	public I_M_HU_PI_Item retrieveDefaultParentPIItem(
			@NonNull final I_M_HU_PI huPI,
			@Nullable final String huUnitType,
			@Nullable final BPartnerId bpartnerId,
			@Nullable final ProductId productId)
	{
		//
		// Fetch all eligible parent PI Items
		final List<I_M_HU_PI_Item> parentPIItems = retrieveParentPIItemsForParentPI(huPI, HuUnitType.ofNullableCode(huUnitType), bpartnerId, productId);

		//
		// Case: no parent PI items found
		// => return null
		if (parentPIItems.isEmpty())
		{
			return null;
		}
		//
		// Case: only one matching PI item found
		// => perfect, return it
		else if (parentPIItems.size() == 1)
		{
			return parentPIItems.get(0);
		}
		//
		// Case: more than one Parent PI Items found
		// => pick the one which is about the default HU PI
		// NOTE: if we get to this case, we assume we are searching for the parent LU PI
		else
		{
			// Get those PI Items which are about Default LUs
			final List<I_M_HU_PI_Item> defaultLUPIItems = parentPIItems
					.stream()
					.sorted(Comparator.<I_M_HU_PI_Item, Integer>comparing(item -> item.getM_Product_ID() > 0 ? 0 : 1) // product-specific items first
							.thenComparing(item -> isDefaultLU(item) ? 0 : 1) // defaults first
							.thenComparing(item -> item.getQty().signum() > 0 ? 0 : 1) // those who have a finite Qty TUs/LU first
							.thenComparing(I_M_HU_PI_Item::getM_HU_PI_Item_ID)) // by ID just to have a deterministic order
					.collect(Collectors.toList());

			return defaultLUPIItems.get(0);
		}
	}

	@NonNull
	public Optional<HuPackingInstructionsItemId> retrieveDefaultParentPIItemId(
			@NonNull final I_M_HU_PI huPI,
			@Nullable final String huUnitType,
			@Nullable final BPartnerId bpartnerId)
	{
		final I_M_HU_PI_Item parentPIItem = retrieveDefaultParentPIItem(huPI, huUnitType, bpartnerId);

		return Optional.ofNullable(parentPIItem)
				.map(I_M_HU_PI_Item::getM_HU_PI_Item_ID)
				.map(HuPackingInstructionsItemId::ofRepoId);
	}

	private boolean isDefaultLU(final I_M_HU_PI_Item parentPIItem)
	{
		return parentPIItem.getM_HU_PI_Version().getM_HU_PI().isDefaultLU();
	}

	@Override
	@Cached(cacheName = I_M_HU_PI.Table_Name + "#by#AD_Org_ID#IsDefaultLU")
	public I_M_HU_PI retrieveDefaultLUOrNull(@CacheCtx final Properties ctx, final int adOrgId)
	{
		return queryBL.createQueryBuilder(I_M_HU_PI.class, ctx, ITrx.TRXNAME_None)
				.addOnlyActiveRecordsFilter()
				.addOnlyContextClientOrSystem()
				.addEqualsFilter(I_M_HU_PI.COLUMN_IsDefaultLU, true)
				.addInArrayOrAllFilter(I_M_HU_PI.COLUMNNAME_AD_Org_ID, Env.CTXVALUE_AD_Org_ID_System, adOrgId)
				.orderBy()
				.addColumn(I_M_HU_PI.COLUMNNAME_AD_Client_ID, Direction.Descending, Nulls.Last)
				.addColumn(I_M_HU_PI.COLUMNNAME_AD_Org_ID, Direction.Descending, Nulls.Last)
				.endOrderBy()
				.create()
				.firstOnly(I_M_HU_PI.class);

	}

	private Set<WarehouseId> retrieveWarehouseIdsForHUs(final List<I_M_HU> hus)
	{
		final Set<Integer> locatorRepoIds = hus.stream()
				.map(I_M_HU::getM_Locator_ID)
				.filter(locatorRepoId -> locatorRepoId > 0)
				.collect(ImmutableSet.toImmutableSet());

		return Services.get(IWarehouseDAO.class).getWarehouseIdsForLocatorRepoIds(locatorRepoIds);
	}

	@Override
	public List<org.compiere.model.I_M_Warehouse> retrieveWarehousesWhichContainNoneOf(final List<I_M_HU> hus)
	{
		if (hus.isEmpty())
		{
			// should never happen
			return Collections.emptyList();
		}

		// used for deciding the org and context
		final I_M_HU firstHU = hus.get(0);

		final OrgId orgId = OrgId.ofRepoId(firstHU.getAD_Org_ID());

		final Set<WarehouseId> huWarehouseIds = retrieveWarehouseIdsForHUs(hus);

		return Services.get(IWarehouseDAO.class).getByOrgId(orgId)
				.stream()
				.filter(warehouse -> !huWarehouseIds.contains(WarehouseId.ofRepoId(warehouse.getM_Warehouse_ID())))
				.collect(ImmutableList.toImmutableList());
	}

	@Override
	public Set<LocatorId> getLocatorIds(final List<I_M_HU> hus)
	{
		final Set<Integer> locatorRepoIds = hus.stream()
				.map(I_M_HU::getM_Locator_ID)
				.filter(locatorRepoId -> locatorRepoId > 0)
				.collect(ImmutableSet.toImmutableSet());

		final IWarehouseDAO warehouseDAO = Services.get(IWarehouseDAO.class);
		return warehouseDAO.getLocatorIdsByRepoIds(locatorRepoIds);
	}

	@Override
	public List<I_M_HU> retrieveByIds(@NonNull final Collection<HuId> huIds)
	{
		if (huIds.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL
				.createQueryBuilder(I_M_HU.class)
				.addInArrayFilter(I_M_HU.COLUMN_M_HU_ID, huIds)
				.create()
				.listImmutable(I_M_HU.class);
	}

	@Override
	public void setReservedByHUIds(@NonNull final Set<HuId> huIds, final boolean reserved)
	{
		if (huIds.isEmpty())
		{
			return;
		}

		for (final I_M_HU hu : getByIds(huIds))
		{
			hu.setIsReserved(reserved);
			saveHU(hu);
		}
	}

	@Override
	public Optional<HuId> getFirstHuIdByExternalLotNo(final String externalLotNo)
	{
		return createHUQueryBuilder()
				.setHUStatus(X_M_HU.HUSTATUS_Active)
				.setOnlyTopLevelHUs()
				.addOnlyWithAttribute(AttributeConstants.HU_ExternalLotNumber, externalLotNo)
				.createQuery()
				.firstIdOnlyOptional(HuId::ofRepoIdOrNull);
	}

	@NonNull
	@Override
	public ImmutableSet<HuId> retrieveHuIdAndDownstream(@NonNull final HuId huId)
	{
		final ImmutableSet.Builder<HuId> huIdAndDownstream = ImmutableSet.builder();
		new HUIterator()
				.setEnableStorageIteration(false)
				.setListener(new HUIteratorListenerAdapter()
				{
					@Override
					public Result beforeHU(final IMutable<I_M_HU> hu)
					{
						huIdAndDownstream.add(HuId.ofRepoId(hu.getValue().getM_HU_ID()));
						return Result.CONTINUE;
					}
				})
				.iterate(getById(huId));

		return huIdAndDownstream.build();
	}

	@Override
	public <T> Stream<T> streamByQuery(@NonNull final IQueryBuilder<I_M_HU> queryBuilder, @NonNull final Function<I_M_HU, T> mapper)
	{
		return queryBuilder
				.create()
				.iterateAndStream()
				.map(mapper);
	}

	@Override
	public void createTUPackingInstructions(final CreateTUPackingInstructionsRequest request)
	{
		CreateTUPackingInstructionsCommand.builder()
				.handlingUnitsDAO(this)
				.request(request)
				.build()
				.execute();
	}

	@Override
	public Optional<I_M_HU_PI_Item> getTUPIItemForLUPIAndItemProduct(final BPartnerId bpartnerId, final @NonNull HuPackingInstructionsId luPIId, final @NonNull HUPIItemProductId piItemProductId)
	{
		return getTUPIItemForLUPIAndItemProduct(bpartnerId, luPIId, piItemProductId, null);
	}

	@Override
	public Optional<I_M_HU_PI_Item> getTUPIItemForLUPIAndItemProduct(final BPartnerId bpartnerId, final @NonNull HuPackingInstructionsId luPIId, final @NonNull HUPIItemProductId piItemProductId, @Nullable final ProductId productId)
	{
		final I_M_HU_PI_Version luPIVersion = retrievePICurrentVersionOrNull(luPIId);
		if (luPIVersion == null || !luPIVersion.isActive() || !luPIVersion.isCurrent() || !X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit.equals(luPIVersion.getHU_UnitType()))
		{
			return Optional.empty();
		}

		final IQueryBuilder<I_M_HU_PI_Item> luItemsQueryBuilder = queryBL.createQueryBuilder(I_M_HU_PI_Item_Product.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_HU_PI_Item_Product.COLUMNNAME_M_HU_PI_Item_Product_ID, piItemProductId)
				.andCollect(I_M_HU_PI_Item_Product.COLUMNNAME_M_HU_PI_Item_ID, I_M_HU_PI_Item.class)
				.addEqualsFilter(I_M_HU_PI_Item.COLUMNNAME_ItemType, X_M_HU_PI_Item.ITEMTYPE_Material)
				.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, bpartnerId, null)
				.addOnlyActiveRecordsFilter()
				.andCollect(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Version_ID, I_M_HU_PI_Version.class)
				.addEqualsFilter(I_M_HU_PI_Version.COLUMNNAME_HU_UnitType, X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit)
				.addEqualsFilter(I_M_HU_PI_Version.COLUMNNAME_IsCurrent, true)
				.addOnlyActiveRecordsFilter()
				.andCollect(I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_ID, I_M_HU_PI.class)
				.andCollectChildren(I_M_HU_PI_Item.COLUMNNAME_Included_HU_PI_ID, I_M_HU_PI_Item.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_HU_PI_Item.COLUMNNAME_ItemType, X_M_HU_PI_Item.ITEMTYPE_HandlingUnit)
				.addEqualsFilter(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Version_ID, luPIVersion.getM_HU_PI_Version_ID())
				.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, bpartnerId, null) // the LU item, too, has to be for our partner or for none
				;

		addProductFilter(luItemsQueryBuilder, productId);

		// same filter and order as retrieveParentPIItemsForParentPI, so this method and retrieveDefaultParentPIItem pick the same item of an LU PI
		return luItemsQueryBuilder
				.orderBy()
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_M_Product_ID, Direction.Descending, Nulls.Last) // lines with product set, first
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_C_BPartner_ID, Direction.Descending, Nulls.Last) // lines with BPartner set, first
				.addColumn(I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Item_ID, Direction.Ascending, Nulls.Last) // just to have a predictable order
				.endOrderBy()
				.create()
				.firstOptional(I_M_HU_PI_Item.class);
	}

	/**
	 * Keeps only the items without product and, if {@code productId} is set, the items of that product.
	 */
	private static void addProductFilter(@NonNull final IQueryBuilder<I_M_HU_PI_Item> queryBuilder, @Nullable final ProductId productId)
	{
		if (productId != null)
		{
			queryBuilder.addInArrayFilter(I_M_HU_PI_Item.COLUMNNAME_M_Product_ID, null, productId);
		}
		else
		{
			queryBuilder.addEqualsFilter(I_M_HU_PI_Item.COLUMNNAME_M_Product_ID, null);
		}
	}
}
