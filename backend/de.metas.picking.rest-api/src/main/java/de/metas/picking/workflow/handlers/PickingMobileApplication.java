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

package de.metas.picking.workflow.handlers;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.document.engine.IDocument;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.grai.GRAISet;
import de.metas.handlingunits.picking.QtyRejectedReasonCode;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfile;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfileService;
import de.metas.handlingunits.picking.config.mobileui.PickingJobAggregationType;
import de.metas.handlingunits.picking.config.mobileui.PickingJobOptions;
import de.metas.handlingunits.picking.job.model.HUInfo;
import de.metas.handlingunits.picking.job.model.LUPickingTarget;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.PickingJobId;
import de.metas.handlingunits.picking.job.model.PickingJobLineId;
import de.metas.handlingunits.picking.job.model.PickingJobQtyAvailable;
import de.metas.handlingunits.picking.job.model.PickingJobStepEvent;
import de.metas.handlingunits.picking.job.model.PickingJobStepEventType;
import de.metas.handlingunits.picking.job.model.PickingJobStepId;
import de.metas.handlingunits.picking.job.model.PickingJobStepPickFromKey;
import de.metas.handlingunits.picking.job.model.TUPickingTarget;
import de.metas.handlingunits.picking.job.service.commands.get_next_eligible_line.GetNextEligibleLineToPackRequest;
import de.metas.handlingunits.picking.job.service.commands.get_next_eligible_line.GetNextEligibleLineToPackResponse;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.serialno.SerialNoSet;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.TranslatableStrings;
import de.metas.mobile.application.MobileApplicationId;
import de.metas.mobile.application.MobileApplicationInfo;
import de.metas.picking.rest_api.json.JsonGetNextEligibleLineRequest;
import de.metas.picking.rest_api.json.JsonGetNextEligibleLineResponse;
import de.metas.picking.rest_api.json.JsonLUPickingTarget;
import de.metas.picking.rest_api.json.JsonPickingEventsList;
import de.metas.picking.rest_api.json.JsonPickingJobAvailableTargets;
import de.metas.picking.rest_api.json.JsonPickingLineCloseRequest;
import de.metas.picking.rest_api.json.JsonPickingLineOpenRequest;
import de.metas.picking.rest_api.json.JsonPickingStepEvent;
import de.metas.picking.rest_api.json.JsonTUPickingTarget;
import de.metas.picking.workflow.DisplayValueProvider;
import de.metas.picking.workflow.DisplayValueProviderService;
import de.metas.picking.workflow.PackedHUCarrierAdviseService;
import de.metas.picking.workflow.PickingJobRestService;
import de.metas.picking.workflow.PickingWFProcessStartParams;
import de.metas.picking.workflow.handlers.activity_handlers.ActualPickingWFActivityHandler;
import de.metas.picking.workflow.handlers.activity_handlers.CompletePickingWFActivityHandler;
import de.metas.picking.workflow.handlers.activity_handlers.SetPickFromHUWFActivityHandler;
import de.metas.picking.workflow.handlers.activity_handlers.SetPickingSlotWFActivityHandler;
import de.metas.picking.workflow.lauchers.PickingWorkflowLaunchersProvider;
import de.metas.rest_workflows.facets.WorkflowLaunchersFacetGroupList;
import de.metas.rest_workflows.facets.WorkflowLaunchersFacetQuery;
import de.metas.picking.rest_api.json.JsonUnpickResolveRequest;
import de.metas.picking.rest_api.json.JsonUnpickResolveResponse;
import de.metas.product.ProductId;
import de.metas.scannable_code.ScannedCode;
import de.metas.uom.X12DE355;
import de.metas.user.UserId;
import de.metas.util.StringUtils;
import de.metas.workflow.rest_api.model.WFActivity;
import de.metas.workflow.rest_api.model.WFActivityAlwaysAvailableToUser;
import de.metas.workflow.rest_api.model.WFActivityId;
import de.metas.workflow.rest_api.model.WFProcess;
import de.metas.workflow.rest_api.model.WFProcessHeaderProperties;
import de.metas.workflow.rest_api.model.WFProcessHeaderProperty;
import de.metas.workflow.rest_api.model.WFProcessId;
import de.metas.workflow.rest_api.model.WorkflowLaunchersList;
import de.metas.workflow.rest_api.model.WorkflowLaunchersQuery;
import de.metas.workflow.rest_api.service.WorkflowBasedMobileApplication;
import de.metas.workflow.rest_api.service.WorkflowStartRequest;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.jetbrains.annotations.NotNull;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;

