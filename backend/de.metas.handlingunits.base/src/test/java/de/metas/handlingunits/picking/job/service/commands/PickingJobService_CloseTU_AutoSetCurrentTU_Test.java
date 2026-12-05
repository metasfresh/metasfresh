package de.metas.handlingunits.picking.job.service.commands;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.I_M_HU_PI_Item;
import de.metas.handlingunits.model.I_M_HU_PI_Item_Product;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.picking.config.mobileui.AllowedPickToStructures;
import de.metas.handlingunits.picking.config.mobileui.PickToStructure;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.inout.ShipmentScheduleId;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.Packageable;
import de.metas.picking.api.PickingSlotIdAndCaption;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleIdSet;
import de.metas.product.ProductId;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * With the picking profile flag {@code isAutoSetCurrentTU}, closing a TU that holds picks opens a new TU of the
 * default-for-picking packing instructions as the current TU. Each negative test differs from the base setup
 * (flag on, structures TU + CU, one job-level order line of 10, one pick of 3) in exactly one condition.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobService_CloseTU_AutoSetCurrentTU_Test
{
	private PickingJobTestHelper helper;
	private ProductId productId;
	private I_M_Product product;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		product = BusinessTestHelper.createProduct("P1", helper.uomEach);
		productId = ProductId.ofRepoId(product.getM_Product_ID());

		setProfile(true, ImmutableSet.of(PickToStructure.TU, PickToStructure.CU));
	}

	private void setProfile(final boolean autoSetCurrentTU, final ImmutableSet<PickToStructure> allowedStructures)
	{
		helper.updateMobileProfile(profile -> profile.toBuilder()
				.isAutoSetCurrentTU(autoSetCurrentTU)
				.defaultPickingJobOptions(profile.getDefaultPickingJobOptions().toBuilder()
						.allowedPickToStructures(AllowedPickToStructures.ofAllowed(allowedStructures))
						.build())
				.build());
	}

	/** A TU packing instruction with a material item for P1, so that a pick can fill it. */
	private I_M_HU_PI createTUPI(@NonNull final String name, final boolean isDefaultForPicking)
	{
		final I_M_HU_PI tuPI = helper.getHuTestHelper().createHUDefinition(name, X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		final I_M_HU_PI_Item miItem = helper.getHuTestHelper().createHU_PI_Item_Material(tuPI);
		final I_M_HU_PI_Item_Product piip = helper.getHuTestHelper().assignProduct(miItem, product, new BigDecimal("100"), helper.uomEach);
		piip.setIsDefaultForProduct(true);
		saveRecord(piip);
		if (isDefaultForPicking)
		{
			tuPI.setIsDefaultForPicking(true);
			saveRecord(tuPI);
		}
		return tuPI;
	}

	private HuPackingInstructionsId piId(final I_M_HU_PI pi)
	{
		return HuPackingInstructionsId.ofRepoId(pi.getM_HU_PI_ID());
	}

	private HUInfo createStock()
	{
		return helper.createVHUInfo(productId, "100", "QR-STOCK-1");
	}

	private PickingJob pick(@NonNull final PickingJob job, @NonNull final PickingJobLine line, @NonNull final HUInfo stock, final String qty)
	{
		return helper.pickingJobService.processStepEvent(job, PickingJobStepEvent.builder()
				.pickingLineId(line.getId())
				.pickingStepId(null) // picked on the fly, no planned step
				.eventType(PickingJobStepEventType.PICK)
				.qrCode(stock.getQrCode().toScannedCode())
				.qtyPicked(new BigDecimal(qty))
				.checkIfAlreadyPacked(true)
				.build());
	}

	private void assertFilledBox(final PickingJob job)
	{
		assertThat(job.getTuPickingTargetEffective(null))
				.as("precondition: the picks went into an existing TU (a filled box)")
				.get()
				.matches(TUPickingTarget::isExistingTU);
	}

	@Test
	void closeFilledBox_setsNewTUTargetOfDefaultPI()
	{
		final I_M_HU_PI karton = createTUPI("Karton", true);
		final HUInfo stock = createStock();
		PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = pick(job, line, stock, "3");
		assertFilledBox(job);
		final TUPickingTarget closedBox = job.getTuPickingTargetEffective(null).get();

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		final TUPickingTarget newTarget = jobAfterClose.getTuPickingTargetEffective(null).orElse(null);
		assertThat(newTarget).isNotNull();
		assertThat(newTarget.isNewTU()).isTrue();
		assertThat(newTarget.getTuPIId()).isEqualTo(piId(karton));
		assertThat(newTarget.getCaption()).isEqualTo("Karton");
		assertThat(newTarget.getTuId()).as("a new box, not the closed one").isNull();
		assertThat(closedBox.getTuId()).isNotNull();

		final PickingJob reloaded = helper.pickingJobService.getById(job.getId());
		assertThat(reloaded.getTuPickingTargetEffective(null))
				.get()
				.matches(TUPickingTarget::isNewTU)
				.extracting(TUPickingTarget::getTuPIId)
				.isEqualTo(piId(karton));
	}

	@Test
	void closeEmptyAutoSetBox_noTarget()
	{
		createTUPI("Karton", true);
		final PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		assertThat(job.getTuPickingTargetEffective(null)).as("precondition: auto-set at job start").isPresent();

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void autoSetOff_closeFilledBox_noTarget()
	{
		final I_M_HU_PI karton = createTUPI("Karton", true);
		setProfile(false, ImmutableSet.of(PickToStructure.TU, PickToStructure.CU));
		final HUInfo stock = createStock();
		PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = helper.pickingJobService.setTUPickingTarget(job, null, TUPickingTarget.ofPackingInstructions(piId(karton), "Karton"));
		job = pick(job, line, stock, "3");
		assertFilledBox(job);

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void nothingLeftToPick_closeFilledBox_noTarget()
	{
		createTUPI("Karton", true);
		final HUInfo stock = createStock();
		PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = pick(job, line, stock, "10");
		assertFilledBox(job);
		assertThat(job.getProgress().isDone()).as("precondition: the whole line qty is picked").isTrue();

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void luCurrent_closeFilledTU_noNewTUTarget()
	{
		setProfile(true, ImmutableSet.of(PickToStructure.TU, PickToStructure.LU_TU, PickToStructure.CU));
		final I_M_HU_PI karton = createTUPI("Karton", true);
		final I_M_HU_PI luPI = helper.getHuTestHelper().createHUDefinition("LU", X_M_HU_PI_Version.HU_UNITTYPE_LoadLogistiqueUnit);
		helper.getHuTestHelper().createHU_PI_Item_IncludedHU(luPI, karton, new BigDecimal("10"));
		final HUInfo stock = createStock();
		PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = helper.pickingJobService.setLUPickingTarget(job, null, LUPickingTarget.ofPackingInstructions(piId(luPI), "LU"));
		job = helper.pickingJobService.setTUPickingTarget(job, null, TUPickingTarget.ofPackingInstructions(piId(karton), "Karton"));
		job = pick(job, line, stock, "3");
		assertFilledBox(job);

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
		assertThat(jobAfterClose.getLuPickingTargetEffective(null)).as("the LU stays current").isPresent();
	}

	@Test
	void noDefaultPI_closeFilledBox_noTarget()
	{
		final I_M_HU_PI karton = createTUPI("Karton", false);
		final HUInfo stock = createStock();
		PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = helper.pickingJobService.setTUPickingTarget(job, null, TUPickingTarget.ofPackingInstructions(piId(karton), "Karton"));
		job = pick(job, line, stock, "3");
		assertFilledBox(job);

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void tuNotAllowedAtClose_noTarget()
	{
		createTUPI("Karton", true);
		final HUInfo stock = createStock();
		PickingJob job = helper.createPickingJobForOneOrderLine(productId, "10");
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = pick(job, line, stock, "3");
		assertFilledBox(job);
		setProfile(true, ImmutableSet.of(PickToStructure.CU));

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, null);

		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void lineLevelClose_noTarget()
	{
		final I_M_HU_PI karton = createTUPI("Karton", true);
		final HUInfo stock = createStock();
		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("SO1");
		final Packageable packageable = helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("10")
				.build();
		final ShipmentScheduleId shipmentScheduleId = packageable.getShipmentScheduleId();
		PickingJob job = helper.pickingJobService.createPickingJob(
						PickingJobCreateRequest.builder()
								.pickerId(PickingJobTestHelper.PICKER_ID)
								.aggregationType(PickingJobAggregationType.PRODUCT)
								.scheduleIds(ShipmentScheduleAndJobScheduleIdSet.of(shipmentScheduleId))
								.deliveryBPLocationId(helper.shipToBPLocationId)
								.isAllowPickingAnyHU(true)
								.build())
				.withPickingSlot(PickingSlotIdAndCaption.of(helper.pickingSlotId, "TEST"));
		final PickingJobLine line = CollectionUtils.singleElement(job.getLines());
		job = helper.pickingJobService.setTUPickingTarget(job, line.getId(), TUPickingTarget.ofPackingInstructions(piId(karton), "Karton"));
		job = pick(job, line, stock, "3");
		assertThat(job.getTuPickingTargetEffective(line.getId()))
				.as("precondition: the line's picks went into an existing TU")
				.get()
				.matches(TUPickingTarget::isExistingTU);

		final PickingJob jobAfterClose = helper.pickingJobService.closeTUPickingTarget(job, line.getId());

		assertThat(jobAfterClose.getTuPickingTargetEffective(line.getId())).isEmpty();
		assertThat(jobAfterClose.getTuPickingTargetEffective(null)).isEmpty();
	}
}
