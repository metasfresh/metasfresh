package de.metas.handlingunits.picking.job.service.commands.pick;

import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.QtyTU;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.config.mobileui.PickingJobOptions;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.PickingUnit;
import de.metas.handlingunits.picking.job.service.commands.LUPackingInstructions;
import de.metas.handlingunits.picking.job.service.commands.PickingJobCreateRequest;
import de.metas.handlingunits.picking.job.service.commands.PickingJobTestHelper;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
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

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Over-pick is blocked (the default) and the picker takes whole TUs whose content differs from the 10 pieces planned per TU.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobPick_OverPickBlocked_Test
{
	private PickingJobTestHelper helper;
	private IHandlingUnitsBL handlingUnitsBL;

	private ProductId productId;
	private HuPackingInstructionsId tuPIId;
	private LUPackingInstructions packingInstructions;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		handlingUnitsBL = helper.getHuTestHelper().handlingUnitsBL();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		productId = BusinessTestHelper.createProductId("P1", helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory("P1-Category", null).getRepoId());
		product.setGuaranteeDaysMin(10);
		InterfaceWrapperHelper.save(product);

		packingInstructions = createPackingInstructions();
	}

	private LUPackingInstructions createPackingInstructions()
	{
		final HUTestHelper huTestHelper = helper.getHuTestHelper();
		final I_M_HU_PI tuPI = huTestHelper.createHUDefinition("TU", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		tuPIId = HuPackingInstructionsId.ofRepoId(tuPI.getM_HU_PI_ID());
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

	private void updatePickingJobOptions(@NonNull final UnaryOperator<PickingJobOptions> updater)
	{
		helper.updateMobileProfile(profile -> profile.toBuilder()
				.defaultPickingJobOptions(updater.apply(profile.getDefaultPickingJobOptions()))
				.build());
	}

	private PickingJob createPickingJob(@NonNull final String qtyToDeliver, @Nullable final HUPIItemProductId tuPackingInstructionId)
	{
		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("salesOrder");
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.huPIItemProductId(tuPackingInstructionId)
				.qtyToDeliver(qtyToDeliver)
				.build();

		return helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.aggregationType(PickingJobAggregationType.SALES_ORDER)
								.pickerId(UserId.ofRepoId(1234))
								.salesOrderId(orderAndLineId.getOrderId())
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(true)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));
	}

	private HuId createTU(@NonNull final String qty)
	{
		final HuId tuId = helper.createHU(tuPIId, productId, helper.qty(qty, productId));
		helper.createQRCode(tuId, "QR-TU-" + tuId.getRepoId());
		return tuId;
	}

	/** Pallet with one TU of 10 pieces and one TU of the given quantity */
	private HuId createPalletWithTUsOf10And(@NonNull final String qtyOfSecondTU)
	{
		final HuId palletId = helper.createLU(packingInstructions, "10");
		helper.createQRCode(palletId, "QR-PALLET-" + palletId.getRepoId());
		HUTransformService.newInstance().tuToExistingLU(handlingUnitsBL.getById(createTU(qtyOfSecondTU)), QtyTU.ONE, handlingUnitsBL.getById(palletId));
		return palletId;
	}

	private PickingJob pick(@NonNull final PickingJob pickingJob, @NonNull final HuId pickFromHUId, final int qty, final boolean isPickWholeTU)
	{
		return helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(getLine(pickingJob).getId())
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(helper.getQRCode(pickFromHUId).toScannedCode())
				.qtyPicked(BigDecimal.valueOf(qty))
				.isPickWholeTU(isPickWholeTU)
				.build());
	}

	private static PickingJobLine getLine(@NonNull final PickingJob pickingJob)
	{
		return CollectionUtils.singleElement(pickingJob.getLines());
	}

	private static void assertPicked(@NonNull final PickingJob pickingJob, @NonNull final String expectedQty)
	{
		assertThat(getLine(pickingJob).getQtyPicked().toBigDecimal()).as("picked").isEqualByComparingTo(expectedQty);
	}

	private void assertRefused(@NonNull final PickingJob pickingJob, @NonNull final Runnable pick)
	{
		final BigDecimal qtyPickedBefore = getLine(pickingJob).getQtyPicked().toBigDecimal();

		assertThatThrownBy(pick::run)
				.isInstanceOfSatisfying(AdempiereException.class, ex -> assertThat(ex.getErrorCode())
						.isEqualTo(PickingJobPickCommand.PICK_OVERDELIVERY_BLOCKED_ERROR_MSG.toAD_Message()));

		assertPicked(helper.pickingJobService.getById(pickingJob.getId()), qtyPickedBefore.toPlainString());
	}

	@Nested
	class pickTUs
	{
		private PickingJob createJobWithOneTUPicked(@NonNull final String qtyToDeliver)
		{
			final PickingJob pickingJob = pickTUs(createTUPickingJob(qtyToDeliver), createTU("10"), 1);
			assertPicked(pickingJob, "10");
			return pickingJob;
		}

		private PickingJob createTUPickingJob(@NonNull final String qtyToDeliver)
		{
			final PickingJob pickingJob = helper.pickingJobService.setLUPickingTarget(
					createPickingJob(qtyToDeliver, packingInstructions.getTuPackingInstructionId()),
					null,
					LUPickingTarget.ofPackingInstructions(packingInstructions.getLuPackingInstructionsId(), "LU"));
			assertThat(getLine(pickingJob).getPickingUnit()).as("guard: TU pick").isEqualTo(PickingUnit.TU);
			return pickingJob;
		}

		private PickingJob pickTUs(@NonNull final PickingJob pickingJob, @NonNull final HuId pickFromHUId, final int qtyTUs)
		{
			return pick(pickingJob, pickFromHUId, qtyTUs, false);
		}

		@Test
		void singleTU_holdsMoreThanPlanned_exceedsOpenQty_refused()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("20");
			final HuId tuId = createTU("13");

			assertRefused(pickingJob, () -> pickTUs(pickingJob, tuId, 1));
		}

		@Test
		void singleTU_holdsLessThanPlanned_fitsIntoOpenQty_accepted()
		{
			final PickingJob pickingJob = pickTUs(createJobWithOneTUPicked("25"), createTU("10"), 1);
			assertPicked(pickingJob, "20");

			assertPicked(pickTUs(pickingJob, createTU("5"), 1), "25");
		}

		@Test
		void severalTUs_holdMoreThanPlanned_exceedOpenQty_refused()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("30");
			final HuId palletId = createPalletWithTUsOf10And("13");

			assertRefused(pickingJob, () -> pickTUs(pickingJob, palletId, 2));
		}

		@Test
		void severalTUs_holdLessThanPlanned_fitIntoOpenQty_accepted()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("25");

			assertPicked(pickTUs(pickingJob, createPalletWithTUsOf10And("5"), 2), "25");
		}

		@Test
		void severalTUs_holdAsPlanned_fitIntoOpenQty_accepted()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("30");

			assertPicked(pickTUs(pickingJob, createPalletWithTUsOf10And("10"), 2), "30");
		}

		/** Pieces with a too short shelf life: without the refusal the picker would be asked to confirm the shelf life first */
		@Test
		void severalTUs_packedFromLoosePieces_exceedOpenQty_refusedBeforeAnythingIsTaken()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("25");
			final HuId loosePiecesId = helper.createVHU(productId, "50");
			helper.createQRCode(loosePiecesId, "QR-LOOSE-PIECES");
			updatePickingJobOptions(options -> options.toBuilder().isWarnShelfLifeUndercut(true).build());
			helper.setHUBestBeforeDate(loosePiecesId, LocalDate.of(2021, 1, 5));
			helper.setShipmentScheduleDeliveryDateEffective(getLine(pickingJob).getScheduleId().getShipmentScheduleId(), LocalDate.of(2021, 1, 1));

			assertRefused(pickingJob, () -> pickTUs(pickingJob, loosePiecesId, 2));
		}

		@Test
		void nothingOpen_refusedBeforeAnythingIsTaken()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("10");
			final HuId palletId = createPalletWithTUsOf10And("5");

			// the pallet has only 2 TUs: taking 3 would fail with "not enough TUs"
			assertRefused(pickingJob, () -> pickTUs(pickingJob, palletId, 3));
		}

		@Test
		void firstPick_neverRefused()
		{
			assertPicked(pickTUs(createTUPickingJob("20"), createPalletWithTUsOf10And("13"), 2), "23");
		}

		@Test
		void overPickWithConfirmation_neverRefused()
		{
			updatePickingJobOptions(options -> options.toBuilder().isShowConfirmationPromptWhenOverPick(true).build());
			final PickingJob pickingJob = createJobWithOneTUPicked("30");

			assertPicked(pickTUs(pickingJob, createPalletWithTUsOf10And("13"), 2), "33");
		}

		@Nested
		class qtyCappedToOpenQty
		{
			@BeforeEach
			void beforeEach()
			{
				updatePickingJobOptions(options -> options.toBuilder().considerSalesOrderCapacity(true).build());
			}

			@Test
			void singleTU_isCapped_accepted()
			{
				final PickingJob pickingJob = createJobWithOneTUPicked("15");

				assertPicked(pickTUs(pickingJob, createTU("10"), 1), "15");
			}

			@Test
			void singleTU_holdsMoreThanOpenQty_isCapped_accepted()
			{
				final PickingJob pickingJob = createJobWithOneTUPicked("20");

				assertPicked(pickTUs(pickingJob, createTU("13"), 1), "20");
			}

			@Test
			void severalTUs_areNotCapped_exceedOpenQty_refused()
			{
				final PickingJob pickingJob = createJobWithOneTUPicked("25");
				final HuId palletId = createPalletWithTUsOf10And("10");

				assertRefused(pickingJob, () -> pickTUs(pickingJob, palletId, 2));
			}

			@Test
			void severalTUs_fitIntoOpenQty_accepted()
			{
				final PickingJob pickingJob = createJobWithOneTUPicked("25");

				assertPicked(pickTUs(pickingJob, createPalletWithTUsOf10And("5"), 2), "25");
			}
		}
	}

	/** The label of a whole TU is scanned: the content of the TU is booked, whatever quantity is sent along. */
	@Nested
	class pickCUs_wholeTUScanned
	{
		private PickingJob createJobWithOneTUPicked(@NonNull final String qtyToDeliver)
		{
			final PickingJob pickingJob = createPickingJob(qtyToDeliver, null);
			assertThat(getLine(pickingJob).getPickingUnit()).as("guard: CU pick").isEqualTo(PickingUnit.CU);
			return pick(pickingJob, createTU("10"), 10, true);
		}

		@Test
		void exceedsOpenQty_refused()
		{
			final PickingJob pickingJob = createJobWithOneTUPicked("20");
			final HuId tuId = createTU("13");

			assertRefused(pickingJob, () -> pick(pickingJob, tuId, 10, true));
		}

		@Test
		void fitsIntoOpenQty_accepted()
		{
			assertPicked(pick(createJobWithOneTUPicked("15"), createTU("5"), 10, true), "15");
		}
	}
}
