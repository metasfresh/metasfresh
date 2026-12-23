/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2021 metas GmbH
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

package de.metas.cucumber.stepdefs.inventory;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.common.util.time.SystemTime;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Locator_StepDefData;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.attribute.M_AttributeSetInstance_StepDefData;
import de.metas.cucumber.stepdefs.charge.C_Charge_StepDefData;
import de.metas.cucumber.stepdefs.context.SharedTestContext;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_Item_Product_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.ShipmentScheduleRecomputeRaceHarness;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.inventory.CreateVirtualInventoryWithQtyReq;
import de.metas.handlingunits.inventory.InventoryLine;
import de.metas.handlingunits.inventory.InventoryLineCountRequest;
import de.metas.handlingunits.inventory.InventoryLineHU;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.I_M_InventoryLine_HU;
import de.metas.handlingunits.model.I_M_ShipmentSchedule;
import de.metas.i18n.AdMessageKey;
import de.metas.inventory.IInventoryDAO;
import de.metas.inventory.InventoryAndLineId;
import de.metas.inventory.InventoryId;
import de.metas.inventory.InventoryLineId;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Optionals;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import de.metas.util.collections.CollectionUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import lombok.Value;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_Charge;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Inventory;
import org.compiere.model.I_M_Product;
import org.compiere.model.X_M_InventoryLine;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.cucumber.stepdefs.accounting.AccountingCucumberHelper.waitUtilPosted;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Step definitions for {@code M_Inventory} and {@code M_InventoryLine}: create, complete, reverse, and assert which inventories reference an {@code M_HU}.
 */
@RequiredArgsConstructor
public class M_Inventory_StepDef
{
	@NonNull private final InventoryService inventoryService = SpringContextHolder.instance.getBean(InventoryService.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);
	@NonNull private final IInventoryDAO inventoryDAO = Services.get(IInventoryDAO.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final M_Inventory_StepDefData inventoryTable;
	@NonNull private final M_InventoryLine_StepDefData inventoryLineTable;
	@NonNull private final M_Product_StepDefData productTable;
	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_HU_StepDefData huTable;
	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final M_Locator_StepDefData locatorTable;
	@NonNull private final M_AttributeSetInstance_StepDefData attributeSetInstanceTable;
	@NonNull private final M_HU_PI_Item_Product_StepDefData huPIItemProductTable;
	@NonNull private final M_HU_PI_StepDefData huPITable;
	@NonNull private final ShipmentScheduleRecomputeRaceHarness recomputeRaceHarness;
	@NonNull private final C_Charge_StepDefData chargeTable;

	@Given("metasfresh contains M_Inventories:")
	public void createInventories(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_Inventory.COLUMNNAME_M_Inventory_ID)
				.forEach(this::createInventory);
	}

