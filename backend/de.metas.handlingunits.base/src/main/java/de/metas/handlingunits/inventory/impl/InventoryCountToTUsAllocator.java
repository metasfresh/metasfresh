/*
 * #%L
 * de.metas.handlingunits.base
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

package de.metas.handlingunits.inventory.impl;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.common.util.CoalesceUtil;
import de.metas.handlingunits.HUPIItemProduct;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.IHUPIItemProductDAO;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.IAllocationDestination;
import de.metas.handlingunits.allocation.IAllocationSource;
import de.metas.handlingunits.allocation.impl.AllocationUtils;
import de.metas.handlingunits.allocation.impl.GenericAllocationSourceDestination;
import de.metas.handlingunits.allocation.impl.HUListAllocationSourceDestination;
import de.metas.handlingunits.allocation.impl.HULoader;
import de.metas.handlingunits.allocation.spi.impl.AggregateHUTrxListener;
import de.metas.handlingunits.allocation.strategy.AllocationStrategyType;
import de.metas.handlingunits.allocation.transfer.impl.LUTUProducerDestination;
import de.metas.handlingunits.attribute.HUAttributeConstants;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.strategy.impl.CopyHUAttributeTransferStrategy;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.inventory.InventoryLineHU;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_PI_Version;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.X_M_HU_PI_Item;
import de.metas.handlingunits.storage.IHUStorage;
import de.metas.handlingunits.storage.impl.PlainProductStorage;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.mm.attributes.AttributeCode;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.mm.attributes.spi.impl.WeightTareAttributeValueCallout;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Attribute;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Books the counted difference of a pallet such that the quantity per TU is the capacity stored in the packing instruction, and the number of TUs changes.
 * Afterwards the pallet has only full TUs, plus at most one TU with the rest. That is no matter if the TUs are aggregated ("group") or separate HUs.
 * <p>
 * If less than one full TU of a group is left, then the group stays, with one TU. So the labels and the HU trace of the group's TUs remain valid.
 * <p>
 * No empties movements are created, because a count tells nothing about where the boxes went.
 * <p>
 * TUs which differ in packing instruction, lot or best-before date are never mixed. So the rule holds for each such {@link Kind} of TUs.
 * <p>
 * It is not applied, and nothing is booked, if one of the following is true (see {@link #allocateIfApplicable()}):
 * <ul>
 * <li>the counted HU is not a pallet, or it is counted to zero
 * <li>the product is stocked in a weight UOM
 * <li>there is product directly on the pallet, i.e. not in a TU, or a TU also contains other products
 * <li>for some TUs there is no quantity per TU, or the pallet's packing instruction doesn't allow to add such TUs
 * </ul>
 */
class InventoryCountToTUsAllocator
{
	/**
	 * Attributes which identify one particular HU
	 */
	private static final ImmutableSet<AttributeCode> IDENTIFYING_ATTRIBUTES = ImmutableSet.of(
			AttributeConstants.ATTR_SSCC18_Value,
			AttributeConstants.ATTR_SerialNo,
			AttributeConstants.ATTR_GRAI);

	private static final ImmutableSet<AttributeCode> ATTRIBUTES_NOT_COPIED_TO_NEW_TUS = ImmutableSet.<AttributeCode>builder()
			.addAll(IDENTIFYING_ATTRIBUTES)
			.addAll(Weightables.WEIGHT_ATTRIBUTES)
			.add(AttributeConstants.ATTR_ExternalBarcode)
			.add(HUAttributeConstants.ATTR_QRCode)
			.build();

	private static final Comparator<TUs> BY_HU_ID = Comparator.comparing(TUs::getHuId);
	private static final Comparator<TUs> LEAST_QTY_FIRST = Comparator.comparing(TUs::getQty).thenComparing(BY_HU_ID);
	private static final Comparator<TUs> MOST_QTY_FIRST = Comparator.comparing(TUs::getQty).reversed().thenComparing(BY_HU_ID);
	private static final Comparator<TUs> GROUPS_FIRST = Comparator.comparing(TUs::isGroup).reversed();
	private static final Comparator<TUs> FEWEST_TUS_FIRST = Comparator.comparing(TUs::getQtyTUs).thenComparing(BY_HU_ID);
	private static final Comparator<TUs> MOST_TUS_FIRST = Comparator.comparing(TUs::getQtyTUs).reversed().thenComparing(BY_HU_ID);

	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	@NonNull private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	@NonNull private final IHUPIItemProductDAO huPIItemProductDAO = Services.get(IHUPIItemProductDAO.class);
	@NonNull private final IProductBL productBL = Services.get(IProductBL.class);
	@NonNull private final IUOMConversionBL uomConversionBL = Services.get(IUOMConversionBL.class);

