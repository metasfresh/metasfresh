package de.metas.handlingunits.picking.job.service;

import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfileService;
import de.metas.handlingunits.picking.config.mobileui.PickToStructure;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.handlingunits.picking.job.service.external.hu.PickingJobHUService;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

import java.util.Optional;

/**
 * The picking profile flag {@code isAutoSetCurrentTU} makes mobile picking keep a TU of the default-for-picking packing
 * instructions as the job's current TU. Used at job creation and after the operator closes a TU that holds picks.
 */
@UtilityClass
public class PickingJobAutoSetCurrentTU
{
	/**
	 * @return the new TU target of the default-for-picking packing instructions, if the profile asks for it, the job has a
	 * job-level (not line-level) pick target, the profile allows picking into TUs, and such packing instructions exist.
	 */
	@NonNull
	public static Optional<TUPickingTarget> getDefaultTUPickingTargetIfEnabled(
			@NonNull final PickingJob pickingJob,
			@NonNull final MobileUIPickingUserProfileService configService,
			@NonNull final PickingJobHUService huService)
	{
		if (!configService.getProfile().isAutoSetCurrentTU()
				|| pickingJob.isLineLevelPickTarget()
				|| !configService.getPickingJobOptions(pickingJob.getCustomerId()).getAllowedPickToStructures().isStrictlyAllowed(PickToStructure.TU))
		{
			return Optional.empty();
		}

		return huService.getDefaultTUPickingTarget();
	}
}