import static de.metas.picking.workflow.handlers.activity_handlers.PickingWFActivityHelper.getPickingJob;

@Component
@RequiredArgsConstructor
public class PickingMobileApplication implements WorkflowBasedMobileApplication
{
	@VisibleForTesting
	public static final MobileApplicationId APPLICATION_ID = MobileApplicationId.ofString("picking");

	public static final WFActivityId ACTIVITY_ID_ScanPickFromHU = WFActivityId.ofString("scanPickFromHU");
	public static final WFActivityId ACTIVITY_ID_ScanPickingSlot = WFActivityId.ofString("scanPickingSlot"); // keep in sync with JavaScript code
	public static final WFActivityId ACTIVITY_ID_PickLines = WFActivityId.ofString("pickLines");
	public static final WFActivityId ACTIVITY_ID_Complete = WFActivityId.ofString("complete");

	private static final AdMessageKey MSG_Caption_ScanPickFromHU = AdMessageKey.of("mobileui.picking.activity.scanPickFromHU");
	private static final AdMessageKey MSG_Caption_ScanPickingSlot = AdMessageKey.of("mobileui.picking.activity.scanPickingSlot");
	private static final AdMessageKey MSG_Caption_PickLines = AdMessageKey.of("mobileui.picking.activity.pickLines");

	@NonNull private final MobileUIPickingUserProfileService profileService;
	@NonNull private final PickingJobRestService pickingJobRestService;
	@NonNull private final PickingWorkflowLaunchersProvider wfLaunchersProvider;
	@NonNull private final DisplayValueProviderService displayValueProviderService;
	@NonNull private final PackedHUCarrierAdviseService packedHUCarrierAdviseService;
	@NonNull private final HUQRCodesService huQRCodesService;

	@Override
	public MobileApplicationId getApplicationId() {return APPLICATION_ID;}

	@Override
	public @NonNull MobileApplicationInfo customizeApplicationInfo(@NonNull final MobileApplicationInfo applicationInfo, @NonNull final UserId loggedUserId)
	{
		final MobileUIPickingUserProfile profile = profileService.getProfile();

		return applicationInfo.toBuilder()
				.requiresWorkplace(profile.isActiveWorkplaceRequired())
				.showFilterByDocumentNo(true)
				.showFilters(true)
				.showFilterByQRCode(profile.isFilterByBarcode())
				.showFilterByQtyAvailableAtPickFromLocator(true)
				.applicationParameter("allowQuickPackAll", profile.isAllowQuickPackAll())
				.applicationParameter("massPrinting", profile.isMassPrinting())
				.applicationParameter("isShowQtyAvailableForLines", profile.isShowQtyAvailableForLines())
				.build();
	}

	@Override
	public WorkflowLaunchersList provideLaunchers(@NonNull final WorkflowLaunchersQuery query)
	{
		return wfLaunchersProvider.provideLaunchers(query);
	}

	@Override
	public WorkflowLaunchersFacetGroupList getFacets(@NonNull final WorkflowLaunchersFacetQuery query)
	{
		return wfLaunchersProvider.getFacets(query);
	}

	@NonNull
	private static PickingJobId toPickingJobId(final @NonNull WFProcessId wfProcessId)
	{
		return wfProcessId.getRepoId(PickingJobId::ofRepoId);
	}

	@Override
	public WFProcess getWFProcessById(@NonNull final WFProcessId wfProcessId)
	{
		final PickingJobId pickingJobId = toPickingJobId(wfProcessId);
		final PickingJob pickingJob = pickingJobRestService.getPickingJobById(pickingJobId);
		return toWFProcess(pickingJob);
	}

	@Override
	public WFProcess changeWFProcessById(
			@NonNull final WFProcessId wfProcessId,
			@NonNull final UnaryOperator<WFProcess> remappingFunction)
	{
		final WFProcess wfProcess = getWFProcessById(wfProcessId);
		return remappingFunction.apply(wfProcess);
	}

	private WFProcess changeWFProcessById(
			@NonNull final WFProcessId wfProcessId,
			@NonNull final BiFunction<WFProcess, PickingJob, PickingJob> remappingFunction)
	{
		final WFProcess wfProcess = getWFProcessById(wfProcessId);
		return mapPickingJob(wfProcess, pickingJob -> remappingFunction.apply(wfProcess, pickingJob));
	}

