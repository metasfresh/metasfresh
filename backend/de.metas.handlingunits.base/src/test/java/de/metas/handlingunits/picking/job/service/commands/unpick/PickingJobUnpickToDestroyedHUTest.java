package de.metas.handlingunits.picking.job.service.commands.unpick;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.scannable_code.ScannedCode;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobStep;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.PickingJobStepId;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickFromKey;
import de.metas.handlingunits.picking.job.service.commands.PickingJobTestHelper;
import de.metas.handlingunits.qrcodes.mobile.MobileQRCodeMessages;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.product.ProductId;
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
 * A typed HU id of a destroyed HU is taken as is, also when its QR code is actively assigned to a live HU.
 * <p>
 * The positive case end to end (the HU this job picked empty is revived and gets its goods back) needs the real HU destroy on a full pick,
 * which the in-memory fixture does not do (a full pick moves the HU itself); it is covered by the mobile Playwright E2E
 * {@code e2e/mobile-webui/tests/spec/picking/pick_qtyLimitedByHU.spec.js}, tests "HU picked empty - unpack the step back onto the same HU ..."
 * (scanned QR code and typed HU id).
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobUnpickToDestroyedHUTest
{
	private PickingJobTestHelper helper;
	private IHandlingUnitsBL handlingUnitsBL;
	private HUQRCodesService huQRCodesService;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		handlingUnitsBL = helper.getHuTestHelper().handlingUnitsBL();
		huQRCodesService = HUQRCodesService.newInstanceForUnitTesting();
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

		unpickOntoQRCode(picked, liveVHU.getQrCode().toScannedCode());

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

		unpickOntoQRCode(picked, liveVHU.getQrCode().toScannedCode());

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
		huQRCodesService.deactivateAssignmentsByHuId(otherHUId);

		assertThatThrownBy(() -> unpickOntoQRCode(picked, ScannedCode.ofString(String.valueOf(otherHUId.getRepoId()))))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(MobileQRCodeMessages.HU_NOT_FOUND.toAD_Message());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(otherHUId))).isTrue();
	}

	/**
	 * The picker types the HU id of the destroyed HU this job picked from, while that HU's last QR code also has an active assignment to a live HU
	 * (one QR code shared by several TUs, see {@code QRCode_Configuration.IsOneQRCodeForAggregatedHUs}):
	 * the unpicked goods go onto the typed HU, the live HU is left alone, and the shared QR code still resolves to the live HU only.
	 * <p>
	 * Fixture: the in-memory pick neither empties nor destroys the picked-from HU, so it keeps its remaining 60 and its picking reservation;
	 * the reservation is released here as for an HU that was picked empty, the 60 stay.
	 */
	@Test
	void unpickOntoTypedHUIdOfPickedFromDestroyedHU_whoseQRCodeAlsoBelongsToLiveHU_movesOntoTheTypedHU()
	{
		final PickedStep picked = pickPartOfStep("QR-SHARED");
		final HUInfo liveVHU = picked.otherVHU;

		final HuId pickFromHUId = picked.pickFromVHU.getId();
		releaseReservation(pickFromHUId);
		assignQRCodeToHUThenDestroyHU(liveVHU.getQrCode(), pickFromHUId);

		unpickOntoQRCode(picked, ScannedCode.ofString(String.valueOf(pickFromHUId.getRepoId())));

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(pickFromHUId))).isFalse();
		assertThat(qtyOf(pickFromHUId, picked.productId)).isEqualByComparingTo("100");
		assertThat(qtyOf(liveVHU.getId(), picked.productId)).isEqualByComparingTo("5");
		assertThat(huQRCodesService.getHuIdByQRCode(liveVHU.getQrCode())).isEqualTo(liveVHU.getId());
	}

	/**
	 * Same as above, but the live HU which shares the QR code is already picked: the typed HU is the target, so this is not refused.
	 */
	@Test
	void unpickOntoTypedHUIdOfPickedFromDestroyedHU_whoseQRCodeAlsoBelongsToPickedHU_movesOntoTheTypedHU()
	{
		final PickedStep picked = pickPartOfStep("QR-SHARED");
		final HUInfo pickedVHU = picked.otherVHU;

		final HuId pickFromHUId = picked.pickFromVHU.getId();
		releaseReservation(pickFromHUId);
		assignQRCodeToHUThenDestroyHU(pickedVHU.getQrCode(), pickFromHUId);

		final I_M_HU pickedHURecord = handlingUnitsBL.getById(pickedVHU.getId());
		pickedHURecord.setHUStatus(X_M_HU.HUSTATUS_Picked);
		InterfaceWrapperHelper.saveRecord(pickedHURecord);

		unpickOntoQRCode(picked, ScannedCode.ofString(String.valueOf(pickFromHUId.getRepoId())));

		assertThat(qtyOf(pickFromHUId, picked.productId)).isEqualByComparingTo("100");
		assertThat(qtyOf(pickedVHU.getId(), picked.productId)).isEqualByComparingTo("5");
	}

	/**
	 * The picker types the HU id of a destroyed HU that this job did not pick from, while that HU's last QR code also has an active assignment
	 * to a live HU: refused, nothing is moved onto the live HU.
	 */
	@Test
	void unpickOntoTypedHUIdOfDestroyedHU_notPickedFromByThisJob_whoseQRCodeAlsoBelongsToLiveHU_isRefused()
	{
		final PickedStep picked = pickPartOfStep("QR-SHARED");
		final HUInfo liveVHU = picked.otherVHU;

		final HuId destroyedHUId = helper.createVHU(picked.productId, "3");
		assignQRCodeToHUThenDestroyHU(liveVHU.getQrCode(), destroyedHUId);

		assertThatThrownBy(() -> unpickOntoQRCode(picked, ScannedCode.ofString(String.valueOf(destroyedHUId.getRepoId()))))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(MobileQRCodeMessages.HU_NOT_FOUND.toAD_Message());

		assertThat(handlingUnitsBL.isDestroyed(handlingUnitsBL.getById(destroyedHUId))).isTrue();
		assertThat(qtyOf(liveVHU.getId(), picked.productId)).isEqualByComparingTo("5");
	}

	/**
	 * Gives the QR code a newer assignment to the given HU, destroys that HU and deactivates its assignments, as the M_HU interceptor does on destroy.
	 */
	private void assignQRCodeToHUThenDestroyHU(final HUQRCode qrCode, final HuId huId)
	{
		huQRCodesService.assign(qrCode, huId, false);
		handlingUnitsBL.markDestroyed(handlingUnitsBL.createMutableHUContext(), handlingUnitsBL.getById(huId));
		huQRCodesService.deactivateAssignmentsByHuId(huId);
	}

	private void releaseReservation(final HuId huId)
	{
		final I_M_HU hu = handlingUnitsBL.getById(huId);
		hu.setIsReserved(false);
		InterfaceWrapperHelper.saveRecord(hu);
	}

	private void unpickOntoQRCode(final PickedStep picked, final ScannedCode unpickToTarget)
	{
		helper.pickingJobService.processStepEvent(picked.pickingJob, PickingJobStepEvent.builder()
				.pickingLineId(picked.line.getId())
				.pickingStepId(picked.stepId)
				.pickFromKey(PickingJobStepPickFromKey.MAIN)
				.eventType(PickingJobStepEventType.UNPICK)
				.qrCode(picked.pickFromVHU.getQrCode().toScannedCode())
				.unpickToTargetQRCode(unpickToTarget)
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

	private void unpickOntoDestroyedHUNotPickedFromByThisJob_isRefused(final boolean isDeactivateAssignment)
	{
		final PickedStep picked = pickPartOfStep("QR-OTHER");
		final HUInfo otherVHU = picked.otherVHU;

		final HuId otherHUId = otherVHU.getId();
		handlingUnitsBL.markDestroyed(handlingUnitsBL.createMutableHUContext(), handlingUnitsBL.getById(otherHUId));
		if (isDeactivateAssignment)
		{
			// as the M_HU interceptor does on destroy
			huQRCodesService.deactivateAssignmentsByHuId(otherHUId);
		}

		assertThatThrownBy(() -> unpickOntoQRCode(picked, otherVHU.getQrCode().toScannedCode()))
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

		PickingJob pickingJob = helper.createPickingJobForOneOrderLine(productId, "100", false);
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
