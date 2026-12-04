package de.metas.handlingunits.picking.job.service.commands;

import com.google.common.collect.ImmutableSet;
import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuPackingInstructionsId;
import de.metas.handlingunits.model.I_M_HU_PI;
import de.metas.handlingunits.model.X_M_HU_PI_Version;
import de.metas.handlingunits.picking.config.mobileui.AllowedPickToStructures;
import de.metas.handlingunits.picking.config.mobileui.PickToStructure;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.inout.ShipmentScheduleId;
import de.metas.order.OrderAndLineId;
import de.metas.picking.api.Packageable;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleIdSet;
import de.metas.product.ProductId;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestWatcher;
import org.compiere.model.I_M_Product;
import org.compiere.util.Env;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Optional;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The picking profile flag {@code isAutoSetCurrentTU} makes a new picking job start with the default-for-picking
 * packing instructions as its current TU target. Each negative test differs from the base setup in exactly one condition.
 */
@ExtendWith(AdempiereTestWatcher.class)
class PickingJobCreateCommand_AutoSetCurrentTU_Test
{
	private PickingJobTestHelper helper;
	private ProductId productId;

	@BeforeEach
	void beforeEach()
	{
		helper = new PickingJobTestHelper();
		Env.setClientId(Env.getCtx(), ClientId.METASFRESH);

		final I_M_Product product = BusinessTestHelper.createProduct("P1", helper.uomEach);
		productId = ProductId.ofRepoId(product.getM_Product_ID());
		helper.createVHU(productId, "10");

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

	private I_M_HU_PI createDefaultPackingInstructions(final String name)
	{
		final I_M_HU_PI pi = helper.getHuTestHelper().createHUDefinition(name, X_M_HU_PI_Version.HU_UNITTYPE_TransportUnit);
		pi.setIsDefaultForPicking(true);
		saveRecord(pi);
		return pi;
	}

	private PickingJob createPickingJob()
	{
		return helper.createPickingJobForOneOrderLine(productId, "10");
	}

	@Test
	void autoSetOn_setsJobLevelTUTargetOfDefaultPI()
	{
		final I_M_HU_PI karton = createDefaultPackingInstructions("Karton");

		final PickingJob job = createPickingJob();

		final TUPickingTarget target = job.getTuPickingTargetEffective(null).orElse(null);
		assertThat(target).isNotNull();
		assertThat(target.getTuPIId()).isEqualTo(HuPackingInstructionsId.ofRepoId(karton.getM_HU_PI_ID()));
		assertThat(target.getCaption()).isEqualTo("Karton");

		final TUPickingTarget firstAvailableTarget = helper.pickingJobService.getTUAvailableTargets(job, null).get(0);
		assertThat(target.getTuPIId()).isEqualTo(firstAvailableTarget.getTuPIId());
		assertThat(target.getCaption()).isEqualTo(firstAvailableTarget.getCaption());

		final PickingJob reloadedJob = helper.pickingJobService.getById(job.getId());
		assertThat(reloadedJob.getTuPickingTargetEffective(null))
				.get()
				.extracting(TUPickingTarget::getTuPIId)
				.isEqualTo(HuPackingInstructionsId.ofRepoId(karton.getM_HU_PI_ID()));
	}

	@Test
	void autoSetOff_noTarget()
	{
		createDefaultPackingInstructions("Karton");
		setProfile(false, ImmutableSet.of(PickToStructure.TU, PickToStructure.CU));

		final PickingJob job = createPickingJob();

		assertThat(job.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void noDefaultPI_noTargetNoError()
	{
		final PickingJob job = createPickingJob();

		assertThat(job.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void aggregationProduct_noTarget()
	{
		createDefaultPackingInstructions("Karton");
		final OrderAndLineId orderAndLineId = helper.createOrderAndLineId("SO1");
		final Packageable packageable = helper.packageable()
				.orderAndLineId(orderAndLineId)
				.productId(productId)
				.qtyToDeliver("10")
				.build();
		final ShipmentScheduleId shipmentScheduleId = packageable.getShipmentScheduleId();

		final PickingJob job = helper.pickingJobService.createPickingJob(
				PickingJobCreateRequest.builder()
						.pickerId(PickingJobTestHelper.PICKER_ID)
						.aggregationType(PickingJobAggregationType.PRODUCT)
						.scheduleIds(ShipmentScheduleAndJobScheduleIdSet.of(shipmentScheduleId))
						.deliveryBPLocationId(helper.shipToBPLocationId)
						.isAllowPickingAnyHU(true)
						.build());

		assertThat(job.getTuPickingTargetEffective(null)).isEmpty();
		job.getLines().forEach(line -> assertThat(job.getTuPickingTargetEffective(line.getId())).isEmpty());
	}

	@Test
	void tuNotAllowed_noTarget()
	{
		createDefaultPackingInstructions("Karton");
		setProfile(true, ImmutableSet.of(PickToStructure.CU));

		final PickingJob job = createPickingJob();

		assertThat(job.getTuPickingTargetEffective(null)).isEmpty();
	}

	@Test
	void twoDefaultPIs_lowestIdIsSet()
	{
		final I_M_HU_PI first = createDefaultPackingInstructions("Karton");
		final I_M_HU_PI second = createDefaultPackingInstructions("Karton2");
		final int lowestId = Math.min(first.getM_HU_PI_ID(), second.getM_HU_PI_ID());

		final PickingJob job = createPickingJob();

		final Optional<TUPickingTarget> target = job.getTuPickingTargetEffective(null);
		assertThat(target).isPresent();
		assertThat(target.get().getTuPIId()).isEqualTo(HuPackingInstructionsId.ofRepoId(lowestId));
	}
}
