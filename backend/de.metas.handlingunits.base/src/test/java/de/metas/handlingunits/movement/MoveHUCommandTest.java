package de.metas.handlingunits.movement;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.product.ProductId;
import de.metas.scannable_code.ScannedCode;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoveHUCommandTest
{
	private static final BigDecimal QTY_CUs_per_TU = new BigDecimal("10");
	private static final int QTY_TUs_per_LU = 5;

	private HUTestHelper helper;
	private IHandlingUnitsBL handlingUnitsBL;
	private IHandlingUnitsDAO handlingUnitsDAO;
	private HUQRCodesService huQRCodesService;

	private I_M_HU_PI_Item luPIItem;
	private I_M_HU_PI_Item_Product tuPIItemProduct;
	private LocatorId locatorId;

	@BeforeEach
	void beforeEach()
	{
		helper = HUTestHelper.newInstanceOutOfTrx();
		handlingUnitsBL = helper.handlingUnitsBL();
		handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
		huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();

		final ProductId productId = BusinessTestHelper.createProductId("P1", helper.uomEach);
		final I_M_HU_PI tuPI = helper.createHUDefinition("TU", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		tuPIItemProduct = helper.assignProduct(helper.createHU_PI_Item_Material(tuPI), productId, QTY_CUs_per_TU, helper.uomEach);
		final I_M_HU_PI luPI = helper.createHUDefinition("LU", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		luPIItem = helper.createHU_PI_Item_IncludedHU(luPI, tuPI, BigDecimal.valueOf(QTY_TUs_per_LU));

		final I_M_Warehouse warehouse = InterfaceWrapperHelper.newInstance(I_M_Warehouse.class);
		warehouse.setValue("WH");
		warehouse.setName("WH");
		InterfaceWrapperHelper.saveRecord(warehouse);
		final I_M_Locator locator = InterfaceWrapperHelper.newInstance(I_M_Locator.class);
		locator.setM_Warehouse_ID(warehouse.getM_Warehouse_ID());
		locator.setValue("LOC");
		InterfaceWrapperHelper.saveRecord(locator);
		locatorId = LocatorId.ofRepoId(WarehouseId.ofRepoId(warehouse.getM_Warehouse_ID()), locator.getM_Locator_ID());
	}

	/**
	 * Some TUs of an aggregate HU are moved onto an LU that is given by its {@code M_HU_ID} instead of a scanned code.
	 */
	@Test
	void moveTUsOutOfAggregate_ontoLUGivenByHuId()
	{
		final I_M_HU sourceLU = createLU();
		final I_M_HU targetLU = createLU();
		final HuId aggregateHUId = HuId.ofRepoId(CollectionUtils.singleElement(handlingUnitsDAO.retrieveIncludedHUs(sourceLU)).getM_HU_ID());

		MoveHUCommand.builder()
				.huQRCodesService(huQRCodesService)
				.requestItems(ImmutableSet.of(MoveHURequestItem.builder()
						.huIdAndQRCode(HUIdAndQRCode.ofHuId(aggregateHUId))
						.numberOfTUs(QtyTU.ofInt(2))
						.build()))
				.targetHuId(HuId.ofRepoId(targetLU.getM_HU_ID()))
				.build()
				.execute();

		assertThat(countTUs(sourceLU)).isEqualTo(QTY_TUs_per_LU - 2);
		assertThat(countTUs(targetLU)).isEqualTo(QTY_TUs_per_LU + 2);
	}

	@Test
	void neitherTargetQRCodeNorTargetHuId_isRefused()
	{
		assertThatThrownBy(() -> MoveHUCommand.builder()
				.huQRCodesService(huQRCodesService)
				.requestItems(ImmutableSet.of())
				.build())
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("Exactly one of targetQRCode and targetHuId is required");
	}

	@Test
	void bothTargetQRCodeAndTargetHuId_isRefused()
	{
		assertThatThrownBy(() -> MoveHUCommand.builder()
				.huQRCodesService(huQRCodesService)
				.requestItems(ImmutableSet.of())
				.targetHuId(HuId.ofRepoId(createLU().getM_HU_ID()))
				.targetQRCode(ScannedCode.ofString("any-target-code"))
				.build())
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("Exactly one of targetQRCode and targetHuId is required");
	}

	private I_M_HU createLU()
	{
		return CollectionUtils.singleElement(helper.newLUs()
				.loadingUnitPIItem(luPIItem)
				.tuPIItemProduct(tuPIItemProduct)
				.totalQtyCU(QTY_CUs_per_TU.multiply(BigDecimal.valueOf(QTY_TUs_per_LU)))
				.locatorId(locatorId)
				.huStatus(X_M_HU.HUSTATUS_Active)
				.build());
	}

	private int countTUs(final I_M_HU lu)
	{
		return handlingUnitsDAO.retrieveIncludedHUs(InterfaceWrapperHelper.load(lu.getM_HU_ID(), I_M_HU.class))
				.stream()
				.mapToInt(tu -> handlingUnitsBL.getTUsCount(tu).toInt())
				.sum();
	}
}
