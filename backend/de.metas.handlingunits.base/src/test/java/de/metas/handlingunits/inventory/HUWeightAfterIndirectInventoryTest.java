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

package de.metas.handlingunits.inventory;

import de.metas.acct.GLCategoryId;
import de.metas.ad_reference.ADReferenceService;
import de.metas.business.BusinessTestHelper;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.document.IDocTypeDAO;
import de.metas.document.IDocTypeDAO.DocTypeCreateRequest;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUContextFactory;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.allocation.impl.HUProducerDestination;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.IWeightable;
import de.metas.handlingunits.attribute.weightable.PlainWeightable;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.impl.HUQtyService;
import de.metas.handlingunits.inventory.interceptor.M_Inventory;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Attribute;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.picking.QtyRejectedReasonCode;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueSchedule;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleCreateRequest;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleProcessRequest;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleRepository;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleService;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.weighting.WeightHUCommand;
import de.metas.organization.OrgId;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.Services;
import de.metas.util.lang.SeqNo;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.mm.attributes.AttributeId;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.adempiere.warehouse.LocatorId;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Attribute;
import org.compiere.model.I_M_AttributeSetInstance;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderRoutingActivityId;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.ZonedDateTime;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * HU weights when an inventory is not entered by the user, but booked by another function: weighing, manufacturing issue, picking with missing stock.
 * <p>
 * The product has a weight: 1 kg net and 1.02 kg gross per kg. The HUs have a lot number, so the inventory line has an attribute set,
 * and that attribute set also carries the weights.
 * <p>
 * Test level: the weights of these three flows are asserted only here, in memory. Playwright tests exist for the manufacturing write-off flow
 * ({@code e2e/mobile-webui/tests/spec/manufacturing/issue_emptyHU_biggerHU.spec.js}), but they do not check the HU weight; Playwright could check it
 * with {@code Backend.expect} (as {@code issue_catchweight_wholeHU.spec.js} does), this is not done yet. Weighing and picking with missing stock
 * have no higher-level test. What this class does not prove: behaviour that differs only on PostgreSQL or through the mobile UI.
 * The user-entered count is covered on the database by {@code inventoryHUWeight.feature}.
 */
@ExtendWith(AdempiereTestWatcher.class)
class HUWeightAfterIndirectInventoryTest
{
	private static final String LOT_NUMBER = "L1";

	private HUTestHelper helper;
	private IHandlingUnitsBL handlingUnitsBL;
	private IDocTypeDAO docTypeDAO;
	private IAttributeSetInstanceBL attributeSetInstanceBL;
	private ITrxManager trxManager;
	private IHUContextFactory huContextFactory;
	private InventoryService inventoryService;
	private HUQtyService huQtyService;
	private PPOrderIssueScheduleService ppOrderIssueScheduleService;

	private ProductId productId;
	private LocatorId locatorId;

	@BeforeEach
	void beforeEach()
	{
		helper = HUTestHelper.newInstanceOutOfTrx();
		handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
		docTypeDAO = Services.get(IDocTypeDAO.class);
		attributeSetInstanceBL = Services.get(IAttributeSetInstanceBL.class);
		trxManager = Services.get(ITrxManager.class);
		huContextFactory = Services.get(IHUContextFactory.class);

		inventoryService = InventoryService.newInstanceForUnitTesting();
		huQtyService = new HUQtyService(inventoryService);
		ppOrderIssueScheduleService = new PPOrderIssueScheduleService(new PPOrderIssueScheduleRepository(), huQtyService);
		SpringContextHolder.registerJUnitBean(HUQRCodesService.newInstanceForUnitTesting());
		SpringContextHolder.registerJUnitBean(ADReferenceService.newMocked());
		POJOLookupMap.get().addModelValidator(new M_Inventory(inventoryService));

		final I_M_Product product = BusinessTestHelper.createProduct("product", helper.uomKg);
		product.setWeight(new BigDecimal("1"));
		product.setGrossWeight(new BigDecimal("1.02"));
		product.setGrossWeight_UOM_ID(helper.uomKg.getC_UOM_ID());
		saveRecord(product);
		productId = ProductId.ofRepoId(product.getM_Product_ID());

		locatorId = LocatorId.ofRecord(BusinessTestHelper.createLocator("locator", BusinessTestHelper.createWarehouse("warehouse")));

		createInventoryDocType(DocSubType.SingleHUInventory);
		createInventoryDocType(DocSubType.VirtualInventory);

		helper.attr_LotNumber.setIsStorageRelevant(true);
		saveRecord(helper.attr_LotNumber);
		setUseInASI(helper.attr_WeightNet);
		setUseInASI(helper.attr_WeightTare);
		setUseInASI(helper.attr_WeightGross);
	}