	@NonNull private final IHUContext huContext;
	@NonNull private final InventoryLineHU inventoryLineHU;
	@NonNull private final I_M_InventoryLine inventoryLineRecord;
	@NonNull private final ProductId productId;
	@NonNull private final I_C_UOM stockUOM;
	@NonNull private final ZonedDateTime date;
	@NonNull private final ImmutableSet<AttributeCode> attributesNotTransferredWithInventory;

	/**
	 * All HUs which were found on the pallet until now, to recognize the ones created by a booking
	 */
	@NonNull private final Set<HuId> knownHuIds = new HashSet<>();

	/**
	 * @param huContext used for all bookings. If the weights shall not be transferred between the HUs and the inventory line, then {@link IHUContext#PROPERTY_AttributesNotTransferred} has to be already set.
	 * @param date      date on which the packing instruction's capacity has to be valid
	 */
	@Builder
	private InventoryCountToTUsAllocator(
			@NonNull final IHUContext huContext,
			@NonNull final InventoryLineHU inventoryLineHU,
			@NonNull final I_M_InventoryLine inventoryLineRecord,
			@NonNull final ProductId productId,
			@NonNull final ZonedDateTime date)
	{
		this.huContext = huContext;
		this.inventoryLineHU = inventoryLineHU;
		this.inventoryLineRecord = inventoryLineRecord;
		this.productId = productId;
		this.stockUOM = productBL.getStockUOM(productId);
		this.date = date;

		final Set<AttributeCode> attributesNotTransferred = huContext.getProperty(IHUContext.PROPERTY_AttributesNotTransferred);
		this.attributesNotTransferredWithInventory = ImmutableSet.<AttributeCode>builder()
				.addAll(CoalesceUtil.coalesceNotNull(attributesNotTransferred, ImmutableSet.of()))
				.addAll(IDENTIFYING_ATTRIBUTES)
				.build();
	}

