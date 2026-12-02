/*
 * #%L
 * de.metas.manufacturing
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

package de.metas.manufacturing.acct;

import de.metas.material.planning.pporder.IPPOrderBOMDAO;
import de.metas.material.planning.pporder.PPOrderUtil;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order_BOMLine;

/**
 * Rules about how a cost collector is posted.
 */
@UtilityClass
class CostCollectorPostingRules
{
	/**
	 * @return {@code true} if the collector takes stock out of the warehouse into WIP, i.e. it is a component issue
	 * ({@link CostCollectorType#ComponentIssue}), or a substitute / unplanned component issued on a normal component BOM line
	 * ({@link CostCollectorType#MethodChangeVariance}, the system sets it when the issued product differs from the BOM line's product).
	 * <p>
	 * A {@link CostCollectorType#MethodChangeVariance} on a co-product / by-product BOM line is NOT such an issue; it keeps being posted as a variance.
	 */
	boolean isIssuedLikeComponent(@NonNull final I_PP_Cost_Collector cc)
	{
		final CostCollectorType type = CostCollectorType.ofCode(cc.getCostCollectorType());
		if (type.isComponentIssue())
		{
			return true;
		}

		final PPOrderBOMLineId orderBOMLineId = PPOrderBOMLineId.ofRepoIdOrNull(cc.getPP_Order_BOMLine_ID());
		if (!type.isMaterialMethodChangeVariance(orderBOMLineId))
		{
			return false;
		}

		final I_PP_Order_BOMLine orderBOMLine = Services.get(IPPOrderBOMDAO.class).getOrderBOMLineById(orderBOMLineId);
		return !PPOrderUtil.isCoOrByProduct(orderBOMLine);
	}
}