	@Override
	public WFProcessHeaderProperties getHeaderProperties(@NonNull final WFProcess wfProcess)
	{
		final PickingJob pickingJob = getPickingJob(wfProcess);

		final MobileUIPickingUserProfile profile = profileService.getProfile();
		final DisplayValueProvider displayValueProvider = displayValueProviderService.newDisplayValueProvider(profile);

		final ImmutableList<WFProcessHeaderProperty> entries = profile.getDetailFieldsInOrder()
				.stream()
				.map(field -> WFProcessHeaderProperty.builder()
						.caption(field.getCaption())
						.value(displayValueProvider.getDisplayValue(field, pickingJob))
						.build())
				.filter(WFProcessHeaderProperty::isValueNotBlank)
				.collect(ImmutableList.toImmutableList());

		return WFProcessHeaderProperties.builder()
				.entries(entries)
				.build();
	}

	@Override
	public WFProcess startWorkflow(@NonNull final WorkflowStartRequest request)
	{
		final UserId invokerId = request.getInvokerId();
		final PickingWFProcessStartParams params = PickingWFProcessStartParams.ofParams(request.getWfParameters());
		final PickingJob pickingJob = pickingJobRestService.createPickingJob(params, invokerId);

		wfLaunchersProvider.invalidateCacheByUserId(invokerId);

		return toWFProcess(pickingJob);
	}

	@Override
	public WFProcess continueWorkflow(@NonNull final WFProcessId wfProcessId, @NonNull final UserId callerId)
	{
		final PickingJobId pickingJobId = toPickingJobId(wfProcessId);
		final PickingJob pickingJob = pickingJobRestService.assignPickingJob(pickingJobId, callerId);
		return toWFProcess(pickingJob);
	}

	public WFProcess complete(@NonNull final WFProcessId wfProcessId, @NonNull final UserId callerId)
	{
		final PickingJob pickingJob = pickingJobRestService.complete(toPickingJobId(wfProcessId), callerId);
		return toWFProcess(pickingJob);
	}

	@Override
	public void abort(@NonNull final WFProcessId wfProcessId, @NonNull final UserId callerId)
	{
		final PickingJobId pickingJobId = toPickingJobId(wfProcessId);
		final PickingJob pickingJob = pickingJobRestService.getPickingJobById(pickingJobId);
		final WFProcess wfProcess = toWFProcess(pickingJob);
		abort(wfProcess, callerId);
	}

	private void abort(@NonNull final WFProcess wfProcess, final @NonNull UserId callerId)
	{
		wfProcess.assertHasAccess(callerId);
		pickingJobRestService.abort(getPickingJob(wfProcess));
		wfLaunchersProvider.invalidateCacheByUserId(callerId);
	}

	@Override
	public void abortAll(final UserId callerId)
	{
		pickingJobRestService.abortAllByUserId(callerId);
		wfLaunchersProvider.invalidateCacheByUserId(callerId);
	}

	public static WFProcess mapPickingJob(@NonNull final WFProcess wfProcess, @NonNull final UnaryOperator<PickingJob> mapper)
	{
		final PickingJob pickingJob = getPickingJob(wfProcess);
		final PickingJob pickingJobChanged = mapper.apply(pickingJob);
		return !Objects.equals(pickingJob, pickingJobChanged)
				? toWFProcess(pickingJobChanged)
				: wfProcess;
	}

	private static WFProcess toWFProcess(@NonNull final PickingJob pickingJob)
	{
		final UserId responsibleId = pickingJob.getLockedBy();

		return WFProcess.builder()
				.id(WFProcessId.ofIdPart(APPLICATION_ID, pickingJob.getId()))
				.responsibleId(responsibleId)
				.document(pickingJob)
				.isAllowAbort(pickingJob.isAllowAbort())
				.activities(toWFActivities(pickingJob))
				.build();
	}

	private static ImmutableList<WFActivity> toWFActivities(@NonNull final PickingJob pickingJob)
	{
		final PickingJobAggregationType aggregationType = pickingJob.getAggregationType();
		switch (aggregationType)
		{
			case SALES_ORDER:
				return toWFActivities_SalesOrderBasedAggregation(pickingJob);
			case PRODUCT:
				return toWFActivities_ProductBasedAggregation(pickingJob);

			case DELIVERY_LOCATION:
				return toWFActivities_DeliveryLocationBasedAggregation(pickingJob);
			default:
				throw new AdempiereException("Unknown aggregation type: " + aggregationType);
		}
	}

