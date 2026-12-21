package de.metas.handlingunits.picking.job.service.commands;

import com.google.common.collect.ImmutableSet;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfileService;
import de.metas.handlingunits.picking.config.mobileui.PickingJobOptions;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobDocStatus;
import de.metas.handlingunits.picking.job.model.PickingJobId;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.handlingunits.picking.job.service.PickingJobLockService;
import de.metas.handlingunits.picking.job.service.PickingJobService;
import de.metas.handlingunits.picking.job.service.PickingJobSlotService;
import de.metas.handlingunits.picking.job.service.commands.grai.PickingJobGRAIValidator;
import de.metas.handlingunits.picking.job.service.external.bpartner.PickingJobBPartnerService;
import de.metas.handlingunits.picking.job.service.external.hu.PickingJobHUService;
import de.metas.handlingunits.picking.job.shipment.PickingShipmentService;
import de.metas.i18n.AdMessageKey;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.impl.PPOrderCloseCostSettlementService;

public class PickingJobCompleteCommand
{
	private final static AdMessageKey PICKING_ON_ALL_STEPS_ERROR_MSG = AdMessageKey.of("de.metas.handlingunits.picking.job.service.commands.PICKING_ON_ALL_STEPS_ERROR_MSG");
	private final static AdMessageKey NOTHING_HAS_BEEN_PICKED = AdMessageKey.of("de.metas.handlingunits.picking.job.service.commands.NOTHING_HAS_BEEN_PICKED");

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	@NonNull private final MobileUIPickingUserProfileService configService;
	@NonNull private final PickingJobService pickingJobService;
	@NonNull private final PickingJobRepository pickingJobRepository;
	@NonNull private final PickingJobLockService pickingJobLockService;
	@NonNull private final PickingJobSlotService pickingSlotService;
	@NonNull private final PickingJobHUService huService;
	@NonNull private final PickingShipmentService shipmentService;
	@NonNull private final PickingJobBPartnerService bpartnerService;

	@NonNull private final PickingJob initialPickingJob0;

	@Builder
	private PickingJobCompleteCommand(
			final @NonNull MobileUIPickingUserProfileService configService,
			final @NonNull PickingJobService pickingJobService,
			final @NonNull PickingJobRepository pickingJobRepository,
			final @NonNull PickingJobLockService pickingJobLockService,
			final @NonNull PickingJobSlotService pickingSlotService,
			final @NonNull PickingJobHUService huService,
			final @NonNull PickingShipmentService shipmentService,
			final @NonNull PickingJobBPartnerService bpartnerService,
			//
			final @NonNull PickingJob pickingJob)
	{
		this.configService = configService;
		this.pickingJobService = pickingJobService;
		this.pickingJobRepository = pickingJobRepository;
		this.pickingJobLockService = pickingJobLockService;
		this.pickingSlotService = pickingSlotService;
		this.huService = huService;
		this.shipmentService = shipmentService;
		this.bpartnerService = bpartnerService;

		this.initialPickingJob0 = pickingJob;
	}

	@SuppressWarnings("unused")
	public static class PickingJobCompleteCommandBuilder
	{
		public PickingJob execute() {return build().execute();}
	}

	public PickingJob execute()
	{
		// do nothing if already completed 
		if (initialPickingJob0.getDocStatus().isCompleted())
		{
			return initialPickingJob0;
		}

		validateJob();
		return trxManager.callInThreadInheritedTrx(this::executeInTrx);
	}

	private PickingJob executeInTrx()
	{
		// State
		PickingJob pickingJob = initialPickingJob0;

		// a posting error before the close must not undo the picking: the picking orders are closed without a cost difference distribution then
		final ImmutableSet<PPOrderId> manufacturingOrderIds = pickingJob.getManufacturingOrderIds();
		PPOrderCloseCostSettlementService.runWithSettlementPostingErrorsTolerated(() -> ppOrderBL.closeOrdersByIds(manufacturingOrderIds));

		pickingJob = pickingJob.withDocStatus(PickingJobDocStatus.Completed);
		pickingJobRepository.save(pickingJob);

		pickingJob = pickingJobService.closeLUAndTUPickingTargets(pickingJob);

		final PickingJobId pickingJobId = pickingJob.getId();
		pickingJob.getPickingSlotId()
				.ifPresent(pickingSlotId -> pickingSlotService.release(pickingSlotId, pickingJobId));

		huService.releaseAllReservations(pickingJob);

		pickingJobLockService.unlockSchedules(pickingJob);

		shipmentService.createShipmentIfNeeded(pickingJob);

		return pickingJob;
	}

	private void validateJob()
	{
		final PickingJob pickingJob = initialPickingJob0;

		pickingJob.assertNotProcessed();
		if (pickingJob.isNothingPicked())
		{
			throw new AdempiereException(NOTHING_HAS_BEEN_PICKED);
		}

		final PickingJobOptions options = configService.getPickingJobOptions(pickingJob.getCustomerId());
		if (!options.isAllowCompletingPartialPickingJob() && !pickingJob.getProgress().isDone())
		{
			throw new AdempiereException(PICKING_ON_ALL_STEPS_ERROR_MSG);
		}

		PickingJobGRAIValidator.builder()
				.huService(huService)
				.bpartnerService(bpartnerService)
				.pickingJob(pickingJob)
				.build()
				.validate();
	}
}
