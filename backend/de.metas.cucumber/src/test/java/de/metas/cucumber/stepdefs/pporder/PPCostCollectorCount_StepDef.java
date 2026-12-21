/*
 * #%L
 * de.metas.cucumber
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

package de.metas.cucumber.stepdefs.pporder;

import de.metas.util.Services;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.eevolution.api.CostCollectorType;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.X_PP_Cost_Collector;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Counts the completed or closed {@code PP_Cost_Collector} rows of one {@code CostCollectorType} of a manufacturing order, e.g. to assert that exactly one
 * cost difference distribution exists. The step takes no DataTable; the order is an identifier of {@code PP_Order_StepDefData}. Example:
 * <pre>
 * And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
 * </pre>
 */
@RequiredArgsConstructor
public class PPCostCollectorCount_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;

	/**
	 * Asserts the exact number of active {@code PP_Cost_Collector} rows of the given {@code CostCollectorType} of a production order whose
	 * {@code DocStatus} is Completed (CO) or Closed (CL). Use it for "exactly one cost difference distribution": the step
	 * {@code no PP_Cost_Collector of type ... exists for PP_Order ...} only covers zero, and the loader step
	 * {@code PP_Cost_Collector are found} takes the first row only.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And PP_Order ppOrder has 1 completed or closed PP_Cost_Collector of type CostDifferenceDistribution
	 * </pre>
	 *
	 * @param ppOrderIdentifier     identifier of the production order
	 * @param expectedCount         the expected number of rows
	 * @param costCollectorTypeName {@link CostCollectorType} enum name
	 */
	@And("^PP_Order (.*) has (\\d+) completed or closed PP_Cost_Collector of type (.*)$")
	public void ppOrder_has_n_completed_or_closed_PP_Cost_Collectors_of_type(
			@NonNull final String ppOrderIdentifier,
			final int expectedCount,
			@NonNull final String costCollectorTypeName)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final CostCollectorType type = CostCollectorType.valueOf(costCollectorTypeName);

		final int count = queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_CostCollectorType, type.getCode())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_IsActive, true)
				.addInArrayFilter(I_PP_Cost_Collector.COLUMNNAME_DocStatus, X_PP_Cost_Collector.DOCSTATUS_Completed, X_PP_Cost_Collector.DOCSTATUS_Closed)
				.create()
				.count();

		assertThat(count)
				.as("number of completed or closed PP_Cost_Collector of type %s for PP_Order %s (PP_Order_ID=%s)", type, ppOrderIdentifier, ppOrder.getPP_Order_ID())
				.isEqualTo(expectedCount);
	}
}