	private static ImmutableList<WFActivity> toWFActivitiesList(@Nullable WFActivity... wfActivities)
	{
		if (wfActivities == null || wfActivities.length == 0)
		{
			return ImmutableList.of();
		}

		return Arrays.stream(wfActivities).filter(Objects::nonNull).collect(ImmutableList.toImmutableList());
	}

	private static ImmutableList<WFActivity> toWFActivities_SalesOrderBasedAggregation(@NonNull final PickingJob pickingJob)
	{
		return toWFActivitiesList(
				toWActivity_ScanPickingSlot(pickingJob),
				toWFActivity_PickLines(pickingJob),
				toWFActivity_Complete(pickingJob)
		);
	}

	private static ImmutableList<WFActivity> toWFActivities_DeliveryLocationBasedAggregation(@NonNull final PickingJob pickingJob)
	{
		return toWFActivitiesList(
				toWActivity_ScanPickingSlot(pickingJob),
				toWFActivity_PickLines(pickingJob),
				toWFActivity_Complete(pickingJob)
		);
	}

	private static ImmutableList<WFActivity> toWFActivities_ProductBasedAggregation(@NonNull final PickingJob pickingJob)
	{
		return toWFActivitiesList(
				toWActivity_PickFromHU(pickingJob),
				toWActivity_ScanPickingSlot(pickingJob),
				toWFActivity_PickLines(pickingJob),
				toWFActivity_Complete(pickingJob)
		);
	}

	private static WFActivity toWActivity_PickFromHU(final @NotNull PickingJob pickingJob)
	{
		return WFActivity.builder()
				.id(ACTIVITY_ID_ScanPickFromHU)
				.caption(TranslatableStrings.adMessage(MSG_Caption_ScanPickFromHU))
				.wfActivityType(SetPickFromHUWFActivityHandler.HANDLED_ACTIVITY_TYPE)
				.status(SetPickFromHUWFActivityHandler.computeActivityState(pickingJob))
				.alwaysAvailableToUser(WFActivityAlwaysAvailableToUser.YES)
				.build();
	}

	@Nullable
	private static WFActivity toWActivity_ScanPickingSlot(final @NotNull PickingJob pickingJob)
	{
		if (!pickingJob.isPickingSlotRequired())
		{
			return null;
		}

		return WFActivity.builder()
				.id(ACTIVITY_ID_ScanPickingSlot)
				.caption(TranslatableStrings.adMessage(MSG_Caption_ScanPickingSlot))
				.wfActivityType(SetPickingSlotWFActivityHandler.HANDLED_ACTIVITY_TYPE)
				.status(SetPickingSlotWFActivityHandler.computeActivityState(pickingJob))
				.alwaysAvailableToUser(WFActivityAlwaysAvailableToUser.YES)
				.build();
	}

	private static WFActivity toWFActivity_PickLines(final @NotNull PickingJob pickingJob)
	{
		return WFActivity.builder()
				.id(ACTIVITY_ID_PickLines)
				.caption(TranslatableStrings.adMessage(MSG_Caption_PickLines))
				.wfActivityType(ActualPickingWFActivityHandler.HANDLED_ACTIVITY_TYPE)
				.status(ActualPickingWFActivityHandler.computeActivityState(pickingJob))
				.alwaysAvailableToUser(pickingJob.isAnonymousPickHUsOnTheFly() ? WFActivityAlwaysAvailableToUser.YES : WFActivityAlwaysAvailableToUser.DEFAULT)
				.build();
	}

	private static WFActivity toWFActivity_Complete(final @NotNull PickingJob pickingJob)
	{
		return WFActivity.builder()
				.id(ACTIVITY_ID_Complete)
				.caption(TranslatableStrings.adRefList(IDocument.ACTION_AD_Reference_ID, IDocument.ACTION_Complete))
				.wfActivityType(CompletePickingWFActivityHandler.HANDLED_ACTIVITY_TYPE)
				.status(CompletePickingWFActivityHandler.computeActivityState(pickingJob))
				.build();
	}

	public WFProcess processStepEvent(
			@NonNull final JsonPickingStepEvent event,
			@NonNull final UserId callerId)
	{
		return processStepEvents(WFProcessId.ofString(event.getWfProcessId()), callerId, ImmutableSet.of(event));
	}