	/**
	 * Adds one inventory line per row to an existing inventory; the inventory is not completed.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (optional) alias for the created M_InventoryLine<br>
	 *   <b>M_Inventory_ID</b> — (required, identifier-ref) the inventory header, from M_Inventory_StepDefData<br>
	 *   <b>M_Product_ID</b> — (required, identifier-ref) product, from M_Product_StepDefData or a product id<br>
	 *   <b>QtyBook</b>, <b>QtyCount</b>, <b>UOM.X12DE355</b> — (required) quantities and their UOM, e.g. "1 PCE"<br>
	 *   <b>M_Locator_ID</b> — (optional, identifier-ref) default: the default locator of the header's warehouse<br>
	 *   <b>M_AttributeSetInstance_ID</b> — (optional, identifier-ref)<br>
	 *   <b>QtyInternalUse</b> — (optional) quantity for an internal-use line<br>
	 *   <b>C_Charge_ID</b> — (optional, identifier-ref) charge from C_Charge_StepDefData; also sets InventoryType = Charge Account, which is the only type that keeps the charge; default: no charge<br>
	 *   <b>CostPrice</b> — (optional) sets IsExplicitCostPrice = Y and the line cost price; default: not explicit<br>
	 *   <b>M_HU_PI_Item_Product_ID</b>, <b>M_LU_HU_PI_ID</b> — (optional, identifier-ref)<br>
	 *   <b>M_HU_ID</b> — (identifier-ref) sets M_InventoryLine.M_HU_ID from M_HU_StepDefData; required when stock leaves (QtyCount below QtyBook); for an inbound line (QtyCount not below QtyBook) optional, and used only if the identifier already exists in M_HU_StepDefData; this step does not complete the inventory and registers no HU<br>
	 * @cucumber.depends StepDefData: M_Inventory_StepDefData, M_Product_StepDefData, M_Locator_StepDefData, C_Charge_StepDefData, M_HU_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Given metasfresh contains M_InventoriesLines:
	 *   | Identifier | M_Inventory_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | C_Charge_ID | M_HU_ID |
	 *   | line1      | inv1           | p1           | 1       | 0        | PCE          | charge1     | hu1     |
	 * </pre>
	 */
	@Given("metasfresh contains M_InventoriesLines:")
	public void addNewInventoryLines(@NonNull final io.cucumber.datatable.DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_InventoryLine.COLUMNNAME_M_InventoryLine_ID)
				.forEach(this::addNewInventoryLine);
	}

	@Given("^the inventory identified by (.*) is completed$")
	public void inventory_is_completed(@NonNull final String inventoryIdentifier)
	{
		final I_M_Inventory inventory = inventoryTable.get(inventoryIdentifier);
		inventory.setDocAction(IDocument.ACTION_Complete);
		documentBL.processEx(inventory, IDocument.ACTION_Complete, IDocument.STATUS_Completed);
	}

	/**
	 * Completes the inventory like {@code the inventory identified by ... is completed}, but keeps the completion's transaction open while the pending
	 * shipment schedule recompute pass runs; the transaction is committed after the pass. Requires the paused recompute queues.
	 * While the transaction is open, asserts that the completion is not visible outside, i.e. that the inventory is not completed in the DB yet.
	 * <p>
	 * Stands in for the completion of a long inventory batch, whose stock changes raise storage-segment flags for the recompute while the batch is
	 * still running ({@code ShipmentScheduleSegmentChangedProcessor}, mid-batch flush). The completion is held open at that point because only a
	 * commit after the recompute pass makes the race deterministic.
	 *
	 * @cucumber.stepdef
	 * @cucumber.params <b>inventoryIdentifier</b> -- the inventory's identifier in M_Inventory_StepDefData
	 * @cucumber.depends StepDefData: M_Inventory_StepDefData<br>
	 *   Given the shipment schedule recompute queues are paused
	 * @cucumber.example
	 * <pre>
	 * When the inventory identified by inventory is completed, committed only after the pending recompute ran
	 * </pre>
	 */
	@Given("the inventory identified by {word} is completed, committed only after the pending recompute ran")
	public void inventory_is_completed_committedAfterRecompute(@NonNull final String inventoryIdentifier) throws InterruptedException
	{
		final InventoryId inventoryId = inventoryTable.getId(StepDefDataIdentifier.ofString(inventoryIdentifier));

		recomputeRaceHarness.runInTransactionCommittedAfterRecompute(
				() -> {
					inventoryService.completeDocument(inventoryId);
					return null;
				},
				() -> assertThat(queryBL.createQueryBuilderOutOfTrx(I_M_Inventory.class)
						.addEqualsFilter(I_M_Inventory.COLUMNNAME_M_Inventory_ID, inventoryId)
						.addEqualsFilter(I_M_Inventory.COLUMNNAME_DocStatus, IDocument.STATUS_Completed)
						.create()
						.count())
						.as("Completed M_Inventory %s visible outside the completing transaction (it must not commit before the recompute pass ran)", inventoryId)
						.isZero());
	}

	/**
	 * Asserts that completing the given inventory is refused with the given {@code AD_Message}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_Inventory_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Then the inventory identified by count cannot be completed because of AD_Message NoUOMConversion
	 * </pre>
	 */
	@And("^the inventory identified by (.*) cannot be completed because of AD_Message (.*)$")
	public void inventory_cannot_be_completed_because_of_AD_Message(
			@NonNull final String inventoryIdentifier,
			@NonNull final String adMessage)
	{
		StepDefUtil.assertThrowsWithAdMessage(() -> inventory_is_completed(inventoryIdentifier), AdMessageKey.of(adMessage));
	}

	/**
	 * Asserts that no {@code M_Inventory} other than the given one references the given {@code M_HU}.
	 * References are found via {@link InventoryService#retrieveAllLinesForHU(HuId)}: {@code M_InventoryLine.M_HU_ID},
	 * {@code M_InventoryLine_HU}, HU assignments, and included HUs.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_Inventory_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And there is no M_Inventory for the M_HU identified by createdCU other than the inventory identified by inventory
	 * </pre>
	 * @see InventoryService#retrieveAllLinesForHU(HuId)
	 */
	@And("^there is no M_Inventory for the M_HU identified by (.*) other than the inventory identified by (.*)$")
	public void validateNoOtherInventoryForHU(@NonNull final String huIdentifier, @NonNull final String inventoryIdentifier)
	{
		final HuId huId = StepDefDataIdentifier.ofString(huIdentifier).lookupIdIn(huTable);
		final InventoryId knownInventoryId = inventoryTable.getId(inventoryIdentifier);

		final ImmutableList<InventoryId> otherInventoryIds = retrieveOtherInventoryIdsForHU(huId, knownInventoryId);
		assertThat(otherInventoryIds).as("M_Inventory_IDs (other than %s) referencing M_HU %s", knownInventoryId, huId).isEmpty();
	}

	/**
	 * Identifies the one {@code M_Inventory}, other than the given one, that references the given {@code M_HU}.
	 * Fails if there is not exactly one such inventory.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_Inventory_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the M_Inventory for the M_HU identified by looseHU other than the inventory identified by initialLoose is identified by importedDraft
	 * </pre>
	 * @see InventoryService#retrieveAllLinesForHU(HuId)
	 */
	@And("^the M_Inventory for the M_HU identified by (.*) other than the inventory identified by (.*) is identified by (.*)$")
	public void identifyOtherInventoryForHU(@NonNull final String huIdentifier, @NonNull final String knownInventoryIdentifier, @NonNull final String newInventoryIdentifier)
	{
		final HuId huId = StepDefDataIdentifier.ofString(huIdentifier).lookupIdIn(huTable);
		final InventoryId knownInventoryId = inventoryTable.getId(knownInventoryIdentifier);

		final ImmutableList<InventoryId> otherInventoryIds = retrieveOtherInventoryIdsForHU(huId, knownInventoryId);
		assertThat(otherInventoryIds).as("M_Inventory_IDs (other than %s) referencing M_HU %s", knownInventoryId, huId).hasSize(1);

		inventoryTable.put(newInventoryIdentifier, inventoryDAO.getById(otherInventoryIds.get(0)));
	}

	/**
	 * @return the distinct {@code M_Inventory_ID}s, other than {@code knownInventoryId}, whose lines reference the given {@code M_HU}
	 */
	@NonNull
	private ImmutableList<InventoryId> retrieveOtherInventoryIdsForHU(@NonNull final HuId huId, @NonNull final InventoryId knownInventoryId)
	{
		return inventoryService.retrieveAllLinesForHU(huId)
				.stream()
				.map(line -> InventoryId.ofRepoId(line.getM_Inventory_ID()))
				.filter(inventoryId -> !InventoryId.equals(inventoryId, knownInventoryId))
				.distinct()
				.collect(ImmutableList.toImmutableList());
	}

	/**
	 * Asserts that exactly the listed {@code M_InventoryLine}s, plus those of the given {@code M_Inventory}, reference the given {@code M_HU}.
	 * The order of the rows does not matter.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>DocStatus</b> — (required) status of the line's {@code M_Inventory}<br>
	 *   <b>QtyBook</b> — (required)<br>
	 *   <b>QtyCount</b> — (required)<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_Inventory_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the M_InventoryLines for the M_HU identified by createdCU other than those of the inventory identified by inventory are:
	 *   | DocStatus | QtyBook | QtyCount |
	 *   | CO        | 10      | 7        |
	 *   | CO        | 7       | 7        |
	 * </pre>
	 * @see InventoryService#retrieveAllLinesForHU(HuId)
	 */
	@And("^the M_InventoryLines for the M_HU identified by (.*) other than those of the inventory identified by (.*) are:$")
	public void validateOtherInventoryLinesForHU(@NonNull final String huIdentifier, @NonNull final String inventoryIdentifier, @NonNull final DataTable dataTable)
	{
		final HuId huId = StepDefDataIdentifier.ofString(huIdentifier).lookupIdIn(huTable);
		final InventoryId knownInventoryId = inventoryTable.getId(inventoryIdentifier);

		final List<String> actualLines = inventoryService.retrieveAllLinesForHU(huId)
				.stream()
				.filter(line -> line.getM_Inventory_ID() != knownInventoryId.getRepoId())
				.map(line -> toComparableString(
						inventoryService.getById(InventoryId.ofRepoId(line.getM_Inventory_ID())).getDocStatus().getCode(),
						line.getQtyBook(),
						line.getQtyCount()))
				.collect(ImmutableList.toImmutableList());

		final List<String> expectedLines = DataTableRows.of(dataTable)
				.stream()
				.map(row -> toComparableString(
						row.getAsString(I_M_Inventory.COLUMNNAME_DocStatus),
						row.getAsBigDecimal(I_M_InventoryLine.COLUMNNAME_QtyBook),
						row.getAsBigDecimal(I_M_InventoryLine.COLUMNNAME_QtyCount)))
				.collect(ImmutableList.toImmutableList());

		assertThat(actualLines).as("M_InventoryLines (other than those of %s) referencing M_HU %s", knownInventoryId, huId).containsExactlyInAnyOrderElementsOf(expectedLines);
	}

	/**
	 * Asserts exactly the stored {@code M_InventoryLine_HU} records of the given {@code M_Inventory}, i.e. which HUs the inventory counts and with which quantities.
	 * The quantities are compared as stored, in the record's {@code C_UOM_ID}; {@code null} compares as 0.
	 * An {@code M_InventoryLine} without {@code M_InventoryLine_HU} records contributes no row. The order of the rows does not matter.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_Product_ID</b> — (required, identifier-ref) product of the {@code M_InventoryLine} that owns the record<br>
	 *   <b>M_HU_ID</b> — (required, identifier-ref, null-allowed) {@code M_InventoryLine_HU.M_HU_ID}; {@code null} for a record without HU, a blank cell fails<br>
	 *   <b>QtyBook</b> — (required) {@code M_InventoryLine_HU.QtyBook} as stored<br>
	 *   <b>QtyCount</b> — (required) {@code M_InventoryLine_HU.QtyCount} as stored<br>
	 * @cucumber.depends StepDefData: M_Inventory_StepDefData, M_Product_StepDefData, M_HU_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the M_InventoryLine_HUs of the inventory identified by importedDraft are:
	 *   | M_Product_ID | M_HU_ID | QtyBook | QtyCount |
	 *   | product      | looseHU | 40      | 35       |
	 * </pre>
	 */
	@And("^the M_InventoryLine_HUs of the inventory identified by (.*) are:$")
	public void validateInventoryLineHUs(@NonNull final String inventoryIdentifier, @NonNull final DataTable dataTable)
	{
		final InventoryId inventoryId = inventoryTable.getId(inventoryIdentifier);

		final List<String> actualRows = retrieveStoredInventoryLineHUs(inventoryId)
				.stream()
				.map(StoredInventoryLineHU::toComparableString)
				.collect(ImmutableList.toImmutableList());

		final List<String> expectedRows = DataTableRows.of(dataTable)
				.stream()
				.map(this::extractExpectedInventoryLineHU)
				.collect(ImmutableList.toImmutableList());

		assertThat(actualRows).as("M_InventoryLine_HUs of M_Inventory %s", inventoryId).containsExactlyInAnyOrderElementsOf(expectedRows);
	}

	private String extractExpectedInventoryLineHU(@NonNull final DataTableRow row)
	{
		return toComparableString(
				row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_Product_ID).lookupIdIn(productTable),
				row.getAsIdentifier(I_M_InventoryLine_HU.COLUMNNAME_M_HU_ID).lookupIdIn(huTable),
				row.getAsBigDecimal(I_M_InventoryLine_HU.COLUMNNAME_QtyBook),
				row.getAsBigDecimal(I_M_InventoryLine_HU.COLUMNNAME_QtyCount));
	}

	/**
	 * @return the stored active {@code M_InventoryLine_HU} records of the inventory's lines, each with the product of its {@code M_InventoryLine}
	 */
	@NonNull
	private ImmutableList<StoredInventoryLineHU> retrieveStoredInventoryLineHUs(@NonNull final InventoryId inventoryId)
	{
		final Map<InventoryLineId, ProductId> productIdsByLineId = inventoryDAO.retrieveLinesForInventoryId(inventoryId)
				.stream()
				.collect(ImmutableMap.toImmutableMap(
						line -> InventoryLineId.ofRepoId(line.getM_InventoryLine_ID()),
						line -> ProductId.ofRepoId(line.getM_Product_ID())));

		return inventoryService.retrieveInventoryLineHURecords(productIdsByLineId.keySet())
				.stream()
				.map(lineHU -> StoredInventoryLineHU.of(productIdsByLineId.get(InventoryLineId.ofRepoId(lineHU.getM_InventoryLine_ID())), lineHU))
				.collect(ImmutableList.toImmutableList());
	}

	@Value(staticConstructor = "of")
	private static class StoredInventoryLineHU
	{
		@NonNull ProductId productId;
		@NonNull I_M_InventoryLine_HU lineHU;

		private String toComparableString()
		{
			return M_Inventory_StepDef.toComparableString(productId, HuId.ofRepoIdOrNull(lineHU.getM_HU_ID()), lineHU.getQtyBook(), lineHU.getQtyCount());
		}
	}

	private static String toComparableString(@NonNull final ProductId productId, @Nullable final HuId huId, @NonNull final BigDecimal qtyBook, @NonNull final BigDecimal qtyCount)
	{
		return "M_Product_ID=" + productId.getRepoId()
				+ ", M_HU_ID=" + (huId != null ? huId.getRepoId() : "null")
				+ ", " + toComparableString(qtyBook, qtyCount);
	}

	private static String toComparableString(@NonNull final String docStatus, @NonNull final BigDecimal qtyBook, @NonNull final BigDecimal qtyCount)
	{
		return "DocStatus=" + docStatus
				+ ", " + toComparableString(qtyBook, qtyCount);
	}

	private static String toComparableString(@NonNull final BigDecimal qtyBook, @NonNull final BigDecimal qtyCount)
	{
		return "QtyBook=" + qtyBook.stripTrailingZeros().toPlainString()
				+ ", QtyCount=" + qtyCount.stripTrailingZeros().toPlainString();
	}

	@Given("^the inventory identified by (.*) is reversed$")
	public void inventory_is_reversed(@NonNull final String inventoryIdentifier)
	{
		final I_M_Inventory inventory = inventoryTable.get(inventoryIdentifier);
		documentBL.processEx(inventory, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);
	}

	/**
	 * Reverses (Reverse-Correct) the inventory and stores its reversal document under a second identifier.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends M_Inventory_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Given the inventory identified by inventory_1 is reversed as inventory_1_reversal
	 * </pre>
	 */
	@Given("^the inventory identified by (.*) is reversed as (.*)$")
	public void inventory_is_reversed_as(@NonNull final String inventoryIdentifier, @NonNull final String reversalIdentifier)
	{
		inventory_is_reversed(inventoryIdentifier);

		final I_M_Inventory reversal = inventoryService.getReversalRecord(inventoryTable.getId(inventoryIdentifier));
		inventoryTable.putOrReplace(StepDefDataIdentifier.ofString(reversalIdentifier), reversal);
	}

	/**
	 * Reverses an inventory whose reversal puts its whole quantity into a new {@code M_HU}, and stores that {@code M_HU}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.depends StepDefData: M_Inventory_StepDefData, M_HU_StepDefData
	 * @cucumber.example
	 * <pre>
	 * When the inventory identified by count is reversed into the new M_HU newHU
	 * </pre>
	 */
	@Given("^the inventory identified by (.*) is reversed into the new M_HU (.*)$")
	public void inventory_is_reversed_into_new_HU(@NonNull final String inventoryIdentifier, @NonNull final String huIdentifier)
	{
		inventory_is_reversed(inventoryIdentifier);

		final I_M_Inventory inventory = inventoryTable.get(inventoryIdentifier);
		InterfaceWrapperHelper.refresh(inventory);

		final InventoryId reversalId = InventoryId.ofRepoId(inventory.getReversal_ID());
		final InventoryLine reversalLine = CollectionUtils.singleElement(inventoryService.getById(reversalId).getLines());
		final InventoryLineHU reversalLineHU = CollectionUtils.singleElement(reversalLine.getInventoryLineHUs());
		assertThat(reversalLineHU.getHuId()).as("new M_HU of the reversal").isNotNull();
		huTable.put(huIdentifier, handlingUnitsBL.getById(reversalLineHU.getHuId()));
	}

	@And("the following virtual inventory is created")
	public void createVirtualInventory(@NonNull final DataTable dataTable)
	{
		final Map<String, String> row = dataTable.asMaps().get(0);

		final String huIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_HU.COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);

		final String shipmentScheduleIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + "." + TABLECOLUMN_IDENTIFIER);
		final de.metas.inoutcandidate.model.I_M_ShipmentSchedule shipmentScheduleRecord = shipmentScheduleTable.get(shipmentScheduleIdentifier);

		final String productIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_Product.COLUMNNAME_M_Product_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_M_Product productRecord = productTable.get(productIdentifier);

		assertThat(productRecord).isNotNull();

		final I_C_UOM productUOM = uomDAO.getById(productRecord.getC_UOM_ID());

		final int qtyToBeAddedParam = DataTableUtil.extractIntForColumnName(row, "QtyToBeAdded");

		final Quantity qtyToBeAdded = Quantity.of(qtyToBeAddedParam, productUOM);

		final WarehouseId warehouseId = WarehouseId.ofRepoId(shipmentScheduleRecord.getM_Warehouse_ID());
		final OrgId orgId = OrgId.ofRepoId(shipmentScheduleRecord.getAD_Org_ID());
		final ClientId clientId = ClientId.ofRepoId(shipmentScheduleRecord.getAD_Client_ID());
		final ProductId productId = ProductId.ofRepoId(productRecord.getM_Product_ID());
		final AttributeSetInstanceId attributeSetInstanceId = AttributeSetInstanceId.ofRepoIdOrNull(shipmentScheduleRecord.getM_AttributeSetInstance_ID());

		final CreateVirtualInventoryWithQtyReq req = CreateVirtualInventoryWithQtyReq.builder()
				.clientId(clientId)
				.orgId(orgId)
				.warehouseId(warehouseId)
				.productId(productId)
				.qty(qtyToBeAdded)
				.movementDate(SystemTime.asZonedDateTime())
				.attributeSetInstanceId(attributeSetInstanceId)
				.build();

		final HuId huId = inventoryService.createInventoryForMissingQty(req);

		huTable.put(huIdentifier, InterfaceWrapperHelper.load(huId, I_M_HU.class));
	}

	@And("complete inventory with inventoryIdentifier {string}")
	public void complete_inventory(@NonNull final String identifiersString)
	{
		final List<StepDefDataIdentifier> identifiers = StepDefDataIdentifier.ofCommaSeparatedString(identifiersString);
		identifiers.forEach(identifier -> {
			final InventoryId inventoryId = inventoryTable.getId(identifier);
			inventoryService.completeDocument(inventoryId);
		});
	}

	private InventoryId createInventory(@NonNull final DataTableRow row)
	{
		final StepDefDataIdentifier warehouseIdentifier = row.getAsIdentifier(I_M_Inventory.COLUMNNAME_M_Warehouse_ID);
		final WarehouseId warehouseId = warehouseTable.getIdOptional(warehouseIdentifier)
				.orElseGet(() -> warehouseIdentifier.getAsId(WarehouseId.class));

		final I_M_Inventory inventoryRecord = newInstance(I_M_Inventory.class);
		inventoryRecord.setAD_Org_ID(StepDefConstants.ORG_ID.getRepoId());
		inventoryRecord.setM_Warehouse_ID(warehouseId.getRepoId());
		inventoryRecord.setMovementDate(row.getAsLocalDateTimestamp(I_M_Inventory.COLUMNNAME_MovementDate));
		inventoryRecord.setDocumentNo(row.getAsOptionalString(I_M_Inventory.COLUMNNAME_DocumentNo).map(StringUtils::trimBlankToNull).orElse("not_important"));
		saveRecord(inventoryRecord);

		row.getAsOptionalIdentifier().ifPresent(inventoryIdentifier -> inventoryTable.put(inventoryIdentifier, inventoryRecord));

		return InventoryId.ofRepoId(inventoryRecord.getM_Inventory_ID());
	}

	private I_M_InventoryLine addNewInventoryLine(@NonNull final DataTableRow row)
	{
		final I_M_InventoryLine inventoryLine = newInstance(I_M_InventoryLine.class);

		final I_M_Inventory inventory = inventoryTable.get(row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_Inventory_ID));
		final WarehouseId warehouseId = WarehouseId.ofRepoId(inventory.getM_Warehouse_ID());

		inventoryLine.setM_Inventory_ID(inventory.getM_Inventory_ID());

		final StepDefDataIdentifier productIdentifier = row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_Product_ID);
		final ProductId productId = productTable.getIdOptional(productIdentifier)
				.orElseGet(() -> productIdentifier.getAsId(ProductId.class));

		final LocatorId locatorId = row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_Locator_ID)
				.map(locatorTable::getId)
				.orElseGet(() -> warehouseBL.getOrCreateDefaultLocatorId(warehouseId));
		assertThat(locatorId.getWarehouseId()).as("line locator is matching header warehouse").isEqualTo(warehouseId);

		inventoryLine.setM_Locator_ID(locatorId.getRepoId());
		inventoryLine.setM_Product_ID(productId.getRepoId());

		final Quantity qtyCount = row.getAsQuantity("QtyCount", "UOM.X12DE355", uomDAO::getByX12DE355);
		final Quantity qtyBook = row.getAsQuantity("QtyBook", "UOM.X12DE355", uomDAO::getByX12DE355);
		final UomId uomId = Quantity.getCommonUomIdOfAll(qtyCount, qtyBook);
		inventoryLine.setC_UOM_ID(uomId.getRepoId());
		inventoryLine.setQtyCount(qtyCount.toBigDecimal());
		inventoryLine.setQtyBook(qtyBook.toBigDecimal());
		inventoryLine.setIsCounted(true);

		row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_AttributeSetInstance_ID)
				.map(attributeSetInstanceTable::getId)
				.ifPresent(asiId -> inventoryLine.setM_AttributeSetInstance_ID(asiId.getRepoId()));

		row.getAsOptionalBigDecimal(I_M_InventoryLine.COLUMNNAME_QtyInternalUse)
				.ifPresent(inventoryLine::setQtyInternalUse);

		row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_C_Charge_ID)
				.map(chargeTable::get)
				.ifPresent(charge -> setCharge(inventoryLine, charge));

		row.getAsOptionalBigDecimal(I_M_InventoryLine.COLUMNNAME_CostPrice)
				.ifPresent(costPrice -> {
					inventoryLine.setIsExplicitCostPrice(true);
					inventoryLine.setCostPrice(costPrice);
				});

		row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_PI_Item_Product_ID)
				.map(huPIItemProductTable::getId)
				.ifPresent(huPIItemProductId -> inventoryLine.setM_HU_PI_Item_Product_ID(huPIItemProductId.getRepoId()));
		row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_LU_HU_PI_ID)
				.map(huPITable::getId)
				.ifPresent(luPIId -> inventoryLine.setM_LU_HU_PI_ID(luPIId.getRepoId()));

		if (isInboundTrx(inventoryLine))
		{
			row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID)
					.flatMap(huTable::getIdOptional)
					.ifPresent(huId -> inventoryLine.setM_HU_ID(huId.getRepoId()));
		}
		else
		{
			final HuId huId = row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID).lookupIdIn(huTable);
			assert huId != null;
			inventoryLine.setM_HU_ID(huId.getRepoId());
		}

		saveRecord(inventoryLine);

		row.getAsOptionalIdentifier().ifPresent(identifier -> inventoryLineTable.put(identifier, inventoryLine));

		return inventoryLine;
	}

	private static void setCharge(@NonNull final I_M_InventoryLine inventoryLine, @NonNull final I_C_Charge charge)
	{
		// the charge is only kept by MInventoryLine.beforeSave for the inventory type "Charge Account"
		inventoryLine.setInventoryType(X_M_InventoryLine.INVENTORYTYPE_ChargeAccount);
		inventoryLine.setC_Charge_ID(charge.getC_Charge_ID());
	}

	private static boolean isInboundTrx(final I_M_InventoryLine inventoryLine)
	{
		return inventoryLine.getQtyCount().subtract(inventoryLine.getQtyBook()).signum() >= 0;
	}

	/**
	 * Counts {@code M_HU}s on drafted {@code M_InventoryLine}s, the same way the mobile inventory application does. The booked quantity is the current quantity of the {@code M_HU}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_InventoryLine_ID</b> — (required, identifier-ref)<br>
	 *   <b>M_HU_ID</b> — (required, identifier-ref)<br>
	 *   <b>QtyCount</b> — (required) counted quantity with UOM (e.g. "90 PCE")<br>
	 * @cucumber.depends StepDefData: M_InventoryLine_StepDefData, M_HU_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And the M_HUs are counted on M_InventoryLines:
	 *   | M_InventoryLine_ID | M_HU_ID | QtyCount |
	 *   | countLine          | hu1     | 90 PCE   |
	 *   | countLine          | hu2     | 75 PCE   |
	 * </pre>
	 */
	@And("the M_HUs are counted on M_InventoryLines:")
	public void countHUsOnInventoryLines(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::countHUOnInventoryLine);
	}

	private void countHUOnInventoryLine(@NonNull final DataTableRow row)
	{
		final InventoryAndLineId inventoryAndLineId = InventoryAndLineId.of(row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_InventoryLine_ID).lookupNotNullIn(inventoryLineTable));
		final HuId huId = row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID).lookupIdIn(huTable);
		final Quantity qtyCount = row.getAsQuantity(I_M_InventoryLine.COLUMNNAME_QtyCount, null, uomDAO::getByX12DE355);

		inventoryService.updateById(inventoryAndLineId.getInventoryId(), inventory -> inventory.updatingLineById(inventoryAndLineId.getInventoryLineId(), line -> {
			final Quantity qtyBook = handlingUnitsBL.getStorageFactory()
					.getStorage(handlingUnitsBL.getById(huId))
					.getProductStorage(line.getProductId())
					.getQty();

			return line.withCounting(InventoryLineCountRequest.builder()
					.huId(huId)
					.qtyBook(qtyBook)
					.qtyCount(qtyCount)
					.asiId(line.getAsiId())
					.build());
		}));
	}

	/**
	 * Creates a separate inventory for each row, each with one line, and completes it; waits until each inventory is posted.
	 * The row columns are those of M_Inventories (header) and M_InventoriesLines (line).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_Inventory_ID</b> — (required) identifier of the created inventory; also read as the line's header<br>
	 *   <b>MovementDate</b> — (required) header movement date<br>
	 *   <b>M_Warehouse_ID</b> — (required, identifier-ref) header warehouse<br>
	 *   <b>DocumentNo</b> — (optional) default: "not_important"<br>
	 *   <b>M_Product_ID</b>, <b>QtyBook</b>, <b>QtyCount</b>, <b>UOM.X12DE355</b>, <b>M_Locator_ID</b>, <b>M_AttributeSetInstance_ID</b>, <b>QtyInternalUse</b>, <b>M_HU_PI_Item_Product_ID</b>, <b>M_LU_HU_PI_ID</b> — as step "metasfresh contains M_InventoriesLines:"<br>
	 *   <b>C_Charge_ID</b> — (optional, identifier-ref) charge from C_Charge_StepDefData; also sets InventoryType = Charge Account, which is the only type that keeps the charge; default: no charge, the line books on the warehouse differences account<br>
	 *   <b>CostPrice</b> — (optional) sets IsExplicitCostPrice = Y and the line cost price; default: not explicit<br>
	 *   <b>M_HU_ID</b> — (identifier) required when stock leaves (QtyCount below QtyBook); for an inbound line (count gain) optional, the HU created by the completion is registered under it (M_HU_ID1 … M_HU_ID10 for several HUs)<br>
	 * @cucumber.depends StepDefData: M_Warehouse_StepDefData, M_Product_StepDefData, M_Locator_StepDefData, C_Charge_StepDefData, M_HU_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Given metasfresh contains single line completed inventories
	 *   | M_Inventory_ID | MovementDate | M_Warehouse_ID | M_Product_ID | QtyBook | QtyCount | UOM.X12DE355 | CostPrice | C_Charge_ID | M_HU_ID |
	 *   | gain1          | 2021-04-14   | wh             | P1           | 0       | 1        | PCE          | 10        | charge1     | hu1     |
	 * </pre>
	 */
	@Given("metasfresh contains single line completed inventories")
	public void addSingleLineInventories(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::addSingleLineInventory);
	}

	private I_M_InventoryLine createSingleLineInventory(@NonNull final DataTableRow row)
	{
		row.setAdditionalRowIdentifierColumnName(I_M_Inventory.COLUMNNAME_M_Inventory_ID);
		final InventoryId inventoryId = createInventory(row);
		SharedTestContext.put("inventoryId", inventoryId);

		row.setAdditionalRowIdentifierColumnName(I_M_InventoryLine.COLUMNNAME_M_InventoryLine_ID);
		final I_M_InventoryLine inventoryLine = addNewInventoryLine(row);
		SharedTestContext.put("inventoryLine", inventoryLine);
		return inventoryLine;
	}

	private void addSingleLineInventory(@NonNull final DataTableRow row) throws InterruptedException
	{
		final I_M_InventoryLine inventoryLine = createSingleLineInventory(row);
		final InventoryId inventoryId = InventoryId.ofRepoId(inventoryLine.getM_Inventory_ID());

		inventoryService.completeDocument(inventoryId);

		if (isInboundTrx(inventoryLine))
		{
			final InventoryLineId inventoryLineId = InventoryLineId.ofRepoId(inventoryLine.getM_InventoryLine_ID());
			loadInventoryLineHUs(row, inventoryId, inventoryLineId);
		}

		waitUtilPosted(TableRecordReference.of(I_M_Inventory.Table_Name, inventoryId));
	}

	/**
	 * Like {@code metasfresh contains single line completed inventories}, but expects the completion to fail.
	 * Column {@code AD_Message}: the value of the AD_Message the error must carry (checked on the exception, not on its translated text).
	 */
	@Given("metasfresh fails to complete single line inventories")
	public void failToCompleteSingleLineInventories(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::failToCompleteSingleLineInventory);
	}

	private void failToCompleteSingleLineInventory(@NonNull final DataTableRow row)
	{
		final AdMessageKey expectedAdMessage = AdMessageKey.of(row.getAsString("AD_Message"));

		final I_M_InventoryLine inventoryLine = createSingleLineInventory(row);
		final InventoryId inventoryId = InventoryId.ofRepoId(inventoryLine.getM_Inventory_ID());

		final Throwable error = catchThrowable(() -> inventoryService.completeDocument(inventoryId));
		assertThat(error).as("completing the inventory must fail").isNotNull();
		assertThat(extractAdMessages(error)).as("AD_Message of the error and its causes").contains(expectedAdMessage);
	}

	/**
	 * @return the {@code AD_Message} parameter of the error and of each of its causes that has one
	 * (set by {@link AdempiereException#AdempiereException(String, AdMessageKey, Object...)})
	 */
	private static List<AdMessageKey> extractAdMessages(@NonNull final Throwable error)
	{
		final List<AdMessageKey> adMessages = new ArrayList<>();
		for (Throwable current = error; current != null; current = current.getCause())
		{
			if (current instanceof AdempiereException)
			{
				final Object adMessage = ((AdempiereException)current).getParameter("AD_Message");
				if (adMessage instanceof AdMessageKey)
				{
					adMessages.add((AdMessageKey)adMessage);
				}
			}
		}
		return adMessages;
	}

	private void loadInventoryLineHUs(final @NotNull DataTableRow row, final InventoryId inventoryId, final InventoryLineId inventoryLineId)
	{
		final ArrayList<StepDefDataIdentifier> huIdentifiers = new ArrayList<>();
		for (int i = 1; i <= 10; i++)
		{
			if (i == 1)
			{
				Optionals.firstPresentOfSuppliers(
						() -> row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID),
						() -> row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID + "1")
				).ifPresent(huIdentifiers::add);
			}
			else
			{
				row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID + i).ifPresent(huIdentifiers::add);
			}
		}

		if (!huIdentifiers.isEmpty())
		{
			final InventoryLine inventoryLine = inventoryService.getById(inventoryId).getLineById(inventoryLineId);
			final ImmutableList<InventoryLineHU> inventoryLineHUs = inventoryLine.getInventoryLineHUs();
			assertThat(inventoryLineHUs).as("inventoryLineHUs").hasSameSizeAs(huIdentifiers);
			for (int i = 0; i < huIdentifiers.size(); i++)
			{
				final InventoryLineHU inventoryLineHU = inventoryLineHUs.get(i);
				final HuId huId = inventoryLineHU.getHuId();
				assertThat(huId).as(() -> "inventory line HU has HU set for line " + inventoryLineHU).isNotNull();
				huTable.put(huIdentifiers.get(i), handlingUnitsBL.getById(huId));
			}
		}
	}
}
