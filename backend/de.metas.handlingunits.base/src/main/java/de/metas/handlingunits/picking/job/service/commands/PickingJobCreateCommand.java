package de.metas.handlingunits.picking.job.service.commands;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ImmutableSet;
import com.google.common.collect.Multimaps;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.picking.PickingCandidateService;
import de.metas.handlingunits.picking.config.mobileui.MobileUIPickingUserProfileService;
import de.metas.handlingunits.picking.config.mobileui.PickToStructure;
import de.metas.handlingunits.picking.job.model.PickingJob;
import de.metas.handlingunits.picking.job.model.ScheduledPackageable;
import de.metas.handlingunits.picking.job.model.ScheduledPackageableList;
import de.metas.handlingunits.picking.job.repository.PickingJobCreateRepoRequest;
import de.metas.handlingunits.picking.job.repository.PickingJobLoaderSupportingServices;
import de.metas.handlingunits.picking.job.repository.PickingJobRepository;
import de.metas.handlingunits.picking.job.service.PickingJobLockService;
import de.metas.handlingunits.picking.job.service.PickingJobSlotService;
import de.metas.handlingunits.picking.job.service.external.hu.PickingJobHUService;
import de.metas.handlingunits.picking.job.service.external.shipmentschedule.PickingJobShipmentScheduleService;
import de.metas.handlingunits.picking.job.service.external.warehouse.PickingJobWarehouseService;
import de.metas.handlingunits.picking.job_schedule.service.PickingJobScheduleService;
import de.metas.handlingunits.picking.plan.generator.CreatePickingPlanRequest;
import de.metas.handlingunits.picking.plan.generator.pickFromHUs.PickFromHU;
import de.metas.handlingunits.picking.plan.model.PickingPlan;
import de.metas.handlingunits.picking.plan.model.PickingPlanLine;
import de.metas.handlingunits.picking.plan.model.PickingPlanLineType;
import de.metas.handlingunits.reservation.HUReservationDocRef;
import de.metas.i18n.AdMessageKey;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.CarrierAdviseStatus;
import de.metas.inoutcandidate.CarrierGoodsTypeId;
import de.metas.inoutcandidate.CarrierServiceId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.order.OrderId;
import de.metas.organization.InstantAndOrgId;
import de.metas.organization.OrgId;
import de.metas.picking.api.Packageable;
import de.metas.picking.api.PackageableQuery;
import de.metas.picking.api.PickingJobScheduleId;
import de.metas.picking.api.PickingSlotId;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleId;
import de.metas.picking.api.ShipmentScheduleAndJobScheduleIdSet;
import de.metas.picking.job_schedule.model.PickingJobSchedule;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.shipping.CarrierProductId;
import de.metas.util.Services;
import de.metas.workplace.Workplace;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import static de.metas.common.util.time.SystemTime.asZonedDateTime;

