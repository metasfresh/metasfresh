package de.metas.handlingunits.impl;

import de.metas.acct.GLCategoryId;
import de.metas.business.BusinessTestHelper;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.document.IDocTypeDAO;
import de.metas.document.IDocTypeDAO.DocTypeCreateRequest;
import de.metas.document.engine.DocStatus;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.UpdateHUQtyRequest;
import de.metas.handlingunits.inventory.Inventory;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.interceptor.M_Inventory;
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
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.util.Services;
import com.google.common.collect.ImmutableList;
import org.adempiere.ad.wrapper.POJOLookupMap;
import org.adempiere.test.AdempiereTestWatcher;
import org.adempiere.warehouse.LocatorId;
import org.compiere.model.I_C_BPartner;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.util.UUID;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies when {@link HUQtyService#updateQty(UpdateHUQtyRequest)} creates an inventory document if the new qty equals the current HU qty.
 */
@ExtendWith(AdempiereTestWatcher.class)
public class HUQtyServiceTest
{
	private HUTestHelper helper;
	private HUQtyService huQtyService;
	private HuId huId;
	private I_C_UOM uomKg;
	private LocatorId locatorId;
	private ProductId productId;

	@BeforeEach
	public void beforeEach()
	{
		helper = HUTestHelper.newInstanceOutOfTrx();

		final InventoryService inventoryService = InventoryService.newInstanceForUnitTesting();
		huQtyService = new HUQtyService(inventoryService);
		POJOLookupMap.get().addModelValidator(new M_Inventory(inventoryService));

		uomKg = helper.uomKg;
		productId = BusinessTestHelper.createProductId("product", uomKg);

		final I_M_Warehouse warehouse = BusinessTestHelper.createWarehouse("warehouse");
		final I_M_Locator locator = BusinessTestHelper.createLocator("locator", warehouse);
		locatorId = LocatorId.ofRecord(locator);

		Services.get(IDocTypeDAO.class).createDocType(DocTypeCreateRequest.builder()
				.ctx(Env.getCtx())
				.docBaseType(DocBaseType.MaterialPhysicalInventory)
				.docSubType(DocSubType.SingleHUInventory)
				.name("inventory")
				.glCategoryId(GLCategoryId.ofRepoId(123))
				.build());

		final I_M_HU_PI piTU = helper.createHUDefinition("TU", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		final I_M_HU_PI_Item piTU_Item = helper.createHU_PI_Item_Material(piTU);
		final I_M_HU_PI_Item_Product piTU_Item_Product = helper.assignProduct(piTU_Item, productId, new BigDecimal("10"), uomKg);
		final I_M_HU_PI piLU = helper.createHUDefinition("LU", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		final I_M_HU_PI_Item piLU_Item = helper.createHU_PI_Item_IncludedHU(piLU, piTU, new BigDecimal("40"), (I_C_BPartner)null);

		huId = helper.newLUs()
				.huStatus(X_M_HU.HUSTATUS_Active)
				.locatorId(locatorId)
				.loadingUnitPIItem(piLU_Item)
				.tuPIItemProduct(piTU_Item_Product)
				.totalQtyCU(new BigDecimal("400"))
				.buildSingleLUId();
	}

	private Quantity kg(final String qty)
	{
		return Quantity.of(qty, uomKg);
	}

	private UpdateHUQtyRequest.UpdateHUQtyRequestBuilder request(final String qty)
	{
		return UpdateHUQtyRequest.builder().huId(huId).qty(kg(qty));
	}

	@Test
	public void unchangedQty_flagOn_createsCompletedInventory()
	{
		final Inventory inventory = huQtyService.updateQty(request("400").isCreateDocIfQtyUnchanged(true).build());

		assertThat(inventory).isNotNull();
		assertThat(inventory.getDocStatus()).isEqualTo(DocStatus.Completed);
		assertThat(inventory.getLines()).hasSize(1);
		assertThat(inventory.getHuIds()).containsExactly(huId);
		assertThat(inventory.getLines().get(0).getInventoryLineHUs()).hasSize(1);
		assertThat(inventory.getLines().get(0).getInventoryLineHUs().get(0).getQtyBook().toBigDecimal()).isEqualByComparingTo("400");
		assertThat(inventory.getLines().get(0).getInventoryLineHUs().get(0).getQtyCount().toBigDecimal()).isEqualByComparingTo("400");
	}

	@Test
	public void unchangedQty_flagOff_createsNothing()
	{
		assertThat(huQtyService.updateQty(request("400").build())).isNull();
	}

	@Test
	public void unchangedQty_flagOn_butNoHuId_createsNothing()
	{
		final Inventory inventory = huQtyService.updateQty(UpdateHUQtyRequest.builder()
				.huId(null)
				.huQRCode(HUQRCode.builder()
						.id(HUQRCodeUniqueId.ofUUID(UUID.randomUUID()))
						.packingInfo(HUQRCodePackingInfo.builder()
								.huUnitType(HUQRCodeUnitType.TU)
								.packingInstructionsId(HuPackingInstructionsId.VIRTUAL)
								.caption("TU")
								.build())
						.product(HUQRCodeProductInfo.builder().id(productId).code("product").name("product").build())
						.attributes(ImmutableList.of())
						.build())
				.locatorId(locatorId)
				.qty(kg("0"))
				.isCreateDocIfQtyUnchanged(true)
				.build());
		assertThat(inventory).isNull();
	}

	@Test
	public void changedQty_createsInventory_withOrWithoutFlag()
	{
		assertThat(huQtyService.updateQty(request("390").build())).isNotNull();
		assertThat(huQtyService.updateQty(request("380").isCreateDocIfQtyUnchanged(true).build())).isNotNull();
	}
}
