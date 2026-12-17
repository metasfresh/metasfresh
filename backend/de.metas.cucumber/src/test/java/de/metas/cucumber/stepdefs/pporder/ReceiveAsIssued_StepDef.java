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
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.billofmaterial.PP_Product_Bom_StepDef;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.pporder.api.IHUPPCostCollectorBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.X12DE355;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_Fact_Acct;
import org.compiere.model.I_M_Product;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.X_PP_Cost_Collector;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Steps of the "Receive as issued" co-product issue method. */
@RequiredArgsConstructor
public class ReceiveAsIssued_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IHUPPCostCollectorBL huPPCostCollectorBL = Services.get(IHUPPCostCollectorBL.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final PP_Cost_Collector_StepDefData ppCostCollectorTable;
	@NonNull private final M_HU_StepDefData huTable;

	/**
	 * Updates an existing PP_Order_BOMLine through the normal save (so the save interceptors run).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>PP_Order_BOMLine_ID.Identifier</b> — (required) the order line<br>
	 *   <b>OPT.IssueMethod</b> — (optional) enum name or code<br>
	 *   <b>OPT.ComponentType</b> — (optional)<br>
	 *   <b>OPT.ErrorCode</b>, <b>OPT.ErrorMessage</b> — (optional) the save must be refused with this AD_Message.ErrorCode / a message containing this text
	 */
	@And("update PP_Order_BOMLine:")
	public void update_PP_Order_BOMLine(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_PP_Order_BOMLine bomLine = row.getAsIdentifier(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID).lookupNotNullIn(ppOrderBOMLineTable);

			PP_Product_Bom_StepDef.parseOptionalIssueMethod(row)
					.ifPresent(issueMethod -> bomLine.setIssueMethod(issueMethod.getCode()));
			row.getAsOptionalEnum(I_PP_Order_BOMLine.COLUMNNAME_ComponentType, BOMComponentType.class)
					.ifPresent(componentType -> bomLine.setComponentType(componentType.getCode()));

			if (PP_Product_Bom_StepDef.assertRefusedIfExpected(row, () -> saveRecord(bomLine)))
			{
				InterfaceWrapperHelper.refresh(bomLine);
			}
			else
			{
				saveRecord(bomLine);
			}
		});
	}

	/** Looks the order line up fresh from the DB: the order lines are re-created when the order is re-pointed to another BOM version. */
	@And("^the PP_Order_BOMLine of PP_Order (.*) for product (.*) has IssueMethod (.*)$")
	public void order_bomLine_has_issueMethod(
			@NonNull final String ppOrderIdentifier,
			@NonNull final String productIdentifier,
			@NonNull final String expectedIssueMethod)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final I_M_Product product = productTable.get(productIdentifier);

		final I_PP_Order_BOMLine bomLine = queryBL.createQueryBuilder(I_PP_Order_BOMLine.class)
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Order_BOMLine.COLUMNNAME_M_Product_ID, product.getM_Product_ID())
				.create()
				.firstOnlyNotNull(I_PP_Order_BOMLine.class);

		InterfaceWrapperHelper.refresh(bomLine);
		assertThat(BOMComponentIssueMethod.ofNullableCode(bomLine.getIssueMethod()))
				.as("PP_Order_BOMLine.IssueMethod of the line for %s of %s", productIdentifier, ppOrderIdentifier)
				.isEqualTo(PP_Product_Bom_StepDef.parseIssueMethod(expectedIssueMethod));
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
		final Set<Integer> excludedIds = excludedIdentifiers == null
				? ImmutableSet.of()
				: Arrays.stream(excludedIdentifiers.split(","))
				.map(identifier -> ppCostCollectorTable.get(identifier).getPP_Cost_Collector_ID())
				.collect(ImmutableSet.toImmutableSet());

		final I_PP_Cost_Collector costCollector = getCompletedCostCollector(bomLineIdentifier, costCollectorType, new BigDecimal(movementQty), excludedIds);
		ppCostCollectorTable.putOrReplace(costCollectorIdentifier, costCollector);
	}

	/**
	 * Finds the one completed co-/by-product receipt cost collector (type MixVariance) of the given order line with the given MovementQty
	 * and registers the one handling unit it received under the given identifier.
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

	/** Number of completed (CO/CL) co-/by-product receipt cost collectors of the line; reversed ones are not counted. */
	@And("^the PP_Order_BOMLine (.*) has (\\d+) completed receipt PP_Cost_Collectors$")
	public void bom_line_has_completed_receipts(@NonNull final String bomLineIdentifier, final int expectedCount)
	{
		final int count = completedCostCollectorsQuery(bomLineIdentifier, CostCollectorType.MixVariance)
				.create()
				.count();

		assertThat(count).as("number of completed receipt PP_Cost_Collectors on PP_Order_BOMLine %s", bomLineIdentifier).isEqualTo(expectedCount);
	}

	/**
	 * Issues only the given quantity of the handling unit to the order line; on processing, the issued quantity is split off the HU
	 * and the rest stays in it.
	 */
	@And("^(\\S+) (\\S+) of the handling unit identified by (.*) are issued to PP_Order_BOMLine (.*)$")
	public void issue_part_of_hu_to_bom_line(
			@NonNull final String qty,
			@NonNull final String uomCode,
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier)
	{
		final I_M_HU hu = huTable.get(huIdentifier);
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);
		final Quantity qtyToIssue = Quantity.of(new BigDecimal(qty), uomDAO.getByX12DE355(X12DE355.ofCode(uomCode)));

		huPPOrderBL.createIssueProducer(PPOrderId.ofRepoId(bomLine.getPP_Order_ID()))
				.considerIssueMethodForQtyToIssueCalculation(false)
				.fixedQtyToIssue(qtyToIssue)
				.targetOrderBOMLine(bomLine)
				.createIssue(hu);
	}

	/** Asserts the current {@code DocStatus} (e.g. CO, RE) of the given cost collector, read fresh from the DB. */
	@And("^the PP_Cost_Collector identified by (.*) has DocStatus (.*)$")
	public void cost_collector_has_docStatus(@NonNull final String costCollectorIdentifier, @NonNull final String expectedDocStatus)
	{
		final I_PP_Cost_Collector costCollector = ppCostCollectorTable.get(costCollectorIdentifier);
		InterfaceWrapperHelper.refresh(costCollector);

		assertThat(costCollector.getDocStatus())
				.as("PP_Cost_Collector.DocStatus of %s", costCollectorIdentifier)
				.isEqualTo(expectedDocStatus);
	}

	/**
	 * Reverse-Corrects the given cost collector and asserts that it is refused with an error containing the given text.
	 * The document engine rolls its transaction back, so nothing of the attempt is persisted.
	 */
	@And("^reversing the PP_Cost_Collector identified by (.*) fails with an error containing (.*)$")
	public void reverse_cost_collector_fails(@NonNull final String costCollectorIdentifier, @NonNull final String errorFragment)
	{
		final I_PP_Cost_Collector costCollector = ppCostCollectorTable.get(costCollectorIdentifier);
		InterfaceWrapperHelper.refresh(costCollector);

		assertThatThrownBy(() -> documentBL.processEx(costCollector, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed))
				.as("reversal of PP_Cost_Collector %s must be refused", costCollectorIdentifier)
				.hasMessageContaining(errorFragment);

		// the in-memory record may carry values of the rolled-back attempt
		InterfaceWrapperHelper.refresh(costCollector);
	}

	private I_PP_Cost_Collector getCompletedCostCollector(
			@NonNull final String bomLineIdentifier,
			@NonNull final CostCollectorType costCollectorType,
			@NonNull final BigDecimal movementQty,
			@NonNull final Set<Integer> excludedCostCollectorIds)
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

	@And("^no PP_Cost_Collector exists for PP_Order_BOMLine (.*)$")
	public void no_cost_collector_for_bom_line(@NonNull final String bomLineIdentifier)
	{
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);

		final int count = queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_BOMLine_ID, bomLine.getPP_Order_BOMLine_ID())
				.create()
				.count();

		assertThat(count).as("number of PP_Cost_Collectors on PP_Order_BOMLine %s", bomLineIdentifier).isZero();
	}

	/** The received (negative) or issued quantity the WebUI shows on the order BOM line. */
	@And("^the PP_Order_BOMLine (.*) has QtyDeliveredActual (.*)$")
	public void bom_line_has_qtyDeliveredActual(@NonNull final String bomLineIdentifier, @NonNull final String expectedQty)
	{
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);
		InterfaceWrapperHelper.refresh(bomLine);

		assertThat(bomLine.getQtyDeliveredActual())
				.as("PP_Order_BOMLine.QtyDeliveredActual of %s", bomLineIdentifier)
				.isEqualByComparingTo(new BigDecimal(expectedQty));
	}

	@And("^no Fact_Acct with a non-zero amount exists for PP_Cost_Collector (.*)$")
	public void no_nonZero_fact_acct(@NonNull final String costCollectorIdentifier)
	{
		final I_PP_Cost_Collector costCollector = ppCostCollectorTable.get(costCollectorIdentifier);

		final int count = queryBL.createQueryBuilder(I_Fact_Acct.class)
				.addEqualsFilter(I_Fact_Acct.COLUMNNAME_AD_Table_ID, InterfaceWrapperHelper.getTableId(I_PP_Cost_Collector.class))
				.addEqualsFilter(I_Fact_Acct.COLUMNNAME_Record_ID, costCollector.getPP_Cost_Collector_ID())
				.filter(queryBL.createCompositeQueryFilter(I_Fact_Acct.class)
						.setJoinOr()
						.addNotEqualsFilter(I_Fact_Acct.COLUMNNAME_AmtAcctDr, BigDecimal.ZERO)
						.addNotEqualsFilter(I_Fact_Acct.COLUMNNAME_AmtAcctCr, BigDecimal.ZERO))
				.create()
				.count();

		assertThat(count).as("number of Fact_Acct with a non-zero amount for PP_Cost_Collector %s", costCollectorIdentifier).isZero();
	}
}
