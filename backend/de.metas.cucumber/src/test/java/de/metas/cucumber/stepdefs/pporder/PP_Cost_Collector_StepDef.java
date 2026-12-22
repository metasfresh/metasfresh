/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2022 metas GmbH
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
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.accounting.AccountingCucumberHelper;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.pporder.api.IHUPPCostCollectorBL;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_Fact_Acct;
import org.compiere.model.I_M_Product;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorBL;
import org.eevolution.api.PPCostCollectorId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.X_PP_Cost_Collector;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static org.assertj.core.api.Assertions.*;
import static org.eevolution.model.I_PP_Cost_Collector.COLUMNNAME_CostCollectorType;
import static org.eevolution.model.I_PP_Cost_Collector.COLUMNNAME_DocStatus;
import static org.eevolution.model.I_PP_Cost_Collector.COLUMNNAME_M_Product_ID;
import static org.eevolution.model.I_PP_Cost_Collector.COLUMNNAME_MovementQty;
import static org.eevolution.model.I_PP_Cost_Collector.COLUMNNAME_PP_Cost_Collector_ID;

@RequiredArgsConstructor
public class PP_Cost_Collector_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	private final IPPCostCollectorBL ppCostCollectorBL = Services.get(IPPCostCollectorBL.class);
	@NonNull private final IHUPPCostCollectorBL huPPCostCollectorBL = Services.get(IHUPPCostCollectorBL.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final PP_Cost_Collector_StepDefData ppCostCollectorTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final PP_Order_BOMLine_StepDefData bomLineTable;
	@NonNull private final M_HU_StepDefData huTable;


	/**
	 * Asserts that the production order has no active, completed or closed cost collector of the given type.
	 * Use it to prove that a cost collector type was NOT booked (e.g. the cost-difference distribution
	 * {@code CostDifferenceDistribution}), which the balance of the order's accounting cannot tell when the
	 * amount would have been 0.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And no PP_Cost_Collector of type CostDifferenceDistribution exists for PP_Order ppOrder
	 * </pre>
	 *
	 * @param costCollectorTypeName {@link CostCollectorType} enum name
	 * @param ppOrderIdentifier identifier of the production order
	 */
	@And("^no PP_Cost_Collector of type (.*) exists for PP_Order (.*)$")
	public void no_PP_Cost_Collector_of_type_exists(@NonNull final String costCollectorTypeName, @NonNull final String ppOrderIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final CostCollectorType type = CostCollectorType.valueOf(costCollectorTypeName);

		final int count = queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(COLUMNNAME_CostCollectorType, type.getCode())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_IsActive, true)
				.addInArrayFilter(COLUMNNAME_DocStatus, X_PP_Cost_Collector.DOCSTATUS_Completed, X_PP_Cost_Collector.DOCSTATUS_Closed)
				.create()
				.count();

		assertThat(count)
				.as("number of completed/closed PP_Cost_Collector of type %s for PP_Order %s (PP_Order_ID=%s)", type, ppOrderIdentifier, ppOrder.getPP_Order_ID())
				.isZero();
	}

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
				.addEqualsFilter(COLUMNNAME_CostCollectorType, type.getCode())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_IsActive, true)
				.addInArrayFilter(COLUMNNAME_DocStatus, X_PP_Cost_Collector.DOCSTATUS_Completed, X_PP_Cost_Collector.DOCSTATUS_Closed)
				.create()
				.count();

		assertThat(count)
				.as("number of completed or closed PP_Cost_Collector of type %s for PP_Order %s (PP_Order_ID=%s)", type, ppOrderIdentifier, ppOrder.getPP_Order_ID())
				.isEqualTo(expectedCount);
	}

	/**
	 * Loads PP_Cost_Collector records from the database by matching the given DataTable rows,
	 * with a timeout to account for asynchronous cost collector creation.
	 *
	 * <p>Each DataTable row describes one PP_Cost_Collector to load and assert. The step waits up to
	 * {@code timeoutSec} for the record to appear in the database, then verifies its properties match
	 * the expected values.
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code PP_Cost_Collector_ID.Identifier} — identifier to store the loaded record (for later reference)</li>
	 *   <li>{@code PP_Order_ID.Identifier} — identifier of the parent production order</li>
	 *   <li>{@code MovementQty} — expected movement quantity (must match the loaded record)</li>
	 *   <li>{@code DocStatus} — expected document status, e.g. "Drafted" or "Completed" (must match the loaded record)</li>
	 * </ul>
	 *
	 * <p>Optional columns:
	 * <ul>
	 *   <li>{@code M_Product_ID.Identifier} — identifier of the product; used to disambiguate when a single PP_Order
	 *   has multiple cost collectors with the same DocStatus (e.g., one for component issue and one for finished-good
	 *   receipt). If omitted, only PP_Order_ID and DocStatus are used to match the record.</li>
	 *   <li>{@code CostCollectorType} — (optional) {@link CostCollectorType} enum name; narrows the match when one
	 *   PP_Order has several completed cost collectors for the same product.</li>
	 *   <li>{@code Reversal_ID.Identifier} — (optional) identifier of an already-known PP_Cost_Collector;
	 *   matches the record whose {@code Reversal_ID} points to it. Needed to tell a reversed cost collector
	 *   apart from its reversal: both carry the same PP_Order_ID/M_Product_ID/CostCollectorType/DocStatus
	 *   ('RE'), so those columns alone match two rows.</li>
	 * </ul>
	 *
	 * <p>Example:
	 * <pre>
	 * And after not more than 5s, PP_Cost_Collector are found:
	 *   | PP_Cost_Collector_ID.Identifier | PP_Order_ID.Identifier | M_Product_ID.Identifier | MovementQty | DocStatus |
	 *   | cc_1                            | order_1                | product_fg              | 100         | Completed |
	 *   | cc_2                            | order_1                | product_comp            | -50         | Drafted   |
	 * </pre>
	 *
	 * @param timeoutSec maximum seconds to wait for each PP_Cost_Collector record to appear
	 * @param dataTable the table defining PP_Cost_Collector records to load and assert
	 * @throws InterruptedException if the wait is interrupted
	 */
	@And("^after not more than (.*)s, PP_Cost_Collector are found:$")
	public void load_PP_Cost_Collector(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		for (final Map<String, String> tableRow : dataTable.asMaps())
		{
			StepDefUtil.tryAndWait(timeoutSec, 500, () -> loadPPCostCollector(tableRow));

			final String ppCostCollectorIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_PP_Cost_Collector_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_PP_Cost_Collector ppCostCollector = ppCostCollectorTable.get(ppCostCollectorIdentifier);
			assertThat(ppCostCollector).isNotNull();

			final String productIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, COLUMNNAME_M_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
			if (productIdentifier != null)
			{
				final I_M_Product product = productTable.get(productIdentifier);
				assertThat(product).isNotNull();
				assertThat(ppCostCollector.getM_Product_ID()).isEqualTo(product.getM_Product_ID());
			}

			final BigDecimal movementQty = DataTableUtil.extractBigDecimalForColumnName(tableRow, COLUMNNAME_MovementQty);
			final String status = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_DocStatus);

			assertThat(ppCostCollector.getMovementQty()).isEqualTo(movementQty);
			assertThat(ppCostCollector.getDocStatus()).isEqualTo(status);

			final String costCollectorTypeName = DataTableUtil.extractStringOrNullForColumnName(tableRow, COLUMNNAME_CostCollectorType);
			if (costCollectorTypeName != null)
			{
				assertThat(ppCostCollector.getCostCollectorType()).isEqualTo(CostCollectorType.valueOf(costCollectorTypeName).getCode());
			}
		}
	}

	/**
	 * Loads a single PP_Cost_Collector record from the database by matching the given table row.
	 *
	 * <p>Queries for a PP_Cost_Collector matching the PP_Order_ID and DocStatus from the row.
	 * If a product identifier is provided, further filters by product to disambiguate when one order
	 * has multiple cost collectors with the same status. Stores the found record in the
	 * {@code ppCostCollectorTable} for later reference.
	 *
	 * @param tableRow a single DataTable row with required columns:
	 *        {@code PP_Order_ID.Identifier}, {@code DocStatus}, and optional {@code M_Product_ID.Identifier}
	 * @return {@code true} if the record was found and stored; {@code false} if not found (caller will retry)
	 */
	@NonNull
	private Boolean loadPPCostCollector(@NonNull final Map<String, String> tableRow)
	{
		final String ppOrderIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_PP_Order.COLUMNNAME_PP_Order_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		final String status = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_DocStatus);

		final IQueryBuilder<I_PP_Cost_Collector> queryBuilder = queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(COLUMNNAME_DocStatus, status);

		// When a single order has several cost collectors with the same DocStatus (e.g. a component issue
		// and a finished-good receipt), disambiguate by the product so each row matches exactly one record.
		final String productIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, COLUMNNAME_M_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (productIdentifier != null)
		{
			queryBuilder.addEqualsFilter(COLUMNNAME_M_Product_ID, productTable.get(productIdentifier).getM_Product_ID());
		}

		final String costCollectorTypeName = DataTableUtil.extractStringOrNullForColumnName(tableRow, COLUMNNAME_CostCollectorType);
		if (costCollectorTypeName != null)
		{
			queryBuilder.addEqualsFilter(COLUMNNAME_CostCollectorType, CostCollectorType.valueOf(costCollectorTypeName).getCode());
		}

		// Disambiguate a reversed cost collector from its reversal: both share PP_Order_ID/M_Product_ID/
		// CostCollectorType/DocStatus ('RE'), so match the one whose Reversal_ID points to the given record.
		final String reversalRefIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, I_PP_Cost_Collector.COLUMNNAME_Reversal_ID + "." + TABLECOLUMN_IDENTIFIER);
		if (reversalRefIdentifier != null)
		{
			final I_PP_Cost_Collector reversalRef = ppCostCollectorTable.get(reversalRefIdentifier);
			queryBuilder.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_Reversal_ID, reversalRef.getPP_Cost_Collector_ID());
		}

		final Optional<I_PP_Cost_Collector> ppCostCollector = queryBuilder
				.create()
				.firstOnlyOptional(I_PP_Cost_Collector.class);

		if (!ppCostCollector.isPresent())
		{
			return false;
		}

		final String ppCostCollectorIdentifier = DataTableUtil.extractStringForColumnName(tableRow, COLUMNNAME_PP_Cost_Collector_ID + "." + TABLECOLUMN_IDENTIFIER);
		ppCostCollectorTable.put(ppCostCollectorIdentifier, ppCostCollector.get());

		return true;
	}

	/**
	 * Reverses (Reverse-Correct) the given PP_Cost_Collector and stores the resulting reversal
	 * cost collector under a new identifier.
	 *
	 * @param identifier identifier of the already-completed PP_Cost_Collector to reverse
	 * @param reversalIdentifier identifier under which the reversal PP_Cost_Collector is stored
	 */
	@And("^the PP_Cost_Collector identified by (.*) is reversed as (.*)$")
	public void reverseCostCollector(@NonNull final String identifier, @NonNull final String reversalIdentifier)
	{
		final I_PP_Cost_Collector costCollector = ppCostCollectorTable.get(identifier);
		InterfaceWrapperHelper.refresh(costCollector);
		documentBL.processEx(costCollector, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);

		final PPCostCollectorId reversalId = PPCostCollectorId.ofRepoId(costCollector.getReversal_ID());
		final I_PP_Cost_Collector reversal = ppCostCollectorBL.getById(reversalId);
		ppCostCollectorTable.put(reversalIdentifier, reversal);
	}

	/**
	 * Asserts that the given PP_Cost_Collector's accounting posting was REJECTED with an error whose
	 * message contains the given fragment — i.e. it reached {@code Posted='E'} rather than posting.
	 * <p>
	 * Used to verify the co-product cost-distribution guard: when the co-products' distribution percent sums to
	 * more than 100% of the order's total inbound costs, the cost-collector posting throws (naming the offending
	 * product(s) and the sum) instead of persisting a negative main-product cost. The document itself stays
	 * completed (its physical receipt already happened); only its GL posting fails.
	 *
	 * @param identifier    identifier of a PP_Cost_Collector loaded earlier in the scenario
	 * @param errorFragment a substring the posting error message must contain
	 */
	@And("^the PP_Cost_Collector identified by (.*) was rejected at posting with error containing (.*)$")
	public void costCollector_rejected_at_posting(
			@NonNull final String identifier,
			@NonNull final String errorFragment)
	{
		final I_PP_Cost_Collector costCollector = ppCostCollectorTable.get(identifier);
		final TableRecordReference recordRef = TableRecordReference.of(costCollector);

		assertThatThrownBy(() -> AccountingCucumberHelper.waitUtilPosted(recordRef))
				.as("posting of PP_Cost_Collector " + identifier + " must be rejected (Posted='E')")
				.hasMessageContaining(errorFragment);
	}

	@And("validate I_PP_Cost_Collector")
	public void validate_cost_collector(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> tableRows = dataTable.asMaps();
		for (final Map<String, String> tableRow : tableRows)
		{
			final String orderIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_PP_Order.COLUMNNAME_PP_Order_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_PP_Order order = ppOrderTable.get(orderIdentifier);

			final String productIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_PP_Order.COLUMNNAME_M_Product_ID + "." + StepDefConstants.TABLECOLUMN_IDENTIFIER);
			final I_M_Product product = productTable.get(productIdentifier);

			final BigDecimal movementQty = DataTableUtil.extractBigDecimalForColumnName(tableRow, COLUMNNAME_MovementQty);

			final String bomLineIdentifier = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_PP_Order_BOMLine bomLine = bomLineIdentifier != null ? bomLineTable.get(bomLineIdentifier) : null;

			final I_PP_Cost_Collector costCollector = queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
					.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_ID, order.getPP_Order_ID())
					.addEqualsFilter(I_PP_Order.COLUMNNAME_M_Product_ID, product.getM_Product_ID())
					.orderBy(I_PP_Cost_Collector.COLUMNNAME_Created)
					.create()
					.first();

			assertThat(costCollector).isNotNull();
			assertThat(costCollector.isProcessed()).isEqualTo(true);
			assertThat(costCollector.getMovementQty()).isEqualTo(movementQty);
			if (bomLine != null)
			{
				assertThat(costCollector.getPP_Order_BOMLine_ID()).isEqualTo(bomLine.getPP_Order_BOMLine_ID());
			}
		}
	}

	/**
	 * Asserts that all ActivityControl cost collectors of the given PP_Order post gracefully with no accounting facts.
	 *
	 * <p>Closing a manufacturing order reports its not-yet-started routing activities, which creates one
	 * ActivityControl cost collector per activity (see {@code closeAllActivities}). When the activity's resource
	 * carries no cost product - e.g. the "no resource" placeholder - there is no activity cost to book, so each
	 * such cost collector must still post successfully ({@code Posted='Y'}) and produce zero Fact_Acct rows
	 * instead of failing the posting pipeline.
	 *
	 * @param timeoutSec maximum seconds to wait for the cost collectors to appear and to become posted
	 * @param ppOrderIdentifier identifier of the parent production order (must be closed beforehand)
	 */
	@And("^after not more than (.*)s, all ActivityControl PP_Cost_Collector for PP_Order (.*) are posted with no Fact_Acct$")
	public void activityControlCostCollectors_arePostedWithNoFacts(
			final int timeoutSec,
			@NonNull final String ppOrderIdentifier) throws InterruptedException
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);
		assertThat(ppOrder).isNotNull();

		StepDefUtil.tryAndWait(timeoutSec, 500, () -> !queryCompletedActivityControlCostCollectors(ppOrder).isEmpty());

		final List<I_PP_Cost_Collector> activityControlCostCollectors = queryCompletedActivityControlCostCollectors(ppOrder);
		assertThat(activityControlCostCollectors).as("ActivityControl cost collectors for the closed PP_Order").isNotEmpty();

		final ImmutableSet<TableRecordReference> recordRefs = activityControlCostCollectors.stream()
				.map(TableRecordReference::of)
				.collect(ImmutableSet.toImmutableSet());

		// Posting must succeed for every ActivityControl cost collector.
		AccountingCucumberHelper.waitUtilPosted(recordRefs);

		// A no-cost ActivityControl cost collector must post zero Fact_Acct rows (graceful no-op).
		for (final TableRecordReference recordRef : recordRefs)
		{
			final int factAcctCount = queryBL.createQueryBuilder(I_Fact_Acct.class)
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_AD_Table_ID, recordRef.getAD_Table_ID())
					.addEqualsFilter(I_Fact_Acct.COLUMNNAME_Record_ID, recordRef.getRecord_ID())
					.create()
					.count();
			assertThat(factAcctCount).as("Fact_Acct rows for ActivityControl cost collector " + recordRef.getRecord_ID()).isZero();
		}
	}

	@NonNull
	private List<I_PP_Cost_Collector> queryCompletedActivityControlCostCollectors(@NonNull final I_PP_Order ppOrder)
	{
		return queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_ID, ppOrder.getPP_Order_ID())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_CostCollectorType, X_PP_Cost_Collector.COSTCOLLECTORTYPE_ActivityControl)
				.addEqualsFilter(COLUMNNAME_DocStatus, IDocument.STATUS_Completed)
				.create()
				.list(I_PP_Cost_Collector.class);
	}

	/**
	 * Asserts the current {@code DocStatus} (e.g. CO, RE) of the given cost collector, read fresh from the DB.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Cost_Collector identified by receipt1 has DocStatus CO
	 * </pre>
	 */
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
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And reversing the PP_Cost_Collector identified by receipt1 fails with an error containing M_Locator_ID mismatch between HU and cost collector
	 * </pre>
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

	/**
	 * Asserts that no PP_Cost_Collector of any type or status exists on the given order line.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And no PP_Cost_Collector exists for PP_Order_BOMLine reworkBomLine
	 * </pre>
	 */
	@And("^no PP_Cost_Collector exists for PP_Order_BOMLine (.*)$")
	public void no_cost_collector_for_bom_line(@NonNull final String bomLineIdentifier)
	{
		final I_PP_Order_BOMLine bomLine = bomLineTable.get(bomLineIdentifier);

		final int count = queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_BOMLine_ID, bomLine.getPP_Order_BOMLine_ID())
				.create()
				.count();

		assertThat(count).as("number of PP_Cost_Collectors on PP_Order_BOMLine %s", bomLineIdentifier).isZero();
	}

	/**
	 * Asserts that the given cost collector has no Fact_Acct with a non-zero debit or credit.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And no Fact_Acct with a non-zero amount exists for PP_Cost_Collector issue1
	 * </pre>
	 */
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

	/**
	 * Finds the one completed component issue ({@code issue}) or co-/by-product receipt ({@code receipt}, type MixVariance, negative MovementQty)
	 * cost collector of the given order line with the given MovementQty and registers it under the given identifier.
	 * The optional {@code besides} list (comma-separated identifiers) leaves out collectors already identified, for a line with several
	 * completed collectors of the same quantity.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the receipt PP_Cost_Collector on PP_Order_BOMLine reworkBomLine with MovementQty -10 besides receipt1 is identified by receipt2
	 * </pre>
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
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the co-product HU received on PP_Order_BOMLine reworkBomLine by the cost collector with MovementQty -10 is identified by reworkHU1
	 * </pre>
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
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the PP_Order_BOMLine reworkBomLine has 2 completed receipt PP_Cost_Collectors
	 * </pre>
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
		final I_PP_Order_BOMLine bomLine = bomLineTable.get(bomLineIdentifier);

		return queryBL.createQueryBuilder(I_PP_Cost_Collector.class)
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_PP_Order_BOMLine_ID, bomLine.getPP_Order_BOMLine_ID())
				.addEqualsFilter(I_PP_Cost_Collector.COLUMNNAME_CostCollectorType, costCollectorType.getCode())
				.addInArrayFilter(I_PP_Cost_Collector.COLUMNNAME_DocStatus, X_PP_Cost_Collector.DOCSTATUS_Completed, X_PP_Cost_Collector.DOCSTATUS_Closed);
	}
}
