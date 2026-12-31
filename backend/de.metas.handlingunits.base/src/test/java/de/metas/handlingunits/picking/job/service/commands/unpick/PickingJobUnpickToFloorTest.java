package de.metas.handlingunits.picking.job.service.commands.unpick;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobLineId;
import de.metas.handlingunits.picking.job.model.PickingJobStep;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.PickingJobStepId;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickFromKey;
import de.metas.handlingunits.picking.job.model.PickingUnit;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.handlingunits.picking.job.service.commands.PickingJobCreateRequest;
import de.metas.handlingunits.picking.job.service.commands.PickingJobTestHelper;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Partial "Unpack item" that <b>skips the target-HU scan (drops to floor)</b> must physically detach the
 * removed CU from the pick-to TU and re-activate it as a standalone floor HU (AC3/AC4/AC4a). The picking is
 * a <b>pick-to-CU into a TU</b> (the CU is packed as a child of a TU picking target) — the structure that
 * surfaced the bug: a customer packed CUs into a reusable transport crate (TU) and unpicked to the floor.
 * <p>
 * Scope of this backend test: it proves the physical HU side effect the mobile UI cannot observe (the
 * unpicked CU ends HUStatus=Active + detached, and the pick-to TU retains no Picked orphan) for a single
 * skip-to-floor unpick. The repeatable unpick&harr;<b>re-pick</b> loop and multi-round no-accumulation
 * (AC4) are covered by the mobile Playwright E2E
 * {@code e2e/mobile-webui/tests/spec/picking/picking_partial_unpack_TU_floor.spec.js}: the in-memory HU
 * harness cannot drive the re-pick step ({@code PickingJobPickCommand#validatePickFromHU} rejects the floor
 * CU with {@code HU_CANNOT_BE_PICKED_ERROR_MSG} because the running-stack pick-plan / pick-from eligibility
 * is not reproducible in-memory — see {@code de.metas.handlingunits.base/CLAUDE.md} § "In-memory JUnit does
 * NOT prove HU flush / materialization").
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobUnpickToFloorTest
{
	private PickingJobTestHelper helper;
	private HUTestHelper huTestHelper;
	private IHandlingUnitsDAO handlingUnitsDAO;
	private IHandlingUnitsBL handlingUnitsBL;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		huTestHelper = helper.getHuTestHelper();
		handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
		handlingUnitsBL = huTestHelper.handlingUnitsBL();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);
	}

	/** A finite-capacity TU PI for the product, so it can be used as a (new-TU) picking target the CU is packed into. */
	private HuPackingInstructionsId createTuPI(@NonNull final I_M_Product product, final int capacity)
	{
		final I_M_HU_PI tuPI = huTestHelper.createHUDefinition("UNPICK-TU-PI", X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		final I_M_HU_PI_Item miItem = huTestHelper.createHU_PI_Item_Material(tuPI);
		final I_M_HU_PI_Item_Product piip = huTestHelper.assignProduct(miItem, product, new BigDecimal(capacity), helper.uomEach);
		piip.setIsDefaultForProduct(true);
		InterfaceWrapperHelper.save(piip);
		return HuPackingInstructionsId.ofRepoId(tuPI.getM_HU_PI_ID());
	}

	@Test
	void unpickToFloor_cuPickedIntoTU_detachesAndActivatesCU()
	{
		final ProductId productId = BusinessTestHelper.createProductId("P-UNPICK", helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory("P-UNPICK-Cat", null).getRepoId());
		InterfaceWrapperHelper.save(product);

		final HuPackingInstructionsId tuPIId = createTuPI(product, 100);

		final HUInfo pickFromVHU = helper.createVHUInfo(productId, "10", "QR-VHU-UNPICK");

		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("salesOrderUnpick");
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("10")
				.build();

		PickingJob pickingJob = helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.aggregationType(PickingJobAggregationType.SALES_ORDER)
								.pickerId(UserId.ofRepoId(1234))
								.salesOrderId(orderAndLineId.getOrderId())
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(false)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));

		final PickingJobLine line = CollectionUtils.singleElement(pickingJob.getLines());
		assertThat(line.getPickingUnit()).as("line must be a CU pick").isEqualTo(PickingUnit.CU);

		// Header-level (SALES_ORDER aggregation) new-TU picking target: the picked CU is packed INTO this TU.
		pickingJob = helper.pickingJobService.setTUPickingTarget(pickingJob, /*lineId*/ null,
				TUPickingTarget.ofPackingInstructions(tuPIId, "UNPICK-TU-PI"));

		final PickingJobStepId stepId = CollectionUtils.singleElement(
				pickingJob.streamSteps().map(PickingJobStep::getId).collect(ImmutableSet.toImmutableSet()));

		// Pick 1 CU into the TU.
		pickingJob = helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.pickingStepId(stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(pickFromVHU.getQrCode().toScannedCode())
				.qtyPicked(BigDecimal.ONE)
				.qtyRejectedReasonCode(null)
				.build());

		// Resolve the physical TU that now holds the picked CU, and the child CU itself.
		final TUPickingTarget tuTarget = pickingJob.getTuPickingTargetEffective(line.getId()).orElse(null);
		assertThat(tuTarget).as("TU picking target after pick").isNotNull();
		assertThat(tuTarget.isExistingTU()).as("after pick the new-TU target must have materialised into a physical TU").isTrue();
		final HuId tuId = tuTarget.getTuIdNotNull();

		final List<I_M_HU> childrenBefore = handlingUnitsDAO.retrieveIncludedHUs(handlingUnitsBL.getById(tuId));
		assertThat(childrenBefore).as("the TU must hold exactly one child CU after the pick").hasSize(1);
		final HuId cuId = HuId.ofRepoId(childrenBefore.get(0).getM_HU_ID());
		assertThat(childrenBefore.get(0).getHUStatus()).as("child CU is Picked after the pick").isEqualTo(X_M_HU.HUSTATUS_Picked);

		// UNPICK the whole picked qty of the product, SKIPPING the target scan (drop to floor: unpickToTargetQRCode == null).
		pickingJob = helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(pickFromVHU.getQrCode().toScannedCode())
				.unpickProductId(productId)
				.qtyToUnpick(BigDecimal.ONE)
				.unpickToTargetQRCode(null) // floor
				.build());

		// AC3/AC4a: the removed CU must be a standalone ACTIVE floor HU, detached from the TU — no orphan Picked CU left.
		final I_M_HU cuAfter = handlingUnitsBL.getById(cuId);
		assertThat(cuAfter.getHUStatus())
				.as("unpicked CU dropped on the floor must be Active (re-pickable), not left Picked")
				.isEqualTo(X_M_HU.HUSTATUS_Active);
		assertThat(cuAfter.getM_HU_Item_Parent_ID())
				.as("unpicked CU must be detached from the TU (no parent)")
				.isLessThanOrEqualTo(0);

		final List<I_M_HU> childrenAfter = handlingUnitsDAO.retrieveIncludedHUs(handlingUnitsBL.getById(tuId));
		assertThat(childrenAfter)
				.as("the pick-to TU must hold NO orphan CU after skip-to-floor unpick")
				.isEmpty();
	}

	private static final class PickedIntoTU
	{
		PickingJob pickingJob;
		PickingJobLine line;
		ProductId productId;
		HUInfo pickFromVHU;
		HuPackingInstructionsId tuPIId;
		HuId tuId;
	}

	/** Creates a job, sets a NEW-TU pick-to target (header or line level), picks 1 CU of "10" into it so the TU materialises. */
	private PickedIntoTU pickCUsIntoNewTU(@NonNull final PickingJobAggregationType aggregationType, @NonNull final String suffix, @NonNull final BigDecimal qtyToPick)
	{
		final PickedIntoTU ctx = new PickedIntoTU();
		ctx.productId = BusinessTestHelper.createProductId("P-UNPICK-" + suffix, helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(ctx.productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory("P-UNPICK-Cat-" + suffix, null).getRepoId());
		InterfaceWrapperHelper.save(product);

		ctx.tuPIId = createTuPI(product, 100);
		ctx.pickFromVHU = helper.createVHUInfo(ctx.productId, "10", "QR-VHU-UNPICK-" + suffix);

		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("salesOrderUnpick" + suffix);
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(ctx.productId)
				.qtyToDeliver("10")
				.build();

		PickingJob pickingJob = helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.aggregationType(aggregationType)
								.pickerId(UserId.ofRepoId(1234))
								.salesOrderId(orderAndLineId.getOrderId())
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(false)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));

		ctx.line = CollectionUtils.singleElement(pickingJob.getLines());
		final PickingJobLineId targetLineId = pickingJob.isLineLevelPickTarget() ? ctx.line.getId() : null;

		pickingJob = helper.pickingJobService.setTUPickingTarget(pickingJob, targetLineId,
				TUPickingTarget.ofPackingInstructions(ctx.tuPIId, "UNPICK-TU-PI"));

		final PickingJobStepId stepId = CollectionUtils.singleElement(
				pickingJob.streamSteps().map(PickingJobStep::getId).collect(ImmutableSet.toImmutableSet()));

		pickingJob = helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(ctx.line.getId())
				.pickingStepId(stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(ctx.pickFromVHU.getQrCode().toScannedCode())
				.qtyPicked(qtyToPick)
				.qtyRejectedReasonCode(null)
				.build());

		final TUPickingTarget tuTarget = pickingJob.getTuPickingTargetEffective(ctx.line.getId()).orElse(null);
		assertThat(tuTarget).as("TU picking target after pick").isNotNull();
		assertThat(tuTarget.isExistingTU()).as("after pick the new-TU target must have materialised into a physical TU").isTrue();
		ctx.tuId = tuTarget.getTuIdNotNull();
		ctx.pickingJob = pickingJob;
		return ctx;
	}

	private PickingJob unpickOneCUToFloor(@NonNull final PickedIntoTU ctx)
	{
		return helper.pickingJobService.processStepEvent(ctx.pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(ctx.line.getId())
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(ctx.pickFromVHU.getQrCode().toScannedCode())
				.unpickProductId(ctx.productId)
				.qtyToUnpick(BigDecimal.ONE)
				.unpickToTargetQRCode(null) // floor
				.build());
	}

	private void assertTUTargetReinitialized(@NonNull final PickingJobAggregationType aggregationType, @NonNull final String suffix)
	{
		final PickedIntoTU ctx = pickCUsIntoNewTU(aggregationType, suffix, BigDecimal.ONE);

		final PickingJob pickingJobAfter = unpickOneCUToFloor(ctx);

		assertThat(handlingUnitsBL.isDestroyed(ctx.tuId))
				.as("precondition: unpicking the last CU must destroy the pick-to TU")
				.isTrue();

		final TUPickingTarget tuTargetAfter = pickingJobAfter.getTuPickingTargetEffective(ctx.line.getId()).orElse(null);
		assertThat(tuTargetAfter).as("TU picking target after destroying unpick").isNotNull();
		assertThat(tuTargetAfter.isNewTU())
				.as("destroyed pack-to TU must be reset to a NEW-TU target, not still reference the destroyed existing-TU")
				.isTrue();
		assertThat(tuTargetAfter.getTuPIIdNotNull()).as("same packing instructions kept").isEqualTo(ctx.tuPIId);
	}

	/** TC2 (header level): destroying unpick must reset the destroyed pack-to TU target. */
	@Test
	void unpickLastCU_destroysTU_headerLevel_resetsTUTargetToNewTU()
	{
		assertTUTargetReinitialized(PickingJobAggregationType.SALES_ORDER, "HDR");
	}

	/** TC2 (line level, PRODUCT aggregation): same as header level. */
	@Test
	void unpickLastCU_destroysTU_lineLevel_resetsTUTargetToNewTU()
	{
		assertTUTargetReinitialized(PickingJobAggregationType.PRODUCT, "LINE");
	}

	/** TC3 (must stay OK): partial unpick leaving qty in the TU keeps the same existing TU as target. */
	@Test
	void unpickOneOfTwoQty_tuKeepsQty_keepsSameExistingTU()
	{
		// pick qty 2 so that unpicking 1 leaves qty in the TU
		final PickedIntoTU ctx = pickCUsIntoNewTU(PickingJobAggregationType.SALES_ORDER, "PART", new BigDecimal("2"));

		final PickingJob pickingJobAfter = unpickOneCUToFloor(ctx);

		final TUPickingTarget tuTargetAfter = pickingJobAfter.getTuPickingTargetEffective(ctx.line.getId()).orElse(null);
		assertThat(tuTargetAfter).isNotNull();
		assertThat(tuTargetAfter.isExistingTU()).as("TU still holds a CU -> must remain the same existing TU").isTrue();
		assertThat(tuTargetAfter.getTuIdNotNull()).isEqualTo(ctx.tuId);
	}

	/** The scanned target is the TU which was just packed: refuse before anything is changed. */
	@Test
	void unpickToPickedTU_isRefused_nothingChanged()
	{
		final PickedIntoTU ctx = pickCUsIntoNewTU(PickingJobAggregationType.SALES_ORDER, "PICKEDTARGET", new BigDecimal("2"));
		assertThat(handlingUnitsBL.getById(ctx.tuId).getHUStatus()).as("precondition: pick-to TU is Picked").isEqualTo(X_M_HU.HUSTATUS_Picked);
		final HUQRCode tuQRCode = HUQRCodesService.newInstanceForUnitTesting().getQRCodeByHuId(ctx.tuId);

		assertThatThrownBy(() -> helper.pickingJobService.processStepEvent(ctx.pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(ctx.line.getId())
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(ctx.pickFromVHU.getQrCode().toScannedCode())
				.unpickProductId(ctx.productId)
				.qtyToUnpick(BigDecimal.ONE)
				.unpickToTargetQRCode(tuQRCode.toScannedCode())
				.build()))
				.hasMessageContaining("UNPICK_TARGET_ALREADY_PICKED_ERROR_MSG");

		final List<I_M_HU> children = handlingUnitsDAO.retrieveIncludedHUs(handlingUnitsBL.getById(ctx.tuId));
		assertThat(children).as("the picked CU stays in the TU, nothing was split off").hasSize(1);
		assertThat(children.get(0).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Picked);
	}

	/** The scanned target already left with another shipment: refuse before anything is changed. */
	@Test
	void unpickToShippedHU_isRefused_nothingChanged()
	{
		final PickedIntoTU ctx = pickCUsIntoNewTU(PickingJobAggregationType.SALES_ORDER, "SHIPPEDTARGET", new BigDecimal("2"));
		final HUInfo shippedHU = helper.createVHUInfo(ctx.productId, "5", "QR-VHU-SHIPPED");
		final I_M_HU shippedHURecord = handlingUnitsBL.getById(shippedHU.getId());
		shippedHURecord.setHUStatus(X_M_HU.HUSTATUS_Shipped);
		handlingUnitsDAO.saveHU(shippedHURecord);

		assertThatThrownBy(() -> helper.pickingJobService.processStepEvent(ctx.pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(ctx.line.getId())
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(ctx.pickFromVHU.getQrCode().toScannedCode())
				.unpickProductId(ctx.productId)
				.qtyToUnpick(BigDecimal.ONE)
				.unpickToTargetQRCode(shippedHU.getQrCode().toScannedCode())
				.build()))
				.hasMessageContaining("UNPICK_TARGET_ALREADY_PICKED_ERROR_MSG");

		final List<I_M_HU> children = handlingUnitsDAO.retrieveIncludedHUs(handlingUnitsBL.getById(ctx.tuId));
		assertThat(children).as("the picked CU stays in the TU, nothing was split off").hasSize(1);
		assertThat(children.get(0).getHUStatus()).isEqualTo(X_M_HU.HUSTATUS_Picked);
	}
}
