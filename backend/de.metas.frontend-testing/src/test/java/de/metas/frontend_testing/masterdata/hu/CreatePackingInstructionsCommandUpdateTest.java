package de.metas.frontend_testing.masterdata.hu;

import com.google.common.collect.ImmutableList;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.product.ProductId;
import de.metas.util.Services;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A second request for a TU and product created before updates that packing. */
public class CreatePackingInstructionsCommandUpdateTest
{
	private static final Identifier TU = Identifier.ofString("TU");
	private static final Identifier PRODUCT = Identifier.ofString("BOM");

	private MasterdataContext context;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		context = new MasterdataContext();

		final I_C_UOM uom = InterfaceWrapperHelper.newInstance(I_C_UOM.class);
		InterfaceWrapperHelper.saveRecord(uom);

		final I_M_Product product = InterfaceWrapperHelper.newInstance(I_M_Product.class);
		product.setC_UOM_ID(uom.getC_UOM_ID());
		InterfaceWrapperHelper.saveRecord(product);
		context.putIdentifier(PRODUCT, ProductId.ofRepoId(product.getM_Product_ID()));
	}

	private JsonPackingInstructionsResponse execute(final JsonPackingInstructionsRequest request)
	{
		return CreatePackingInstructionsCommand.builder()
				.context(context)
				.request(request)
				.identifier(Identifier.ofString("PI"))
				.build()
				.execute();
	}

	private I_M_HU_PI_Item_Product createPacking(final boolean isDefaultForProduct)
	{
		execute(JsonPackingInstructionsRequest.builder()
				.tu(TU)
				.product(PRODUCT)
				.qtyCUsPerTU(BigDecimal.valueOf(15))
				.isDefaultForProduct(isDefaultForProduct)
				.build());
		return InterfaceWrapperHelper.load(context.getId(Identifier.ofString("TU_BOM"), HUPIItemProductId.class), I_M_HU_PI_Item_Product.class);
	}

	private static JsonPackingInstructionsRequest.JsonPackingInstructionsRequestBuilder update()
	{
		return JsonPackingInstructionsRequest.builder()
				.tu(TU)
				.product(PRODUCT);
	}

	private static int count(final Class<?> modelClass)
	{
		return Services.get(IQueryBL.class).createQueryBuilder(modelClass).create().count();
	}

	@Test
	public void defaultSwitchedOn()
	{
		final I_M_HU_PI_Item_Product packing = createPacking(false);

		final JsonPackingInstructionsResponse response = execute(update().isDefaultForProduct(true).build());

		InterfaceWrapperHelper.refresh(packing);
		assertThat(packing.isDefaultForProduct()).isTrue();
		assertThat(response.getTuPIItemProductTestId().getAsString()).isEqualTo("tuPIItemProduct-" + packing.getM_HU_PI_Item_Product_ID());
	}

	@Test
	public void defaultSwitchedOff()
	{
		final I_M_HU_PI_Item_Product packing = createPacking(true);

		execute(update().isDefaultForProduct(false).build());

		InterfaceWrapperHelper.refresh(packing);
		assertThat(packing.isDefaultForProduct()).isFalse();
	}

	@Test
	public void nothingElseIsCreated()
	{
		createPacking(false);
		final int packingInstructions = count(I_M_HU_PI.class);
		final int items = count(I_M_HU_PI_Item.class);
		final int packings = count(I_M_HU_PI_Item_Product.class);

		execute(update().isDefaultForProduct(true).build());

		assertThat(count(I_M_HU_PI.class)).isEqualTo(packingInstructions);
		assertThat(count(I_M_HU_PI_Item.class)).isEqualTo(items);
		assertThat(count(I_M_HU_PI_Item_Product.class)).isEqualTo(packings);
	}

	@Test
	public void unsupportedFields_areRefused_andNothingChanges()
	{
		final I_M_HU_PI_Item_Product packing = createPacking(false);

		assertThatThrownBy(() -> execute(update().isDefaultForProduct(true).qtyCUsPerTU(BigDecimal.TEN).lu(Identifier.ofString("LU")).qtyTUsPerLU(20).build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("qtyCUsPerTU, lu, qtyTUsPerLU");

		InterfaceWrapperHelper.refresh(packing);
		assertThat(packing.isDefaultForProduct()).isFalse();
		assertThat(count(I_M_HU_PI.class)).isEqualTo(1);
	}

	@Test
	public void unsupportedFieldsOfTUAndLUStructure_areRefused()
	{
		createPacking(false);

		assertThatThrownBy(() -> execute(update()
				.tuProductlessItemProduct(true)
				.luProduct(PRODUCT)
				.luSSCC18(true)
				.additionalLUItems(ImmutableList.of(JsonPackingInstructionsRequest.AdditionalLUItem.builder().product(PRODUCT).qtyTUsPerLU(20).build()))
				.isDefaultForPicking(true)
				.build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("tuProductlessItemProduct, luProduct, luSSCC18, additionalLUItems, isDefaultForPicking");
	}
}
