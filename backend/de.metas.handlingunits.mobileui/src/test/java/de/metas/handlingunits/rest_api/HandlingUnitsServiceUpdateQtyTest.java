/*
 * #%L
 * de.metas.handlingunits.mobileui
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

package de.metas.handlingunits.rest_api;

import com.google.common.collect.ImmutableList;
import de.metas.acct.GLCategoryId;
import de.metas.ad_reference.ADReferenceService;
import de.metas.business.BusinessTestHelper;
import de.metas.common.rest_api.v2.JsonQuantity;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.document.IDocTypeDAO;
import de.metas.document.IDocTypeDAO.DocTypeCreateRequest;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHUContextFactory;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.attribute.storage.IAttributeStorage;
import de.metas.handlingunits.attribute.weightable.IWeightable;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.handlingunits.grai.HUGraiService;
import de.metas.handlingunits.grai.HUPIGraiRepository;
import de.metas.handlingunits.impl.HUQtyService;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.interceptor.M_Inventory;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.model.HUQRCodePackingInfo;
import de.metas.handlingunits.qrcodes.model.HUQRCodeProductInfo;
import de.metas.handlingunits.qrcodes.model.HUQRCodeUniqueId;
import de.metas.handlingunits.qrcodes.model.HUQRCodeUnitType;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.report.labels.HULabelService;
import de.metas.inventory.InventoryCandidateRepository;
import de.metas.inventory.InventoryCandidateService;
import de.metas.material.planning.ddorder.DistributionNetworkRepository;
import de.metas.product.ProductId;
import de.metas.scannable_code.ScannedCode;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestWatcher;
import org.adempiere.warehouse.LocatorId;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_M_Product;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link HandlingUnitsService#updateQty(JsonHUQtyChangeRequest, boolean)} as the mobile HU Manager calls it: the label of one TU is scanned and its qty is changed.
 * <p>
 * A TU holds 10 kg. The product weighs 1 kg net per kg, the packing material of a TU 0.5 kg and the one of a pallet 25 kg.
 */
@ExtendWith(AdempiereTestWatcher.class)
class HandlingUnitsServiceUpdateQtyTest
{
	private HUTestHelper helper;
	private IHandlingUnitsBL handlingUnitsBL;
	private IHandlingUnitsDAO handlingUnitsDAO;
	private HUQRCodesService huQRCodesService;
	private HandlingUnitsService handlingUnitsService;

	private ProductId productId;
	private LocatorId locatorId;
	private I_M_HU_PI_Item_Product tuPIItemProduct;
	private I_M_HU_PI_Item luPIItem;

	@BeforeEach
	void beforeEach()
	{
		helper = HUTestHelper.newInstanceOutOfTrx();
		handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
		handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);

		huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
		SpringContextHolder.registerJUnitBean(huQRCodesService);
		SpringContextHolder.registerJUnitBean(new DistributionNetworkRepository());
		final ADReferenceService adReferenceService = ADReferenceService.newMocked();
		SpringContextHolder.registerJUnitBean(adReferenceService);
		final InventoryService inventoryService = InventoryService.newInstanceForUnitTesting();
		POJOLookupMap.get().addModelValidator(new M_Inventory(inventoryService));
		handlingUnitsService = new HandlingUnitsService(
				huQRCodesService,
				new HUQtyService(inventoryService, huQRCodesService),
				HULabelService.newInstanceForUnitTesting(),
				new InventoryCandidateService(adReferenceService, new InventoryCandidateRepository()),
				new HUGraiService(new HUPIGraiRepository()));

		final I_M_Product product = BusinessTestHelper.createProduct("product", helper.uomKg);
		product.setWeight(BigDecimal.ONE);
		saveRecord(product);
		productId = ProductId.ofRepoId(product.getM_Product_ID());

		final I_M_Warehouse warehouse = BusinessTestHelper.createWarehouse("warehouse");
		helper.addEmptiesNetworkLine(warehouse);
		locatorId = LocatorId.ofRecord(BusinessTestHelper.createLocator("locator", warehouse));

