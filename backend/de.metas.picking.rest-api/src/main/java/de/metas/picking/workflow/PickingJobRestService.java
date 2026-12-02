/*
 * #%L
 * de.metas.picking.rest-api
 * %%
 * Copyright (C) 2021 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.picking.workflow;

import com.google.common.collect.ImmutableList;
import de.metas.ad_reference.ADRefList;
import de.metas.bpartner.BPartnerId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.grai.GRAI;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfile;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfileService;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.config.mobileui.PickingJobOptions;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobCandidate;
import de.metas.handlingunits.picking.job.model.PickingJobId;
import de.metas.handlingunits.picking.job.model.PickingJobLine;
import de.metas.handlingunits.picking.job.model.PickingJobLineId;
import de.metas.handlingunits.picking.job.model.PickingJobQtyAvailable;
import de.metas.handlingunits.picking.job.model.PickingJobQuery;
import de.metas.handlingunits.picking.job.model.PickingJobReference;
import de.metas.handlingunits.picking.job.model.PickingJobReferenceQuery;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobUnpickResolveResult;
import de.metas.handlingunits.picking.job.model.PickingSlotSuggestions;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.handlingunits.picking.job.model.facets.CollectingParameters;
import de.metas.handlingunits.picking.job.model.facets.PickingJobFacets;
import de.metas.handlingunits.picking.job.service.PickingJobService;
import de.metas.handlingunits.picking.job.service.commands.PickingJobCreateRequest;
import de.metas.handlingunits.picking.job.service.commands.get_next_eligible_line.GetNextEligibleLineToPackRequest;
import de.metas.handlingunits.picking.job.service.commands.get_next_eligible_line.GetNextEligibleLineToPackResponse;
import de.metas.picking.qrcode.PickingSlotQRCode;
import de.metas.picking.rest_api.json.JsonUnpickResolveResponse;
import de.metas.quantity.Quantity;
import de.metas.scannable_code.ScannedCode;
import de.metas.user.UserId;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class PickingJobRestService
{
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);

	private final PickingJobService pickingJobService;
	private final MobileUIPickingUserProfileService configService;

	public PickingJob getPickingJobById(final PickingJobId pickingJobId)
	{
		return pickingJobService.getById(pickingJobId);
	}

	@NonNull
	public Stream<PickingJobReference> streamDraftPickingJobReferences(@NonNull final PickingJobReferenceQuery query)
	{
		return pickingJobService.streamDraftPickingJobReferences(query);
	}

	public Stream<PickingJobCandidate> streamPickingJobCandidates(@NonNull final PickingJobQuery query)
	{
		return pickingJobService.streamPickingJobCandidates(query);
	}

	@NonNull
	public PickingJobFacets getFacets(
			@NonNull final PickingJobQuery query,
			@NonNull final CollectingParameters collectingParameters)
	{
		return pickingJobService.streamPackageable(query)
				.collect(PickingJobFacets.collectFromPackageables(collectingParameters));
	}

	public PickingJob createPickingJob(
			final @NonNull PickingWFProcessStartParams params,
			final @NonNull UserId invokerId)
	{
		final PickingJobAggregationType aggregationType = params.getAggregationType();

		final BPartnerId customerId = params.getCustomerId();
		final PickingJobOptions pickingJobOptions = customerId != null ? getPickingJobOptions(customerId) : null;
		final boolean allowPickingAnyHU = pickingJobOptions != null ? pickingJobOptions.isAllowPickingAnyHU() : aggregationType.isDefaultAllowPickingAnyHU();

		return pickingJobService.createPickingJob(PickingJobCreateRequest.builder()
				.pickerId(invokerId)
				.aggregationType(aggregationType)
				.salesOrderId(params.getSalesOrderId())
				.deliveryBPLocationId(params.getDeliveryBPLocationId())
				.warehouseTypeId(params.getWarehouseTypeId())
				.isAllowPickingAnyHU(allowPickingAnyHU)
				.scheduleIds(params.getScheduleIds())
				.build());
	}

	public PickingJob setPickFromHU(
			@NonNull final PickingJob pickingJob,
			@NonNull final HUInfo pickFromHU)
	{
		return pickingJobService.setPickFromHU(pickingJob, pickFromHU);
	}

	public PickingJob allocateAndSetPickingSlot(
			@NonNull final PickingJob pickingJob,
			@NonNull final PickingSlotQRCode pickingSlotQRCode)
	{
		return pickingJobService.allocateAndSetPickingSlot(pickingJob, pickingSlotQRCode);
	}

	public PickingJob processStepEvents(
			@NonNull final PickingJob pickingJob,
			@NonNull final List<PickingJobStepEvent> events)
	{
		return pickingJobService.processStepEvents(pickingJob, events);
	}

	public PickingJob closeLine(@NonNull final PickingJob pickingJob, @NonNull final PickingJobLineId pickingLineId)
	{
		return pickingJobService.closeLine(pickingJob, pickingLineId);
	}

	public PickingJob openLine(final PickingJob pickingJob, final PickingJobLineId pickingLineId)
	{
		return pickingJobService.openLine(pickingJob, pickingLineId);
	}

	public PickingJob complete(@NonNull final PickingJobId pickingJobId, @NonNull final UserId callerId)
	{
		return pickingJobService.complete(pickingJobId, callerId);
	}

	public void abort(@NonNull final PickingJob pickingJob)
	{
		pickingJobService.abort(pickingJob);
	}

	public void abortAllByUserId(final @NonNull UserId userId)
	{
		pickingJobService.abortAllByUserId(userId);
	}

	public void unassignAllByUserId(final @NonNull UserId userId)
	{
		pickingJobService.unassignAllByUserId(userId);
	}

	public PickingJob assignPickingJob(@NonNull final PickingJobId pickingJobId, @NonNull final UserId newResponsibleId)
	{
		return pickingJobService.assignPickingJob(pickingJobId, newResponsibleId);
	}

	public PickingJob complete(@NonNull final PickingJob pickingJob)
	{
		return pickingJobService.complete(pickingJob);
	}

	public ADRefList getQtyRejectedReasons()
	{
		return pickingJobService.getQtyRejectedReasons();
	}

	public List<LUPickingTarget> getLUAvailableTargets(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId)
	{
		return pickingJobService.getLUAvailableTargets(pickingJob, lineId);
	}

	public List<TUPickingTarget> getTUAvailableTargets(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId)
	{
		return pickingJobService.getTUAvailableTargets(pickingJob, lineId);
	}

	public PickingJob setLUPickingTarget(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId,
			@Nullable final LUPickingTarget target)
	{
		return pickingJobService.setLUPickingTarget(pickingJob, lineId, target);
	}

	public PickingJob setTUPickingTarget(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId,
			@Nullable final TUPickingTarget target)
	{
		return pickingJobService.setTUPickingTarget(pickingJob, lineId, target);
	}

	/**
	 * Processes the GRAI-scan TU-target assignment.
	 * Resolves the TU type/capacity from the scanned GRAI, builds a new-TU target carrying the
	 * GRAI, and stores it on the line (or at job/header level when {@code lineId == null}).
	 * No physical HU is created here.
	 *
	 * @param lineId the picking-job line; {@code null} → header-level (no-line) scan: ONLY the per-product
	 *               capacity check is skipped (no single line product at header level; capacity resolves
	 *               per-line at pick time). The TU-allowed-on-LU check STILL runs against the job-level LU.
	 *               The TU target is stored at job level.
	 */
	public PickingJob setTUPickingTargetFromGRAI(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId,
			@NonNull final ScannedCode scannedGrai)
	{
		return pickingJobService.createTUFromGRAI(pickingJob, lineId, scannedGrai);
	}

	public boolean isGraiScanEnabled(@NonNull final PickingJob pickingJob)
	{
		return pickingJobService.isGraiScanEnabled(pickingJob.getCustomerId());
	}

	@NonNull
	public List<GRAI> getExistingLuGrais(@NonNull final PickingJob pickingJob, @Nullable final PickingJobLineId lineId)
	{
		return pickingJobService.getExistingLuGrais(pickingJob, lineId);
	}

	public PickingJob closeLUAndTUPickingTargets(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId)
	{
		return pickingJobService.closeLUAndTUPickingTargets(pickingJob, lineId);
	}

	public PickingJob closeTUPickingTarget(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId)
	{
		return pickingJobService.closeTUPickingTarget(pickingJob, lineId);
	}

	@NonNull
	public MobileUIPickingUserProfile getProfile()
	{
		return configService.getProfile();
	}

	@NonNull
	public PickingJobOptions getPickingJobOptions(@Nullable final BPartnerId customerId) {return configService.getPickingJobOptions(customerId);}

	public boolean isAnyLabelRequiredLine(@NonNull final Collection<PickingJobLine> lines) {return configService.isAnyLabelRequiredLine(lines);}

	@NonNull
	public List<HuId> getClosedLUs(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobLineId lineId)
	{
		final Set<HuId> pickedHuIds = pickingJob.getPickedHuIds(lineId);
		if (pickedHuIds.isEmpty())
		{
			return ImmutableList.of();
		}

		final HuId currentlyOpenedLUId = pickingJob.getLuPickingTarget(lineId)
				.map(LUPickingTarget::getLuId)
				.orElse(null);

		return handlingUnitsBL.getTopLevelHUs(IHandlingUnitsBL.TopLevelHusQuery.builder()
						.hus(handlingUnitsBL.getByIds(pickedHuIds))
						.build())
				.stream()
				.filter(handlingUnitsBL::isLoadingUnit)
				.map(I_M_HU::getM_HU_ID)
				.map(HuId::ofRepoId)
				.filter(huId -> !HuId.equals(huId, currentlyOpenedLUId))
				.collect(ImmutableList.toImmutableList());
	}

	public PickingSlotSuggestions getPickingSlotsSuggestions(@NonNull final PickingJob pickingJob)
	{
		return pickingJobService.getPickingSlotsSuggestions(pickingJob);
	}

	public PickingJob pickAll(@NonNull final PickingJobId pickingJobId, final @NonNull UserId callerId)
	{
		return pickingJobService.pickAll(pickingJobId, callerId);
	}

	public PickingJobQtyAvailable getQtyAvailable(@NonNull final PickingJobId pickingJobId, final @NonNull UserId callerId)
	{
		return pickingJobService.getQtyAvailable(pickingJobId, callerId);
	}

	public GetNextEligibleLineToPackResponse getNextEligibleLineToPack(final @NonNull GetNextEligibleLineToPackRequest request)
	{
		return pickingJobService.getNextEligibleLineToPack(request);
	}

	public HUInfo resolvePickFromHU(
			@NonNull final PickingJobId pickingJobId,
			@NonNull final PickingJobLineId lineId,
			@NonNull final ScannedCode scannedCode,
			@NonNull final UserId callerId)
	{
		return pickingJobService.resolvePickFromHU(pickingJobId, lineId, scannedCode, callerId);
	}

	@NonNull
	public Optional<Quantity> getHUQtyInLineUOMIfPickLimitedToHUQty(
			@NonNull final PickingJobId pickingJobId,
			@NonNull final PickingJobLineId lineId,
			@NonNull final HuId huId,
			@NonNull final UserId callerId)
	{
		return pickingJobService.getHUQtyInLineUOMIfPickLimitedToHUQty(pickingJobId, lineId, huId, callerId);
	}

	@NonNull
	public JsonUnpickResolveResponse resolveUnpick(
			@NonNull final PickingJobId pickingJobId,
			@NonNull final ScannedCode scannedCode,
			@NonNull final UserId callerId,
			@NonNull final String adLanguage)
	{
		final PickingJobUnpickResolveResult result = pickingJobService.resolveUnpick(pickingJobId, scannedCode, callerId);

		final Quantity packedQty = result.getPackedQty();
		return JsonUnpickResolveResponse.builder()
				.productId(String.valueOf(result.getProductId().getRepoId()))
				.productName(result.getProductName().translate(adLanguage))
				.packedQty(packedQty != null ? packedQty.toBigDecimal() : null)
				.packedQtyUom(packedQty != null ? packedQty.getUOMSymbol() : null)
				.unpickable(result.isUnpickable())
				.build();
	}
}
