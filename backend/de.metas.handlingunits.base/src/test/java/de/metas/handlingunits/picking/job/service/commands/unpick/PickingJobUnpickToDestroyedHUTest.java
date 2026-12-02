package de.metas.handlingunits.picking.job.service.commands.unpick;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobStep;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.PickingJobStepId;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickFromKey;
import de.metas.handlingunits.picking.job.service.commands.PickingJobCreateRequest;
import de.metas.handlingunits.picking.job.service.commands.PickingJobTestHelper;
import de.metas.handlingunits.qrcodes.mobile.MobileQRCodeMessages;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.collections.CollectionUtils;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unpicking a step onto the QR code of a destroyed HU whose QR code assignment is inactive.
 * Only an HU this picking job picked from is made active again; any other destroyed HU stays unknown to the scan.
 * <p>
 * The positive case (the HU this job picked empty is revived and gets its goods back) needs the real HU destroy on a full pick,
 * which the in-memory fixture does not do (a full pick moves the HU itself); it is covered by the mobile Playwright E2E
 * {@code e2e/mobile-webui/tests/spec/picking/pick_qtyLimitedByHU.spec.js}, test "HU picked empty - unpack the step back onto the same HU".
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobUnpickToDestroyedHUTest
{
	private PickingJobTestHelper helper;
	private IHandlingUnitsBL handlingUnitsBL;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		handlingUnitsBL = helper.getHuTestHelper().handlingUnitsBL();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);
	}

	@Test
	void unpickOntoDestroyedHU_withDeactivatedAssignment_notPickedFromByThisJob_staysRefused()
	{
		unpickOntoDestroyedHUNotPickedFromByThisJob_isRefused(true);
	}

	/**
	 * An HU destroyed before its QR code assignment was deactivated on destroy keeps an active assignment.
	 */
	@Test
	void unpickOntoDestroyedHU_withActiveAssignment_notPickedFromByThisJob_staysRefused()
	{
		unpickOntoDestroyedHUNotPickedFromByThisJob_isRefused(false);
	}

	/**
	 * One QR code with an older active assignment to a live HU and a newer, deactivated assignment to a destroyed HU
	 * (e.g. an aggregate's QR code that was also assigned to an extracted TU which was later destroyed).
	 * The scan resolves to the live HU: the unpick must not be refused and the destroyed HU must stay destroyed.
	 */
	@Test
	void unpickOntoQRCodeWithActiveAssignmentToLiveHU_andNewerDeactivatedAssignmentToDestroyedHU_movesOntoLiveHU()
	{
		final ProductId productId = BusinessTestHelper.createProductId("P1", helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory("P1-Category", null).getRepoId());
		InterfaceWrapperHelper.save(product);

		final HUInfo pickFromVHU = helper.createVHUInfo(productId, "100", "QR-PICK-FROM");
		final HUInfo liveVHU = helper.createVHUInfo(productId, "5", "QR-SHARED");

		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("SO1");
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("100")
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
		final PickingJobStepId stepId = CollectionUtils.singleElement(line.getSteps().stream().map(PickingJobStep::getId).collect(ImmutableSet.toImmutableSet()));

		pickingJob = helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.pickingStepId(stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(pickFromVHU.getQrCode().toScannedCode())
				.qtyPicked(new BigDecimal("40"))
				.build());

		// newer assignment of the same QR code, to an HU that is then destroyed (assignment deactivated as the M_HU interceptor does)
		final HuId destroyedHUId = helper.createVHU(productId, "3");
		final HUQRCodesService huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
		huQRCodesService.assign(liveVHU.getQrCode(), destroyedHUId, false);
		handlingUnitsBL.markDestroyed(handlingUnitsBL.createMutableHUContext(), handlingUnitsBL.getById(destroyedHUId));
		huQRCodesService.deactivateAssignmentsByHuId(destroyedHUId);

		helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.pickingStepId(stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(pickFromVHU.getQrCode().toScannedCode())
				.unpickToTargetQRCode(liveVHU.getQrCode())
				.build());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(destroyedHUId))).isTrue();
		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(liveVHU.getId()))).isFalse();
	}

	private void unpickOntoDestroyedHUNotPickedFromByThisJob_isRefused(final boolean deactivateAssignment)
	{
		final ProductId productId = BusinessTestHelper.createProductId("P1", helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory("P1-Category", null).getRepoId());
		InterfaceWrapperHelper.save(product);

		final HUInfo pickFromVHU = helper.createVHUInfo(productId, "100", "QR-PICK-FROM");
		final HUInfo otherVHU = helper.createVHUInfo(productId, "5", "QR-OTHER");

		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("SO1");
		helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("100")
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
		final PickingJobStepId stepId = CollectionUtils.singleElement(line.getSteps().stream().map(PickingJobStep::getId).collect(ImmutableSet.toImmutableSet()));

		pickingJob = helper.pickingJobService.processStepEvent(pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.pickingStepId(stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(pickFromVHU.getQrCode().toScannedCode())
				.qtyPicked(new BigDecimal("40"))
				.build());

		final HuId otherHUId = otherVHU.getId();
		handlingUnitsBL.markDestroyed(handlingUnitsBL.createMutableHUContext(), handlingUnitsBL.getById(otherHUId));
		final HUQRCodesService huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
		if (deactivateAssignment)
		{
			// as the M_HU interceptor does on destroy
			huQRCodesService.deactivateAssignmentsByHuId(otherHUId);
		}

		final PickingJob pickingJobAfterPick = pickingJob;
		assertThatThrownBy(() -> helper.pickingJobService.processStepEvent(pickingJobAfterPick, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.pickingStepId(stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(pickFromVHU.getQrCode().toScannedCode())
				.unpickToTargetQRCode(otherVHU.getQrCode())
				.build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(MobileQRCodeMessages.HU_NOT_FOUND.toAD_Message());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(otherHUId))).isTrue();
	}
}
