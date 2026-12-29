package de.metas.frontend_testing.packing;

import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class SetPackingFlagsCommandTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	private static I_M_HU_PI_Item_Product createPacking(final boolean isDefaultForProduct)
	{
		final I_M_HU_PI_Item_Product packing = InterfaceWrapperHelper.newInstance(I_M_HU_PI_Item_Product.class);
		packing.setIsDefaultForProduct(isDefaultForProduct);
		InterfaceWrapperHelper.saveRecord(packing);
		return packing;
	}

	private static JsonSetPackingFlagsResponse execute(final int huPIItemProductId, final Boolean isDefaultForProduct)
	{
		return SetPackingFlagsCommand.builder()
				.request(JsonSetPackingFlagsRequest.builder()
						.huPIItemProductId(huPIItemProductId)
						.isDefaultForProduct(isDefaultForProduct)
						.build())
				.build()
				.execute();
	}

	@Test
	public void setDefault_returnsPrevious()
	{
		final I_M_HU_PI_Item_Product packing = createPacking(false);

		final JsonSetPackingFlagsResponse response = execute(packing.getM_HU_PI_Item_Product_ID(), true);

		assertThat(response.getIsDefaultForProduct()).isFalse();
		InterfaceWrapperHelper.refresh(packing);
		assertThat(packing.isDefaultForProduct()).isTrue();
	}

	@Test
	public void removeDefault_returnsPrevious()
	{
		final I_M_HU_PI_Item_Product packing = createPacking(true);

		final JsonSetPackingFlagsResponse response = execute(packing.getM_HU_PI_Item_Product_ID(), false);

		assertThat(response.getIsDefaultForProduct()).isTrue();
		InterfaceWrapperHelper.refresh(packing);
		assertThat(packing.isDefaultForProduct()).isFalse();
	}

	@Test
	public void omittedFlag_staysUnchanged()
	{
		final I_M_HU_PI_Item_Product packing = createPacking(true);

		execute(packing.getM_HU_PI_Item_Product_ID(), null);

		InterfaceWrapperHelper.refresh(packing);
		assertThat(packing.isDefaultForProduct()).isTrue();
	}
}
