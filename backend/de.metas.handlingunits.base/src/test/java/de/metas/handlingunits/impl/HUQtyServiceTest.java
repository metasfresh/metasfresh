package de.metas.handlingunits.impl;

import de.metas.acct.GLCategoryId;
import de.metas.business.BusinessTestHelper;
import de.metas.document.DocBaseType;
import de.metas.document.DocSubType;
import de.metas.document.IDocTypeDAO;
import de.metas.document.IDocTypeDAO.DocTypeCreateRequest;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.UpdateHUQtyRequest;
import de.metas.handlingunits.inventory.Inventory;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.inventory.interceptor.M_Inventory;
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
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Warehouse;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies when {@link HUQtyService#updateQty(UpdateHUQtyRequest)} creates an inventory document if the new qty equals the current HU qty.
 */
@ExtendWith(AdempiereTestWatcher.class)
public class HUQtyServiceTest
{
	private HUTestHelper helper;
	private HUQtyService huQtyService;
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
	}

	private Quantity kg(final String qty)
	{
		return Quantity.of(qty, uomKg);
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
}
