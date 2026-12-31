/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2023 metas GmbH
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

package de.metas.cucumber.stepdefs.hu;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import de.metas.JsonObjectMapperHolder;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.handlingunits.JsonClearanceStatus;
import de.metas.common.handlingunits.JsonGetSingleHUResponse;
import de.metas.common.handlingunits.JsonHU;
import de.metas.common.handlingunits.JsonHUAttributeCodeAndValues;
import de.metas.common.handlingunits.JsonHUAttributesRequest;
import de.metas.common.handlingunits.JsonHUType;
import de.metas.common.handlingunits.JsonSetClearanceStatusRequest;
import de.metas.common.rest_api.common.JsonMetasfreshId;
import de.metas.common.util.EmptyUtil;
import de.metas.common.util.time.SystemTime;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.M_Locator_StepDefData;
import de.metas.cucumber.stepdefs.M_Product_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.StepDefUtil;
import de.metas.cucumber.stepdefs.context.SharedTestContext;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.inventory.M_InventoryLine_StepDefData;
import de.metas.cucumber.stepdefs.inventory.M_Inventory_StepDefData;
import de.metas.cucumber.stepdefs.warehouse.M_Warehouse_StepDefData;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.HuPackingInstructionsVersionId;
import de.metas.handlingunits.IHUContext;
import de.metas.handlingunits.IHUContextFactory;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.impl.AllocationUtils;
import de.metas.handlingunits.allocation.impl.HUListAllocationSourceDestination;
import de.metas.handlingunits.allocation.impl.HULoader;
import de.metas.handlingunits.allocation.impl.LULoader;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.allocation.transfer.impl.LUTUProducerDestination;
import de.metas.handlingunits.hutransaction.IHUTrxBL;
import de.metas.handlingunits.inout.returns.ReturnsServiceFacade;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.internaluse.HUInternalUseInventoryCreateRequest;
import de.metas.handlingunits.inventory.internaluse.HUInternalUseInventoryCreateResponse;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_HU_QRCode;
import de.metas.handlingunits.model.I_M_HU_QRCode_Assignment;
import de.metas.handlingunits.model.I_M_HU_Storage;
import de.metas.handlingunits.model.I_M_HU_Trace;
import de.metas.handlingunits.model.I_M_Picking_Candidate;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.movement.api.IHUMovementBL;
import de.metas.handlingunits.rest_api.HandlingUnitsService;
import de.metas.handlingunits.storage.IHUProductStorage;
import de.metas.inventory.InventoryLineId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.X12DE355;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.model.PlainContextAware;
import org.adempiere.warehouse.LocatorId;
import org.assertj.core.api.SoftAssertions;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_InventoryLine;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.model.X_M_InventoryLine;
import org.compiere.util.DB;
import org.jetbrains.annotations.NotNull;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static de.metas.cucumber.stepdefs.StepDefConstants.HU_ATTR_LOT_NUMBER;
import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.handlingunits.model.I_M_HU.COLUMNNAME_ClearanceNote;
import static de.metas.handlingunits.model.I_M_HU.COLUMNNAME_ClearanceStatus;
import static de.metas.handlingunits.model.I_M_HU.COLUMNNAME_HUStatus;
import static de.metas.handlingunits.model.I_M_HU.COLUMNNAME_IsActive;
import static de.metas.handlingunits.model.I_M_HU.COLUMNNAME_M_HU_ID;
import static de.metas.handlingunits.model.I_M_HU.COLUMNNAME_M_HU_Item_Parent_ID;
import static de.metas.handlingunits.model.I_M_HU.COLUMN_M_HU_Item_Parent_ID;
import static de.metas.handlingunits.model.I_M_HU_Item_Storage.COLUMNNAME_Qty;
import static de.metas.handlingunits.model.I_M_HU_PI_Item.COLUMNNAME_M_HU_PI_Item_ID;
import static de.metas.handlingunits.model.I_M_HU_PI_Item_Product.COLUMNNAME_M_HU_PI_Item_Product_ID;
import static de.metas.handlingunits.model.I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_ID;
import static de.metas.handlingunits.model.I_M_HU_PI_Version.COLUMNNAME_M_HU_PI_Version_ID;
import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_M_Inventory.COLUMNNAME_MovementDate;
import static org.compiere.model.I_M_Inventory.COLUMNNAME_M_Inventory_ID;
import static org.compiere.model.I_M_Locator.COLUMNNAME_M_Locator_ID;
import static org.compiere.model.I_M_Product.COLUMNNAME_M_Product_ID;