		Services.get(IDocTypeDAO.class).createDocType(DocTypeCreateRequest.builder()
				.ctx(Env.getCtx())
				.docBaseType(DocBaseType.MaterialPhysicalInventory)
				.docSubType(DocSubType.SingleHUInventory)
				.name("inventory")
				.glCategoryId(GLCategoryId.ofRepoId(123))
				.build());

		final I_M_HU_PI tuPI = helper.createHUDefinition("TU", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		tuPIItemProduct = helper.assignProduct(helper.createHU_PI_Item_Material(tuPI), productId, BigDecimal.TEN, helper.uomKg);
		helper.createHU_PI_Item_PackingMaterial(tuPI, helper.pmBag);
		final I_M_HU_PI luPI = helper.createHUDefinition("LU", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		luPIItem = helper.createHU_PI_Item_IncludedHU(luPI, tuPI, new BigDecimal("40"));
		helper.createHU_PI_Item_PackingMaterial(luPI, helper.pmPalet);
	}

	@Nested
	class separateTU
	{
		@Test
		void staysOnItsPallet()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);
			final HUQRCode tuQRCode = assignQRCode(tuId);

			assertThat(changeQty(tuId, tuQRCode, "4")).isEqualTo(tuId);
			assertTUOnPallet(tuId, "4", palletId, "34", 4);

			changeQty(tuId, tuQRCode, "7");
			assertTUOnPallet(tuId, "7", palletId, "37", 4);
		}

