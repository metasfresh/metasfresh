package de.metas.manufacturing.job.service.commands.create_job;

import de.metas.business.BusinessTestHelper;
import de.metas.common.util.time.SystemTime;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_PP_Order;
import de.metas.manufacturing.config.ReceiveUnitType;
import de.metas.manufacturing.job.service.ManufacturingJobLoaderAndSaverSupportingServices;
import de.metas.product.ProductId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.sql.Timestamp;

import static org.adempiere.model.InterfaceWrapperHelper.load;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

class ManufacturingJobCreateCommandTest
{
	/**
	 * The packing lookup runs for real: it reads the order's own packing field, so the order matters in which the field is emptied and looked up.
	 */
	@Nested
	class UpdateReceivingPackings
	{
		private ManufacturingJobLoaderAndSaverSupportingServices supportingServices;
		private I_C_UOM uom;
		private ProductId productId;
		private ProductId otherProductId;
		private I_PP_Order ppOrder;

		@BeforeEach
		void beforeEach()
		{
			AdempiereTestHelper.get().init();
			supportingServices = ManufacturingJobLoaderAndSaverSupportingServices.newInstanceForUnitTesting();
			uom = BusinessTestHelper.createUomKg();
			productId = BusinessTestHelper.createProductId("product", uom);
			otherProductId = BusinessTestHelper.createProductId("other product", uom);

			final I_M_HU_PI_Item_Product virtualPacking = newInstance(I_M_HU_PI_Item_Product.class);
			virtualPacking.setM_HU_PI_Item_Product_ID(HUPIItemProductId.VIRTUAL_HU.getRepoId());
			virtualPacking.setIsAllowAnyProduct(true);
			virtualPacking.setIsInfiniteCapacity(true);
			virtualPacking.setM_HU_PI_Item_ID(101);
			saveRecord(virtualPacking);

			ppOrder = newInstance(I_PP_Order.class);
			ppOrder.setM_Product_ID(productId.getRepoId());
			ppOrder.setDatePromised(Timestamp.from(SystemTime.asInstant()));
			saveRecord(ppOrder);
		}

		@Test
		void emptyField_defaultPacking_written()
		{
			final int defaultPackingId = createPacking(productId, 15, true);

			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(defaultPackingId, defaultPackingId);
		}

		@Test
		void emptyField_noPacking_virtualWritten()
		{
			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(HUPIItemProductId.VIRTUAL_HU.getRepoId(), 0);
		}

		@Test
		void emptyField_receivingPackingStored_fieldStillWritten()
		{
			final int defaultPackingId = createPacking(productId, 15, true);
			final int storedPackingId = createPacking(productId, 10, false);
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(storedPackingId);

			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(defaultPackingId, storedPackingId);
		}

		@Test
		void finitePackingInField_unchanged()
		{
			createPacking(productId, 15, true);
			final int packingId = createPacking(productId, 10, false);
			assertFieldUnchanged(packingId, packingId);
		}

		@Test
		void unlimitedPackingInField_unchanged()
		{
			createPacking(productId, 15, true);
			final int packingId = createPacking(productId, null, false);
			assertFieldUnchanged(packingId, packingId);
		}

		@Test
		void virtualPackingInField_unchanged()
		{
			createPacking(productId, 15, true);
			assertFieldUnchanged(HUPIItemProductId.VIRTUAL_HU.getRepoId(), 0);
		}

		@Test
		void packingOfOtherProductInField_replaced()
		{
			final int defaultPackingId = createPacking(productId, 15, true);
			ppOrder.setM_HU_PI_Item_Product_ID(createPacking(otherProductId, 10, false));

			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(defaultPackingId, defaultPackingId);
		}

		@Test
		void receivingPackingOfOtherProduct_replaced()
		{
			final int defaultPackingId = createPacking(productId, 15, true);
			ppOrder.setM_HU_PI_Item_Product_ID(defaultPackingId);
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(createPacking(otherProductId, 10, false));

			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(defaultPackingId, defaultPackingId);
		}

		@Test
		void receivingPackingOfOtherProduct_noneFound_cleared()
		{
			ppOrder.setM_HU_PI_Item_Product_ID(HUPIItemProductId.VIRTUAL_HU.getRepoId());
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(createPacking(otherProductId, 10, false));

			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(HUPIItemProductId.VIRTUAL_HU.getRepoId(), 0);
		}