	/**
	 * @return true if the difference was booked; false if the rule doesn't apply. In that case nothing was changed, and the caller has to book the difference.
	 */
	public boolean allocateIfApplicable()
	{
		final HuId palletId = inventoryLineHU.getHuId();
		if (palletId == null
				|| inventoryLineHU.getQtyCount().signum() <= 0
				|| Quantity.zero(stockUOM).isWeightable())
		{
			return false;
		}

		final I_M_HU pallet = handlingUnitsBL.getById(palletId);
		if (!handlingUnitsBL.isLoadingUnit(pallet))
		{
			return false;
		}

		final Quantity qtyDiff = uomConversionBL.convertToProductUOM(inventoryLineHU.getQtyCountMinusBooked(), productId).withoutSource();
		final Quantity qtyStored = getQty(pallet);
		if (qtyDiff.signum() == 0 || qtyStored.add(qtyDiff).signum() <= 0)
		{
			return false;
		}

		final ImmutableList<TUs> tusOnPallet = retrieveTUs(palletId);
		if (!isCompletelyInTUs(qtyStored, tusOnPallet) || tusOnPallet.stream().anyMatch(this::hasOtherProducts))
		{
			return false;
		}

		final ImmutableList<Kind> kinds = createKinds(pallet, tusOnPallet);
		if (kinds.isEmpty())
		{
			return false;
		}

		huContext.getHUPackingMaterialsCollector().disable();
		if (qtyDiff.signum() > 0)
		{
			increase(kinds, qtyDiff);
		}
		else
		{
			decrease(kinds, qtyDiff.negate());
		}
		kinds.forEach(this::normalize);

		return true;
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Read the pallet
	//
	//

	private ImmutableList<TUs> retrieveTUs(@NonNull final HuId palletId)
	{
		final ImmutableList.Builder<TUs> result = ImmutableList.builder();
		for (final I_M_HU includedHU : handlingUnitsBL.retrieveIncludedHUs(palletId))
		{
			final HuId huId = HuId.ofRepoId(includedHU.getM_HU_ID());
			knownHuIds.add(huId);

			if (handlingUnitsBL.isTransportUnitOrAggregate(includedHU))
			{
				final TUs tus = retrieveTUsById(huId);
				if (!tus.isEmpty())
				{
					result.add(tus);
				}
			}
		}
		return result.build();
	}

	private TUs retrieveTUsById(@NonNull final HuId huId)
	{
		final I_M_HU hu = handlingUnitsBL.getById(huId);
		return TUs.builder()
				.huId(huId)
				.hu(hu)
				.group(handlingUnitsBL.isAggregateHU(hu))
				.qtyTUs(handlingUnitsBL.getTUsCount(hu))
				.qty(getQty(hu))
				.build();
	}

	private Quantity getQty(@NonNull final I_M_HU hu)
	{
		return handlingUnitsBL.getStorageFactory().getStorage(hu).getQuantity(productId, stockUOM);
	}

	private boolean isCompletelyInTUs(@NonNull final Quantity qtyStored, @NonNull final ImmutableList<TUs> tusOnPallet)
	{
		return sumQty(tusOnPallet).compareTo(qtyStored) == 0;
	}

	private Quantity sumQty(@NonNull final Iterable<TUs> list)
	{
		Quantity result = Quantity.zero(stockUOM);
		for (final TUs tus : list)
		{
			result = result.add(tus.getQty());
		}
		return result;
	}

	private boolean hasOtherProducts(@NonNull final TUs tus)
	{
		final IHUStorage storage = handlingUnitsBL.getStorageFactory().getStorage(tus.getHu());
		return storage.streamProductStorages()
				.anyMatch(productStorage -> !ProductId.equals(productStorage.getProductId(), productId) && !productStorage.isEmpty());
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Kinds of TUs and their quantity per TU
	//
	//

	/**
	 * @return empty if the quantity per TU or the pallet's packing instruction item is missing for at least one kind
	 */
	private ImmutableList<Kind> createKinds(@NonNull final I_M_HU pallet, @NonNull final ImmutableList<TUs> tusOnPallet)
	{
		final Map<KindKey, List<TUs>> tusByKey = tusOnPallet.stream()
				.sorted(MOST_QTY_FIRST)
				.collect(Collectors.groupingBy(this::extractKindKey, LinkedHashMap::new, Collectors.toList()));

		final ImmutableList.Builder<Kind> result = ImmutableList.builder();
		for (final Map.Entry<KindKey, List<TUs>> entry : tusByKey.entrySet())
		{
			final Kind kind = createKindOrNull(pallet, entry.getKey().getTuPackingInstructionsId(), ImmutableList.copyOf(entry.getValue()));
			if (kind == null)
			{
				return ImmutableList.of();
			}
			result.add(kind);
		}
		return result.build();
	}

	private KindKey extractKindKey(@NonNull final TUs tus)
	{
		final IAttributeStorage attributes = getAttributeStorage(tus.getHu());
		final boolean hasLotNumber = attributes.hasAttribute(AttributeConstants.ATTR_LotNumber);
		final boolean hasBestBeforeDate = attributes.hasAttribute(AttributeConstants.ATTR_BestBeforeDate);

		return KindKey.builder()
				.tuPackingInstructionsId(handlingUnitsBL.getEffectivePackingInstructionsId(tus.getHu()))
				.lotNumber(hasLotNumber ? StringUtils.trimBlankToNull(attributes.getValueAsString(AttributeConstants.ATTR_LotNumber)) : null)
				.bestBeforeDate(hasBestBeforeDate ? attributes.getValueAsLocalDate(AttributeConstants.ATTR_BestBeforeDate) : null)
				.build();
	}

	@Nullable
	private Kind createKindOrNull(
			@NonNull final I_M_HU pallet,
			@NonNull final HuPackingInstructionsId tuPackingInstructionsId,
			@NonNull final ImmutableList<TUs> mostQtyFirst)
	{
		final I_M_HU mainTU = mostQtyFirst.get(0).getHu();
		final BPartnerId bpartnerId = CoalesceUtil.coalesceSuppliers(
				() -> IHandlingUnitsBL.extractBPartnerIdOrNull(pallet),
				() -> IHandlingUnitsBL.extractBPartnerIdOrNull(mainTU));

		final I_M_HU_PI_Item palletItem = retrievePalletItemOrNull(pallet, tuPackingInstructionsId, bpartnerId);
		if (palletItem == null)
		{
			return null;
		}

		final Quantity qtyPerTU = CoalesceUtil.coalesceSuppliers(
				() -> getStoredCapacityOrNull(pallet, tuPackingInstructionsId, mostQtyFirst, bpartnerId),
				() -> getWholeQtyPerTUOfLargestGroupOrNull(mostQtyFirst));
		if (qtyPerTU == null)
		{
			return null;
		}

		return new Kind(pallet, tuPackingInstructionsId, palletItem, qtyPerTU, extractAttributesForNewTUs(mainTU), mostQtyFirst);
	}

	/**
	 * @return the item of the pallet's packing instruction which allows to put such TUs on the pallet. An item of the given partner is preferred to a generic one.
	 */
	@Nullable
	private I_M_HU_PI_Item retrievePalletItemOrNull(
			@NonNull final I_M_HU pallet,
			@NonNull final HuPackingInstructionsId tuPackingInstructionsId,
			@Nullable final BPartnerId bpartnerId)
	{
		return handlingUnitsBL.retrievePIItems(handlingUnitsBL.getPIVersion(pallet), bpartnerId)
				.stream()
				.filter(piItem -> X_M_HU_PI_Item.ITEMTYPE_HandlingUnit.equals(piItem.getItemType()))
				.filter(piItem -> tuPackingInstructionsId.equals(HuPackingInstructionsId.ofRepoIdOrNull(piItem.getIncluded_HU_PI_ID())))
				.min(Comparator.comparing((I_M_HU_PI_Item piItem) -> piItem.getC_BPartner_ID() > 0 ? 0 : 1)
						.thenComparing(I_M_HU_PI_Item::getM_HU_PI_Item_ID))
				.orElse(null);
	}

	/**
	 * The records linked to the TUs win over the one linked to the pallet. The packing instruction itself is only asked if there is no link.
	 */
	@Nullable
	private Quantity getStoredCapacityOrNull(
			@NonNull final I_M_HU pallet,
			@NonNull final HuPackingInstructionsId tuPackingInstructionsId,
			@NonNull final ImmutableList<TUs> mostQtyFirst,
			@Nullable final BPartnerId bpartnerId)
	{
		final HUPIItemProduct itemProduct = Stream.concat(mostQtyFirst.stream().map(TUs::getHu), Stream.of(pallet))
				.map(hu -> getLinkedItemProductOrNull(hu, tuPackingInstructionsId))
				.filter(Objects::nonNull)
				.findFirst()
				.orElseGet(() -> retrieveItemProductOrNull(mostQtyFirst.get(0).getHu(), bpartnerId));
		return itemProduct != null ? getCapacityOrNull(itemProduct) : null;
	}

	/**
	 * @return the CU-TU assignment which is set in the given HU, but only if it is about our product and the given packing instruction
	 */
	@Nullable
	private HUPIItemProduct getLinkedItemProductOrNull(@NonNull final I_M_HU hu, @NonNull final HuPackingInstructionsId tuPackingInstructionsId)
	{
		final HUPIItemProductId itemProductId = HUPIItemProductId.ofRepoIdOrNull(hu.getM_HU_PI_Item_Product_ID());
		if (itemProductId == null)
		{
			return null;
		}

		final HUPIItemProduct itemProduct = handlingUnitsBL.getPIItemProduct(itemProductId);
		final boolean productMatches = itemProduct.getProductId().map(productId::equals).orElse(true);
		return productMatches && tuPackingInstructionsId.equals(handlingUnitsBL.getPackingInstructionsId(itemProduct.getPiItemId()))
				? itemProduct
				: null;
	}

	@Nullable
	private HUPIItemProduct retrieveItemProductOrNull(@NonNull final I_M_HU tu, @Nullable final BPartnerId bpartnerId)
	{
		final I_M_HU_PI_Version tuPIVersion = handlingUnitsBL.getEffectivePIVersion(tu);
		if (tuPIVersion == null)
		{
			return null;
		}

		return handlingUnitsBL.retrievePIItems(tuPIVersion, bpartnerId)
				.stream()
				.filter(piItem -> X_M_HU_PI_Item.ITEMTYPE_Material.equals(piItem.getItemType()))
				.findFirst()
				.map(materialItem -> huPIItemProductDAO.retrievePIMaterialItemProduct(materialItem, bpartnerId, productId, date))
				.map(I_M_HU_PI_Item_Product::getM_HU_PI_Item_Product_ID)
				.map(HUPIItemProductId::ofRepoId)
				.map(handlingUnitsBL::getPIItemProduct)
				.orElse(null);
	}

	/**
	 * @return null if the capacity is infinite, or if it can't be converted to the stock UOM
	 */
	@Nullable
	private Quantity getCapacityOrNull(@NonNull final HUPIItemProduct itemProduct)
	{
		if (itemProduct.isInfiniteCapacity())
		{
			return null;
		}

		final Quantity capacity = itemProduct.getQtyCUsPerTU();
		final BigDecimal capacityInStockUOM = uomConversionBL.convertToProductUOM(productId, capacity.toBigDecimal(), capacity.getUomId());
		return capacityInStockUOM != null && capacityInStockUOM.signum() > 0
				? Quantity.of(capacityInStockUOM, stockUOM)
				: null;
	}

	@Nullable
	private Quantity getWholeQtyPerTUOfLargestGroupOrNull(@NonNull final ImmutableList<TUs> mostQtyFirst)
	{
		final TUs largestGroup = mostQtyFirst.stream().filter(TUs::isGroup).findFirst().orElse(null);
		if (largestGroup == null)
		{
			return null;
		}

		final BigDecimal qty = largestGroup.getQty().toBigDecimal();
		final BigDecimal qtyTUs = largestGroup.getQtyTUs().toBigDecimal();
		return qty.remainder(qtyTUs).signum() == 0
				? Quantity.of(qty.divideToIntegralValue(qtyTUs), stockUOM)
				: null;
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Book the difference
	//
	//

	private void increase(@NonNull final ImmutableList<Kind> kinds, @NonNull final Quantity qtyToAdd)
	{
		final Kind kind = kinds.stream()
				.min(Comparator.comparing((Kind k) -> sumQty(k.getTus())).reversed())
				.orElseThrow(() -> new IllegalStateException("no TUs")); // shall not happen, checked by the caller

		Quantity qtyRemaining = qtyToAdd;
		while (qtyRemaining.signum() > 0)
		{
			final TUs partialTU = kind.streamPartialTUs().min(MOST_QTY_FIRST).orElse(null);
			if (partialTU == null)
			{
				break;
			}
			final Quantity qty = qtyRemaining.min(kind.getQtyFree(partialTU));
			addFromInventory(kind, partialTU, qty);
			qtyRemaining = qtyRemaining.subtract(qty);
		}

		if (qtyRemaining.signum() > 0)
		{
			final TUs group = kind.streamFullGroups().min(MOST_TUS_FIRST).orElse(null);
			if (group != null)
			{
				addFromInventory(kind, group, qtyRemaining);
			}
			else
			{
				addNewTUsFromInventory(kind, qtyRemaining);
			}
		}
	}

	private void decrease(@NonNull final ImmutableList<Kind> kinds, @NonNull final Quantity qtyToRemove)
	{
		final ImmutableList<Kind> leastQtyFirst = kinds.stream()
				.sorted(Comparator.comparing((Kind kind) -> sumQty(kind.getTus())))
				.collect(ImmutableList.toImmutableList());

		Quantity qtyRemaining = qtyToRemove;
		for (final Kind kind : leastQtyFirst)
		{
			while (qtyRemaining.signum() > 0 && !kind.getTus().isEmpty())
			{
				final TUs tus = getNextToDecrease(kind);
				final Quantity qty = qtyRemaining.min(kind.isOverfullTU(tus) ? kind.getQtySurplus(tus) : tus.getQty());
				removeToInventory(kind, tus, qty);
				qtyRemaining = qtyRemaining.subtract(qty);
			}
		}
	}

	private static TUs getNextToDecrease(@NonNull final Kind kind)
	{
		return Stream.<Stream<TUs>>of(
						kind.streamOverfullTUs().sorted(BY_HU_ID),
						kind.streamPartialTUs().sorted(LEAST_QTY_FIRST),
						kind.streamFullGroups().sorted(FEWEST_TUS_FIRST),
						kind.streamSeparateTUs().sorted(BY_HU_ID.reversed()))
				.flatMap(tus -> tus)
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("no TUs")); // shall not happen, checked by the caller
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Make all TUs but one full, without changing the total of the pallet
	//
	//

	private void normalize(@NonNull final Kind kind)
	{
		for (final TUs group : kind.getUnevenGroups())
		{
			if (kind.isPartialTU(group))
			{
				setToOneTU(kind, group);
			}
			else
			{
				moveOutRest(kind, group);
			}
		}

		TUs overfullTU = kind.getFirstOverfullTUOrNull();
		while (overfullTU != null)
		{
			moveOut(kind, overfullTU, kind.getQtySurplus(overfullTU));
			overfullTU = kind.getFirstOverfullTUOrNull();
		}

		while (kind.streamPartialTUs().count() > 1)
		{
			final TUs source = kind.streamPartialTUs()
					.min(GROUPS_FIRST.reversed().thenComparing(LEAST_QTY_FIRST))
					.orElseThrow(() -> new IllegalStateException("no partial TU")); // shall not happen, there are at least two
			moveOut(kind, source, source.getQty());
		}
	}

	/**
	 * A group which was not booked, but has less than one full TU. There is nothing to move, so {@link AggregateHUTrxListener} can't correct the number of TUs.
	 */
	private void setToOneTU(@NonNull final Kind kind, @NonNull final TUs group)
	{
		final I_M_HU_Item groupItem = group.getHu().getM_HU_Item_Parent();
		groupItem.setQty(BigDecimal.ONE);
		handlingUnitsDAO.saveHUItem(groupItem);
		updateTare(group.getHu());

		refresh(kind, group);
	}

	private void updateTare(@NonNull final I_M_HU group)
	{
		final IAttributeStorage attributes = getAttributeStorage(group);
		if (attributes.hasAttribute(Weightables.ATTR_WeightTare))
		{
			attributes.setSaveOnChange(true);
			attributes.setValue(Weightables.ATTR_WeightTare, WeightTareAttributeValueCallout.calculateWeightTare(group));
			attributes.pushUp();
			attributes.saveChangesIfNeeded();
		}
	}

	/**
	 * Moving something out of a group makes {@link AggregateHUTrxListener} set the right number of TUs and split off a remaining rest. So one move is enough.
	 */
	private void moveOutRest(@NonNull final Kind kind, @NonNull final TUs group)
	{
		final Quantity qtyRest = kind.getQtyRest(group.getQty());
		moveOut(kind, group, qtyRest.signum() > 0 ? qtyRest : kind.getQtyPerTU());
	}

	/**
	 * Moves the quantity, or the part of it that fits, to a partial TU: to a group if there is one, else to the fullest separate TU.
	 * If there is no partial TU, then the quantity is moved to new TUs.
	 */
	private void moveOut(@NonNull final Kind kind, @NonNull final TUs source, @NonNull final Quantity qty)
	{
		final TUs target = kind.streamPartialTUs()
				.filter(tu -> !HuId.equals(tu.getHuId(), source.getHuId()))
				.min(GROUPS_FIRST.thenComparing(MOST_QTY_FIRST))
				.orElse(null);
		if (target != null)
		{
			moveToTU(kind, source, target, qty.min(kind.getQtyFree(target)));
		}
		else
		{
			moveToNewTUs(kind, source, qty);
		}
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Single bookings
	//
	//

	private void addFromInventory(@NonNull final Kind kind, @NonNull final TUs tus, @NonNull final Quantity qty)
	{
		prepareInventoryBooking(kind, tus, tus.getQty().add(qty));
		load(inventoryAsSourceOrDestination(qty), tusAsSourceOrDestination(tus), qty, attributesNotTransferredWithInventory);
		refresh(kind, tus);
	}

	private void addNewTUsFromInventory(@NonNull final Kind kind, @NonNull final Quantity qty)
	{
		load(inventoryAsSourceOrDestination(qty), newTUsAsDestination(kind), qty, attributesNotTransferredWithInventory);
		refresh(kind);
	}

	private void removeToInventory(@NonNull final Kind kind, @NonNull final TUs tus, @NonNull final Quantity qty)
	{
		prepareInventoryBooking(kind, tus, tus.getQty().subtract(qty));
		load(tusAsSourceOrDestination(tus).setDestroyEmptyHUs(true), inventoryAsSourceOrDestination(qty), qty, attributesNotTransferredWithInventory);
		refresh(kind, tus);
	}

	private void moveToTU(@NonNull final Kind kind, @NonNull final TUs source, @NonNull final TUs target, @NonNull final Quantity qty)
	{
		prepareMove(kind, source, source.getQty().subtract(qty));
		prepareMove(kind, target, target.getQty().add(qty));
		load(tusAsSourceOrDestination(source).setDestroyEmptyHUs(true), tusAsSourceOrDestination(target), qty, IDENTIFYING_ATTRIBUTES);
		refresh(kind, source, target);
	}

	private void moveToNewTUs(@NonNull final Kind kind, @NonNull final TUs source, @NonNull final Quantity qty)
	{
		prepareMove(kind, source, source.getQty().subtract(qty));
		load(tusAsSourceOrDestination(source).setDestroyEmptyHUs(true), newTUsAsDestination(kind), qty, IDENTIFYING_ATTRIBUTES);
		refresh(kind, source);
	}

	/**
	 * If a rest will remain besides full TUs, then {@link AggregateHUTrxListener} shall do nothing,
	 * because it would split off the rest without the rest's weight, if the weights are not transferred with this booking.
	 * In that case {@link #moveOutRest(Kind, TUs)} is done later.
	 */
	private void prepareInventoryBooking(@NonNull final Kind kind, @NonNull final TUs tus, @NonNull final Quantity qtyAfterBooking)
	{
		final boolean restBesidesFullTUs = qtyAfterBooking.compareTo(kind.getQtyPerTU()) > 0 && kind.getQtyRest(qtyAfterBooking).signum() != 0;
		setQtyPerTUForListener(tus, restBesidesFullTUs ? null : getQtyPerTUAfterBooking(kind, qtyAfterBooking));
	}

	private void prepareMove(@NonNull final Kind kind, @NonNull final TUs tus, @NonNull final Quantity qtyAfterBooking)
	{
		setQtyPerTUForListener(tus, getQtyPerTUAfterBooking(kind, qtyAfterBooking));
	}

	/**
	 * @return the whole quantity if it's less than one full TU, so that {@link AggregateHUTrxListener} keeps the group with one TU
	 */
	private static Quantity getQtyPerTUAfterBooking(@NonNull final Kind kind, @NonNull final Quantity qtyAfterBooking)
	{
		return qtyAfterBooking.signum() > 0 ? qtyAfterBooking.min(kind.getQtyPerTU()) : kind.getQtyPerTU();
	}

	private void setQtyPerTUForListener(@NonNull final TUs tus, @Nullable final Quantity qtyPerTU)
	{
		if (tus.isGroup())
		{
			huContext.setProperty(
					AggregateHUTrxListener.mkItemCuQtyPropertyKey(tus.getHu().getM_HU_Item_Parent()),
					qtyPerTU != null ? qtyPerTU.toBigDecimal() : null);
		}
	}

	private void load(
			@NonNull final IAllocationSource source,
			@NonNull final IAllocationDestination destination,
			@NonNull final Quantity qty,
			@NonNull final ImmutableSet<AttributeCode> attributesNotTransferred)
	{
		huContext.setProperty(IHUContext.PROPERTY_AttributesNotTransferred, attributesNotTransferred);

		HULoader.of(source, destination)
				.load(AllocationUtils.builder()
						.setHUContext(huContext)
						.setDateAsToday()
						.setProduct(productId)
						.setQuantity(qty)
						.setFromReferencedModel(inventoryLineRecord)
						.setForceQtyAllocation(true)
						.setDeleteEmptyAndJustCreatedAggregatedTUs(true)
						.create());
	}

	private GenericAllocationSourceDestination inventoryAsSourceOrDestination(@NonNull final Quantity qty)
	{
		return new GenericAllocationSourceDestination(new PlainProductStorage(productId, qty), inventoryLineRecord);
	}

	private static HUListAllocationSourceDestination tusAsSourceOrDestination(@NonNull final TUs tus)
	{
		// UNIFORM, because the default strategy would overwrite what setQtyPerTUForListener did with the group's current quantity per TU
		return HUListAllocationSourceDestination.of(tus.getHu(), AllocationStrategyType.UNIFORM);
	}

	private IAllocationDestination newTUsAsDestination(@NonNull final Kind kind)
	{
		final LUTUProducerDestination producer = new LUTUProducerDestination();
		producer.setLU(kind.getPallet());
		producer.setLUItemPI(kind.getPalletItem());
		producer.setTUPI(kind.getTuPackingInstructionsId());
		producer.setMaxTUsPerLUInfinite();
		producer.addCUPerTU(productId, kind.getQtyPerTU().toBigDecimal(), stockUOM);
		return producer;
	}

	/**
	 * Re-reads the booked TUs, and adds the TUs which were created by the booking.
	 */
	private void refresh(@NonNull final Kind kind, @NonNull final TUs... booked)
	{
		for (final TUs tus : booked)
		{
			kind.update(retrieveTUsById(tus.getHuId()));
		}

		for (final I_M_HU includedHU : handlingUnitsBL.retrieveIncludedHUs(kind.getPalletId()))
		{
			final HuId huId = HuId.ofRepoId(includedHU.getM_HU_ID());
			if (knownHuIds.add(huId))
			{
				final TUs newTUs = retrieveTUsById(huId);
				setMissingAttributes(newTUs.getHu(), kind.getAttributesForNewTUs());
				kind.update(newTUs);
			}
		}
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Attributes of new TUs
	//
	//

	private IAttributeStorage getAttributeStorage(@NonNull final I_M_HU hu)
	{
		return huContext.getHUAttributeStorageFactory().getAttributeStorage(hu);
	}

	private ImmutableMap<AttributeCode, Object> extractAttributesForNewTUs(@NonNull final I_M_HU tu)
	{
		final IAttributeStorage attributes = getAttributeStorage(tu);
		final ImmutableMap.Builder<AttributeCode, Object> result = ImmutableMap.builder();
		for (final I_M_Attribute attribute : attributes.getAttributes())
		{
			final AttributeCode attributeCode = AttributeCode.ofString(attribute.getValue());
			final Object value = attributes.getValue(attributeCode);
			if (!isEmptyValue(value)
					&& !ATTRIBUTES_NOT_COPIED_TO_NEW_TUS.contains(attributeCode)
					&& attributes.retrieveTransferStrategy(attribute) instanceof CopyHUAttributeTransferStrategy)
			{
				result.put(attributeCode, value);
			}
		}
		return result.build();
	}

	private void setMissingAttributes(@NonNull final I_M_HU tu, @NonNull final ImmutableMap<AttributeCode, Object> values)
	{
		final IAttributeStorage attributes = getAttributeStorage(tu);
		attributes.setSaveOnChange(true);
		values.forEach((attributeCode, value) -> {
			if (attributes.hasAttribute(attributeCode) && isEmptyValue(attributes.getValue(attributeCode)))
			{
				attributes.setValue(attributeCode, value);
			}
		});
		attributes.saveChangesIfNeeded();
	}

	private static boolean isEmptyValue(@Nullable final Object value)
	{
		return value == null || Check.isBlank(value.toString());
	}

	//
	//
	// ------------------------------------------------------------------------------------------------------------
	// Helper classes
	//
	//

	/**
	 * A group of TUs (aggregated HU), or one separate TU
	 */
	@Value
	@Builder
	private static class TUs
	{
		@NonNull HuId huId;
		@NonNull I_M_HU hu;
		boolean group;
		@NonNull QtyTU qtyTUs;
		@NonNull Quantity qty;

		boolean isEmpty() {return qtyTUs.isZero() || qty.signum() <= 0;}
	}

	@Value
	@Builder
	private static class KindKey
	{
		@NonNull HuPackingInstructionsId tuPackingInstructionsId;
		@Nullable String lotNumber;
		@Nullable LocalDate bestBeforeDate;
	}

	/**
	 * The TUs of a pallet which have the same packing instruction, lot and best-before date.
	 * The TUs are assigned once, because a booking can transfer another lot or date from the inventory line to some of them.
	 */
	@Getter
	private static class Kind
	{
		@NonNull private final I_M_HU pallet;
		@NonNull private final HuPackingInstructionsId tuPackingInstructionsId;
		@NonNull private final I_M_HU_PI_Item palletItem;
		@NonNull private final Quantity qtyPerTU;
		@NonNull private final ImmutableMap<AttributeCode, Object> attributesForNewTUs;

		@NonNull private final Map<HuId, TUs> tusById = new LinkedHashMap<>();

		private Kind(
				@NonNull final I_M_HU pallet,
				@NonNull final HuPackingInstructionsId tuPackingInstructionsId,
				@NonNull final I_M_HU_PI_Item palletItem,
				@NonNull final Quantity qtyPerTU,
				@NonNull final ImmutableMap<AttributeCode, Object> attributesForNewTUs,
				@NonNull final ImmutableList<TUs> tus)
		{
			this.pallet = pallet;
			this.tuPackingInstructionsId = tuPackingInstructionsId;
			this.palletItem = palletItem;
			this.qtyPerTU = qtyPerTU;
			this.attributesForNewTUs = attributesForNewTUs;
			tus.forEach(this::update);
		}

		HuId getPalletId() {return HuId.ofRepoId(pallet.getM_HU_ID());}

		ImmutableList<TUs> getTus() {return ImmutableList.copyOf(tusById.values());}

		void update(@NonNull final TUs tus)
		{
			if (tus.isEmpty())
			{
				tusById.remove(tus.getHuId());
			}
			else
			{
				tusById.put(tus.getHuId(), tus);
			}
		}

		Stream<TUs> streamFullGroups() {return getTus().stream().filter(tus -> tus.isGroup() && !isPartialTU(tus));}

		ImmutableList<TUs> getUnevenGroups()
		{
			return getTus().stream()
					.filter(tus -> tus.isGroup() && !isEvenGroup(tus))
					.sorted(BY_HU_ID)
					.collect(ImmutableList.toImmutableList());
		}

		Stream<TUs> streamSeparateTUs() {return getTus().stream().filter(tus -> !tus.isGroup());}

		Stream<TUs> streamOverfullTUs() {return streamSeparateTUs().filter(this::isOverfullTU);}

		Stream<TUs> streamPartialTUs() {return getTus().stream().filter(this::isPartialTU);}

		@Nullable
		TUs getFirstOverfullTUOrNull() {return streamOverfullTUs().min(BY_HU_ID).orElse(null);}

		boolean isOverfullTU(@NonNull final TUs tus) {return !tus.isGroup() && getQtySurplus(tus).signum() > 0;}

		Quantity getQtySurplus(@NonNull final TUs tu) {return tu.getQty().subtract(qtyPerTU);}

		Quantity getQtyFree(@NonNull final TUs tu) {return qtyPerTU.subtract(tu.getQty());}

		/**
		 * @return true for a separate TU which is not full, and for a group with less than one full TU
		 */
		boolean isPartialTU(@NonNull final TUs tus) {return getQtyFree(tus).signum() > 0;}

		private boolean isEvenGroup(@NonNull final TUs group)
		{
			return isPartialTU(group)
					? group.getQtyTUs().isOne()
					: group.getQty().compareTo(qtyPerTU.multiply(group.getQtyTUs().toInt())) == 0;
		}

		/**
		 * @return what remains of the given quantity after filling as many TUs as possible
		 */
		Quantity getQtyRest(@NonNull final Quantity qty)
		{
			return Quantity.of(qty.toBigDecimal().remainder(qtyPerTU.toBigDecimal()), qtyPerTU.getUOM());
		}
	}
}