	public void processStepEvents(
			@NonNull final JsonPickingEventsList eventsList,
			@NonNull final UserId callerId)
	{
		final ImmutableListMultimap<WFProcessId, JsonPickingStepEvent> eventsByWFProcessId = eventsList
				.getEvents()
				.stream()
				.collect(ImmutableListMultimap.toImmutableListMultimap(
						event -> WFProcessId.ofString(event.getWfProcessId()),
						event -> event));

		eventsByWFProcessId
				.asMap()
				.forEach((wfProcessId, events) -> processStepEvents(wfProcessId, callerId, events));
	}

	public static PickingJobStepEventType fromJson(final JsonPickingStepEvent.EventType json)
	{
		switch (json)
		{
			case PICK:
				return PickingJobStepEventType.PICK;
			case UNPICK:
				return PickingJobStepEventType.UNPICK;
			default:
				throw new AdempiereException("Unknown event type: " + json);
		}
	}

	private WFProcess processStepEvents(
			@NonNull final WFProcessId wfProcessId,
			@NonNull final UserId callerId,
			@NonNull final Collection<JsonPickingStepEvent> jsonEvents)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					assertPickingActivityType(jsonEvents, wfProcess);
					return processStepEvents(pickingJob, jsonEvents);
				});
	}

	private PickingJob processStepEvents(@NonNull final PickingJob pickingJob, @NonNull final Collection<JsonPickingStepEvent> jsonEvents)
	{
		final PickingJobOptions pickingJobOptions = profileService.getPickingJobOptions(pickingJob.getCustomerId());

		final ImmutableList<PickingJobStepEvent> events = jsonEvents.stream()
				.map(json -> fromJson(json, pickingJob, pickingJobOptions))
				.collect(ImmutableList.toImmutableList());

		return pickingJobRestService.processStepEvents(pickingJob, events);
	}

	/**
	 * Resolves the unpick target: the HU id of a destroyed HU resolves to that HU's last QR code, also when its assignment is inactive;
	 * any other code resolves as an HU QR code.
	 */
	private HUQRCode toUnpickToTargetQRCode(@NonNull final ScannedCode scannedCode)
	{
		return huQRCodesService.getQRCodeOfDestroyedHUByValue(scannedCode)
				.orElseGet(() -> huQRCodesService.getQRCodeByScannedCode(scannedCode));
	}

	private PickingJobStepEvent fromJson(
			@NonNull final JsonPickingStepEvent json,
			@NonNull final PickingJob pickingJob,
			@NonNull final PickingJobOptions pickingJobOptions)
	{
		final ScannedCode qrCode = ScannedCode.ofString(json.getHuQRCode());
		final PickingJobLineId pickingLineId = PickingJobLineId.ofString(json.getPickingLineId());
		final PickingJobStepId pickingStepId = PickingJobStepId.ofNullableString(json.getPickingStepId());

		return PickingJobStepEvent.builder()
				.timestamp(SystemTime.asInstant())
				.pickingLineId(pickingLineId)
				.pickingStepId(pickingStepId)
				.pickFromKey(getPickingJobStepPickFromKey(pickingJob, pickingStepId, qrCode))
				.eventType(fromJson(json.getType()))
				.qrCode(qrCode)
				.qtyPicked(json.getQtyPicked())
				.isPickWholeTU(json.isPickWholeTU())
				.checkIfAlreadyPacked(isCheckIfAlreadyPacked(json, pickingJobOptions))
				.qtyRejected(json.getQtyRejected())
				.qtyRejectedReasonCode(QtyRejectedReasonCode.ofNullableCode(json.getQtyRejectedReasonCode()).orElse(null))
				.catchWeight(json.getCatchWeight())
				.isSetBestBeforeDate(json.isSetBestBeforeDate())
				.bestBeforeDate(json.getBestBeforeDate())
				.isSetLotNo(json.isSetLotNo())
				.lotNo(json.getLotNo())
				.isSetSerialNos(json.isSetSerialNos())
				.serialNos(json.getSerialNos() != null ? SerialNoSet.parseStrings(json.getSerialNos()) : null)
				.isCloseTarget(json.isCloseTarget())
				.isSetGrais(json.isSetGrais())
				// Parse the raw scanned strings (canonical or GS1 AI 8003) into a GRAISet once, here at the
				// REST→domain boundary, so the picking command works with a typed GRAISet instead of re-parsing.
				.graiCodes(json.getGraiCodes() != null ? GRAISet.parseStrings(json.getGraiCodes()) : null)
				.isShelfLifeConfirmed(json.isShelfLifeConfirmed())
				//
				// Any supported HU label may identify the unpack target - a metasfresh global QR code, a
				// configured scannable code format, or the plain M_HU.Value / ExternalBarcode printed on the
				// unit. Resolving through the shared bridge keeps this in step with the pick-from side, which
				// has always accepted all of them. A skipped target scan stays legal (unpick to the floor),
				// so the blank-tolerant Optional chain is preserved.
				.unpickToTargetQRCode(StringUtils.trimBlankToOptional(json.getUnpickToTargetQRCode())
						.map(ScannedCode::ofString)
						.map(this::toUnpickToTargetQRCode)
						.orElse(null))
				.unpickProductId(ProductId.ofNullableString(json.getUnpickProductId()))
				.qtyToUnpick(json.getUnpickQty())
				.build();
	}

	@Nullable
	private static PickingJobStepPickFromKey getPickingJobStepPickFromKey(
			@NonNull final PickingJob pickingJob,
			@Nullable final PickingJobStepId pickingStepId,
			@NonNull final ScannedCode qrCode)
	{
		if (pickingStepId == null) {return null;}

		final HUQRCode huQRCode = HUQRCode.parse(qrCode).orElse(null);
		if (huQRCode == null) {return null;}

		return pickingJob.getStepById(pickingStepId).getPickFromByHUQRCode(huQRCode).getPickFromKey();
	}

	private static boolean isCheckIfAlreadyPacked(
			@NonNull final JsonPickingStepEvent json,
			@NonNull final PickingJobOptions pickingJobOptions)
	{
		if (pickingJobOptions.isAlwaysSplitHUsEnabled())
		{
			return false;
		}
		return json.getCheckIfAlreadyPacked() == null || json.getCheckIfAlreadyPacked();
	}

	private static void assertPickingActivityType(
			final @NonNull Collection<JsonPickingStepEvent> events,
			final @NonNull WFProcess wfProcess)
	{
		events.stream()
				.map(event -> WFActivityId.ofString(event.getWfActivityId()))
				.distinct()
				.map(wfProcess::getActivityById)
				.map(WFActivity::getWfActivityType)
				.forEach(ActualPickingWFActivityHandler.HANDLED_ACTIVITY_TYPE::assertActual);
	}

	@Override
	public void logout(final @NonNull UserId userId)
	{
		pickingJobRestService.unassignAllByUserId(userId);
		wfLaunchersProvider.invalidateCacheByUserId(userId);
	}

	public WFProcess closeLine(@NonNull final JsonPickingLineCloseRequest request, @NonNull final UserId callerId)
	{
		return changeWFProcessById(
				request.getWfProcessId(),
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.closeLine(pickingJob, request.getPickingLineId());
				});
	}

	public WFProcess openLine(@NonNull final JsonPickingLineOpenRequest request, @NonNull final UserId callerId)
	{
		return changeWFProcessById(
				request.getWfProcessId(),
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.openLine(pickingJob, request.getPickingLineId());
				});

	}

	public JsonPickingJobAvailableTargets getAvailableTargets(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final UserId callerId)
	{
		final WFProcess wfProcess = getWFProcessById(wfProcessId);
		wfProcess.assertHasAccess(callerId);

		final PickingJob pickingJob = getPickingJob(wfProcess);

		return JsonPickingJobAvailableTargets.builder()
				.targets(pickingJobRestService.getLUAvailableTargets(pickingJob, lineId)
						.stream()
						.map(JsonLUPickingTarget::of)
						.collect(ImmutableList.toImmutableList()))
				.tuTargets(pickingJobRestService.getTUAvailableTargets(pickingJob, lineId)
						.stream()
						.map(JsonTUPickingTarget::of)
						.collect(ImmutableList.toImmutableList()))
				.graiScanEnabled(pickingJobRestService.isGraiScanEnabled(pickingJob))
				.existingLuGrais(pickingJobRestService.getExistingLuGrais(pickingJob, lineId))
				.build();
	}

	public WFProcess setLUPickingTarget(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@Nullable final LUPickingTarget target,
			@NonNull final UserId callerId)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.setLUPickingTarget(pickingJob, lineId, target);
				});

	}

	public WFProcess setTUPickingTarget(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@Nullable final TUPickingTarget target,
			@NonNull final UserId callerId)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.setTUPickingTarget(pickingJob, lineId, target);
				});

	}

	public WFProcess setTUPickingTargetFromGRAI(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final ScannedCode scannedGrai,
			@NonNull final UserId callerId)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.setTUPickingTargetFromGRAI(pickingJob, lineId, scannedGrai);
				});
	}

	public WFProcess closeLUPickingTarget(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final UserId callerId)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.closeLUAndTUPickingTargets(pickingJob, lineId);
				});

	}

	public WFProcess advisePackedHU(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final UserId callerId)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return packedHUCarrierAdviseService.advise(pickingJob, lineId);
				});
	}

	public WFProcess closeTUPickingTarget(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final UserId callerId)
	{
		return changeWFProcessById(
				wfProcessId,
				(wfProcess, pickingJob) -> {
					wfProcess.assertHasAccess(callerId);
					return pickingJobRestService.closeTUPickingTarget(pickingJob, lineId);
				});

	}

	public boolean hasClosedLUs(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final UserId callerId)
	{
		return !getClosedLUs(wfProcessId, lineId, callerId).isEmpty();
	}

	@NonNull
	public List<HuId> getClosedLUs(
			@NonNull final WFProcessId wfProcessId,
			@Nullable final PickingJobLineId lineId,
			@NonNull final UserId callerId)
	{
		final WFProcess wfProcess = getWFProcessById(wfProcessId);
		wfProcess.assertHasAccess(callerId);
		final PickingJob pickingJob = getPickingJob(wfProcess);
		return pickingJobRestService.getClosedLUs(pickingJob, lineId);
	}

	public WFProcess pickAll(@NonNull final WFProcessId wfProcessId, @NonNull final UserId callerId)
	{
		final PickingJobId pickingJobId = toPickingJobId(wfProcessId);
		final PickingJob pickingJob = pickingJobRestService.pickAll(pickingJobId, callerId);
		return toWFProcess(pickingJob);
	}

	public PickingJobQtyAvailable getQtyAvailable(final WFProcessId wfProcessId, final @NotNull UserId callerId)
	{
		final PickingJobId pickingJobId = toPickingJobId(wfProcessId);
		return pickingJobRestService.getQtyAvailable(pickingJobId, callerId);
	}

	public JsonGetNextEligibleLineResponse getNextEligibleLineToPack(final @NonNull JsonGetNextEligibleLineRequest request, final @NotNull UserId callerId)
	{
		final GetNextEligibleLineToPackResponse response = pickingJobRestService.getNextEligibleLineToPack(
				GetNextEligibleLineToPackRequest.builder()
						.callerId(callerId)
						.pickingJobId(toPickingJobId(request.getWfProcessId()))
						.excludeLineId(request.getExcludeLineId())
						.huScannedCode(request.getHuScannedCode())
						.build()
		);

		return JsonGetNextEligibleLineResponse.builder()
				.lineId(response.getLineId())
				.logs(response.getLogs())
				.build();
	}

	@NonNull
	public JsonUnpickResolveResponse resolveUnpick(
			@NonNull final JsonUnpickResolveRequest request,
			@NonNull final UserId callerId,
			@NonNull final String adLanguage)
	{
		final PickingJobId pickingJobId = toPickingJobId(WFProcessId.ofString(request.getWfProcessId()));
		return pickingJobRestService.resolveUnpick(pickingJobId, ScannedCode.ofString(request.getScannedCode()), callerId, adLanguage);
	}

	public HUInfo resolvePickFromHU(
			@NonNull final WFProcessId wfProcessId,
			@NonNull final PickingJobLineId lineId,
			@NonNull final ScannedCode scannedCode,
			@NonNull final UserId callerId)
	{
		return pickingJobRestService.resolvePickFromHU(toPickingJobId(wfProcessId), lineId, scannedCode, callerId);
	}

	@NonNull
	public BigDecimal convertToLineUOM(
			@NonNull final WFProcessId wfProcessId,
			@NonNull final PickingJobLineId lineId,
			@NonNull final BigDecimal qty,
			@NonNull final X12DE355 qtyUomCode)
	{
		return pickingJobRestService.convertToLineUOM(toPickingJobId(wfProcessId), lineId, qty, qtyUomCode);
	}
}
