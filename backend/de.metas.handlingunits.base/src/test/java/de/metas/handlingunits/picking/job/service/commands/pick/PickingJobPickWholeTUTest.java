package de.metas.handlingunits.picking.job.service.commands.pick;

import com.google.common.collect.ImmutableList;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.PickingUnit;
import de.metas.handlingunits.picking.job.service.commands.LUPackingInstructions;
import de.metas.handlingunits.picking.job.service.commands.PickingJobCreateRequest;
import de.metas.handlingunits.picking.job.service.commands.PickingJobTestHelper;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Picks whole TUs from a pallet that holds 3 full TUs of 10 pieces (one aggregate TU) and one part-filled TU of 5 pieces (its own HU).
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobPickWholeTUTest
{
	private PickingJobTestHelper helper;
	private HUTestHelper huTestHelper;
	private IHandlingUnitsBL handlingUnitsBL;

	private ProductId productId;
	private LUPackingInstructions packingInstructions;
	private HuId palletId;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		huTestHelper = helper.getHuTestHelper();
		handlingUnitsBL = huTestHelper.handlingUnitsBL();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		productId = createProduct("P1");
		packingInstructions = createPackingInstructions();
		palletId = helper.createLU(packingInstructions, "35");
		helper.createQRCode(palletId, "QR-PALLET");
	}

	private ProductId createProduct(@NonNull final String value)
	{
		final ProductId productId = BusinessTestHelper.createProductId(value, helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory(value + "-Category", null).getRepoId());
		InterfaceWrapperHelper.save(product);
		return productId;
	}

	private LUPackingInstructions createPackingInstructions()
	{
		final I_M_HU_PI tuPI = huTestHelper.createHUDefinition("TU", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		final I_M_HU_PI_Item tuMaterialItem = huTestHelper.createHU_PI_Item_Material(tuPI);
		final I_M_HU_PI_Item_Product tuPIItemProduct = huTestHelper.assignProduct(tuMaterialItem, productId, BigDecimal.TEN, helper.uomEach);

		final I_M_HU_PI luPI = huTestHelper.createHUDefinition("LU", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		final I_M_HU_PI_Item luPIItem = huTestHelper.createHU_PI_Item_IncludedHU(luPI, tuPI, new BigDecimal("20"));

		return LUPackingInstructions.builder()
				.luPackingInstructionsId(HuPackingInstructionsId.ofRepoId(luPI.getM_HU_PI_ID()))
				.luPIItem(luPIItem)
				.tuPackingInstructionId(HUPIItemProductId.ofRepoId(tuPIItemProduct.getM_HU_PI_Item_Product_ID()))
				.build();
	}

	private void setCapTUContentToRemainingQty()
	{
		helper.updateMobileProfile(profile -> profile.toBuilder()
				.defaultPickingJobOptions(profile.getDefaultPickingJobOptions().toBuilder()
						.considerSalesOrderCapacity(true)
						.build())
				.build());
	}

	private void setAllowOverPick()
	{
		helper.updateMobileProfile(profile -> profile.toBuilder()
				.defaultPickingJobOptions(profile.getDefaultPickingJobOptions().toBuilder()
						.isShowConfirmationPromptWhenOverPick(true)
						.build())
				.build());
	}

	private PickingJob createPickingJob(@NonNull final String qtyToDeliver)
	{
		final LUPickingTarget newLU = LUPickingTarget.ofPackingInstructions(packingInstructions.getLuPackingInstructionsId(), "LU");
		return helper.pickingJobService.setLUPickingTarget(createPickingJobWithoutTarget(qtyToDeliver), null, newLU);
	}

	private PickingJob createPickingJobWithoutTarget(@NonNull final String qtyToDeliver)
	{
		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("salesOrder");
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.huPIItemProductId(packingInstructions.getTuPackingInstructionId())
				.qtyToDeliver(qtyToDeliver)
				.build();

		final PickingJob pickingJob = helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.aggregationType(PickingJobAggregationType.SALES_ORDER)
								.pickerId(UserId.ofRepoId(1234))
								.salesOrderId(orderAndLineId.getOrderId())
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(true)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));
		assertThat(getLine(pickingJob).getPickingUnit()).as("guard: TU pick").isEqualTo(PickingUnit.TU);

		return pickingJob;
	}

	private PickingJob pick(@NonNull final PickingJob pickingJob, @NonNull final HuId pickFromHUId, final int qtyTUs)
	{
		return helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(getLine(pickingJob).getId())
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(helper.getQRCode(pickFromHUId).toScannedCode())
				.qtyPicked(BigDecimal.valueOf(qtyTUs))
				.build());
	}

	private static PickingJobLine getLine(@NonNull final PickingJob pickingJob)
	{
		return CollectionUtils.singleElement(pickingJob.getLines());
	}

	private HuId getPartFilledTUId()
	{
		final I_M_HU partFilledTU = Services.get(IHandlingUnitsDAO.class).retrieveIncludedHUs(handlingUnitsBL.getById(palletId))
				.stream()
				.filter(tu -> !handlingUnitsBL.isAggregateHU(tu))
				.collect(ImmutableList.toImmutableList())
				.get(0);
		return HuId.ofRepoId(partFilledTU.getM_HU_ID());
	}

	private void assertBooked(@NonNull final PickingJob pickingJob, @NonNull final String expectedQty)
	{
		assertThat(getLine(pickingJob).getQtyPicked().toBigDecimal()).as("picked on the job line").isEqualByComparingTo(expectedQty);

		final BigDecimal qtyOnShipmentSchedule = Services.get(IQueryBL.class).createQueryBuilder(I_M_ShipmentSchedule_QtyPicked.class)
				.create()
				.stream()
				.map(I_M_ShipmentSchedule_QtyPicked::getQtyPicked)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		assertThat(qtyOnShipmentSchedule).as("picked on the shipment schedule").isEqualByComparingTo(expectedQty);
	}

	private void assertPieces(@NonNull final HuId huId, @NonNull final String expectedQty)
	{
		assertPieces(huId, productId, expectedQty);
	}

	private void assertPieces(@NonNull final HuId huId, @NonNull final ProductId productId, @NonNull final String expectedQty)
	{
		final BigDecimal qty = handlingUnitsBL.getStorageFactory().getStorage(handlingUnitsBL.getById(huId)).getQty(productId, helper.uomEach);
		assertThat(qty).as("pieces in HU " + huId).isEqualByComparingTo(expectedQty);
	}

	private HuId getPickedLUId(@NonNull final PickingJob pickingJob)
	{
		return pickingJob.getExistingLuPickingTargetEffective(getLine(pickingJob).getId()).orElseThrow(() -> new AdempiereException("No LU picked")).getLuIdNotNull();
	}

	@Test
	void scanPallet_pick2TUs()
	{
		final PickingJob pickingJob = pick(createPickingJob("20"), palletId, 2);

		assertBooked(pickingJob, "20");
		assertPieces(getPickedLUId(pickingJob), "20");
		assertPieces(palletId, "15");
		assertThat(pickingJob.getProgress().isDone()).isTrue();
	}

	@Test
	void scanPallet_pick1TU()
	{
		final PickingJob pickingJob = pick(createPickingJob("10"), palletId, 1);

		assertBooked(pickingJob, "10");
		assertPieces(getPickedLUId(pickingJob), "10");
		assertPieces(palletId, "25");
	}

	@Test
	void scanPartFilledTU()
	{
		final HuId partFilledTUId = createPartFilledTUWithQRCode();

		final PickingJob pickingJob = pick(createPickingJob("10"), partFilledTUId, 1);

		assertBooked(pickingJob, "5");
		assertPieces(getPickedLUId(pickingJob), "5");
		assertPieces(palletId, "30");
		assertThat(getLine(pickingJob).getQtyRemainingToPick().toBigDecimal()).as("remaining").isEqualByComparingTo("5");
		assertThat(pickingJob.getProgress().isDone()).as("done").isFalse();
	}

	private HuId createPartFilledTUWithQRCode()
	{
		final HuId partFilledTUId = getPartFilledTUId();
		helper.createQRCode(partFilledTUId, "QR-PART-FILLED-TU");
		return partFilledTUId;
	}

	@Test
	void scanPartFilledTU_ontoExistingPallet()
	{
		final HuId targetPalletId = helper.createLU(packingInstructions, "20");
		final HUQRCode targetPalletQRCode = helper.createQRCode(targetPalletId, "QR-TARGET-PALLET");
		final PickingJob pickingJob = helper.pickingJobService.setLUPickingTarget(
				createPickingJobWithoutTarget("10"),
				null,
				LUPickingTarget.ofExistingHU(targetPalletId, targetPalletQRCode));

		assertBooked(pick(pickingJob, createPartFilledTUWithQRCode(), 1), "5");
		assertPieces(targetPalletId, "25");
		assertPieces(palletId, "30");
	}

	@Test
	void scanPartFilledTU_withoutTarget()
	{
		final PickingJob pickingJob = pick(createPickingJobWithoutTarget("10"), createPartFilledTUWithQRCode(), 1);

		assertBooked(pickingJob, "5");
		assertPieces(CollectionUtils.singleElement(getLine(pickingJob).getPickedHUIds()), "5");
		assertPieces(palletId, "30");
	}

	@Test
	void scanPartFilledTU_thenUnpack()
	{
		final HuId partFilledTUId = createPartFilledTUWithQRCode();
		final PickingJob pickingJob = pick(createPickingJob("10"), partFilledTUId, 1);
		assertBooked(pickingJob, "5");

		final PickingJob unpickedJob = helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(getLine(pickingJob).getId())
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(helper.getQRCode(partFilledTUId).toScannedCode())
				.unpickProductId(productId)
				.qtyToUnpick(new BigDecimal("5"))
				.build());

		assertBooked(unpickedJob, "0");
		assertPieces(partFilledTUId, "5");
		assertThat(handlingUnitsBL.getById(partFilledTUId).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Active);
	}

	/**
	 * Loose pieces that are packed into one new TU: the entered quantity is booked, not what the picked-from HU held.
	 */
	@Test
	void scanLoosePieces_packedInto1TU()
	{
		final HuId looseCUsId = helper.createVHU(productId, "50");
		helper.createQRCode(looseCUsId, "QR-LOOSE-PIECES");

		final PickingJob pickingJob = pick(createPickingJob("10"), looseCUsId, 1);

		assertBooked(pickingJob, "10");
		assertPieces(getPickedLUId(pickingJob), "10");
		assertPieces(looseCUsId, "40");
	}

	@Test
	void scanPallet_pickAllTUs_palletIsTakenAsItIs()
	{
		final PickingJob pickingJob = pick(createPickingJob("40"), palletId, 4);

		assertBooked(pickingJob, "35");
		assertThat(getPickedLUId(pickingJob)).isEqualTo(palletId);
	}

	/**
	 * Pallet with 3 TUs of the ordered product (one aggregate TU) and a separate TU of another product
	 */
	@Nested
	class palletWithTwoProducts
	{
		private ProductId otherProductId;
		private HuId mixedPalletId;

		@BeforeEach
		void beforeEach()
		{
			otherProductId = createProduct("P2");
			final I_M_HU_PI_Item luPIItem = packingInstructions.getLuPIItem();
			final HuPackingInstructionsId tuPIId = HuPackingInstructionsId.ofRepoId(luPIItem.getIncluded_HU_PI_ID());

			mixedPalletId = helper.createLU(packingInstructions, "30");
			helper.createQRCode(mixedPalletId, "QR-MIXED-PALLET");
			final HuId otherTUId = helper.createHU(tuPIId, otherProductId, helper.qty("10", otherProductId));
			HUTransformService.newInstance().tuToExistingLU(handlingUnitsBL.getById(otherTUId), QtyTU.ONE, handlingUnitsBL.getById(mixedPalletId));
		}

		@ParameterizedTest
		@CsvSource({
				"1, 10, 20",
				"2, 20, 10",
				"3, 30, 0",
		})
		void onlyOrderedProductIsTaken(final int qtyTUs, final String expectedBooked, final String expectedOnPallet)
		{
			final PickingJob pickingJob = pick(createPickingJob("40"), mixedPalletId, qtyTUs);

			assertBooked(pickingJob, expectedBooked);
			assertPieces(getPickedLUId(pickingJob), expectedBooked);
			assertPieces(mixedPalletId, expectedOnPallet);
			assertPieces(mixedPalletId, otherProductId, "10");
		}

		@Test
		void moreTUsThanOfOrderedProduct_fails()
		{
			final PickingJob pickingJob = createPickingJob("40");
			assertThatThrownBy(() -> pick(pickingJob, mixedPalletId, 4))
					.hasMessageContaining("NOT_ENOUGH_TUS_ERROR_MSG");
		}
	}

	/**
	 * The profile option caps what is taken from a TU to the open quantity of the order; it must neither be lost nor hide that the TU holds less.
	 */
	@Test
	void capTUContentToRemainingQty_fullTU()
	{
		setCapTUContentToRemainingQty();

		assertBooked(pick(createPickingJob("7"), palletId, 1), "7");
	}

	@Test
	void capTUContentToRemainingQty_partFilledTU()
	{
		setCapTUContentToRemainingQty();
		final HuId partFilledTUId = createPartFilledTUWithQRCode();

		assertBooked(pick(createPickingJob("7"), partFilledTUId, 1), "5");
	}

	/**
	 * 17 pieces are open and the TU holds 13: all 13 fit, although the packing instructions plan 10 per TU.
	 */
	@Test
	void capTUContentToRemainingQty_overfullTU_fitsIntoOpenQty()
	{
		setCapTUContentToRemainingQty();

		assertBooked(pick(createPickingJob("17"), createOverfullTU(), 1), "13");
	}

	@Test
	void capTUContentToRemainingQty_overfullTU_exceedsOpenQty()
	{
		setCapTUContentToRemainingQty();

		assertBooked(pick(createPickingJob("12"), createOverfullTU(), 1), "12");
	}

	/**
	 * Nothing is open any more: the quantity planned per TU is the cap. Such a pick is only possible if over-picking is allowed.
	 */
	@Test
	void capTUContentToRemainingQty_nothingOpen()
	{
		setCapTUContentToRemainingQty();
		setAllowOverPick();
		final PickingJob pickingJob = pick(createPickingJob("10"), palletId, 1);
		assertBooked(pickingJob, "10");

		assertBooked(pick(pickingJob, createOverfullTU(), 1), "20");
	}

	private HuId createOverfullTU()
	{
		final HuPackingInstructionsId tuPIId = HuPackingInstructionsId.ofRepoId(packingInstructions.getLuPIItem().getIncluded_HU_PI_ID());
		final HuId tuId = helper.createHU(tuPIId, productId, helper.qty("13", productId));
		helper.createQRCode(tuId, "QR-OVERFULL-TU");
		return tuId;
	}
}
