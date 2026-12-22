package de.metas.handlingunits.inventory;

import au.com.origin.snapshots.Expect;
import au.com.origin.snapshots.junit5.SnapshotExtension;
import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.document.DocBaseAndSubType;
import de.metas.document.DocTypeId;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_M_HU_Assignment;
import de.metas.handlingunits.model.I_M_InventoryLine;
import de.metas.handlingunits.model.I_M_InventoryLine_HU;
import de.metas.inventory.AggregationType;
import de.metas.inventory.HUAggregationType;
import de.metas.inventory.InventoryId;
import de.metas.inventory.InventoryLineId;
import de.metas.organization.OrgId;
import de.metas.organization.StoreCreditCardNumberMode;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.Check;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.ad.wrapper.POJONextIdSuppliers;
import org.adempiere.ad.table.api.impl.TableIdsCache;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.test.AdempiereTestWatcher;
import org.adempiere.warehouse.LocatorId;
import org.compiere.model.I_AD_Org;
import org.compiere.model.I_AD_OrgInfo;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_AttributeSetInstance;
import org.compiere.model.I_M_Inventory;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;

import static java.math.BigDecimal.ONE;
import static java.math.BigDecimal.TEN;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/*
 * #%L
 * de.metas.handlingunits.base
 * %%
 * Copyright (C) 2019 metas GmbH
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
 * License along with this program. If not, seef
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

@ExtendWith({ AdempiereTestWatcher.class, SnapshotExtension.class })
class InventoryRepositoryTest
{
	private static final ZoneId orgTimeZone = ZoneId.of("UTC-8");
	private OrgId orgId;

	private InventoryRepository inventoryRepository;
	private I_C_UOM uomRecord;
	private I_M_Locator locatorRecord;

	@SuppressWarnings("unused") private Expect expect;

	@BeforeEach
	public void beforeEach()
	{
		AdempiereTestHelper.get().init();
		POJOLookupMap.setNextIdSupplier(POJONextIdSuppliers.newPerTableSequence());

		orgId = createOrg(orgTimeZone);

		uomRecord = BusinessTestHelper.createUomEach();
		saveRecord(uomRecord);

		final I_M_Warehouse warehouseRecord = newInstance(I_M_Warehouse.class);
		saveRecord(warehouseRecord);
		locatorRecord = newInstance(I_M_Locator.class);
		locatorRecord.setM_Warehouse_ID(warehouseRecord.getM_Warehouse_ID());
		saveRecord(locatorRecord);

		inventoryRepository = new InventoryRepository();
	}

	private AttributeSetInstanceId newAsiId()
	{
		final I_M_AttributeSetInstance asi = InventoryTestHelper.createAsi();
		return AttributeSetInstanceId.ofRepoId(asi.getM_AttributeSetInstance_ID());
	}

	@SuppressWarnings("SameParameterValue")
	private OrgId createOrg(final ZoneId timeZone)
	{
		final I_AD_Org org = newInstance(I_AD_Org.class);
		saveRecord(org);
		final OrgId orgId = OrgId.ofRepoId(org.getAD_Org_ID());

		final I_AD_OrgInfo orgInfo = newInstance(I_AD_OrgInfo.class);
		orgInfo.setAD_Org_ID(orgId.getRepoId());
		orgInfo.setTimeZone(timeZone.getId());
		orgInfo.setStoreCreditCardData(StoreCreditCardNumberMode.DONT_STORE.getCode());
		saveRecord(orgInfo);

		return orgId;
	}

	@Builder(builderMethodName = "inventoryRecord", builderClassName = "$InventoryRecordBuilder")
	private InventoryId createInventoryRecord(
			@NonNull final DocBaseAndSubType docBaseAndSubType,
			@NonNull final String movementDate)
	{
		final DocTypeId docTypeId = InventoryTestHelper.createDocType(docBaseAndSubType);

		final I_M_Inventory inventoryRecord = newInstance(I_M_Inventory.class);
		inventoryRecord.setAD_Org_ID(orgId.getRepoId());
		inventoryRecord.setC_DocType_ID(docTypeId.getRepoId());
		inventoryRecord.setDocStatus(DocStatus.Drafted.getCode());
		inventoryRecord.setMovementDate(TimeUtil.asTimestamp(LocalDate.parse("2020-06-15"), orgTimeZone));
		inventoryRecord.setDocumentNo("documentNo");
		saveRecord(inventoryRecord);
		return InventoryId.ofRepoId(inventoryRecord.getM_Inventory_ID());
	}

	@Test
	void toInventory()
	{
		final InventoryId inventoryId = inventoryRecord()
				.docBaseAndSubType(AggregationType.SINGLE_HU.getDocBaseAndSubType())
				.movementDate("2020-06-15")
				.build();

		final Inventory inventory = inventoryRepository.getById(inventoryId);
		assertThat(inventory.getMovementDate())
				.isEqualTo(LocalDate.parse("2020-06-15").atStartOfDay(orgTimeZone));
		assertThat(inventory.getDocStatus()).isEqualTo(DocStatus.Drafted);
	}

	@Test
	void retrieveInventoryLineHURecords_returnsOnlyActiveRecordsOfTheGivenLines()
	{
		final InventoryId inventoryId = inventoryRecord()
				.docBaseAndSubType(AggregationType.SINGLE_HU.getDocBaseAndSubType())
				.movementDate("2020-06-15")
				.build();
		final InventoryLineId lineId = createInventoryLineRecord(inventoryId);
		final InventoryLineId otherLineId = createInventoryLineRecord(inventoryId);

		final I_M_InventoryLine_HU active = createInventoryLineHURecord(inventoryId, lineId, HuId.ofRepoId(100), true);
		createInventoryLineHURecord(inventoryId, lineId, HuId.ofRepoId(200), false);
		final I_M_InventoryLine_HU activeWithLowerHuId = createInventoryLineHURecord(inventoryId, lineId, HuId.ofRepoId(50), true);
		createInventoryLineHURecord(inventoryId, otherLineId, HuId.ofRepoId(300), true);

		assertThat(inventoryRepository.retrieveInventoryLineHURecords(ImmutableSet.of(lineId)))
				.extracting(I_M_InventoryLine_HU::getM_InventoryLine_HU_ID)
				.containsExactly(activeWithLowerHuId.getM_InventoryLine_HU_ID(), active.getM_InventoryLine_HU_ID());
		assertThat(inventoryRepository.retrieveInventoryLineHURecords(ImmutableSet.of())).isEmpty();
	}

	private InventoryLineId createInventoryLineRecord(final InventoryId inventoryId)
	{
		final I_M_InventoryLine lineRecord = newInstance(I_M_InventoryLine.class);
		lineRecord.setM_Inventory_ID(inventoryId.getRepoId());
		saveRecord(lineRecord);
		return InventoryLineId.ofRepoId(lineRecord.getM_InventoryLine_ID());
	}

	private I_M_InventoryLine_HU createInventoryLineHURecord(final InventoryId inventoryId, final InventoryLineId lineId, final HuId huId, final boolean isActive)
	{
		final I_M_InventoryLine_HU lineHU = newInstance(I_M_InventoryLine_HU.class);
		lineHU.setM_Inventory_ID(inventoryId.getRepoId());
		lineHU.setM_InventoryLine_ID(lineId.getRepoId());
		lineHU.setM_HU_ID(huId.getRepoId());
		lineHU.setIsActive(isActive);
		saveRecord(lineHU);
		return lineHU;
	}

	@Test
	void saveInventoryLine()
	{
		final InventoryId inventoryId = inventoryRecord()
				.docBaseAndSubType(AggregationType.SINGLE_HU.getDocBaseAndSubType())
				.movementDate("2020-06-15")
				.build();

		final InventoryLineId inventoryLineId;
		{
			final I_M_InventoryLine inventoryLineRecord = newInstance(I_M_InventoryLine.class);
			inventoryLineRecord.setM_Inventory_ID(inventoryId.getRepoId());
			saveRecord(inventoryLineRecord);
			inventoryLineId = InventoryLineId.ofRepoId(inventoryLineRecord.getM_InventoryLine_ID());
		}

		final InventoryLine inventoryLine = InventoryLine.builder()
				.orgId(orgId)
				.id(inventoryLineId)
				.locatorId(LocatorId.ofRecord(locatorRecord))
				.productId(ProductId.ofRepoId(40))
				.asiId(newAsiId())
				.huAggregationType(HUAggregationType.MULTI_HU)
				.counted(true)
				.qtyBookFixed(Quantity.of("30", uomRecord))
				.qtyCountFixed(Quantity.of("3", uomRecord))
				.inventoryLineHU(InventoryLineHU.builder()
						.asiId(newAsiId())
						.huId(HuId.ofRepoId(100))
						.qtyCount(Quantity.of(ONE, uomRecord))
						.qtyBook(Quantity.of(TEN, uomRecord))
						.isCounted(false)
						.build())
				.inventoryLineHU(InventoryLineHU.builder()
						.asiId(newAsiId())
						.huId(HuId.ofRepoId(200))
						.qtyCount(Quantity.of("2", uomRecord))
						.qtyBook(Quantity.of("20", uomRecord))
						.isCounted(true)
						.build())
				.build();

		inventoryLine.getInventoryLineHUs()
				.forEach(lineHU -> InventoryTestHelper.createStorageFor(
						inventoryLine.getProductId(),
						lineHU.getQtyBook(),
						Check.assumeNotNull(lineHU.getHuId(), "huId shall not be null: {}", lineHU)
				));

		// invoke the method under test
		inventoryRepository.saveInventoryLine(inventoryLine, inventoryId);

		final Inventory reloadedResult = inventoryRepository.getById(inventoryId);
		expect.toMatchSnapshot(reloadedResult);

		assertThat(reloadedResult.getLineById(inventoryLineId)).usingRecursiveComparison().isEqualTo(inventoryLine);
		assertThat(reloadedResult.getLineById(inventoryLineId)).isEqualTo(inventoryLine);
	}

	@Test
	void getById_multiHU_empty()
	{
		final InventoryId inventoryId = inventoryRecord()
				.docBaseAndSubType(AggregationType.MULTIPLE_HUS.getDocBaseAndSubType())
				.movementDate("2020-06-15")
				.build();
		final InventoryLineId inventoryLineId;
		{
			final I_M_InventoryLine inventoryLineRecord = newInstance(I_M_InventoryLine.class);
			inventoryLineRecord.setM_Inventory_ID(inventoryId.getRepoId());
			inventoryLineRecord.setHUAggregationType(AggregationType.MULTIPLE_HUS.getHuAggregationTypeCode());
			inventoryLineRecord.setC_UOM_ID(uomRecord.getC_UOM_ID());
			inventoryLineRecord.setM_Locator_ID(locatorRecord.getM_Locator_ID());
			inventoryLineRecord.setM_Product_ID(40);
			saveRecord(inventoryLineRecord);
			inventoryLineId = InventoryLineId.ofRepoId(inventoryLineRecord.getM_InventoryLine_ID());
		}

		final InventoryLine result = inventoryRepository
				.getById(inventoryId)
				.getLineById(inventoryLineId);

		final Quantity zero = Quantity.zero(uomRecord);
		assertThat(result.getInventoryLineHUs())
				.extracting("huId", "qtyBook", "qtyCount")
				.containsOnly(tuple(null, zero, zero));
	}

	@Test
	void getById_multiHU_nullHuId()
	{
		final InventoryId inventoryId = inventoryRecord()
				.docBaseAndSubType(AggregationType.MULTIPLE_HUS.getDocBaseAndSubType())
				.movementDate("2020-06-15")
				.build();

		final InventoryLineId inventoryLineId;
		{
			final I_M_InventoryLine inventoryLineRecord = newInstance(I_M_InventoryLine.class);
			inventoryLineRecord.setM_Inventory_ID(inventoryId.getRepoId());
			inventoryLineRecord.setHUAggregationType(AggregationType.MULTIPLE_HUS.getHuAggregationTypeCode());
			inventoryLineRecord.setC_UOM_ID(uomRecord.getC_UOM_ID());
			inventoryLineRecord.setM_Locator_ID(locatorRecord.getM_Locator_ID());
			inventoryLineRecord.setM_Product_ID(40);
			saveRecord(inventoryLineRecord);
			inventoryLineId = InventoryLineId.ofRepoId(inventoryLineRecord.getM_InventoryLine_ID());

			final I_M_InventoryLine_HU inventoryLineHURecord = newInstance(I_M_InventoryLine_HU.class);
			inventoryLineHURecord.setM_Inventory_ID(inventoryId.getRepoId());
			inventoryLineHURecord.setM_InventoryLine_ID(inventoryLineRecord.getM_InventoryLine_ID());
			inventoryLineHURecord.setQtyBook(new BigDecimal("2"));
			inventoryLineHURecord.setQtyCount(new BigDecimal("10"));
			inventoryLineHURecord.setC_UOM_ID(uomRecord.getC_UOM_ID());
			saveRecord(inventoryLineHURecord);
		}

		final InventoryLine result = inventoryRepository
				.getById(inventoryId)
				.getLineById(inventoryLineId);
		assertThat(result.getInventoryLineHUs())
				.extracting("huId", "qtyBook", "qtyCount")
				.containsOnly(tuple(null, Quantity.of("2", uomRecord), Quantity.of("10", uomRecord)));
	}

	@Test
	void retrieveAllLinesForHU_lineLinkedViaHUAssignmentOnly()
	{
		final HuId huId = HuId.ofRepoId(500);
		InventoryTestHelper.createStorageFor(ProductId.ofRepoId(40), Quantity.of(TEN, uomRecord), huId);

		final InventoryId inventoryId = inventoryRecord()
				.docBaseAndSubType(AggregationType.SINGLE_HU.getDocBaseAndSubType())
				.movementDate("2020-06-15")
				.build();

		final I_M_InventoryLine inventoryLineRecord = newInstance(I_M_InventoryLine.class);
		inventoryLineRecord.setM_Inventory_ID(inventoryId.getRepoId());
		inventoryLineRecord.setC_UOM_ID(uomRecord.getC_UOM_ID());
		inventoryLineRecord.setM_Locator_ID(locatorRecord.getM_Locator_ID());
		inventoryLineRecord.setM_Product_ID(40);
		saveRecord(inventoryLineRecord);

		// the ONLY link between the HU and the line: an M_HU_Assignment pointing at the line
		final I_M_HU_Assignment huAssignment = newInstance(I_M_HU_Assignment.class);
		huAssignment.setAD_Table_ID(TableIdsCache.instance.getTableIdNotNull(I_M_InventoryLine.Table_Name).getRepoId());
		huAssignment.setRecord_ID(inventoryLineRecord.getM_InventoryLine_ID());
		huAssignment.setM_HU_ID(huId.getRepoId());
		saveRecord(huAssignment);

		assertThat(inventoryRepository.retrieveAllLinesForHU(huId))
				.extracting(I_M_InventoryLine::getM_InventoryLine_ID)
				.containsExactly(inventoryLineRecord.getM_InventoryLine_ID());
	}

}