@Builder
public class PickingJobCreateCommand
{
	private static final AdMessageKey MSG_NotAllItemsAreAvailableToBePicked = AdMessageKey.of("PickingJobCreateCommand.notAllItemsAreAvailableToBePicked");
	private static final AdMessageKey MORE_THAN_ONE_JOB_ERROR_MSG = AdMessageKey.of("PickingJobCreateCommand.MORE_THAN_ONE_JOB_ERROR_MSG");

	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);
	@NonNull MobileUIPickingUserProfileService configService;
	@NonNull private final PickingJobShipmentScheduleService shipmentScheduleService;
	@NonNull private final PickingJobRepository pickingJobRepository;
	@NonNull private final PickingJobLockService pickingJobLockService;
	@NonNull private final PickingCandidateService pickingCandidateService;
	private final PickingJobLoaderSupportingServices loadingSupportServices;
	@NonNull private final PickingJobSlotService pickingJobSlotService;
	@NonNull private final PickingJobWarehouseService warehouseService;
	@NonNull private final PickingJobScheduleService pickingJobScheduleService;
	@NonNull private final PickingJobHUService huService;

	@NonNull private final PickingJobCreateRequest request;

	public PickingJob execute()
	{
		return trxManager.callInThreadInheritedTrx(this::executeInTrx);
	}

	private PickingJob executeInTrx()
	{
		trxManager.assertThreadInheritedTrxExists();

		final ScheduledPackageableList items = getItemsToPick();

		final ShipmentScheduleAndJobScheduleIdSet scheduleIds = items.getScheduleIds();
		// the list the picker chose from may be older than the picking gates' state
		shipmentScheduleService.assertReleasedForPicking(scheduleIds.getShipmentScheduleIds());
		pickingJobLockService.lockSchedules(scheduleIds, request.getPickerId());
		try
		{
			final PickingJobHeaderKey headerKey = extractPickingJobHeaderKey(items);

			PickingJob pickingJob = pickingJobRepository.createNewAndGet(
					PickingJobCreateRepoRequest.builder()
							.aggregationType(request.getAggregationType())
							.orgId(headerKey.getOrgId())
							.salesOrderId(headerKey.getSalesOrderId())
							.preparationDate(headerKey.getPreparationDate())
							.deliveryDate(headerKey.getDeliveryDate())
							.deliveryBPLocationId(headerKey.getDeliveryBPLocationId())
							.deliveryRenderedAddress(headerKey.getDeliveryRenderedAddress())
							.pickerId(request.getPickerId())
							.isAllowPickingAnyHU(request.isAllowPickingAnyHU())
							.lines(createLinesRequests(items))
							.handoverLocationId(headerKey.getHandoverLocationId())
							.build(),
					loadingSupportServices);

			// Initialise the header carrier from the (all-unprocessed) lines at creation, so the carrier-advise
			// caption is shown as soon as the job is opened — before any parcel (LU/TU select/close) event.
			// All lines share one carrier → that carrier; divergent → null (shown per-line in the line view).
			pickingJob = pickingJob.withHeaderCarrierFromUnprocessedLines();
			pickingJob = withDefaultTUPickingTargetIfEnabled(pickingJob);
			pickingJobRepository.save(pickingJob);

			huService.reservePickFromHUs(pickingJob);

			return allocatePickingSlotIfPossible(pickingJob);
		}
		catch (final Exception createJobException)
		{
			try
			{
				pickingJobLockService.unlockSchedules(scheduleIds, request.getPickerId());
			}
			catch (final Exception unlockException)
			{
				createJobException.addSuppressed(unlockException);
			}

			throw AdempiereException.wrapIfNeeded(createJobException);
		}
	}

	/**
	 * If the picking profile asks for it, starts the job with the default-for-picking packing instructions as its current TU.
	 * Only for jobs with a job-level (not line-level) pick target, and only if the profile allows picking into TUs.
	 */
	@NonNull
	private PickingJob withDefaultTUPickingTargetIfEnabled(@NonNull final PickingJob pickingJob)
	{
		if (!configService.isAutoSetCurrentTU()
				|| pickingJob.isLineLevelPickTarget()
				|| !configService.getPickingJobOptions(pickingJob.getCustomerId()).isStrictlyAllowed(PickToStructure.TU))
		{
			return pickingJob;
		}

		return huService.getDefaultTUPickingTarget()
				.map(target -> pickingJob.withTuPickingTarget(null, target))
				.orElse(pickingJob);
	}

	@NonNull
	private PickingJob allocatePickingSlotIfPossible(@NonNull final PickingJob pickingJob)
	{
		final PickingSlotId pickingSlotId = warehouseService.getWorkplaceByUserId(request.getPickerId())
				.map(Workplace::getPickingSlotId)
				.orElse(null);

		if (pickingSlotId == null)
		{
			return pickingJob;
		}

		return PickingJobAllocatePickingSlotCommand.builder()
				.pickingJobRepository(pickingJobRepository)
				.pickingSlotService(pickingJobSlotService)
				//
				.pickingJob(pickingJob)
				.pickingSlotId(pickingSlotId)
				.failIfNotAllocated(false)
				//
				.build().execute();
	}

	private ScheduledPackageableList getItemsToPick()
	{
		final Set<PickingJobScheduleId> jobScheduleIds = request.getScheduleIds() != null ? request.getScheduleIds().getJobScheduleIds() : ImmutableSet.of();
		final ImmutableListMultimap<ShipmentScheduleId, PickingJobSchedule> jobSchedulesMap = Multimaps.index(
				pickingJobScheduleService.getByIds(jobScheduleIds),
				PickingJobSchedule::getShipmentScheduleId
		);

		final PackageableQuery query = toPackageableQuery(request);
		final ScheduledPackageableList items = shipmentScheduleService.stream(query)
				.flatMap(packageable -> toScheduledPackageables(packageable, jobSchedulesMap))
				.collect(ScheduledPackageableList.collect());
		if (items.isEmpty())
		{
			throw new AdempiereException(MSG_NotAllItemsAreAvailableToBePicked)
					.markAsUserValidationError()
					.setParameter("detail", "Absolutely nothing to pick")
					.setParameter("query", query);
		}

		return items;
	}

	private static Stream<ScheduledPackageable> toScheduledPackageables(
			@NonNull final Packageable packageable,
			final ImmutableListMultimap<ShipmentScheduleId, PickingJobSchedule> jobSchedulesMap)
	{
		final ImmutableList<PickingJobSchedule> jobSchedules = jobSchedulesMap.get(packageable.getShipmentScheduleId());
		if (jobSchedules.isEmpty())
		{
			return Stream.of(ScheduledPackageable.ofPackageable(packageable));
		}
		else
		{
			return jobSchedules.stream().map(jobSchedule -> ScheduledPackageable.of(packageable, jobSchedule));
		}
	}

	private static PackageableQuery toPackageableQuery(@NonNull final PickingJobCreateRequest request)
	{
		final ZonedDateTime zonedDateTime = asZonedDateTime();

		return PackageableQuery.builder()
				.onlyFromSalesOrder(true)
				.salesOrderId(request.getSalesOrderId())
				.deliveryBPLocationId(request.getDeliveryBPLocationId())
				.warehouseTypeId(request.getWarehouseTypeId())
				.onlyShipmentScheduleIds(request.getScheduleIds() != null ? request.getScheduleIds().getShipmentScheduleIds() : null)
				.maximumFixedPreparationDate(zonedDateTime)
				.maximumFixedPromisedDate(zonedDateTime)
				.build();
	}

	@Value
	@Builder
	private static class PickingJobHeaderKey
	{
		@NonNull OrgId orgId;
		@Nullable OrderId salesOrderId;
		@Nullable InstantAndOrgId preparationDate;
		@Nullable InstantAndOrgId deliveryDate;
		@Nullable BPartnerLocationId deliveryBPLocationId;
		@Nullable String deliveryRenderedAddress;
		@Nullable BPartnerLocationId handoverLocationId;
	}

	private PickingJobHeaderKey extractPickingJobHeaderKey(@NonNull final ScheduledPackageableList items)
	{
		return PickingJobHeaderKey.builder()
				.orgId(items.getSingleOrgId())
				.salesOrderId(items.getSingleSalesOrderId().orElse(null))
				.preparationDate(items.getSinglePreparationDate().orElse(null))
				.deliveryDate(items.getSingleDeliveryDate().orElse(null))
				.deliveryBPLocationId(items.getSingleCustomerLocationId().orElse(null))
				.deliveryRenderedAddress(items.getSingleCustomerAddress().orElse(null))
				.handoverLocationId(items.getSingleHandoverLocationId().orElse(null))
				.build();
	}

	private ImmutableList<PickingJobCreateRepoRequest.Line> createLinesRequests(final ScheduledPackageableList items)
	{
		loadingSupportServices.warmUpCachesFrom(items);

		return items.groupBy(PickingJobCreateCommand::extractPickingJobLineKey)
				.map(this::createLineRequest)
				.collect(ImmutableList.toImmutableList());
	}

	@Value
	@Builder
	private static class PickingJobLineKey
	{
		@NonNull ShipmentScheduleAndJobScheduleId scheduleId;
	}

	private static PickingJobLineKey extractPickingJobLineKey(@NonNull final ScheduledPackageable item)
	{
		return PickingJobLineKey.builder()
				.scheduleId(item.getId())
				.build();
	}

	private PickingJobCreateRepoRequest.Line createLineRequest(@NonNull final ScheduledPackageableList items)
	{
		if (request.isAllowPickingAnyHU())
		{
			return createLineRequest_NoPickingPlan(items);
		}
		else
		{
			return createLineRequest_WithPickingPlan(items);
		}
	}

	@NonNull
	private CarrierAdviseState getCarrierAdviseState(@NonNull final ScheduledPackageableList items)
	{
		final ShipmentScheduleAndJobScheduleId scheduleId = items.getSingleScheduleIdIfUnique().orElse(null);
		if (scheduleId == null)
		{
			return CarrierAdviseState.NONE;
		}

		final I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleService.getByIdAsRecord(scheduleId.getShipmentScheduleId());
		final CarrierAdviseStatus advisingStatus = CarrierAdviseStatus.ofNullableCode(shipmentSchedule.getCarrier_Advising_Status());

		return CarrierAdviseState.builder()
				.carrierProductId(CarrierProductId.ofRepoIdOrNull(shipmentSchedule.getCarrier_Product_ID()))
				.carrierGoodsTypeId(CarrierGoodsTypeId.ofRepoIdOrNull(shipmentSchedule.getCarrier_Goods_Type_ID()))
				.carrierServices(shipmentScheduleService.getCarrierServiceIds(scheduleId.getShipmentScheduleId()))
				.isManual(advisingStatus != null && advisingStatus.isManual())
				.build();
	}

	@Value
	@Builder
	private static class CarrierAdviseState
	{
		static final CarrierAdviseState NONE = CarrierAdviseState.builder().build();

		@Nullable CarrierProductId carrierProductId;
		@Nullable CarrierGoodsTypeId carrierGoodsTypeId;
		@Builder.Default @NonNull ImmutableSet<CarrierServiceId> carrierServices = ImmutableSet.of();
		boolean isManual;
	}

	private PickingJobCreateRepoRequest.Line createLineRequest_WithPickingPlan(final @NonNull ScheduledPackageableList items)
	{
		final PickingPlan plan = pickingCandidateService.createPlan(CreatePickingPlanRequest.builder()
				.packageables(items)
				.considerAttributes(configService.isConsiderAttributes())
				.build());

		final ImmutableList<PickingPlanLine> lines = plan.getLines();
		if (lines.isEmpty())
		{
			throw new AdempiereException(MSG_NotAllItemsAreAvailableToBePicked)
					.markAsUserValidationError()
					.setParameter("detail", "Not all materials are available")
					.setParameter("items", items)
					.setParameter("plan", plan);
		}

		// Compute once for all steps (all lines share the same SO line within a ScheduledPackageableList)
		final ImmutableSet<HuId> allowedReservedVhuIds = huService.getVHUIdsByDocumentRef(
				HUReservationDocRef.ofSalesOrderLineId(items.getSingleSalesOrderLineId()));

		final CarrierAdviseState carrierAdviseState = getCarrierAdviseState(items);

		return PickingJobCreateRepoRequest.Line.builder()
				.productId(items.getSingleProductId())
				.huPIItemProductId(items.getSinglePackToHUPIItemProductId())
				.qtyToPick(plan.getQtyToPick())
				.salesOrderAndLineId(items.getSingleSalesOrderLineId())
				.deliveryBPLocationId(items.getSingleCustomerLocationId().orElseThrow(() -> new AdempiereException("No single customer location found for " + items)))
				.scheduleId(items.getSingleScheduleIdIfUnique().orElse(null))
				.carrierProductId(carrierAdviseState.getCarrierProductId())
				.carrierGoodsTypeId(carrierAdviseState.getCarrierGoodsTypeId())
				.carrierServices(carrierAdviseState.getCarrierServices())
				.isManual(carrierAdviseState.isManual())
				.catchWeightUomId(items.getSingleCatchWeightUomIdIfUnique().orElse(null))
				.steps(lines.stream()
						.map(planLine -> createStepRequest(planLine, allowedReservedVhuIds))
						.collect(ImmutableList.toImmutableList()))
				.pickFromAlternatives(plan.getAlternatives()
						.stream()
						.map(alt -> PickingJobCreateRepoRequest.PickFromAlternative.of(alt.getLocatorId(), alt.getHuId(), alt.getAvailableQty()))
						.collect(ImmutableSet.toImmutableSet()))
				.build();
	}

	private PickingJobCreateRepoRequest.Line createLineRequest_NoPickingPlan(final @NonNull ScheduledPackageableList items)
	{
		final CarrierAdviseState carrierAdviseState = getCarrierAdviseState(items);

		return PickingJobCreateRepoRequest.Line.builder()
				.productId(items.getSingleProductId())
				.huPIItemProductId(items.getSinglePackToHUPIItemProductId())
				.qtyToPick(items.getQtyToPick())
				.salesOrderAndLineId(items.getSingleSalesOrderLineId())
				.deliveryBPLocationId(items.getSingleCustomerLocationId().orElseThrow(() -> new AdempiereException("No single customer location found for " + items)))
				.scheduleId(items.getSingleScheduleIdIfUnique().orElseThrow(() -> new AdempiereException("No single schedule found for " + items)))
				.carrierProductId(carrierAdviseState.getCarrierProductId())
				.carrierGoodsTypeId(carrierAdviseState.getCarrierGoodsTypeId())
				.carrierServices(carrierAdviseState.getCarrierServices())
				.isManual(carrierAdviseState.isManual())
				.catchWeightUomId(items.getSingleCatchWeightUomIdIfUnique().orElse(null))
				.pickFromManufacturingOrderId(items.getSingleManufacturingOrderId().orElse(null))
				.build();
	}

	private PickingJobCreateRepoRequest.Step createStepRequest(
			@NonNull final PickingPlanLine planLine,
			@NonNull final ImmutableSet<HuId> allowedReservedVhuIds)
	{
		final PickingPlanLineType type = planLine.getType();
		switch (type)
		{
			case PICK_FROM_HU:
			{
				return createStepRequest_PickFromHU(planLine, allowedReservedVhuIds);
			}
			case UNALLOCABLE:
			{
				throw new AdempiereException(MSG_NotAllItemsAreAvailableToBePicked)
						.markAsUserValidationError()
						.setParameter("planLine", planLine);
			}
			default:
			{
				throw new AdempiereException("Line type not supported: " + planLine);
			}
		}
	}

	private PickingJobCreateRepoRequest.Step createStepRequest_PickFromHU(
			final @NonNull PickingPlanLine planLine,
			final @NonNull ImmutableSet<HuId> allowedReservedVhuIds)
	{
		final ProductId productId = planLine.getProductId();
		final Quantity qtyToPick = planLine.getQty();

		final PickFromHU pickFromHU = Objects.requireNonNull(planLine.getPickFromHU());

		final PickingJobCreateRepoRequest.StepPickFrom mainPickFrom = PickingJobCreateRepoRequest.StepPickFrom.builder()
				.pickFromLocatorId(pickFromHU.getLocatorId())
				.pickFromHUId(extractTopLevelCUIfNeeded(pickFromHU.getTopLevelHUId(), productId, qtyToPick, allowedReservedVhuIds))
				.build();

		final ImmutableSet<PickingJobCreateRepoRequest.StepPickFrom> pickFromAlternatives = pickFromHU.getAlternatives()
				.stream()
				.map(alt -> PickingJobCreateRepoRequest.StepPickFrom.builder()
						.pickFromLocatorId(alt.getLocatorId())
						.pickFromHUId(alt.getHuId())
						.build())
				.collect(ImmutableSet.toImmutableSet());

		return PickingJobCreateRepoRequest.Step.builder()
				.scheduleId(planLine.getSourceDocumentInfo().getScheduleId())
				.salesOrderLineId(Objects.requireNonNull(planLine.getSourceDocumentInfo().getSalesOrderLineId()))
				.productId(productId)
				.qtyToPick(qtyToPick)
				.mainPickFrom(mainPickFrom)
				.pickFromAlternatives(pickFromAlternatives)
				.packToSpec(planLine.getSourceDocumentInfo().getPackToSpec())
				.build();
	}

	/**
	 * If the given HU is a top level CU, and it has the storage quantity greater than the qty we have to pick,
	 * then split out a top level CU for the qty we have to pick.
	 * <p>
	 * Why do we do this?
	 * We do this because when we reserve the HU/Qty, the reservation service is splitting out the reserved Qty and tries to keep the CU under the same HU,
	 * but in this case our CU is a top level one, so we will end up with a new top level CU which is not our <code>pickFromHUId</code>.
	 * The <code>pickFromHUId</code> will remain there but with qtyToPick less quantity which might not be enough for picking.
	 * <p>
	 * In this case we will deliberately split out a new CU, and we will use it for picking.
	 */
	private HuId extractTopLevelCUIfNeeded(
			@NonNull final HuId pickFromHUId,
			@NonNull final ProductId productId,
			@NonNull final Quantity qtyToPick,
			@NonNull final ImmutableSet<HuId> allowedReservedVhuIds)
	{
		return huService.extractTopLevelCUIfNeeded(pickFromHUId, productId, qtyToPick, allowedReservedVhuIds);
	}
}
