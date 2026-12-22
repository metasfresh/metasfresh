package de.metas.manufacturing.issue.plan;

import com.google.common.collect.ImmutableList;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.picking.plan.generator.pickFromHUs.PickFromHUsSupplier;
import de.metas.handlingunits.pporder.source_hu.PPOrderSourceHUService;
import de.metas.handlingunits.reservation.HUReservationService;
import de.metas.i18n.AdMessageKey;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.material.planning.pporder.RawMaterialsIssueStrategy;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.util.Services;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.adempiere.warehouse.api.IWarehouseDAO;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.IPPOrderRoutingRepository;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderRouting;
import org.eevolution.model.I_PP_Order_BOMLine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class PPOrderIssuePlanCreateCommand
{
	//
	// Services
	private final PPOrderSourceHUService ppOrderSourceHUService;
	private final IPPOrderBOMBL ppOrderBOMBL = Services.get(IPPOrderBOMBL.class);
	private final IProductBL productBL = Services.get(IProductBL.class);
	private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);
	private final IWarehouseDAO warehouseDAO = Services.get(IWarehouseDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);

	private static final AdMessageKey MSG_CannotFullAllocate = AdMessageKey.of("PPOrderIssuePlanCreateCommand.CannotFullyAllocated");
	private static final String SYS_CONFIG_CONSIDER_HUs_FROM_THE_WHOLE_WAREHOUSE = "de.metas.manufacturing.issue.plan.PPOrderIssuePlanCreateCommand.considerHUsFromTheWholeWarehouse";

	//
	// Params
	private final PPOrderId ppOrderId;

	//
	// State
	private final AllocableHUsMap allocableHUsMap;
	private final PPOrderRouting ppOrderRouting;

	@Builder
	private PPOrderIssuePlanCreateCommand(
			final @NonNull PPOrderSourceHUService ppOrderSourceHUService,
			final @NonNull HUReservationService huReservationService,
			//
			final @NonNull PPOrderId ppOrderId)
	{
		this.ppOrderSourceHUService = ppOrderSourceHUService;
		this.ppOrderId = ppOrderId;

		this.allocableHUsMap = AllocableHUsMap.builder()
				.storageFactory(Services.get(IHandlingUnitsBL.class).getStorageFactory())
				.uomConverter(Services.get(IUOMConversionBL.class))
				.pickFromHUsSupplier(PickFromHUsSupplier.builder()
						.huReservationService(huReservationService)
						.build())
				.build();
		
		final IPPOrderRoutingRepository ppOrderRoutingRepository = Services.get(IPPOrderRoutingRepository.class);
		this.ppOrderRouting = ppOrderRoutingRepository.getByOrderId(ppOrderId);
	}

	public PPOrderIssuePlan execute()
	{
		allocableHUsMap.addSourceHUs(ppOrderSourceHUService.getSourceHUIds(ppOrderId));

		final ImmutableList<PPOrderIssuePlanStep> steps = ppOrderBOMBL.getOrderBOMLines(ppOrderId, I_PP_Order_BOMLine.class)
				.stream()
				.flatMap(this::createSteps)
				.collect(ImmutableList.toImmutableList());

		return PPOrderIssuePlan.builder()
				.orderId(ppOrderId)
				.steps(steps)
				.build();
	}

	private Stream<PPOrderIssuePlanStep> createSteps(final I_PP_Order_BOMLine orderBOMLine)
	{
		final BOMComponentType bomComponentType = BOMComponentType.optionalOfNullableCode(orderBOMLine.getComponentType()).orElse(BOMComponentType.Component);
		if (!bomComponentType.isIssue() || !productBL.isStocked(ProductId.ofRepoId(orderBOMLine.getM_Product_ID())))
		{
			return Stream.of();
		}

		final PPOrderBOMLineId orderBOMLineId = PPOrderBOMLineId.ofRepoId(orderBOMLine.getPP_Order_BOMLine_ID());
		final ProductId productId = ProductId.ofRepoId(orderBOMLine.getM_Product_ID());
		final LocatorId pickFromLocatorId = getPickFromLocatorId(orderBOMLine);

		final OrderBOMLineQuantities lineQtys = ppOrderBOMBL.getQuantities(orderBOMLine);
		final Quantity targetQty = lineQtys.getRemainingQtyToIssue();
		// A Variant without quantity takes over the quantity of its main line, so its HUs are planned as alternatives only.
		// They are issued in the HU's own UOM, as when the HU is scanned without a plan: a wheel is issued as 1 piece, not as 1 kg.
		final boolean isAlternativesInHuUom = bomComponentType.isVariant() && lineQtys.getQtyRequired().isZero();
		final ArrayList<PPOrderIssuePlanStep> planSteps = new ArrayList<>();

		final Quantity allocatedQty = prepareCreateAndCollectSteps()
				.orderBOMLineId(orderBOMLineId)
				.productId(productId)
				.targetQty(targetQty)
				.pickFromLocatorId(pickFromLocatorId)
				.planSteps(planSteps)
				.isCreateStepsForIncludedTUs(true)
				.isAlternativesInHuUom(isAlternativesInHuUom)
				.build();

		Quantity qtyToAllocate = targetQty.subtract(allocatedQty);

		if (qtyToAllocate.signum() > 0 && isConsiderHUsFromTheWholeWarehouse())
		{
			final Set<LocatorId> theOtherLocatorsInWarehouse = warehouseDAO.getLocatorIds(pickFromLocatorId.getWarehouseId())
					.stream()
					.filter(locId -> !locId.equals(pickFromLocatorId))
					.collect(Collectors.toSet());

			for (final LocatorId locatorId : theOtherLocatorsInWarehouse)
			{
				final Quantity additionalAllocatedQty = prepareCreateAndCollectSteps()
						.orderBOMLineId(orderBOMLineId)
						.productId(productId)
						.targetQty(qtyToAllocate)
						.pickFromLocatorId(locatorId)
						.planSteps(planSteps)
						.isCreateStepsForIncludedTUs(false)
						.isAlternativesInHuUom(isAlternativesInHuUom)
						.build();

				qtyToAllocate = qtyToAllocate.subtract(additionalAllocatedQty);

				if (qtyToAllocate.signum() <= 0)
				{
					break;
				}
			}
		}

		if (qtyToAllocate.signum() > 0)
		{
			throw new AdempiereException(MSG_CannotFullAllocate,
					productBL.getProductName(productId),
					warehouseBL.getLocatorNameById(pickFromLocatorId),
					qtyToAllocate,
					targetQty)
					.markAsUserValidationError();
		}

		return planSteps
				.stream()
				.sorted(Comparator.comparing(PPOrderIssuePlanStep::isAlternative));
	}

	@NonNull
	@Builder(builderMethodName = "prepareCreateAndCollectSteps", builderClassName = "CreateAndCollectStepsBuilder", access = AccessLevel.PRIVATE)
	private Quantity createAndCollectSteps(
			@NonNull final PPOrderBOMLineId orderBOMLineId,
			@NonNull final ProductId productId,
			@NonNull final Quantity targetQty,
			@NonNull final LocatorId pickFromLocatorId,
			@NonNull final ArrayList<PPOrderIssuePlanStep> planSteps,
			final boolean isCreateStepsForIncludedTUs,
			final boolean isAlternativesInHuUom)
	{
		Quantity allocatedQty = targetQty.toZero();
		final AllocableHUsList availableHUs = getAvailableHusForLine(orderBOMLineId, pickFromLocatorId);
		for (final AllocableHU allocableHU : availableHUs)
		{
			final Quantity remainingQtyToAllocate = targetQty.subtract(allocatedQty);
			final Quantity alternativeQtyToIssue = isAlternativesInHuUom
					? allocableHU.getQtyAvailableToAllocateInHuUom().toZero()
					: targetQty.toZero();

			//
			// Case 1: We fully allocated everything,
			// but we are just creating these placeholder lines for possible alternatives
			if (remainingQtyToAllocate.signum() <= 0)
			{
				planSteps.add(PPOrderIssuePlanStep.builder()
						.orderBOMLineId(orderBOMLineId)
						.productId(productId)
						.qtyToIssue(alternativeQtyToIssue)
						.pickFromLocatorId(allocableHU.getLocatorId())
						.pickFromTopLevelHU(allocableHU.getTopLevelHU())
						.isAlternative(true)
						.build());
			}
			else // if (remainingQtyToAllocate.signum() > 0)
			{
				final Quantity huQtyAvailable = allocableHU.getQtyAvailableToAllocate(remainingQtyToAllocate.getUomId());

				//
				// Case 2: Current HU has enough qty to allocate the remaining Qty
				final PPOrderIssuePlanStep planStep;
				if (huQtyAvailable.isGreaterThan(remainingQtyToAllocate))
				{
					planStep = PPOrderIssuePlanStep.builder()
							.orderBOMLineId(orderBOMLineId)
							.productId(productId)
							.qtyToIssue(remainingQtyToAllocate)
							.pickFromLocatorId(allocableHU.getLocatorId())
							.pickFromTopLevelHU(allocableHU.getTopLevelHU())
							.isAlternative(false)
							.build();

					allocableHU.addQtyAllocated(remainingQtyToAllocate);
					allocatedQty = targetQty; // fully allocated
				}
				//
				// Case 3: current HU has not enough qty to allocate the remaining Qty, so this step
				// consumes it whole. The quantity is taken in the HU's own UOM: the HU engine only
				// re-parents a fully consumed CU when the requested UOM matches the HU's storage, and
				// otherwise falls back to a split that cannot express the HU's content exactly.
				else
				{
					final Quantity huQtyAvailableInHuUom = allocableHU.getQtyAvailableToAllocateInHuUom();

					planStep = PPOrderIssuePlanStep.builder()
							.orderBOMLineId(orderBOMLineId)
							.productId(productId)
							.qtyToIssue(huQtyAvailableInHuUom)
							.pickFromLocatorId(allocableHU.getLocatorId())
							.pickFromTopLevelHU(allocableHU.getTopLevelHU())
							.isAlternative(false)
							.build();

					// addQtyAllocated converts into the HU's UOM itself, and the running total stays in
					// the BOM line's UOM, so both are fed the quantity in the unit they expect.
					allocableHU.addQtyAllocated(huQtyAvailableInHuUom);
					allocatedQty = allocatedQty.add(huQtyAvailable);
				}
				planSteps.add(planStep);
			}

			if (isCreateStepsForIncludedTUs)
			{
				streamIncludedTUs(allocableHU)
						.map(tu -> PPOrderIssuePlanStep.builder()
								.orderBOMLineId(orderBOMLineId)
								.productId(productId)
								.qtyToIssue(alternativeQtyToIssue)
								.pickFromLocatorId(allocableHU.getLocatorId())
								.pickFromTopLevelHU(tu)
								.isAlternative(true)
								.build())
						.forEach(planSteps::add);
			}
		}

		return allocatedQty;
	}

	private boolean isConsiderHUsFromTheWholeWarehouse()
	{
		return sysConfigBL.getBooleanValue(SYS_CONFIG_CONSIDER_HUs_FROM_THE_WHOLE_WAREHOUSE, false);
	}

	@NonNull
	private AllocableHUsList getAvailableHusForLine(
			@NonNull final PPOrderBOMLineId orderBOMLineId,
			@NonNull final LocatorId pickFromLocatorId)
	{
		final I_PP_Order_BOMLine orderBOMLine = ppOrderBOMBL.getOrderBOMLineById(orderBOMLineId);

		final RawMaterialsIssueStrategy issueStrategy = ppOrderRouting.getIssueStrategyForRawMaterialsActivity();
		final RawMaterialsIssueStrategy actualStrategy = issueStrategy.applies(BOMComponentIssueMethod.ofNullableCode(orderBOMLine.getIssueMethod()))
				? issueStrategy
				: RawMaterialsIssueStrategy.DEFAULT;
		final ProductId productId = ProductId.ofRepoId(orderBOMLine.getM_Product_ID());

		switch (actualStrategy)
		{
			case AssignedHUsOnly:
				return allocableHUsMap.getAllocableHUs(AllocableHUsGroupingKey.onlySourceHUs(productId));
			case DEFAULT:
				return allocableHUsMap.getAllocableHUs(AllocableHUsGroupingKey.of(productId, pickFromLocatorId));
			default:
				throw new AdempiereException("Unknown RawMaterialsIssueStrategy")
						.appendParametersToMessage()
						.setParameter("RawMaterialsIssueStrategy", issueStrategy);
		}
	}

	@NonNull
	private Stream<I_M_HU> streamIncludedTUs(@NonNull final AllocableHU allocableHU)
	{
		if (!handlingUnitsBL.isLoadingUnit(allocableHU.getTopLevelHU()))
		{
			return Stream.empty();
		}
		return handlingUnitsDAO.retrieveIncludedHUs(allocableHU.getTopLevelHU())
				.stream()
				.filter(handlingUnitsBL::isTransportUnitOrAggregate);
	}

	private static LocatorId getPickFromLocatorId(@NonNull final I_PP_Order_BOMLine orderBOMLine)
	{
		return LocatorId.ofRepoId(orderBOMLine.getM_Warehouse_ID(), orderBOMLine.getM_Locator_ID());
	}
}
