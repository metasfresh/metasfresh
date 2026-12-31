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

import de.metas.handlingunits.HuId;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.quantity.Quantity;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.util.Comparator;

/**
 * A group of TUs (aggregated HU), or one separate TU
 */
@Value
@Builder
class CountedTUs
{
	static final Comparator<CountedTUs> BY_HU_ID = Comparator.comparing(CountedTUs::getHuId);
	static final Comparator<CountedTUs> LEAST_QTY_FIRST = Comparator.comparing(CountedTUs::getQty).thenComparing(BY_HU_ID);
	static final Comparator<CountedTUs> MOST_QTY_FIRST = Comparator.comparing(CountedTUs::getQty).reversed().thenComparing(BY_HU_ID);
	static final Comparator<CountedTUs> GROUPS_FIRST = Comparator.comparing(CountedTUs::isGroup).reversed();
	static final Comparator<CountedTUs> FEWEST_TUS_FIRST = Comparator.comparing(CountedTUs::getQtyTUs).thenComparing(BY_HU_ID);
	static final Comparator<CountedTUs> MOST_TUS_FIRST = Comparator.comparing(CountedTUs::getQtyTUs).reversed().thenComparing(BY_HU_ID);

	@NonNull HuId huId;
	@NonNull I_M_HU hu;
	boolean isGroup;
	@NonNull QtyTU qtyTUs;
	@NonNull Quantity qty;

	boolean isEmpty() {return qtyTUs.isZero() || qty.signum() <= 0;}
}
