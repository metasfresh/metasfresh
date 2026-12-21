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

import com.google.common.collect.ImmutableSet;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.billofmaterial.PP_Product_Bom_StepDef;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.pporder.api.IHUPPCostCollectorBL;
import de.metas.util.Services;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.table.api.AdTableId;
import org.adempiere.ad.table.api.IADTableDAO;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_AD_Column;
import org.compiere.model.I_AD_Field;
import org.compiere.model.I_AD_Tab;
import org.compiere.model.I_AD_UI_Element;
import org.compiere.model.I_M_Product;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.PPCostCollectorId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.X_PP_Cost_Collector;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Steps of the "Receive as issued" co-product issue method: asserting the issue method and component type of order lines, identifying completed
 * issue and receipt PP_Cost_Collectors and their received HUs, and asserting the received quantities and the window layout.
 * <p>
 * Every step takes its inputs from the step text.
 * <p>
 * Example:
 * <pre>
 * And the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has IssueMethod ReceiveAsIssued
 * And the PP_Order_BOMLine reworkBomLine has 1 completed receipt PP_Cost_Collectors
 * </pre>
 */
@RequiredArgsConstructor
public class ReceiveAsIssued_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IHUPPCostCollectorBL huPPCostCollectorBL = Services.get(IHUPPCostCollectorBL.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final PP_Cost_Collector_StepDefData ppCostCollectorTable;
	@NonNull private final M_HU_StepDefData huTable;

	/** Looks the order line of the given order and product up fresh from the DB. */
	private I_PP_Order_BOMLine retrieveOrderBOMLineFresh(@NonNull final String ppOrderIdentifier, @NonNull final String productIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final I_M_Product product = productTable.get(productIdentifier);

		final I_PP_Order_BOMLine bomLine = queryBL.createQueryBuilder(I_PP_Order_BOMLine.class)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_M_Product_ID, product.getM_Product_ID())
				.create()
				.firstOnlyNotNull(I_PP_Order_BOMLine.class);

		InterfaceWrapperHelper.refresh(bomLine);
		return bomLine;
	}

	/**
	 * Looks the order line up fresh from the DB: the order lines are re-created when the order is re-pointed to another BOM version.
	 * <p>
	 * Example: {@code the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has IssueMethod ReceiveAsIssued}
	 */
	@And("^the PP_Order_BOMLine of PP_Order (.*) for product (.*) has IssueMethod (.*)$")
	public void order_bomLine_has_issueMethod(
			@NonNull final String ppOrderIdentifier,
			@NonNull final String productIdentifier,
			@NonNull final String expectedIssueMethod)
	{
		final I_PP_Order_BOMLine bomLine = retrieveOrderBOMLineFresh(ppOrderIdentifier, productIdentifier);
		assertThat(BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()))
				.as("PP_Order_BOMLine.IssueMethod of the line for %s of %s", productIdentifier, ppOrderIdentifier)
				.isEqualTo(PP_Product_Bom_StepDef.parseIssueMethod(expectedIssueMethod));
	}

	/**
	 * Looks the order line up fresh from the DB and asserts its ComponentType.
	 * <p>
	 * Example: {@code the PP_Order_BOMLine of PP_Order ppOrder for product reworkProd has ComponentType CP}
	 */
	@And("^the PP_Order_BOMLine of PP_Order (.*) for product (.*) has ComponentType (.*)$")
	public void order_bomLine_has_componentType(
			@NonNull final String ppOrderIdentifier,
			@NonNull final String productIdentifier,
			@NonNull final String expectedComponentType)
	{
		final I_PP_Order_BOMLine bomLine = retrieveOrderBOMLineFresh(ppOrderIdentifier, productIdentifier);
		assertThat(bomLine.getComponentType())
				.as("PP_Order_BOMLine.ComponentType of the line for %s of %s", productIdentifier, ppOrderIdentifier)
				.isEqualTo(BOMComponentType.ofCode(expectedComponentType).getCode());
	}

	/**
	 * Finds the one completed component issue ({@code issue}) or co-/by-product receipt ({@code receipt}, type MixVariance, negative MovementQty)
	 * cost collector of the given order line with the given MovementQty and registers it under the given identifier.
	 * The optional {@code besides} list (comma-separated identifiers) leaves out collectors already identified, for a line with several
	 * completed collectors of the same quantity.
	 * <p>
	 * Example: {@code the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 besides receipt1 is identified by receipt2}
	 */
	@And("^the (issue|receipt) PP_Cost_Collector on PP_Order_BOMLine (\\S+) with MovementQty (\\S+)(?: besides (\\S+))? is identified by (\\S+)$")
	public void identify_cost_collector(
			@NonNull final String issueOrReceipt,
			@NonNull final String bomLineIdentifier,
			@NonNull final String movementQty,
			@Nullable final String excludedIdentifiers,
			@NonNull final String costCollectorIdentifier)
	{
		final CostCollectorType costCollectorType = "issue".equals(issueOrReceipt) ? CostCollectorType.ComponentIssue : CostCollectorType.MixVariance;
		final Set<PPCostCollectorId> excludedIds = excludedIdentifiers == null
				? ImmutableSet.of()
				: Arrays.stream(excludedIdentifiers.split(","))
				.map(identifier -> PPCostCollectorId.ofRepoId(ppCostCollectorTable.get(identifier).getPP_Cost_Collector_ID()))
				.collect(ImmutableSet.toImmutableSet());

		final I_PP_Cost_Collector costCollector = getCompletedCostCollector(bomLineIdentifier, costCollectorType, new BigDecimal(movementQty), excludedIds);
		ppCostCollectorTable.putOrReplace(costCollectorIdentifier, costCollector);
	}

	/**
	 * Finds the one completed co-/by-product receipt cost collector (type MixVariance) of the given order line with the given MovementQty
	 * and registers the one handling unit it received under the given identifier.
	 * <p>
	 * Example: {@code the co-product HU received on PP_Order_BOMLine reworkBomLine by the cost collector with MovementQty -10 is identified by reworkHU1}
	 */
	@And("^the co-product HU received on PP_Order_BOMLine (.*) by the cost collector with MovementQty (.*) is identified by (.*)$")
	public void identify_received_hu(
			@NonNull final String bomLineIdentifier,
			@NonNull final String movementQty,
			@NonNull final String huIdentifier)
	{
		final I_PP_Cost_Collector costCollector = getCompletedCostCollector(bomLineIdentifier, CostCollectorType.MixVariance, new BigDecimal(movementQty), ImmutableSet.of());

		final List<I_M_HU> hus = huPPCostCollectorBL.getTopLevelHUs(costCollector);
		assertThat(hus).as("HUs received by PP_Cost_Collector_ID=%s", costCollector.getPP_Cost_Collector_ID()).hasSize(1);
		huTable.putOrReplace(huIdentifier, hus.get(0));
	}

	/**
	 * Number of completed (CO/CL) co-/by-product receipt cost collectors of the line; reversed ones are not counted.
	 * <p>
	 * Example: {@code the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors}
	 */
	@And("^the PP_Order_BOMLine (.*) has (\\d+) completed receipt PP_Cost_Collectors$")
	public void bom_line_has_completed_receipts(@NonNull final String bomLineIdentifier, final int expectedCount)
	{
		final int count = completedCostCollectorsQuery(bomLineIdentifier, CostCollectorType.MixVariance)
				.create()
				.count();

		assertThat(count).as("number of completed receipt PP_Cost_Collectors on PP_Order_BOMLine %s", bomLineIdentifier).isEqualTo(expectedCount);
	}

	private I_PP_Cost_Collector getCompletedCostCollector(
			@NonNull final String bomLineIdentifier,
			@NonNull final CostCollectorType costCollectorType,
			@NonNull final BigDecimal movementQty,
			@NonNull final Set<PPCostCollectorId> excludedCostCollectorIds)
	{
		final List<I_PP_Cost_Collector> costCollectors = completedCostCollectorsQuery(bomLineIdentifier, costCollectorType)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_MovementQty, movementQty)
				.addNotInArrayFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Cost_Collector_ID, excludedCostCollectorIds)
				.create()
				.list(I_PP_Cost_Collector.class);

		assertThat(costCollectors)
				.as("completed %s PP_Cost_Collectors on PP_Order_BOMLine %s with MovementQty %s", costCollectorType, bomLineIdentifier, movementQty)
				.hasSize(1);
		return costCollectors.get(0);
	}

	/** Completed (CO/CL) cost collectors of the given type on the given order line; reversed ones are left out. */
	private IQueryBuilder<I_PP_Cost_Collector> completedCostCollectorsQuery(
			@NonNull final String bomLineIdentifier,
			@NonNull final CostCollectorType costCollectorType)
	{
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);

		return queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_BOMLine_ID, bomLine.getPP_Order_BOMLine_ID())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_CostCollectorType, costCollectorType.getCode())
				.addInArrayFilter(I_PP_Cost_Collector.COLUMNNAME_DocStatus, X_PP_Cost_Collector.DOCSTATUS_Completed, X_PP_Cost_Collector.DOCSTATUS_Closed);
	}

	/**
	 * The received (negative) or issued quantity the WebUI shows on the order BOM line.
	 * <p>
	 * Example: {@code the PP_Order_BOMLine reworkBomLine has QtyDeliveredActual -20}
	 */
	@And("^the PP_Order_BOMLine (.*) has QtyDeliveredActual (.*)$")
	public void bom_line_has_qtyDeliveredActual(@NonNull final String bomLineIdentifier, @NonNull final String expectedQty)
	{
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);
		InterfaceWrapperHelper.refresh(bomLine);

		assertThat(bomLine.getQtyDeliveredActual())
				.as("PP_Order_BOMLine.QtyDeliveredActual of %s", bomLineIdentifier)
				.isEqualByComparingTo(new BigDecimal(expectedQty));
	}

	/**
	 * Asserts that the given column is laid out in a window tab (so the WebUI can show it): an active AD_Field of the column on an active AD_Tab of the table,
	 * displayed in the AD_Field and laid out by an active, displayed AD_UI_Element (for a section-backed tab the AD_UI_Element decides, not the AD_Field).
	 * Cucumber does not render the WebUI and the step checks no particular window (any active tab of the table); it checks the metadata only.
	 * <p>
	 * Example: {@code the column PP_Order_BOMLine.QtyDeliveredActual is laid out in a window tab}
	 */
	@And("^the column (\\w+)\\.(\\w+) is laid out in a window tab$")
	public void column_is_laid_out_in_window_tab(@NonNull final String tableName, @NonNull final String columnName)
	{
		final AdTableId tableId = Services.get(IADTableDAO.class).retrieveAdTableId(tableName);

		final List<I_AD_Field> fields = queryBL.createQueryBuilder(I_AD_Field.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_Field.COLUMNNAME_IsDisplayed, true)
				.addInSubQueryFilter(I_AD_Field.COLUMNNAME_AD_Column_ID, I_AD_Column.COLUMNNAME_AD_Column_ID,
						queryBL.createQueryBuilder(I_AD_Column.class)
								.addOnlyActiveRecordsFilter()
								.addEqualsFilter(I_AD_Column.COLUMNNAME_AD_Table_ID, tableId)
								.addEqualsFilter(I_AD_Column.COLUMNNAME_ColumnName, columnName)
								.create())
				.addInSubQueryFilter(I_AD_Field.COLUMNNAME_AD_Tab_ID, I_AD_Tab.COLUMNNAME_AD_Tab_ID,
						queryBL.createQueryBuilder(I_AD_Tab.class)
								.addOnlyActiveRecordsFilter()
								.addEqualsFilter(I_AD_Tab.COLUMNNAME_AD_Table_ID, tableId)
								.create())
				.create()
				.list();
		assertThat(fields).as("displayed AD_Field of %s.%s on an active AD_Tab", tableName, columnName).isNotEmpty();

		final boolean laidOut = fields.stream().anyMatch(field -> queryBL.createQueryBuilder(I_AD_UI_Element.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_AD_UI_Element.COLUMNNAME_AD_Field_ID, field.getAD_Field_ID())
				.addEqualsFilter(I_AD_UI_Element.COLUMNNAME_IsDisplayed, true)
				.create()
				.anyMatch());
		assertThat(laidOut).as("active, displayed AD_UI_Element of the AD_Field of %s.%s", tableName, columnName).isTrue();
	}
}