		@Test
		void withoutQRCode()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);

			changeQty(tuId, null, "4");

			assertTUOnPallet(tuId, "4", palletId, "34", 4);
		}

		@Test
		void unchangedQty_staysOnItsPallet()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);

			changeQty(tuId, assignQRCode(tuId), "5");

			assertTUOnPallet(tuId, "5", palletId, "35", 4);
		}

		@Test
		void onlyTUOfThePallet_palletSurvives()
		{
			final HuId palletId = createPallet("5");
			final HuId tuId = getSeparateTUId(palletId);

			changeQty(tuId, assignQRCode(tuId), "4");

			assertTUOnPallet(tuId, "4", palletId, "4", 1);
		}

		@Test
		void lotNumberIsSetToo()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);

			handlingUnitsService.updateQty(request(tuId, assignQRCode(tuId), "4").toBuilder().setLotNo(true).lotNo("L1").build(), true);

			assertTUOnPallet(tuId, "4", palletId, "34", 4);
			assertThat(getAttributeStorage(tuId).getValueAsString(helper.attr_LotNumber)).isEqualTo("L1");
		}

		/**
		 * Taking the TU off and putting it back would fail here.
		 */
		@Test
		void palletPackingInstructionsDoNotListTheTUAnymore()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);
			luPIItem.setIsActive(false);
			saveRecord(luPIItem);

			changeQty(tuId, assignQRCode(tuId), "4");

			assertTUOnPallet(tuId, "4", palletId, "34", 4);
		}

		@Test
		void toZero()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);

			changeQty(tuId, assignQRCode(tuId), "0");

			assertThat(isDestroyed(tuId)).isTrue();
			assertThat(isDestroyed(palletId)).isFalse();
			assertPallet(palletId, "30", 3);
		}

		@Test
		void onlyTUOfThePallet_toZero()
		{
			final HuId palletId = createPallet("5");
			final HuId tuId = getSeparateTUId(palletId);

			changeQty(tuId, assignQRCode(tuId), "0");

			assertThat(isDestroyed(tuId)).isTrue();
			assertThat(isDestroyed(palletId)).isTrue();
		}

		@Test
		void reserved_isRefused()
		{
			final HuId palletId = createPallet("35");
			final HuId tuId = getSeparateTUId(palletId);
			final HUQRCode tuQRCode = assignQRCode(tuId);
			final I_M_HU tu = load(tuId, I_M_HU.class);
			tu.setIsReserved(true);
			saveRecord(tu);

			assertThatThrownBy(() -> changeQty(tuId, tuQRCode, "4"))
					.isInstanceOf(AdempiereException.class)
					.hasMessageContaining("CannotTransformReservedHU");

			assertTUOnPallet(tuId, "5", palletId, "35", 4);
		}
	}

	@Nested
	class tuOfGroup
	{
		@Test
		void staysOnItsPallet()
		{
			final HuId palletId = createPallet("30");
			final HuId groupId = getSingleIncludedId(palletId);
			final HUQRCode tuQRCode = assignQRCode(groupId);

			final HuId tuId = changeQty(groupId, tuQRCode, "9");
			assertThat(tuId).isNotEqualTo(groupId);
			assertTUOnPallet(tuId, "9", palletId, "29", 3);

			assertThat(changeQty(tuId, tuQRCode, "8")).isEqualTo(tuId);
			assertTUOnPallet(tuId, "8", palletId, "28", 3);
		}

		@Test
		void severalTUsChanged()
		{
			final HuId palletId = createPallet("40");
			final HuId groupId = getSingleIncludedId(palletId);

			final HuId tu1Id = changeQty(groupId, assignQRCode(groupId), "9");
			assertTUOnPallet(tu1Id, "9", palletId, "39", 4);

			final HuId tu2Id = changeQty(groupId, assignQRCode(groupId), "8");
			assertTUOnPallet(tu2Id, "8", palletId, "37", 4);
			assertTU(tu1Id, "9");
		}

		@Test
		void withoutQRCode()
		{
			final HuId palletId = createPallet("30");

			final HuId tuId = changeQty(getSingleIncludedId(palletId), null, "9");

			assertTUOnPallet(tuId, "9", palletId, "29", 3);
		}

		@Test
		void onlyTUOfThePallet_palletSurvives()
		{
			final HuId palletId = createPallet("10");
			final HuId groupId = getSingleIncludedId(palletId);
			assertThat(handlingUnitsBL.isAggregateHU(load(groupId, I_M_HU.class))).as("guard: group").isTrue();

			final HuId tuId = changeQty(groupId, assignQRCode(groupId), "9");

			assertTUOnPallet(tuId, "9", palletId, "9", 1);
			assertThat(handlingUnitsBL.getTUsCount(load(tuId, I_M_HU.class)).toInt()).isEqualTo(1);
		}
	}

	@Test
	void tuWithoutPallet()
	{
		final HuId palletId = createPallet("35");
		final HuId tuId = getSeparateTUId(palletId);
		HUTransformService.newInstance().extractToTopLevel(tuId, null);

		changeQty(tuId, assignQRCode(tuId), "4");

		assertOnPallet(tuId, tuId);
		assertTU(tuId, "4");
		assertQty(palletId, "30");
	}

	private HuId createPallet(final String qty)
	{
		return helper.newLUs()
				.huStatus(X_M_HU.HUSTATUS_Active)
				.locatorId(locatorId)
				.loadingUnitPIItem(luPIItem)
				.tuPIItemProduct(tuPIItemProduct)
				.totalQtyCU(new BigDecimal(qty))
				.buildSingleLUId();
	}

	private HuId getSeparateTUId(final HuId palletId)
	{
		final List<I_M_HU> separateTUs = handlingUnitsDAO.retrieveIncludedHUs(palletId)
				.stream()
				.filter(hu -> !handlingUnitsBL.isAggregateHU(hu))
				.collect(Collectors.toList());
		return HuId.ofRepoId(CollectionUtils.singleElement(separateTUs).getM_HU_ID());
	}

	private HuId getSingleIncludedId(final HuId palletId)
	{
		return HuId.ofRepoId(CollectionUtils.singleElement(handlingUnitsDAO.retrieveIncludedHUs(palletId)).getM_HU_ID());
	}

	private HUQRCode assignQRCode(final HuId huId)
	{
		final HUQRCode qrCode = HUQRCode.builder()
				.id(HUQRCodeUniqueId.ofUUID(UUID.randomUUID()))
				.packingInfo(HUQRCodePackingInfo.builder()
						.huUnitType(HUQRCodeUnitType.TU)
						.packingInstructionsId(HuPackingInstructionsId.ofRepoId(tuPIItemProduct.getM_HU_PI_Item().getM_HU_PI_Version().getM_HU_PI_ID()))
						.caption("TU")
						.build())
				.product(HUQRCodeProductInfo.builder().id(productId).code("product").name("product").build())
				.attributes(ImmutableList.of())
				.build();
		huQRCodesService.assign(qrCode, huId, true);
		return qrCode;
	}

	private HuId changeQty(final HuId huId, @Nullable final HUQRCode qrCode, final String qty)
	{
		return handlingUnitsService.updateQty(request(huId, qrCode, qty), true);
	}

	private JsonHUQtyChangeRequest request(final HuId huId, @Nullable final HUQRCode qrCode, final String qty)
	{
		return JsonHUQtyChangeRequest.builder()
				.huId(huId)
				.huQRCode(qrCode != null ? ScannedCode.ofString(qrCode.toGlobalQRCodeString()) : null)
				.qty(JsonQuantity.builder().qty(new BigDecimal(qty)).uomCode(helper.uomKg.getX12DE355()).build())
				.splitOneIfAggregated(true)
				.build();
	}

	private void assertTUOnPallet(final HuId tuId, final String expectedTUQty, final HuId palletId, final String expectedPalletQty, final int expectedQtyTUs)
	{
		assertOnPallet(tuId, palletId);
		assertTU(tuId, expectedTUQty);
		assertPallet(palletId, expectedPalletQty, expectedQtyTUs);
	}

	private void assertTU(final HuId tuId, final String expectedQty)
	{
		assertQty(tuId, expectedQty);
		assertWeights(tuId, new BigDecimal(expectedQty), helper.pBag_Weight_0_5Kg);
	}

	private void assertPallet(final HuId palletId, final String expectedQty, final int expectedQtyTUs)
	{
		assertQty(palletId, expectedQty);
		assertWeights(palletId,
				new BigDecimal(expectedQty),
				helper.pPalet_Weight_25kg.add(helper.pBag_Weight_0_5Kg.multiply(BigDecimal.valueOf(expectedQtyTUs))));
	}

	private void assertOnPallet(final HuId tuId, final HuId topLevelHUId)
	{
		assertThat(isDestroyed(topLevelHUId)).as("%s destroyed", topLevelHUId).isFalse();
		assertThat(handlingUnitsBL.getTopLevelParent(tuId).getM_HU_ID()).as("top level HU of the TU").isEqualTo(topLevelHUId.getRepoId());
	}

	private void assertWeights(final HuId huId, final BigDecimal expectedNet, final BigDecimal expectedTare)
	{
		final IWeightable weightable = Weightables.wrap(getAttributeStorage(huId));
		assertThat(weightable.getWeightNet()).as("WeightNet of %s", huId).isEqualByComparingTo(expectedNet);
		assertThat(weightable.getWeightTareTotal()).as("WeightTare of %s", huId).isEqualByComparingTo(expectedTare);
		assertThat(weightable.getWeightGross()).as("WeightGross of %s", huId).isEqualByComparingTo(expectedNet.add(expectedTare));
	}

	private void assertQty(final HuId huId, final String expected)
	{
		final BigDecimal qty = handlingUnitsBL.getStorageFactory().getStorage(load(huId, I_M_HU.class)).getProductStorage(productId).getQty().toBigDecimal();
		assertThat(qty).as("Qty of %s", huId).isEqualByComparingTo(expected);
	}

	private boolean isDestroyed(final HuId huId)
	{
		return handlingUnitsBL.isDestroyed(load(huId, I_M_HU.class));
	}

	private IAttributeStorage getAttributeStorage(final HuId huId)
	{
		return Services.get(IHUContextFactory.class)
				.createMutableHUContext()
				.getHUAttributeStorageFactory()
				.getAttributeStorage(load(huId, I_M_HU.class));
	}
}
