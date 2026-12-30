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

		@Nested
		class ReceiptInPieces
		{
			@Test
			void noTarget_clearsPalletAndPacking()
			{
				update(null, null);

				assertStored(0, 0);
			}

			@Test
			void targetWithoutPacking_clearsPalletAndPacking()
			{
				update(ReceivingTarget.ofExistingTUId(HuId.ofRepoId(33)), null);

				assertStored(0, 0);
			}

			@Test
			void targetWithPacking_setsPalletAndPacking()
			{
				update(palletTarget(44, 55), null);

				assertStored(44, 55);
			}
		}

		@Nested
		class ReceiptInTUs
		{
			@Test
			void noTarget_clearsPalletAndKeepsPacking()
			{
				update(null, HUPIItemProductId.ofRepoId(22));

				assertStored(0, 22);
			}

			@Test
			void targetWithoutPacking_clearsPalletAndKeepsPacking()
			{
				update(ReceivingTarget.ofExistingTUId(HuId.ofRepoId(33)), HUPIItemProductId.ofRepoId(22));

				assertStored(0, 22);
			}

			@Test
			void targetWithOtherPacking_setsPalletAndCountedPacking()
			{
				update(palletTarget(44, 55), HUPIItemProductId.ofRepoId(66));

				assertStored(44, 66);
			}
		}

		private void update(@Nullable final ReceivingTarget target, @Nullable final HUPIItemProductId countedTUPackingId)
		{
			ManufacturingJobLoaderAndSaver.updateRecordFromReceivingTarget(ppOrder, target, countedTUPackingId);
		}

		private ReceivingTarget palletTarget(final int luId, final int tuPIItemProductId)
		{
			return ReceivingTarget.builder()
					.luId(HuId.ofRepoId(luId))
					.tuPIItemProductId(HUPIItemProductId.ofRepoId(tuPIItemProductId))
					.build();
		}

		/**
		 * @param luId {@code 0} if the column is expected to be empty
		 * @param tuPIItemProductId {@code 0} if the column is expected to be empty
		 */
		private void assertStored(final int luId, final int tuPIItemProductId)
		{
			assertThat(Math.max(ppOrder.getCurrent_Receiving_LU_HU_ID(), 0)).as("LU").isEqualTo(luId);
			assertThat(Math.max(ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID(), 0)).as("TU packing").isEqualTo(tuPIItemProductId);
		}
	}
}