@RequiredArgsConstructor
public class M_HU_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);

	private final InventoryService inventoryService = SpringContextHolder.instance.getBean(InventoryService.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	private final IHUTrxBL huTrxBL = Services.get(IHUTrxBL.class);
	@NonNull private final IHUMovementBL huMovementBL = Services.get(IHUMovementBL.class);
	private final ReturnsServiceFacade returnsServiceFacade = SpringContextHolder.instance.getBean(ReturnsServiceFacade.class);

	private final C_BPartner_StepDefData bpartnerTable;
	private final C_BPartner_Location_StepDefData bpLocationTable;
	private final M_Product_StepDefData productTable;
	private final M_HU_StepDefData huTable;
	private final M_HU_PI_Item_Product_StepDefData huPiItemProductTable;
	private final M_HU_PI_Item_StepDefData huPiItemTable;
	private final M_HU_PI_Version_StepDefData huPiVersionTable;
	private final M_HU_PI_StepDefData huPiTable;
	private final M_InventoryLine_StepDefData inventoryLineTable;
	@NonNull private final M_Inventory_StepDefData inventoryTable;
	private final M_Locator_StepDefData locatorTable;
	private final M_Warehouse_StepDefData warehouseTable;
	private final M_HU_QRCode_StepDefData qrCodesTable;
	private final TestContext restTestContext;

	private final HandlingUnitsService handlingUnitsService = SpringContextHolder.instance.getBean(HandlingUnitsService.class);

	/**
	 * @cucumber.stepdef
	 * @cucumber.columns (none — no DataTable)
	 * @cucumber.example
	 * <pre>
	 * And all the hu data is reset
	 * </pre>
	 */
	@And("all the hu data is reset")
	public void reset_data()
	{
		DB.executeUpdateAndThrowExceptionOnFail("TRUNCATE TABLE m_hu cascade", ITrx.TRXNAME_None);
	}

	/**
	 * Validate M_HU records by identifier. Uses SoftAssertions to check all columns before failing.
	 * Also validates M_HU_Storage (product/qty) if M_Product_ID or Qty columns are present.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required) alias from M_HU_StepDefData<br>
	 *   <b>M_HU_Parent</b> — (optional, identifier-ref) if set, loads the single child HU of this parent and re-stores it under Identifier<br>
	 *   <b>M_HU_PI_ID</b> — (optional, identifier-ref or literal ID) expected packing instructions<br>
	 *   <b>M_HU_PI_Version_ID</b> — (optional, identifier-ref or literal ID) expected PI version<br>
	 *   <b>M_Locator_ID</b> — (optional, identifier-ref) expected locator<br>
	 *   <b>M_HU_PI_Item_Product_ID</b> — (optional, identifier-ref) expected PI item product<br>
	 *   <b>HUStatus</b> — (optional) expected HU status: P, A, D, S, E, I<br>
	 *   <b>ClearanceStatus</b> — (optional) expected clearance status: C, L, Q, P<br>
	 *   <b>ClearanceNote</b> — (optional) expected clearance note text<br>
	 *   <b>C_BPartner_ID</b> — (optional, identifier-ref or null) expected business partner; use "null" for no BPartner<br>
	 *   <b>C_BPartner_Location_ID</b> — (optional, identifier-ref or null) expected BP location; use "null" for no location<br>
	 *   <b>M_Product_ID</b> — (optional, identifier-ref) validates M_HU_Storage product<br>
	 *   <b>Qty</b> — (optional) validates M_HU_Storage qty with UOM, format "10 PCE"<br>
	 *   <b>IsAggregate</b> — (optional) true/false, checks if HU is aggregate<br>
	 *   <b>QtyTUs</b> — (optional) expected TU count (for aggregate HUs)<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_HU_PI_StepDefData, M_HU_PI_Version_StepDefData, M_HU_PI_Item_Product_StepDefData, M_Locator_StepDefData, M_Product_StepDefData, C_BPartner_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And validate M_HUs:
	 *   | Identifier | HUStatus | M_Product_ID | Qty    | M_Locator_ID |
	 *   | vhu_1      | A        | product_1    | 10 PCE | locator_1    |
	 * </pre>
	 */
	@And("validate M_HUs:")
	public void validate_M_HUs(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_M_HU_ID)
				.forEach(this::validate_M_HU);
	}

	private void validate_M_HU(@NonNull final DataTableRow row)
	{
		final SoftAssertions softly = new SoftAssertions();

		//
		// Load the actual HU
		final StepDefDataIdentifier huIdentifier = row.getAsIdentifier();
		final StepDefDataIdentifier parentHUIdentifier = row.getAsOptionalIdentifier("M_HU_Parent").orElse(null);
		if (parentHUIdentifier != null && parentHUIdentifier.isNotNullPlaceholder())
		{
			final HuId parentHUId = huTable.getId(parentHUIdentifier);
			final I_M_HU currentHU = getSingleIncludedHU(parentHUId);
			huTable.putOrReplace(huIdentifier, currentHU);
		}
		// Load it again, because the one from the table still has the parent item (e.g. the number of TUs) which it had when it was first used
		final I_M_HU hu = handlingUnitsBL.getById(huTable.getId(huIdentifier));
		SharedTestContext.put("hu", hu);

		//
		// Test it:
		//

		if (parentHUIdentifier != null && parentHUIdentifier.isNullPlaceholder())
		{
			softly.assertThat(hu.getM_HU_Item_Parent_ID()).as("M_HU_Item_Parent_ID").isLessThanOrEqualTo(0);
		}

		row.getAsOptionalIdentifier(COLUMNNAME_M_HU_PI_ID)
				.map(identifier -> huPiTable.getIdOptional(identifier)
						.orElseGet(() -> identifier.getAsId(HuPackingInstructionsId.class)))
				.ifPresent(piId -> softly.assertThat(handlingUnitsBL.getEffectivePackingInstructionsId(hu)).as("M_HU_PI_ID").isEqualTo(piId));
		row.getAsOptionalIdentifier(COLUMNNAME_M_HU_PI_Version_ID)
				.map(identifier -> huPiVersionTable.getIdOptional(identifier)
						.orElseGet(() -> identifier.getAsId(HuPackingInstructionsVersionId.class)))
				.ifPresent(piVersionId -> softly.assertThat(handlingUnitsBL.getEffectivePIVersion(hu).getM_HU_PI_Version_ID()).as("M_HU_PI_Version_ID").isEqualTo(piVersionId.getRepoId()));

		row.getAsOptionalIdentifier(COLUMNNAME_M_Locator_ID)
				.ifPresent(locatorIdentifier -> {
					final LocatorId locatorId = locatorTable.getId(locatorIdentifier);
					softly.assertThat(hu.getM_Locator_ID()).as("M_Locator_ID").isEqualTo(locatorId.getRepoId());
				});

		row.getAsOptionalIdentifier(COLUMNNAME_M_HU_PI_Item_Product_ID)
				.ifPresent(huPiItemProductIdentifier -> {
					final HUPIItemProductId huPiItemProductId = huPiItemProductTable.getId(huPiItemProductIdentifier);
					softly.assertThat(hu.getM_HU_PI_Item_Product_ID()).as("M_HU_PI_Item_Product_ID").isEqualTo(huPiItemProductId.getRepoId());
				});

		row.getAsOptionalString(COLUMNNAME_HUStatus)
				.ifPresent(huStatus -> softly.assertThat(hu.getHUStatus()).as("HUStatus").isEqualTo(huStatus));

		row.getAsOptionalString(COLUMNNAME_ClearanceStatus)
				.ifPresent(clearanceStatus -> softly.assertThat(hu.getClearanceStatus()).as("ClearanceStatus").isEqualTo(clearanceStatus));
		row.getAsOptionalString(COLUMNNAME_ClearanceNote)
				.ifPresent(clearanceNote -> softly.assertThat(hu.getClearanceNote()).as("ClearanceNote").isEqualTo(clearanceNote));

		row.getAsOptionalIdentifier(I_M_HU.COLUMNNAME_C_BPartner_ID)
				.ifPresent(bpartnerIdentifier -> {
					if (bpartnerIdentifier.isNullPlaceholder())
					{
						softly.assertThat(hu.getC_BPartner_ID()).as("C_BPartner_ID").isLessThanOrEqualTo(0);
					}
					else
					{
						final int expectedBPartnerId = bpartnerTable.getOptional(bpartnerIdentifier)
								.map(bp -> bp.getC_BPartner_ID())
								.orElseGet(bpartnerIdentifier::getAsInt);
						softly.assertThat(hu.getC_BPartner_ID()).as("C_BPartner_ID").isEqualTo(expectedBPartnerId);
					}
				});

		row.getAsOptionalIdentifier(I_M_HU.COLUMNNAME_C_BPartner_Location_ID)
				.ifPresent(bpLocationIdentifier -> {
					if (bpLocationIdentifier.isNullPlaceholder())
					{
						softly.assertThat(hu.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID").isLessThanOrEqualTo(0);
					}
					else
					{
						softly.assertThat(hu.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID").isEqualTo(bpLocationIdentifier.getAsInt());
					}
				});

		final ProductId singleProductId = row.getAsOptionalIdentifier("M_Product_ID").map(productTable::getId).orElse(null);
		final Quantity singleQty = row.getAsOptionalQuantity("Qty", uomDAO::getByX12DE355).orElse(null);
		if (singleProductId != null || singleQty != null)
		{
			final HuId huId = HuId.ofRepoId(hu.getM_HU_ID());
			final I_M_HU_Storage huStorage = getSingleHUStorageRecord(huId).orElse(null);
			softly.assertThat(huStorage).as("HUStorage").isNotNull();
			if (huStorage != null)
			{
				if (singleProductId != null)
				{
					softly.assertThat(huStorage.getM_Product_ID()).as("M_Product_ID").isEqualTo(singleProductId.getRepoId());
				}
				if (singleQty != null)
				{
					softly.assertThat(huStorage.getQty()).as("Qty").isEqualTo(singleQty.toBigDecimal());
					softly.assertThat(huStorage.getC_UOM_ID()).as("C_UOM_ID").isEqualTo(singleQty.getUomId().getRepoId());
				}
			}
		}

		row.getAsOptionalBoolean("IsAggregate")
				.ifPresent(isAggregate -> assertThat(handlingUnitsBL.isAggregateHU(hu)).as("isAggregate").isEqualTo(isAggregate));

		row.getAsOptionalInt("QtyTUs")
				.map(QtyTU::ofInt)
				.ifPresent(qtyTUs -> assertThat(handlingUnitsBL.getTUsCount(hu)).as("QtyTUs").isEqualTo(qtyTUs));

		softly.assertAll();
	}

	private @NotNull I_M_HU getSingleIncludedHU(final HuId parentHUId)
	{
		final I_M_HU_Item huItem = queryBL.createQueryBuilder(I_M_HU_Item.class)
				.addEqualsFilter(I_M_HU_Item.COLUMNNAME_M_HU_ID, parentHUId)
				.orderByDescending(I_M_HU_Item.COLUMNNAME_M_HU_Item_ID)
				.create()
				.firstNotNull(I_M_HU_Item.class);

		return queryBL.createQueryBuilder(I_M_HU.class)
				.addEqualsFilter(COLUMNNAME_M_HU_Item_Parent_ID, huItem.getM_HU_Item_ID())
				.orderByDescending(COLUMNNAME_M_HU_ID)
				.create()
				.firstNotNull(I_M_HU.class);
	}

	@And("^after not more than (.*)s, there are added M_HUs for inventory$")
	public void find_HUs(final int timeoutSec, @NonNull final DataTable dataTable) throws InterruptedException
	{
		// Group rows by inventory line identifier to handle multiple HUs per line
		final ImmutableListMultimap<StepDefDataIdentifier, DataTableRow> rowsByInventoryLine = DataTableRows.of(dataTable)
				.stream()
				.collect(ImmutableListMultimap.toImmutableListMultimap(row -> row.getAsIdentifier(I_M_InventoryLine.COLUMNNAME_M_InventoryLine_ID), Function.identity()));

		// Process each inventory line and its associated rows
		for (final StepDefDataIdentifier inventoryLineIdentifier : rowsByInventoryLine.keySet())
		{
			final List<DataTableRow> rows = rowsByInventoryLine.get(inventoryLineIdentifier);
			final InventoryLineId inventoryLineId = inventoryLineTable.getId(inventoryLineIdentifier);
			final I_M_InventoryLine inventoryLine = inventoryLineTable.get(inventoryLineIdentifier);
			assertThat(inventoryLine).isNotNull();
			if (Objects.equals(inventoryLine.getHUAggregationType(), X_M_InventoryLine.HUAGGREGATIONTYPE_SINGLE_HU) && rows.size() == 1)
			{
				findSingleHUForInventoryLine(timeoutSec, rows.get(0), inventoryLineId);
			}
			else
			{
				// Get all assigned HU IDs for this inventory line via the M_InventoryLine_HU table
				findMultipleHUsForInventoryLine(timeoutSec, inventoryLineIdentifier, inventoryLineId, rows);
			}
		}
	}

	private void findMultipleHUsForInventoryLine(final int timeoutSec, final StepDefDataIdentifier inventoryLineIdentifier, final InventoryLineId inventoryLineId, final List<DataTableRow> rows) throws InterruptedException
	{
		final Set<HuId> assignedHuIds = StepDefUtil.tryAndWaitForItem(
				timeoutSec,
				500,
				() -> {
					final Set<HuId> huIds = inventoryService.getAssignedHUIds(inventoryLineId);
					// Wait until we have the expected number of HUs
					return huIds.size() >= rows.size() ? Optional.of(huIds) : Optional.empty();
				}
		);

		assertThat(assignedHuIds)
				.as("Expected at least %d HU(s) for inventory line %s", rows.size(), inventoryLineIdentifier)
				.hasSizeGreaterThanOrEqualTo(rows.size());

		// Convert Set to List for indexed access
		final List<HuId> huIdsList = assignedHuIds.stream().sorted().collect(Collectors.toList());

		// Map each row to an HU ID and load the HU
		for (int i = 0; i < rows.size(); i++)
		{
			final DataTableRow row = rows.get(i);
			final StepDefDataIdentifier huIdentifier = row.getAsIdentifier(COLUMNNAME_M_HU_ID);
			final HuId huId = huIdsList.get(i);

			StepDefUtil.tryAndWait(timeoutSec, 500, () -> loadHU(LoadHURequest.builder()
					.huId(huId)
					.huIdentifier(huIdentifier)
					.build()));

			restTestContext.setIdVariableFromRow(row, huId);
		}
	}

	private void findSingleHUForInventoryLine(final int timeoutSec, final DataTableRow row, final InventoryLineId inventoryLineId) throws InterruptedException
	{
		final HuId huId = inventoryService.getLineHuId(inventoryLineId);
		assertThat(huId).as("inventory line has HU set").isNotNull();
		final StepDefDataIdentifier huIdentifier = row.getAsIdentifier(COLUMNNAME_M_HU_ID);
		StepDefUtil.tryAndWait(timeoutSec, 500, () -> loadHU(LoadHURequest.builder()
				.huId(huId)
				.huIdentifier(huIdentifier)
				.build()));

		restTestContext.setIdVariableFromRow(row, huId);
	}

	@And("^after not more than (.*)s, M_HUs should have$")
	public void wait_M_HUs_status(final int timeoutSec, @NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach((row) -> {
			final StepDefDataIdentifier huIdentifier = row.getAsIdentifier(COLUMNNAME_M_HU_ID);
			final HuId huId = huTable.getId(huIdentifier);

			final LoadHURequest.LoadHURequestBuilder requestBuilder = LoadHURequest.builder()
					.huId(huId)
					.huIdentifier(huIdentifier);

			row.getAsOptionalString(COLUMNNAME_HUStatus).ifPresent(requestBuilder::huStatus);
			row.getAsOptionalIdentifier(COLUMNNAME_M_HU_PI_Item_Product_ID)
					.map(huPiItemProductTable::getId)
					.ifPresent(requestBuilder::piItemProductId);

			final LoadHURequest request = requestBuilder.build();

			StepDefUtil.tryAndWait(timeoutSec, 500, () -> loadHU(request));
		});
	}

	/**
	 * Moves a quantity from a source CU into an existing target TU.
	 *
	 * <ul>
	 *   <li><b>sourceCU</b>: identifier of the source CU</li>
	 *   <li><b>targetTU</b>: identifier of the target TU</li>
	 *   <li><b>qty</b>: quantity to move</li>
	 *   <li><b>OPT.UOM.X12DE355</b>: unit of measure X12 code; defaults to PCE</li>
	 * </ul>
	 */
	@And("move CU to existing TU")
	public void moveCUtoExistingTU(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> huTrxBL.process(huContext -> {
			final I_M_HU sourceCU = row.getAsIdentifier("sourceCU").lookupNotNullIn(huTable);
			final I_M_HU targetTU = row.getAsIdentifier("targetTU").lookupNotNullIn(huTable);
			final Quantity qty = row.getAsQuantity("qty", "UOM.X12DE355", X12DE355.EACH, uomDAO::getByX12DE355);
			HUTransformService.newInstance(huContext).cuToExistingTU(sourceCU, qty, targetTU);
		}));
	}

	/**
	 * @param dataTable: <ul>
	 *                   <li>OPT.resultedNewTUs: comma-separated identifiers of the TUs that are expected when the given quantity is transferred using the given packing-instruction.<br>
	 *                   If given, then the stepdef expects one identifier for each TU that resulted from the transfer.</li>
	 *                   <li>OPT.resultedNewCUs: comma-separated identifiers of the CUs that are expected from the transfer.<br>
	 *                   If given, then there need to be as many CU-identifiers as there are TU-identifiers.</li>
	 *                   </ul>
	 */
	@And("transform CU to new TUs")
	public void transformCUtoNewTUs(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach((row) -> {

			final StepDefDataIdentifier sourceCuIdentifier = row.getAsIdentifier("sourceCU");
			final BigDecimal cuQty = row.getAsBigDecimal("cuQty");
			final StepDefDataIdentifier huPIItemProductIdentifier = row.getAsIdentifier(COLUMNNAME_M_HU_PI_Item_Product_ID);

			final I_M_HU cuHU = huTable.get(sourceCuIdentifier);
			assertThat(cuHU).as("sourceCU").isNotNull();

			final I_C_UOM uom = uomDAO.getById(StepDefConstants.PCE_UOM_ID);
			final Quantity cuQuantity = Quantity.of(cuQty, uom);

			final I_M_HU_PI_Item_Product huPiItemProduct = huPiItemProductTable.get(huPIItemProductIdentifier);
			assertThat(huPiItemProduct).isNotNull();

			final List<I_M_HU> resultedNewTUs = HUTransformService.newInstance().cuToNewTUs(cuHU, cuQuantity, huPiItemProduct, false);

			final List<StepDefDataIdentifier> tuIdentifiers = row.getAsOptionalIdentifier("resultedNewTUs")
					.map(StepDefDataIdentifier::toCommaSeparatedList)
					.orElse(null);
			if (tuIdentifiers != null)
			{
				assertThat(tuIdentifiers).as("resultedNewTUs").hasSameSizeAs(resultedNewTUs);
			}

			final List<StepDefDataIdentifier> cuIdentifiers = row.getAsOptionalIdentifier("resultedNewCUs")
					.map(StepDefDataIdentifier::toCommaSeparatedList)
					.orElse(null);
			if (cuIdentifiers != null)
			{
				assertThat(cuIdentifiers).as("resultedNewCUs").hasSameSizeAs(resultedNewTUs);
			}

			for (int index = 0; index < resultedNewTUs.size(); index++)
			{
				final I_M_HU currentTU = resultedNewTUs.get(index);

				if (tuIdentifiers != null)
				{
					huTable.putOrReplace(tuIdentifiers.get(index), currentTU);
				}

				if (cuIdentifiers != null)
				{
					final I_M_HU_Item tuItem = queryBL.createQueryBuilder(I_M_HU_Item.class)
							.addEqualsFilter(I_M_HU_Item.COLUMNNAME_M_HU_ID, currentTU.getM_HU_ID())
							.orderByDescending(COLUMNNAME_M_HU_ID)
							.create()
							.firstNotNull(I_M_HU_Item.class);

					final I_M_HU includedCU = queryBL.createQueryBuilder(I_M_HU.class)
							.addEqualsFilter(COLUMN_M_HU_Item_Parent_ID, tuItem.getM_HU_Item_ID())
							.orderByDescending(COLUMNNAME_M_HU_ID)
							.create()
							.firstNotNull(I_M_HU.class);

					huTable.putOrReplace(cuIdentifiers.get(index), includedCU);
				}
			}
		});
	}

	@And("transform TU to new LUs")
	public void transformTUtoNewLUs(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> rows = dataTable.asMaps();
		for (final Map<String, String> row : rows)
		{
			final String sourceTUIdentifier = DataTableUtil.extractStringForColumnName(row, "sourceTU." + TABLECOLUMN_IDENTIFIER);
			final QtyTU tuQty = QtyTU.ofBigDecimal(DataTableUtil.extractBigDecimalForColumnName(row, "tuQty"));
			final String huPIItemIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_PI_Item_ID + "." + TABLECOLUMN_IDENTIFIER);

			final I_M_HU tuHU = huTable.get(sourceTUIdentifier);
			assertThat(tuHU).isNotNull();

			final I_M_HU_PI_Item huPiItem = huPiItemTable.get(huPIItemIdentifier);
			assertThat(huPiItem).isNotNull();

			final List<I_M_HU> resultedNewLUs = HUTransformService.newInstance().tuToNewLUs(tuHU, tuQty, huPiItem, false).getLURecords();

			final String resultedNewLUsIdentifiers = DataTableUtil.extractStringForColumnName(row, "resultedNewLUs." + TABLECOLUMN_IDENTIFIER);
			final List<String> identifiers = StepDefUtil.splitIdentifiers(resultedNewLUsIdentifiers);

			for (int index = 0; index < resultedNewLUs.size(); index++)
			{
				huTable.putOrReplace(identifiers.get(index), resultedNewLUs.get(index));
			}
		}
	}

	/**
	 * Moves TUs onto an already existing LU via {@link HUTransformService#tuToExistingLU}, the same call as the HU editor's transform action "TU to existing LU".
	 * Called "move" rather than "transform" because no HU is created: the TUs are attached to an LU that already exists.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>sourceTU</b> — (required, identifier-ref) the TU (or aggregate TU) to move<br>
	 *   <b>tuQty</b> — (required) number of TUs to move<br>
	 *   <b>targetLU</b> — (required, identifier-ref) the existing LU<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And move TU to existing LU
	 *   | sourceTU | tuQty | targetLU |
	 *   | tu_1     | 1     | lu_1     |
	 * </pre>
	 */
	@And("move TU to existing LU")
	public void moveTUToExistingLU(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_M_HU tuHU = handlingUnitsBL.getById(row.getAsIdentifier("sourceTU").lookupIdIn(huTable));
			final QtyTU tuQty = QtyTU.ofInt(row.getAsInt("tuQty"));
			final I_M_HU luHU = handlingUnitsBL.getById(row.getAsIdentifier("targetLU").lookupIdIn(huTable));

			HUTransformService.newInstance().tuToExistingLU(tuHU, tuQty, luHU);
		});
	}

	@And("aggregate TUs to new LU")
	public void aggregateTUsToNewLU(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> huTrxBL.process(huContext -> {
			final LULoader luLoader = new LULoader(huContext);

			@NonNull final List<StepDefDataIdentifier> sourceTUIdentifiers = row.getAsIdentifier("sourceTUs").toCommaSeparatedList();
			for (final StepDefDataIdentifier sourceTUIdentifier : sourceTUIdentifiers)
			{
				final I_M_HU sourceTU = huTable.get(sourceTUIdentifier);
				luLoader.addTU(sourceTU);
			}

			luLoader.close();

			row.getAsOptionalIdentifier("newLUs")
					.map(StepDefDataIdentifier::toCommaSeparatedList)
					.ifPresent(newLUIdentifiers -> {
						final List<I_M_HU> newLUs = luLoader.getLU_HUs();
						assertThat(newLUs).hasSameSizeAs(newLUIdentifiers);
						for (int index = 0; index < newLUs.size(); index++)
						{
							huTable.put(newLUIdentifiers.get(index), newLUs.get(index));
						}
					});
		}));
	}

	@And("transform CU to new LU")
	public void transformCUtoNewLUs(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> huTrxBL.process(huContext -> {
			transformCUtoNewLU(row, huContext);
		}));
	}

	private void transformCUtoNewLU(final DataTableRow row, final IHUContext huContext)
	{
		final I_M_HU sourceCU = row.getAsIdentifier("sourceCU").lookupNotNullIn(huTable);

		final IHUProductStorage sourceCUProductStorage = handlingUnitsBL.getSingleHUProductStorage(sourceCU);
		final ProductId productId = sourceCUProductStorage.getProductId();
		final I_C_UOM uom = sourceCUProductStorage.getC_UOM();

		final LUTUProducerDestination producer = new LUTUProducerDestination();

		producer.setHUStatus(sourceCU.getHUStatus());
		producer.setLocatorId(IHandlingUnitsBL.extractLocatorId(sourceCU));
		final BPartnerLocationId bpartnerLocationId = IHandlingUnitsBL.extractBPartnerLocationIdOrNull(sourceCU);
		if (bpartnerLocationId != null)
		{
			producer.setBPartnerAndLocationId(bpartnerLocationId);
		}

		final I_M_HU_PI tuPI = row.getAsIdentifier("TU_PI_ID").lookupNotNullIn(huPiTable);
		final BigDecimal qtyCUsPerTU = row.getAsBigDecimal("QtyCUsPerTU");
		final QtyTU qtyTUs = QtyTU.ofInt(row.getAsInt("QtyTUsPerLU"));
		producer.setTUPI(tuPI);
		producer.addCUPerTU(productId, qtyCUsPerTU, uom);
		producer.setMaxTUsPerLU(qtyTUs.toInt());

		final BPartnerId bpartnerId = bpartnerLocationId != null ? bpartnerLocationId.getBpartnerId() : null;
		final I_M_HU_PI_Item luPIItem = handlingUnitsDAO.retrieveDefaultParentPIItem(tuPI, X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit, bpartnerId);
		assertThat(luPIItem).as(() -> "LU PI Item for tuPI=" + tuPI + ", bpartnerId=" + bpartnerId).isNotNull();
		producer.setLUItemPI(luPIItem);
		producer.setLUPI(luPIItem.getM_HU_PI_Version().getM_HU_PI());
		producer.setCreateTUsForRemainingQty(false);
		producer.setMaxLUs(1);
		HULoader.builder()
				.source(HUListAllocationSourceDestination.of(sourceCU))
				.destination(producer)
				.load(AllocationUtils.builder()
						.setHUContext(huContext)
						.setProduct(productId)
						.setQuantity(Quantity.of(qtyCUsPerTU.multiply(qtyTUs.toBigDecimal()), uom))
						.setDateAsToday()
						.setForceQtyAllocation(true)
						.create());

		final I_M_HU newLU = producer.getSingleCreatedHU().orElseThrow(() -> new AdempiereException("No LU was created"));
		row.getAsIdentifier("newLU").put(huTable, newLU);
	}

	@And("store JsonHUAttributesRequest in context")
	public void store_JsonHUAttributesRequest_in_context(@NonNull final DataTable dataTable) throws JsonProcessingException
	{
		final Map<String, String> row = dataTable.asMaps().get(0);

		final String huIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);
		final String attrLotNo = DataTableUtil.extractStringOrNullForColumnName(row, "attributes." + HU_ATTR_LOT_NUMBER);

		final I_M_HU hu = huTable.get(huIdentifier);
		assertThat(hu).isNotNull();

		final JsonHUAttributeCodeAndValues attributes = new JsonHUAttributeCodeAndValues();
		attributes.putAttribute(HU_ATTR_LOT_NUMBER, attrLotNo);

		final JsonHUAttributesRequest jsonHUAttributesRequest = JsonHUAttributesRequest.builder()
				.huId(String.valueOf(hu.getM_HU_ID()))
				.attributes(attributes)
				.build();

		final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();
		restTestContext.setRequestPayload(mapper.writeValueAsString(jsonHUAttributesRequest));
	}

	@And("^store HU endpointPath (.*) in context$")
	public void store_hu_endpointPath_in_context(@NonNull String endpointPath)
	{
		final String regex = "@[a-zA-Z\\d_-]+@";

		final Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
		final Matcher matcher = pattern.matcher(endpointPath);

		while (matcher.find())
		{
			final String huIdentifierGroup = matcher.group();
			final String huIdentifier = huIdentifierGroup.replaceAll("@", "");

			final I_M_HU hu = huTable.get(huIdentifier);
			assertThat(hu).isNotNull();

			endpointPath = endpointPath.replace(huIdentifierGroup, String.valueOf(hu.getM_HU_ID()));

			restTestContext.setEndpointPath(endpointPath);
		}
	}

	@Then("validate \"retrieve hu\" response:")
	public void validate_retrieve_HU_response(@NonNull final DataTable dataTable) throws JsonProcessingException
	{
		final JsonGetSingleHUResponse getHUResponse = restTestContext.getApiResponseBodyAs(JsonGetSingleHUResponse.class);
		final JsonHU topLevelHU = getHUResponse.getResult();
		assertThat(topLevelHU).isNotNull();

		final List<Map<String, String>> rows = dataTable.asMaps();

		final Map<String, Map<String, String>> identifierToRow = rows.stream()
				.collect(Collectors.toMap(row -> DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER),
						Function.identity()));

		final Map<String, String> topRow = rows.get(0);
		final String huIdentifier = DataTableUtil.extractStringForColumnName(topRow, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);

		validateHU(ImmutableList.of(topLevelHU), ImmutableList.of(huIdentifier), identifierToRow);
	}

	/**
	 * Validate M_HU_Storage records (product and quantity stored in an HU). Uses legacy DataTableUtil (not DataTableRow).
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_HU_ID.Identifier</b> — (required) alias from M_HU_StepDefData<br>
	 *   <b>M_Product_ID.Identifier</b> — (required) alias from M_Product_StepDefData<br>
	 *   <b>Qty</b> — (required) expected storage quantity as string<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_Product_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And M_HU_Storage are validated
	 *   | M_HU_ID.Identifier | M_Product_ID.Identifier | Qty |
	 *   | vhu_1              | product_1               | 100 |
	 * </pre>
	 */
	@And("M_HU_Storage are validated")
	public void validate_HU_Storage(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(this::validateHUStorage);
	}

	/**
	 * Validate M_HU records — alternate step with different column set. Re-loads the HU fresh from DB before validating.
	 * Supports comma-separated identifiers in M_HU_ID column to validate multiple HUs with same expectations.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_HU_ID</b> — (required, identifier-ref) alias(es) from M_HU_StepDefData; comma-separated for multiple<br>
	 *   <b>HUStatus</b> — (optional) expected HU status: P, A, D, S, E, I<br>
	 *   <b>IsActive</b> — (optional) true/false<br>
	 *   <b>M_Locator_ID</b> — (optional, identifier-ref) expected locator<br>
	 *   <b>IsTopLevel</b> — (optional) true/false, whether HU has no parent<br>
	 *   <b>Parent</b> — (optional, identifier-ref or null) expected parent HU; use "null" for no parent<br>
	 *   <b>Parent_M_HU_PI_Item_ID</b> — (optional, identifier-ref) expected PI item of the parent HU's item via which the HU is attached<br>
	 *   <b>C_BPartner_ID</b> — (optional, identifier-ref or null) expected business partner; use "null" for no BPartner<br>
	 *   <b>C_BPartner_Location_ID</b> — (optional, identifier-ref or null) expected BP location; use "null" for no location<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_Locator_StepDefData, C_BPartner_StepDefData, C_BPartner_Location_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And M_HU are validated:
	 *   | M_HU_ID | HUStatus | IsActive | IsTopLevel |
	 *   | vhu_1   | A        | true     | false      |
	 * </pre>
	 */
	@And("M_HU are validated:")
	public void validateHUs(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(this::validateHU);
	}

	/**
	 * Dispose (destroy) HUs by creating an internal-use inventory and completing it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_HU_ID</b> — (required, identifier-ref) alias from M_HU_StepDefData<br>
	 *   <b>MovementDate</b> — (required) disposal date, e.g., "2022-05-17"<br>
	 *   <b>M_Inventory_ID</b> — (optional, identifier) alias under which the created internal-use inventory is stored in M_Inventory_StepDefData<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_Inventory_StepDefData
	 * @cucumber.example
	 * <pre>
	 * Given M_HU are disposed:
	 *   | M_HU_ID | MovementDate | M_Inventory_ID |
	 *   | vhu_1   | 2022-05-17   | disposal_1     |
	 * </pre>
	 */
	@Given("M_HU are disposed:")
	public void disposeHUs(@NonNull final DataTable table)
	{
		DataTableRows.of(table).forEach(this::disposeHU);
	}

	@And("store JsonSetClearanceStatusRequest in context")
	public void store_JsonSetClearanceStatusRequest_in_context(@NonNull final DataTable dataTable) throws JsonProcessingException
	{
		final Map<String, String> row = dataTable.asMaps().get(0);

		final String clearanceStatus = DataTableUtil.extractStringForColumnName(row, I_M_HU.COLUMNNAME_ClearanceStatus);
		final String clearanceNote = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_M_HU.COLUMNNAME_ClearanceNote);

		final JsonClearanceStatus jsonClearanceStatus = JsonClearanceStatus.valueOf(clearanceStatus);

		final JsonSetClearanceStatusRequest jsonSetClearanceStatusRequest = JsonSetClearanceStatusRequest.builder()
				.huIdentifier(getHUIdentifier(row))
				.clearanceStatus(jsonClearanceStatus)
				.clearanceNote(clearanceNote)
				.build();

		final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();
		restTestContext.setRequestPayload(mapper.writeValueAsString(jsonSetClearanceStatusRequest));
	}

	@And("load M_HU by QR code:")
	public void load_hu_by_qr_code(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> rows = dataTable.asMaps();
		for (final Map<String, String> row : rows)
		{
			final String qrCodeIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_HU_QRCode.COLUMNNAME_M_HU_QRCode_ID + "." + TABLECOLUMN_IDENTIFIER);
			final String huIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);

			final I_M_HU_QRCode qrCode = qrCodesTable.get(qrCodeIdentifier);
			InterfaceWrapperHelper.refresh(qrCode);

			final I_M_HU_QRCode_Assignment singleAssignment = queryBL.createQueryBuilder(I_M_HU_QRCode_Assignment.class)
					.addEqualsFilter(I_M_HU_QRCode_Assignment.COLUMNNAME_M_HU_QRCode_ID, qrCode.getM_HU_QRCode_ID())
					.create()
					.firstOnlyNotNull(I_M_HU_QRCode_Assignment.class);

			final I_M_HU hu = load(singleAssignment.getM_HU_ID(), I_M_HU.class);

			assertThat(hu).isNotNull();

			huTable.putOrReplace(huIdentifier, hu);
			qrCodesTable.putOrReplace(qrCodeIdentifier, qrCode);
		}
	}

	@And("update HU clearance status")
	public void update_clearance_status(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> rows = dataTable.asMaps();
		for (final Map<String, String> row : rows)
		{
			final String huIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_M_HU hu = huTable.get(huIdentifier);

			final String clearanceStatus = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_ClearanceStatus);
			final String clearanceNote = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_ClearanceNote);

			final JsonSetClearanceStatusRequest.JsonHUIdentifier identifier = JsonSetClearanceStatusRequest.JsonHUIdentifier
					.ofJsonMetasfreshId(JsonMetasfreshId.of(hu.getM_HU_ID()));

			final JsonSetClearanceStatusRequest request = JsonSetClearanceStatusRequest.builder()
					.huIdentifier(identifier)
					.clearanceNote(clearanceNote)
					.clearanceStatus(JsonClearanceStatus.valueOf(clearanceStatus))
					.build();

			handlingUnitsService.setClearanceStatus(request);

			huTable.putOrReplace(huIdentifier, hu);
		}
	}

	/**
	 * @cucumber.stepdef Destroys a single HU identified by its step-internal identifier (sets it to
	 * {@code HUStatus=Destroyed} / inactive), so its on-hand stock no longer counts as available at its
	 * locator. Used to change the per-locator stock picture between reconcile passes.
	 * @cucumber.example
	 * <pre>
	 * When the HU identified by huA is destroyed
	 * </pre>
	 */
	@And("^the HU identified by (.*) is destroyed$")
	public void destroy_hu_by_identifier(@NonNull final String huIdentifier)
	{
		final I_M_HU hu = huTable.get(huIdentifier);

		final IHUContextFactory huContextFactory = Services.get(IHUContextFactory.class);
		final IHUContext huContext = huContextFactory.createMutableHUContextForProcessing(PlainContextAware.newOutOfTrx());

		handlingUnitsBL.markDestroyed(huContext, hu);

		huTable.putOrReplace(huIdentifier, hu);
	}

	@And("destroy existing M_HUs")
	public void destroy_existing_hus()
	{
		final IHUContextFactory huContextFactory = Services.get(IHUContextFactory.class);
		final IHUContext huContext = huContextFactory.createMutableHUContextForProcessing(PlainContextAware.newOutOfTrx());

		final List<I_M_HU> availableHUs = queryBL.createQueryBuilder(I_M_HU.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.list(I_M_HU.class);

		handlingUnitsBL.markDestroyed(huContext, availableHUs);
	}

	@And("^after not more than (.*)s, load newly created M_HU record based on SourceHU$")
	public void load_newly_created_M_HU(
			final int timeoutSec,
			@NonNull final DataTable dataTable) throws InterruptedException
	{
		final List<Map<String, String>> rows = dataTable.asMaps();
		for (final Map<String, String> row : rows)
		{
			final String vhuSourceIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_HU_Trace.COLUMNNAME_VHU_Source_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_M_HU vhuSourceHU = huTable.get(vhuSourceIdentifier);
			assertThat(vhuSourceHU).isNotNull();

			final BigDecimal qty = DataTableUtil.extractBigDecimalForColumnName(row, I_M_HU_Trace.COLUMNNAME_Qty);
			final String huTraceType = DataTableUtil.extractStringForColumnName(row, I_M_HU_Trace.COLUMNNAME_HUTraceType);

			final Supplier<Optional<I_M_HU>> huSupplier = () -> queryBL.createQueryBuilder(I_M_HU_Trace.class)
					.addOnlyActiveRecordsFilter()
					.addEqualsFilter(I_M_HU_Trace.COLUMNNAME_VHU_Source_ID, vhuSourceHU.getM_HU_ID())
					.addEqualsFilter(I_M_HU_Trace.COLUMNNAME_Qty, qty)
					.addEqualsFilter(I_M_HU_Trace.COLUMN_HUTraceType, huTraceType)
					.orderByDescending(I_M_HU_Trace.COLUMNNAME_Created)
					.create()
					.stream()
					.map(I_M_HU_Trace::getM_HU_ID)
					.findFirst()
					.map(id -> InterfaceWrapperHelper.load(id, I_M_HU.class));

			final I_M_HU newHU = StepDefUtil.tryAndWaitForItem(timeoutSec, 500, huSupplier);

			final String huIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);
			huTable.putOrReplace(huIdentifier, newHU);
		}
	}

	private void validateHU(@NonNull final DataTableRow row)
	{
		for (final StepDefDataIdentifier huIdentifier : row.getAsIdentifier("M_HU_ID").toCommaSeparatedList())
		{
			final HuId huId = huIdentifier.lookupIdIn(huTable);
			SharedTestContext.put("huIdentifier", huIdentifier);
			final I_M_HU huRecord = handlingUnitsBL.getById(huId); // load it fresh!
			SharedTestContext.put("hu", huRecord);

			final SoftAssertions softly = new SoftAssertions();

			row.getAsOptionalString(COLUMNNAME_HUStatus).ifPresent(huStatus -> softly.assertThat(huRecord.getHUStatus()).as("HUStatus").isEqualTo(huStatus));
			row.getAsOptionalBoolean(COLUMNNAME_IsActive).ifPresent(isActive -> softly.assertThat(huRecord.isActive()).as("IsActive").isEqualTo(isActive));
			row.getAsOptionalIdentifier(COLUMNNAME_M_Locator_ID)
					.map(locatorTable::getId)
					.ifPresent(locatorId -> softly.assertThat(huRecord.getM_Locator_ID()).as("M_Locator_ID").isEqualTo(locatorId.getRepoId()));
			row.getAsOptionalBoolean("IsTopLevel")
					.ifPresent(isTopLevel -> softly.assertThat(handlingUnitsBL.isTopLevel(huRecord)).as("IsTopLevel").isEqualTo(isTopLevel));
			row.getAsOptionalIdentifier("Parent")
					.ifPresent(parentHUIdentifier -> {
						final HuId expectedParentId = parentHUIdentifier.isNullPlaceholder() ? null : huTable.getId(parentHUIdentifier);
						final HuId actualParentId = handlingUnitsDAO.retrieveParentId(huRecord);
						softly.assertThat(actualParentId).as("Parent").isEqualTo(expectedParentId);
					});
			row.getAsOptionalIdentifier("Parent_M_HU_PI_Item_ID")
					.map(huPiItemTable::get)
					.ifPresent(expectedParentPIItem -> {
						final I_M_HU_Item parentItem = handlingUnitsDAO.retrieveParentItem(huRecord);
						softly.assertThat(parentItem).as("parent HU item").isNotNull();
						if (parentItem != null)
						{
							softly.assertThat(parentItem.getM_HU_PI_Item_ID()).as("Parent_M_HU_PI_Item_ID").isEqualTo(expectedParentPIItem.getM_HU_PI_Item_ID());
						}
					});
			row.getAsOptionalIdentifier(I_M_HU.COLUMNNAME_C_BPartner_ID)
					.ifPresent(bpartnerIdentifier -> {
						if (bpartnerIdentifier.isNullPlaceholder())
						{
							softly.assertThat(huRecord.getC_BPartner_ID()).as("C_BPartner_ID").isLessThanOrEqualTo(0);
						}
						else
						{
							final int expectedBPartnerId = bpartnerTable.getOptional(bpartnerIdentifier)
									.map(bp -> bp.getC_BPartner_ID())
									.orElseGet(bpartnerIdentifier::getAsInt);
							softly.assertThat(huRecord.getC_BPartner_ID()).as("C_BPartner_ID").isEqualTo(expectedBPartnerId);
						}
					});
			row.getAsOptionalIdentifier(I_M_HU.COLUMNNAME_C_BPartner_Location_ID)
					.ifPresent(bpLocationIdentifier -> {
						if (bpLocationIdentifier.isNullPlaceholder())
						{
							softly.assertThat(huRecord.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID").isLessThanOrEqualTo(0);
						}
						else
						{
							final int expectedLocationId = bpLocationTable.getOptional(bpLocationIdentifier)
									.map(I_C_BPartner_Location::getC_BPartner_Location_ID)
									.orElseGet(bpLocationIdentifier::getAsInt);
							softly.assertThat(huRecord.getC_BPartner_Location_ID()).as("C_BPartner_Location_ID").isEqualTo(expectedLocationId);
						}
					});

			softly.assertAll();
		}
	}

	private void validateHUStorage(final DataTableRow row)
	{
		final HuId huId = row.getAsIdentifier(COLUMNNAME_M_HU_ID).lookupIdIn(huTable);
		assertThat(huId).isNotNull();
		final I_M_Product productRecord = row.getAsIdentifier(COLUMNNAME_M_Product_ID).lookupIn(productTable);
		assertThat(productRecord).isNotNull();
		final Optional<I_M_HU_Storage> huStorageRecord = getSingleHUStorageRecord(huId);

		final String qty = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_Qty);

		assertThat(huStorageRecord).isPresent();
		assertThat(huStorageRecord.get().getM_Product_ID()).isEqualTo(productRecord.getM_Product_ID());
		assertThat(huStorageRecord.get().getQty()).isEqualTo(qty);
	}

	private Optional<I_M_HU_Storage> getSingleHUStorageRecord(@NonNull final HuId huId)
	{
		return queryBL.createQueryBuilder(I_M_HU_Storage.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_HU_Storage.COLUMNNAME_M_HU_ID, huId)
				.create()
				.firstOnlyOptional(I_M_HU_Storage.class);
	}

	private void validateHU(
			@NonNull final List<JsonHU> jsonHUs,
			@NonNull final List<String> husIdentifiers,
			@NonNull final Map<String, Map<String, String>> huIdentifierToRow)
	{
		assertThat(jsonHUs).hasSameSizeAs(husIdentifiers);

		for (final String huIdentifier : husIdentifiers)
		{
			final Map<String, String> row = huIdentifierToRow.get(huIdentifier);
			final I_M_HU hu = huTable.get(huIdentifier);

			final HuId huId = HuId.ofRepoId(hu.getM_HU_ID());

			final JsonHU jsonHU = jsonHUs.stream()
					.filter(jsonHu -> HuId.ofHUValue(jsonHu.getId()).equals(huId))
					.findFirst().orElseThrow(() -> new AdempiereException("No HU found for HuId:" + huId));

			final String jsonHUType = DataTableUtil.extractStringForColumnName(row, "jsonHUType");
			final String attrLotNo = DataTableUtil.extractStringOrNullForColumnName(row, "attributes." + HU_ATTR_LOT_NUMBER);
			final String productQty = DataTableUtil.extractStringForColumnName(row, "products.qty");
			final String uom = DataTableUtil.extractStringOrNullForColumnName(row, "products.uom");
			final int numberOfAggregatedHUs = DataTableUtil.extractIntForColumnName(row, "numberOfAggregatedHUs");
			final String huStatus = DataTableUtil.extractStringForColumnName(row, "huStatus");

			final String warehouseIdentifier = DataTableUtil.extractStringForColumnName(row, "warehouseValue." + TABLECOLUMN_IDENTIFIER);
			final I_M_Warehouse warehouse = warehouseTable.get(warehouseIdentifier);
			assertThat(warehouse).isNotNull();

			final String locatorIdentifier = DataTableUtil.extractStringForColumnName(row, "locatorValue." + TABLECOLUMN_IDENTIFIER);
			final I_M_Locator locator = locatorTable.get(locatorIdentifier);
			assertThat(locator).isNotNull();

			final String clearanceNote = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_M_HU.COLUMNNAME_ClearanceNote);
			if (Check.isNotBlank(clearanceNote))
			{
				assertThat(jsonHU.getClearanceNote()).isEqualTo(clearanceNote);
			}

			final String clearanceStatusKey = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_ClearanceStatus + "." + "key");
			if (Check.isNotBlank(clearanceStatusKey))
			{
				assertThat(jsonHU.getClearanceStatus()).isNotNull();
				assertThat(jsonHU.getClearanceStatus().getKey()).isEqualTo(clearanceStatusKey);
			}

			final String clearanceStatusCaption = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + COLUMNNAME_ClearanceStatus + "." + "caption");
			if (Check.isNotBlank(clearanceStatusCaption))
			{
				assertThat(jsonHU.getClearanceStatus()).isNotNull();
				assertThat(jsonHU.getClearanceStatus().getCaption()).isEqualTo(clearanceStatusCaption);
			}

			assertThat(jsonHU.getUnitType()).isEqualTo(JsonHUType.valueOf(jsonHUType));
			assertThat(jsonHU.getAttributes().getAttributes()).containsEntry(HU_ATTR_LOT_NUMBER, attrLotNo);
			assertThat(jsonHU.getProducts().get(0).getProductName()).as("products.productName").isIn(extractProductNames(row));
			assertThat(jsonHU.getProducts().get(0).getProductValue()).isIn(extractProductValues(row));
			assertThat(jsonHU.getProducts().get(0).getQty()).isEqualTo(productQty);
			assertThat(jsonHU.getProducts().get(0).getUom()).isEqualTo(uom);
			assertThat(jsonHU.getNumberOfAggregatedHUs()).isEqualTo(numberOfAggregatedHUs);
			assertThat(jsonHU.getHuStatus()).isEqualTo(huStatus);
			assertThat(jsonHU.getWarehouseValue()).isEqualTo(warehouse.getValue());
			assertThat(jsonHU.getLocatorValue()).isEqualTo(locator.getValue());

			final String includedHus = DataTableUtil.extractStringOrNullForColumnName(row, "includedHUs");
			if (EmptyUtil.isNotBlank(includedHus))
			{
				final List<String> includedHusIdentifiers = StepDefUtil.splitIdentifiers(includedHus);
				assertThat(jsonHU.getIncludedHUs()).hasSameSizeAs(includedHusIdentifiers);
				validateHU(jsonHU.getIncludedHUs(), includedHusIdentifiers, huIdentifierToRow);
			}
		}
	}

	private Set<String> extractProductNames(final Map<String, String> row)
	{
		final HashSet<String> result = new HashSet<>();
		final String productName = DataTableUtil.extractStringForColumnName(row, "products.productName");
		result.add(productName);

		productTable.getOptional(productName).map(I_M_Product::getName).ifPresent(result::add);

		return result;
	}

	private Set<String> extractProductValues(final Map<String, String> row)
	{
		final HashSet<String> result = new HashSet<>();
		final String productValue = DataTableUtil.extractStringForColumnName(row, "products.productValue");
		result.add(productValue);

		productTable.getOptional(productValue).map(I_M_Product::getValue).ifPresent(result::add);

		return result;
	}

	@And("return hu from customer")
	public void return_HU_from_customer(@NonNull final DataTable dataTable)
	{
		for (final Map<String, String> tableRow : dataTable.asMaps())
		{
			returnHUFromCustomer(tableRow);
		}
	}

	private void returnHUFromCustomer(@NonNull final Map<String, String> tableRow)
	{
		final String huIdentifier = DataTableUtil.extractStringForColumnName(tableRow, I_M_Picking_Candidate.COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_M_HU hu = huTable.get(huIdentifier);
		assertThat(hu).isNotNull();

		returnsServiceFacade.createCustomerReturnInOutForHUs(ImmutableList.of(hu));
	}

	@NonNull
	private Boolean loadHU(@NonNull final LoadHURequest request)
	{
		final IQueryBuilder<I_M_HU> queryBuilder = queryBL.createQueryBuilder(I_M_HU.class)
				.addEqualsFilter(COLUMNNAME_M_HU_ID, request.getHuId());
		if (EmptyUtil.isNotBlank(request.getHuStatus()))
		{
			queryBuilder.addEqualsFilter(COLUMNNAME_HUStatus, request.getHuStatus());
		}
		if (request.getPiItemProductId() != null)
		{
			queryBuilder.addEqualsFilter(COLUMNNAME_M_HU_PI_Item_Product_ID, request.getPiItemProductId());
		}

		final I_M_HU hu = queryBuilder.create().firstOnlyOptional(I_M_HU.class).orElse(null);
		if (hu == null)
		{
			return false;
		}

		huTable.putOrReplace(request.getHuIdentifier(), hu);

		return true;
	}

	@NonNull
	private JsonSetClearanceStatusRequest.JsonHUIdentifier getHUIdentifier(@NonNull final Map<String, String> row)
	{
		final JsonSetClearanceStatusRequest.JsonHUIdentifier.JsonHUIdentifierBuilder builder = JsonSetClearanceStatusRequest.JsonHUIdentifier.builder();

		final String qrCodeIdentifier = DataTableUtil.extractStringOrNullForColumnName(row, "OPT." + I_M_HU_QRCode.COLUMNNAME_M_HU_QRCode_ID + "." + TABLECOLUMN_IDENTIFIER);

		if (Check.isNotBlank(qrCodeIdentifier))
		{
			final I_M_HU_QRCode qrCode = qrCodesTable.get(qrCodeIdentifier);

			return builder.qrCode(qrCode.getRenderedQRCode())
					.build();
		}

		final String huIdentifier = DataTableUtil.extractStringForColumnName(row, COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);

		final I_M_HU hu = huTable.get(huIdentifier);
		return builder
				.metasfreshId(JsonMetasfreshId.of(hu.getM_HU_ID()))
				.build();
	}

	private void disposeHU(@NonNull final DataTableRow row)
	{
		final I_M_HU huRecord = row.getAsIdentifier(COLUMNNAME_M_HU_ID).lookupIn(huTable);
		final ZonedDateTime movementDate = row.getAsInstant(COLUMNNAME_MovementDate).atZone(SystemTime.zoneId());

		final HUInternalUseInventoryCreateResponse result = inventoryService.moveToGarbage(
				HUInternalUseInventoryCreateRequest.builder()
						.hus(ImmutableList.of(huRecord))
						.movementDate(movementDate)
						.completeInventory(true)
						.moveEmptiesToEmptiesWarehouse(true)
						.build()
		);

		assertThat(result.getInventories()).isNotEmpty();

		row.getAsOptionalIdentifier(COLUMNNAME_M_Inventory_ID)
				.ifPresent(inventoryIdentifier -> inventoryTable.putOrReplace(inventoryIdentifier, CollectionUtils.singleElement(result.getInventories())));
	}

	@And("load M_HU from REST response JSON path")
	public void loadHUByRestResponseJSONPath(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final String jsonPath = row.getAsString("JsonPath");
			final StepDefDataIdentifier huIdentifier = row.getAsIdentifier("M_HU_ID");

			final int huRepoId = restTestContext.getApiResponse().getByJsonPathAsInt(jsonPath);
			final I_M_HU hu = handlingUnitsBL.getById(HuId.ofRepoId(huRepoId));
			huTable.put(huIdentifier, hu);
		});
	}

	/**
	 * Moves the handling unit to the locator, like a warehouse movement does; the locator of the HU then differs from the one of the receipt.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the HU identified by reworkHU1 is moved to M_Locator otherLocator
	 * </pre>
	 */
	@And("^the HU identified by (.*) is moved to M_Locator (.*)$")
	public void move_hu_to_locator(@NonNull final String huIdentifier, @NonNull final String locatorIdentifier)
	{
		final I_M_HU hu = huTable.get(huIdentifier);
		final I_M_Locator locator = locatorTable.get(locatorIdentifier);
		final LocatorId locatorId = LocatorId.ofRepoId(locator.getM_Warehouse_ID(), locator.getM_Locator_ID());

		huMovementBL.moveHUsToLocator(ImmutableList.of(hu), locatorId);
	}
}
