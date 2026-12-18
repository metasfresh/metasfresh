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
import de.metas.cucumber.stepdefs.context.SharedTestContext;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_Item_Product_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_PI_StepDefData;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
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
import lombok.Value;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Inventory;
import org.compiere.model.I_M_Product;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static de.metas.common.util.CoalesceUtil.coalesce;
import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.cucumber.stepdefs.accounting.AccountingCucumberHelper.waitUtilPosted;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Step definitions for {@code M_Inventory} and {@code M_InventoryLine}: create, complete, reverse, and assert which inventories reference an {@code M_HU}.
 */
@RequiredArgsConstructor
public class M_Inventory_StepDef
{
	@NonNull private final InventoryService inventoryService = SpringContextHolder.instance.getBean(InventoryService.class);
	@NonNull private final IDocumentBL documentBL = Services.get(IDocumentBL.class);
	@NonNull private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	@NonNull private final IInventoryDAO inventoryDAO = Services.get(IInventoryDAO.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);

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

	@Given("metasfresh contains M_Inventories:")
	public void createInventories(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_Inventory.COLUMNNAME_M_Inventory_ID)
				.forEach(this::createInventory);
	}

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
	 * Identifies the one {@code M_Inventory}, other than the given one, that references the given {@code M_HU},
	 * e.g. a draft created by a data import.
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
	 * The values are those persisted in the records (in the record's {@code C_UOM_ID}, not converted), read without the domain loader that would refresh {@code QtyBook} from the current HU storage.
	 * An {@code M_InventoryLine} without {@code M_InventoryLine_HU} records contributes no row. A {@code null} {@code QtyBook} or {@code QtyCount} compares as 0.
	 * The order of the rows does not matter.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_Product_ID</b> — (required, identifier-ref) product of the {@code M_InventoryLine} that owns the record<br>
	 *   <b>M_HU_ID</b> — (required, identifier-ref, null-allowed) {@code M_InventoryLine_HU.M_HU_ID}; {@code null} for a record without HU<br>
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
				.map(storedRow -> toComparableString(
						storedRow.getProductId(),
						HuId.ofRepoIdOrNull(storedRow.getLineHU().getM_HU_ID()),
						coalesce(storedRow.getLineHU().getQtyBook(), BigDecimal.ZERO),
						coalesce(storedRow.getLineHU().getQtyCount(), BigDecimal.ZERO)))
				.collect(ImmutableList.toImmutableList());

		final List<String> expectedRows = DataTableRows.of(dataTable)
				.stream()
				.map(row -> toComparableString(
						row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_Product_ID).lookupIdIn(productTable),
						row.getAsOptionalIdentifier(I_M_InventoryLine.COLUMNNAME_M_HU_ID)
								.filter(StepDefDataIdentifier::isNotNullPlaceholder)
								.map(huIdentifier -> huIdentifier.lookupIdIn(huTable))
								.orElse(null),
						row.getAsBigDecimal(I_M_InventoryLine.COLUMNNAME_QtyBook),
						row.getAsBigDecimal(I_M_InventoryLine.COLUMNNAME_QtyCount)))
				.collect(ImmutableList.toImmutableList());

		assertThat(actualRows).as("M_InventoryLine_HUs of M_Inventory %s", inventoryId).containsExactlyInAnyOrderElementsOf(expectedRows);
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
		if (productIdsByLineId.isEmpty())
		{
			return ImmutableList.of();
		}

		return queryBL.createQueryBuilder(I_M_InventoryLine_HU.class)
				.addOnlyActiveRecordsFilter()
				.addInArrayFilter(I_M_InventoryLine_HU.COLUMNNAME_M_InventoryLine_ID, productIdsByLineId.keySet())
				.orderBy(I_M_InventoryLine_HU.COLUMNNAME_M_InventoryLine_HU_ID)
				.create()
				.stream()
				.map(lineHU -> new StoredInventoryLineHU(productIdsByLineId.get(InventoryLineId.ofRepoId(lineHU.getM_InventoryLine_ID())), lineHU))
				.collect(ImmutableList.toImmutableList());
	}

	@Value
	private static class StoredInventoryLineHU
	{
		@NonNull ProductId productId;
		@NonNull I_M_InventoryLine_HU lineHU;
	}

	private static String toComparableString(@NonNull final ProductId productId, @Nullable final HuId huId, @NonNull final BigDecimal qtyBook, @NonNull final BigDecimal qtyCount)
	{
		return "M_Product_ID=" + productId.getRepoId()
				+ ", M_HU_ID=" + (huId != null ? huId.getRepoId() : "null")
				+ ", QtyBook=" + qtyBook.stripTrailingZeros().toPlainString()
				+ ", QtyCount=" + qtyCount.stripTrailingZeros().toPlainString();
	}

	private static String toComparableString(@NonNull final String docStatus, @NonNull final BigDecimal qtyBook, @NonNull final BigDecimal qtyCount)
	{
		return "DocStatus=" + docStatus
				+ ", QtyBook=" + qtyBook.stripTrailingZeros().toPlainString()
				+ ", QtyCount=" + qtyCount.stripTrailingZeros().toPlainString();
	}

	@Given("^the inventory identified by (.*) is reversed$")
	public void inventory_is_reversed(@NonNull final String inventoryIdentifier)
	{
		final I_M_Inventory inventory = inventoryTable.get(inventoryIdentifier);
		documentBL.processEx(inventory, IDocument.ACTION_Reverse_Correct, IDocument.STATUS_Reversed);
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

	@Given("metasfresh contains single line completed inventories")
	public void addSingleLineInventories(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::addSingleLineInventory);
	}

	private void addSingleLineInventory(@NonNull final DataTableRow row) throws InterruptedException
	{
		row.setAdditionalRowIdentifierColumnName(I_M_Inventory.COLUMNNAME_M_Inventory_ID);
		final InventoryId inventoryId = createInventory(row);
		SharedTestContext.put("inventoryId", inventoryId);

		row.setAdditionalRowIdentifierColumnName(I_M_InventoryLine.COLUMNNAME_M_InventoryLine_ID);
		final I_M_InventoryLine inventoryLine = addNewInventoryLine(row);
		SharedTestContext.put("inventoryLine", inventoryLine);

		inventoryService.completeDocument(inventoryId);

		if (isInboundTrx(inventoryLine))
		{
			final InventoryLineId inventoryLineId = InventoryLineId.ofRepoId(inventoryLine.getM_InventoryLine_ID());
			loadInventoryLineHUs(row, inventoryId, inventoryLineId);
		}

		waitUtilPosted(TableRecordReference.of(I_M_Inventory.Table_Name, inventoryId));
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
