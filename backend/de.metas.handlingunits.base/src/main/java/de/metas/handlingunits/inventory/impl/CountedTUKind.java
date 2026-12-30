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
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.quantity.Quantity;
import lombok.Getter;
import lombok.NonNull;
import org.adempiere.mm.attributes.AttributeCode;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The TUs of a pallet which have the same packing instruction, lot and best-before date.
 * The TUs are assigned once, because a booking can transfer another lot or date from the inventory line to some of them.
 */
@Getter
class CountedTUKind
{
	@NonNull private final I_M_HU pallet;
	@NonNull private final HuPackingInstructionsId tuPackingInstructionsId;
	@NonNull private final I_M_HU_PI_Item palletItem;
	@NonNull private final Quantity qtyPerTU;
	@NonNull private final ImmutableMap<AttributeCode, Object> attributesForNewTUs;

	@NonNull private final Map<HuId, CountedTUs> tusById = new LinkedHashMap<>();

	CountedTUKind(
			@NonNull final I_M_HU pallet,
			@NonNull final HuPackingInstructionsId tuPackingInstructionsId,
			@NonNull final I_M_HU_PI_Item palletItem,
			@NonNull final Quantity qtyPerTU,
			@NonNull final ImmutableMap<AttributeCode, Object> attributesForNewTUs,
			@NonNull final ImmutableList<CountedTUs> tus)
	{
		this.pallet = pallet;
		this.tuPackingInstructionsId = tuPackingInstructionsId;
		this.palletItem = palletItem;
		this.qtyPerTU = qtyPerTU;
		this.attributesForNewTUs = attributesForNewTUs;
		tus.forEach(this::update);
	}

	HuId getPalletId() {return HuId.ofRepoId(pallet.getM_HU_ID());}

	ImmutableList<CountedTUs> getTus() {return ImmutableList.copyOf(tusById.values());}

	void update(@NonNull final CountedTUs tus)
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

	Stream<CountedTUs> streamFullGroups() {return getTus().stream().filter(tus -> tus.isGroup() && !isPartialTU(tus));}

	ImmutableList<CountedTUs> getUnevenGroups()
	{
		return getTus().stream()
				.filter(tus -> tus.isGroup() && !isEvenGroup(tus))
				.sorted(CountedTUs.BY_HU_ID)
				.collect(ImmutableList.toImmutableList());
	}

	Stream<CountedTUs> streamSeparateTUs() {return getTus().stream().filter(tus -> !tus.isGroup());}

	Stream<CountedTUs> streamOverfullTUs() {return streamSeparateTUs().filter(this::isOverfullTU);}

	Stream<CountedTUs> streamPartialTUs() {return getTus().stream().filter(this::isPartialTU);}

	@Nullable
	CountedTUs getFirstOverfullTUOrNull() {return streamOverfullTUs().min(CountedTUs.BY_HU_ID).orElse(null);}

	boolean isOverfullTU(@NonNull final CountedTUs tus) {return !tus.isGroup() && getQtySurplus(tus).signum() > 0;}

	Quantity getQtySurplus(@NonNull final CountedTUs tu) {return tu.getQty().subtract(qtyPerTU);}

	Quantity getQtyFree(@NonNull final CountedTUs tu) {return qtyPerTU.subtract(tu.getQty());}

	/**
	 * @return true for a separate TU which is not full, and for a group with less than one full TU
	 */
	boolean isPartialTU(@NonNull final CountedTUs tus) {return getQtyFree(tus).signum() > 0;}

	private boolean isEvenGroup(@NonNull final CountedTUs group)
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