	@Nested
	class Weighing
	{
		@ParameterizedTest(name = "400 to {0} kg")
		@CsvSource({
				// weight, tare
				"390, 7.8",
				"410, 8.2",
		})
		void cu(final String weight, final String expectedTare)
		{
			final HuId huId = createCU("400");
			assertHU(huId, "400", "400", "8");

			weigh(huId, weight);
			assertHU(huId, weight, weight, expectedTare);
		}

		@ParameterizedTest(name = "400 to {0} kg")
		@CsvSource({
				// weight, tare
				"390, 7.8",
				"410, 8.2",
		})
		void lu(final String weight, final String expectedTare)
		{
			final HuId huId = createLU("400");
			assertHU(huId, "400", "400", "8");

			weigh(huId, weight);
			assertHU(huId, weight, weight, expectedTare);
		}
	}

	@Nested
	class ManufacturingIssue
	{
		@Test
		void restOfTheHUIsWrittenOff()
		{
			final HuId huId = createCU("100");
			final HuId issuedHUId = splitCU(huId, "70");
			assertHU(huId, "30", "30", "0.6");

			issueNothing(huId, null, QtyRejectedReasonCode.EMPTIED);

			assertHU(huId, "0", "0", "0");
			assertHU(issuedHUId, "70", "70", "1.4");
		}

		@ParameterizedTest(name = "102 to {0} kg gross")
		@CsvSource({
				// weightGross, qty = weightGross - tare before, tare
				"95,  93,  1.86",
				"120, 118, 2.36",
		})
		void huIsWeighedBefore(final String weightGross, final String expectedQty, final String expectedTare)
		{
			final HuId huId = createCU("100");
			assertHU(huId, "100", "100", "2");

			issueNothing(huId, weightGross, null);

			assertHU(huId, expectedQty, expectedQty, expectedTare);
		}
	}

	@ParameterizedTest(name = "WeightNet already on the line: {0}")
	@CsvSource(value = { "-", "5" }, nullValues = "-")
	void pickingWithMissingStock(@Nullable final String weightNetOfLine)
	{
		final HuId huId = inventoryService.createInventoryForMissingQty(CreateVirtualInventoryWithQtyReq.builder()
				.clientId(ClientId.ofRepoIdOrSystem(Env.getAD_Client_ID(Env.getCtx())))
				.orgId(OrgId.ANY)
				.warehouseId(locatorId.getWarehouseId())
				.locatorId(locatorId)
				.productId(productId)
				.qty(Quantity.of(new BigDecimal("7"), helper.uomKg))
				.movementDate(ZonedDateTime.parse("2026-12-16T10:00:00+01:00"))
				.attributeSetInstanceId(createASI(weightNetOfLine))
				.build());

		assertHU(huId, "7", "7", "0.14");
	}

	private void createInventoryDocType(final DocSubType docSubType)
	{
		docTypeDAO.createDocType(DocTypeCreateRequest.builder()
				.ctx(Env.getCtx())
				.docBaseType(DocBaseType.MaterialPhysicalInventory)
				.docSubType(docSubType)
				.name("inventory " + docSubType)
				.glCategoryId(GLCategoryId.ofRepoId(123))
				.build());
	}

	private void setUseInASI(final I_M_Attribute attribute)
	{
		final I_M_HU_PI_Attribute piAttribute = POJOLookupMap.get().getFirstOnly(
				I_M_HU_PI_Attribute.class,
				record -> record.getM_Attribute_ID() == attribute.getM_Attribute_ID());
		piAttribute.setUseInASI(true);
		saveRecord(piAttribute);
	}

