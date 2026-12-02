package de.metas.handlingunits.picking.job.service.commands.unpick;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.scannable_code.ScannedCode;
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
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.collections.CollectionUtils;
import lombok.Value;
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
 * Unpicking a step onto a QR code that belongs, or once belonged, to a destroyed HU: the scan resolves to the HU of the QR code's active
 * assignment (a destroyed HU whose assignment is still active included); only when there is none, to the HU of its most recent assignment.
 * A destroyed target is made active again only when this picking job picked from it, and refused otherwise; a live HU is never refused or replaced.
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
	 * The scan resolves to the live HU: the unpick is not refused and the unpicked goods land on the live HU.
	 */
	@Test
	void unpickOntoQRCodeWithActiveAssignmentToLiveHU_andNewerDeactivatedAssignmentToDestroyedHU_movesOntoLiveHU()
	{
		final PickedStep picked = pickPartOfStep("QR-SHARED");
		final HUInfo liveVHU = picked.otherVHU;

		final HuId destroyedHUId = helper.createVHU(picked.productId, "3");
		assignQRCodeToHUThenDestroyHU(liveVHU.getQrCode(), destroyedHUId);

		unpickOntoQRCode(picked, liveVHU.getQrCode());

		assertThat(qtyOf(liveVHU.getId(), picked.productId)).isEqualByComparingTo("45");
	}

	/**
	 * Same QR code state, but the newer deactivated assignment belongs to the HU this job picked from (and that is destroyed):
	 * that HU must not be made active again, the goods go to the live HU of the active assignment.
	 */
	@Test
	void unpickOntoQRCodeWithActiveAssignmentToLiveHU_andNewerDeactivatedAssignmentToPickedFromDestroyedHU_movesOntoLiveHU()
	{
		final PickedStep picked = pickPartOfStep("QR-SHARED");
		final HUInfo liveVHU = picked.otherVHU;

		final HuId pickFromHUId = picked.pickFromVHU.getId();
		assignQRCodeToHUThenDestroyHU(liveVHU.getQrCode(), pickFromHUId);

		unpickOntoQRCode(picked, liveVHU.getQrCode());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(pickFromHUId))).isTrue();
		assertThat(qtyOf(liveVHU.getId(), picked.productId)).isEqualByComparingTo("45");
	}

	/**
	 * The picker types the HU id of a destroyed HU that this job did not pick from: the event carries the raw typed code, the unpick command
	 * resolves it to that HU and refuses.
	 */
	@Test
	void unpickOntoTypedHUIdOfDestroyedHU_notPickedFromByThisJob_isRefused()
	{
		final PickedStep picked = pickPartOfStep("QR-OTHER");
		final HuId otherHUId = picked.otherVHU.getId();
		handlingUnitsBL.markDestroyed(handlingUnitsBL.createMutableHUContext(), handlingUnitsBL.getById(otherHUId));
		HUQRCodesService.newInstanceForUnitTesting().deactivateAssignmentsByHuId(otherHUId);

		assertThatThrownBy(() -> helper.pickingJobService.processStepEvent(picked.pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(picked.line.getId())
				.pickingStepId(picked.stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(picked.pickFromVHU.getQrCode().toScannedCode())
				.unpickToTargetQRCode(ScannedCode.ofString(String.valueOf(otherHUId.getRepoId())))
				.build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(MobileQRCodeMessages.HU_NOT_FOUND.toAD_Message());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(otherHUId))).isTrue();
	}

	/**
	 * Gives the QR code a newer assignment to the given HU, destroys that HU and deactivates its assignments, as the M_HU interceptor does on destroy.
	 */
	private void assignQRCodeToHUThenDestroyHU(final HUQRCode qrCode, final HuId huId)
	{
		final HUQRCodesService huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
		huQRCodesService.assign(qrCode, huId, false);
		handlingUnitsBL.markDestroyed(handlingUnitsBL.createMutableHUContext(), handlingUnitsBL.getById(huId));
		huQRCodesService.deactivateAssignmentsByHuId(huId);
	}

	private void unpickOntoQRCode(final PickedStep picked, final HUQRCode unpickToQRCode)
	{
		helper.pickingJobService.processStepEvent(picked.pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(picked.line.getId())
				.pickingStepId(picked.stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(picked.pickFromVHU.getQrCode().toScannedCode())
				.unpickToTargetQRCode(unpickToQRCode.toScannedCode())
				.build());
	}

	private BigDecimal qtyOf(final HuId huId, final ProductId productId)
	{
		return handlingUnitsBL.getStorageFactory()
				.getStorage(handlingUnitsBL.getById(huId))
				.getProductStorage(productId)
				.getQtyInStockingUOM()
				.toBigDecimal();
	}

	private void unpickOntoDestroyedHUNotPickedFromByThisJob_isRefused(final boolean deactivateAssignment)
	{
		final PickedStep picked = pickPartOfStep("QR-OTHER");
		final ProductId productId = picked.productId;
		final HUInfo pickFromVHU = picked.pickFromVHU;
		final HUInfo otherVHU = picked.otherVHU;
		final PickingJobLine line = picked.line;
		final PickingJobStepId stepId = picked.stepId;
		final PickingJob pickingJob = picked.pickingJob;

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
				.unpickToTargetQRCode(otherVHU.getQrCode().toScannedCode())
				.build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(MobileQRCodeMessages.HU_NOT_FOUND.toAD_Message());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(otherHUId))).isTrue();
	}

	private PickedStep pickPartOfStep(final String otherQrCodeId)
	{
		final ProductId productId = BusinessTestHelper.createProductId("P1", helper.uomEach);
		final I_M_Product product = InterfaceWrapperHelper.load(productId, I_M_Product.class);
		product.setM_Product_Category_ID(BusinessTestHelper.createProductCategory("P1-Category", null).getRepoId());
		InterfaceWrapperHelper.save(product);

		final HUInfo pickFromVHU = helper.createVHUInfo(productId, "100", "QR-PICK-FROM");
		final HUInfo otherVHU = helper.createVHUInfo(productId, "5", otherQrCodeId);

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

		return new PickedStep(productId, pickFromVHU, otherVHU, line, stepId, pickingJob);
	}

	@Value
	private static class PickedStep
	{
		ProductId productId;
		HUInfo pickFromVHU;
		HUInfo otherVHU;
		PickingJobLine line;
		PickingJobStepId stepId;
		PickingJob pickingJob;
	}
}