		@Test
		void packingForAnyProductInField_unchanged()
		{
			createPacking(productId, 15, true);
			final I_M_HU_PI_Item_Product anyProductPacking = load(createPacking(otherProductId, 10, false), I_M_HU_PI_Item_Product.class);
			anyProductPacking.setIsAllowAnyProduct(true);
			saveRecord(anyProductPacking);

			assertFieldUnchanged(anyProductPacking.getM_HU_PI_Item_Product_ID(), anyProductPacking.getM_HU_PI_Item_Product_ID());
		}

		@Test
		void bothFilled_unchanged()
		{
			final int defaultPackingId = createPacking(productId, 15, true);
			ppOrder.setM_HU_PI_Item_Product_ID(defaultPackingId);
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(createPacking(productId, 10, false));
			final int receivingPackingId = ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID();

			assertThat(update(ReceiveUnitType.TU)).isFalse();

			assertPackings(defaultPackingId, receivingPackingId);
		}

		@Test
		void unlimitedReceivingPacking_orderFinite_replaced()
		{
			final int defaultPackingId = createPacking(productId, 15, true);
			ppOrder.setM_HU_PI_Item_Product_ID(defaultPackingId);
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(createPacking(productId, null, false));

			assertThat(update(ReceiveUnitType.TU)).isTrue();

			assertPackings(defaultPackingId, defaultPackingId);
		}

		@Test
		void unlimitedReceivingPacking_orderWithoutPacking_unchanged()
		{
			ppOrder.setM_HU_PI_Item_Product_ID(HUPIItemProductId.VIRTUAL_HU.getRepoId());
			final int storedPackingId = createPacking(productId, null, false);
			ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(storedPackingId);

			assertThat(update(ReceiveUnitType.TU)).isFalse();

			assertPackings(HUPIItemProductId.VIRTUAL_HU.getRepoId(), storedPackingId);
		}

		@Test
		void pieces_nothingWritten()
		{
			createPacking(productId, 15, true);

			assertThat(update(ReceiveUnitType.CU)).isFalse();

			assertPackings(0, 0);
		}

		private void assertFieldUnchanged(final int packingId, final int expectedReceivingPackingId)
		{
			ppOrder.setM_HU_PI_Item_Product_ID(packingId);

			update(ReceiveUnitType.TU);

			assertPackings(packingId, expectedReceivingPackingId);
		}

		private boolean update(final ReceiveUnitType receiveUnitType)
		{
			return ManufacturingJobCreateCommand.updateReceivingPackings(ppOrder, receiveUnitType, supportingServices);
		}

		/**
		 * @param qtyCUsPerTU {@code null} for an unlimited capacity
		 */
		private int createPacking(final ProductId packingProductId, @Nullable final Integer qtyCUsPerTU, final boolean isDefault)
		{
			final I_M_HU_PI_Item_Product packing = newInstance(I_M_HU_PI_Item_Product.class);
			packing.setM_Product_ID(packingProductId.getRepoId());
			packing.setM_HU_PI_Item_ID(1000);
			packing.setC_UOM_ID(uom.getC_UOM_ID());
			packing.setIsInfiniteCapacity(qtyCUsPerTU == null);
			packing.setQty(qtyCUsPerTU != null ? BigDecimal.valueOf(qtyCUsPerTU) : BigDecimal.ZERO);
			packing.setIsDefaultForProduct(isDefault);
			packing.setValidFrom(Timestamp.valueOf("2000-01-01 00:00:00"));
			saveRecord(packing);
			return packing.getM_HU_PI_Item_Product_ID();
		}

		/**
		 * @param orderPackingId {@code 0} if the column is expected to be empty
		 * @param receivingPackingId {@code 0} if the column is expected to be empty
		 */
		private void assertPackings(final int orderPackingId, final int receivingPackingId)
		{
			assertThat(Math.max(ppOrder.getM_HU_PI_Item_Product_ID(), 0)).as("order packing").isEqualTo(orderPackingId);
			assertThat(Math.max(ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID(), 0)).as("receiving packing").isEqualTo(receivingPackingId);
		}
	}
}