	private HuId createCU(final String qty)
	{
		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI();
		producer.setLocatorId(locatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		helper.load(producer, productId, new BigDecimal(qty), helper.uomKg);

		final I_M_HU hu = producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no HU"));
		return setLotNumber(HuId.ofRepoId(hu.getM_HU_ID()));
	}

	private HuId createLU(final String qty)
	{
		final I_M_HU_PI piTU = helper.createHUDefinition("TU", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		final I_M_HU_PI_Item_Product piTUItemProduct = helper.assignProduct(helper.createHU_PI_Item_Material(piTU), productId, BigDecimal.TEN, helper.uomKg);
		final I_M_HU_PI piLU = helper.createHUDefinition("LU", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		final I_M_HU_PI_Item piLUItem = helper.createHU_PI_Item_IncludedHU(piLU, piTU, new BigDecimal("40"));

		return setLotNumber(helper.newLUs()
				.huStatus(X_M_HU.HUSTATUS_Active)
				.locatorId(locatorId)
				.loadingUnitPIItem(piLUItem)
				.tuPIItemProduct(piTUItemProduct)
				.totalQtyCU(new BigDecimal(qty))
				.buildSingleLUId());
	}

	private HuId setLotNumber(final HuId huId)
	{
		final IAttributeStorage huAttributes = getAttributeStorage(huId);
		huAttributes.setSaveOnChange(true);
		huAttributes.setValue(helper.attr_LotNumber, LOT_NUMBER);
		huAttributes.saveChangesIfNeeded();
		return huId;
	}

	private HuId splitCU(final HuId huId, final String qty)
	{
		final I_M_HU splitHU = HUTransformService.newInstance(helper.getHUContext())
				.cuToNewCU(handlingUnitsBL.getById(huId), Quantity.of(new BigDecimal(qty), helper.uomKg))
				.get(0);
		return HuId.ofRepoId(splitHU.getM_HU_ID());
	}

	private AttributeSetInstanceId createASI(@Nullable final String weightNet)
	{
		final I_M_AttributeSetInstance asi = newInstance(I_M_AttributeSetInstance.class);
		saveRecord(asi);
		final AttributeSetInstanceId asiId = AttributeSetInstanceId.ofRepoId(asi.getM_AttributeSetInstance_ID());
		if (weightNet != null)
		{
			attributeSetInstanceBL
					.setAttributeInstanceValue(asiId, AttributeId.ofRepoId(helper.attr_WeightNet.getM_Attribute_ID()), new BigDecimal(weightNet));
		}
		return asiId;
	}

	private void weigh(final HuId huId, final String weight)
	{
		WeightHUCommand.builder()
				.huQtyService(huQtyService)
				.huId(huId)
				.targetWeight(PlainWeightable.builder()
						.uom(helper.uomKg)
						.weightGross(new BigDecimal(weight))
						.weightNet(new BigDecimal(weight))
						.build())
				.build()
				.execute();
	}

	/**
	 * Only the steps before and after the issue itself: weighing the HU and writing off its rest.
	 */
	private void issueNothing(final HuId huId, @Nullable final String weightGrossBeforeIssue, @Nullable final QtyRejectedReasonCode rejectedReasonCode)
	{
		final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
		ppOrder.setDocumentNo("ppOrder");
		saveRecord(ppOrder);
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());

		final PPOrderIssueSchedule issueSchedule = ppOrderIssueScheduleService.createSchedule(PPOrderIssueScheduleCreateRequest.builder()
				.ppOrderId(ppOrderId)
				.ppOrderBOMLineId(PPOrderBOMLineId.ofRepoId(1))
				.seqNo(SeqNo.ofInt(10))
				.productId(productId)
				.qtyToIssue(Quantity.of(BigDecimal.ONE, helper.uomKg))
				.issueFromHUId(huId)
				.issueFromLocatorId(locatorId)
				.build());

		final PPOrderIssueScheduleProcessRequest request = PPOrderIssueScheduleProcessRequest.builder()
				.activityId(PPOrderRoutingActivityId.ofRepoId(ppOrderId, 1))
				.issueScheduleId(issueSchedule.getId())
				.huWeightGrossBeforeIssue(weightGrossBeforeIssue != null ? new BigDecimal(weightGrossBeforeIssue) : null)
				.qtyIssued(BigDecimal.ZERO)
				.qtyRejected(rejectedReasonCode != null ? BigDecimal.ONE : null)
				.qtyRejectedReasonCode(rejectedReasonCode)
				.build();

		trxManager.runInThreadInheritedTrx(() -> ppOrderIssueScheduleService.issue(request));
	}

	private IAttributeStorage getAttributeStorage(final HuId huId)
	{
		return huContextFactory
				.createMutableHUContext()
				.getHUAttributeStorageFactory()
				.getAttributeStorage(load(huId, I_M_HU.class));
	}

	private void assertHU(final HuId huId, final String expectedQty, final String expectedNet, final String expectedTare)
	{
		final BigDecimal qty = handlingUnitsBL.getStorageFactory().getStorage(load(huId, I_M_HU.class)).getProductStorage(productId).getQty().toBigDecimal();
		assertThat(qty).as("Qty").isEqualByComparingTo(expectedQty);

		final IWeightable weightable = Weightables.wrap(getAttributeStorage(huId));
		assertThat(weightable.getWeightNet()).as("WeightNet").isEqualByComparingTo(expectedNet);
		assertThat(weightable.getWeightTare()).as("WeightTare").isEqualByComparingTo(expectedTare);
		assertThat(weightable.getWeightGross()).as("WeightGross").isEqualByComparingTo(new BigDecimal(expectedNet).add(new BigDecimal(expectedTare)));
	}
}
