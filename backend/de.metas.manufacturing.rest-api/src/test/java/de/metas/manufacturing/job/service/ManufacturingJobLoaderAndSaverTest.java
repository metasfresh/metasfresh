package de.metas.manufacturing.job.service;

import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUPIItemProduct;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsItemId;
import de.metas.i18n.TranslatableStrings;
import de.metas.manufacturing.job.model.ReceivingTarget;
import de.metas.quantity.Quantity;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class ManufacturingJobLoaderAndSaverTest
{
	@Test
	void manualReceiptIsNotAllowed_whenReceiveAsIssued()
	{
		assertThat(ManufacturingJobLoaderAndSaver.isManualReceiptAllowed(BOMComponentIssueMethod.ReceiveAsIssued.getCode())).isFalse();
	}

	@Test
	void manualReceiptIsAllowed_forEveryOtherIssueMethodAndWhenUnset()
	{
		for (final BOMComponentIssueMethod issueMethod : BOMComponentIssueMethod.values())
		{
			if (issueMethod != BOMComponentIssueMethod.ReceiveAsIssued)
			{
				assertThat(ManufacturingJobLoaderAndSaver.isManualReceiptAllowed(issueMethod.getCode())).as(issueMethod.name()).isTrue();
			}
		}
		assertThat(ManufacturingJobLoaderAndSaver.isManualReceiptAllowed(null)).isTrue();
	}

	@Nested
	class GetPackingToCountWith
	{
		private I_C_UOM uom;

		@BeforeEach
		void beforeEach()
		{
			AdempiereTestHelper.get().init();
			uom = BusinessTestHelper.createUomKg();
		}

		@Test
		void storedFinite_orderFinite_stored()
		{
			final HUPIItemProductId result = ManufacturingJobLoaderAndSaver.getPackingToCountWith(
					packing(1, 15),
					() -> Optional.of(packing(2, 10)));

			assertThat(result).isEqualTo(HUPIItemProductId.ofRepoId(1));
		}

		@Test
		void storedFinite_orderUnlimited_null()
		{
			assertThat(ManufacturingJobLoaderAndSaver.getPackingToCountWith(packing(1, 15), () -> Optional.of(packing(2, null)))).isNull();
		}

		@Test
		void storedFinite_orderWithoutPacking_null()
		{
			assertThat(ManufacturingJobLoaderAndSaver.getPackingToCountWith(packing(1, 15), Optional::empty)).isNull();
		}

		@Test
		void storedUnlimited_null()
		{
			assertThat(ManufacturingJobLoaderAndSaver.getPackingToCountWith(packing(1, null), () -> Optional.of(packing(2, 10)))).isNull();
		}

		@Test
		void nothingStored_nullAndOrderPackingNotLookedUp()
		{
			assertThat(ManufacturingJobLoaderAndSaver.getPackingToCountWith(null, () -> {
				throw new AssertionError("the order's packing is not needed if nothing is stored");
			})).isNull();
		}

		private HUPIItemProduct packing(final int id, @Nullable final Integer qtyCUsPerTU)
		{
			return HUPIItemProduct.builder()
					.id(HUPIItemProductId.ofRepoId(id))
					.name(TranslatableStrings.anyLanguage("TU " + id))
					.piItemId(HuPackingInstructionsItemId.ofRepoId(id))
					.qtyCUsPerTU(qtyCUsPerTU != null ? new Quantity(BigDecimal.valueOf(qtyCUsPerTU), uom) : null)
					.build();
		}
	}

	@Nested
	class UpdateOrderFromReceivingTarget
	{
		private I_PP_Order ppOrder;

		@BeforeEach
		void beforeEach()
		{
			AdempiereTestHelper.get().init();
			ppOrder = InterfaceWrapperHelper.newInstance(I_PP_Order.class);
			ppOrder.setCurrent_Receiving_LU_HU_ID(11);
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(22);
		}

		@Test
		void noTarget_keepsPackingAndClearsPallet()
		{
			ManufacturingJobLoaderAndSaver.updateRecordFromReceivingTarget(ppOrder, null);

			assertThat(ppOrder.getCurrent_Receiving_LU_HU_ID()).isLessThanOrEqualTo(0);
			assertThat(ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID()).isEqualTo(22);
		}

		@Test
		void targetWithoutPacking_keepsPackingAndClearsPallet()
		{
			ManufacturingJobLoaderAndSaver.updateRecordFromReceivingTarget(ppOrder, ReceivingTarget.ofExistingTUId(HuId.ofRepoId(33)));

			assertThat(ppOrder.getCurrent_Receiving_LU_HU_ID()).isLessThanOrEqualTo(0);
			assertThat(ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID()).isEqualTo(22);
		}

		@Test
		void targetWithPacking_setsPalletAndPacking()
		{
			ManufacturingJobLoaderAndSaver.updateRecordFromReceivingTarget(ppOrder, ReceivingTarget.builder()
					.luId(HuId.ofRepoId(44))
					.tuPIItemProductId(HUPIItemProductId.ofRepoId(55))
					.build());

			assertThat(ppOrder.getCurrent_Receiving_LU_HU_ID()).isEqualTo(44);
			assertThat(ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID()).isEqualTo(55);
		}
	}
}
