package de.metas.manufacturing.job.service.commands.create_job;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.collect.ArrayListMultimap;
import de.metas.handlingunits.HUPIItemProduct;
import de.metas.handlingunits.HUPIItemProductId;
import de.metas.handlingunits.model.I_PP_Order;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueSchedule;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleCreateRequest;
import de.metas.handlingunits.pporder.api.issue_schedule.PPOrderIssueScheduleService;
import de.metas.handlingunits.pporder.source_hu.PPOrderSourceHUService;
import de.metas.handlingunits.reservation.HUReservationService;
import de.metas.manufacturing.config.MobileUIManufacturingConfig;
import de.metas.manufacturing.config.MobileUIManufacturingConfigRepository;
import de.metas.manufacturing.config.ReceiveUnitType;
import de.metas.manufacturing.issue.plan.PPOrderIssuePlan;
import de.metas.manufacturing.issue.plan.PPOrderIssuePlanCreateCommand;
import de.metas.manufacturing.issue.plan.PPOrderIssuePlanStep;
import de.metas.manufacturing.job.model.ManufacturingJob;
import de.metas.manufacturing.job.service.ManufacturingJobLoaderAndSaver;
import de.metas.manufacturing.job.service.ManufacturingJobLoaderAndSaverSupportingServices;
import de.metas.product.ProductId;
import de.metas.user.UserId;
import de.metas.util.GuavaCollectors;
import de.metas.util.lang.SeqNoProvider;
import lombok.Builder;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import java.util.ArrayList;
import java.util.Comparator;

@Slf4j
public class ManufacturingJobCreateCommand
{
	@NonNull private final ITrxManager trxManager;
	@NonNull private final IHUPPOrderBL ppOrderBL;
	@NonNull private final HUReservationService huReservationService;
	@NonNull private final PPOrderSourceHUService ppOrderSourceHUService;
	@NonNull private final PPOrderIssueScheduleService ppOrderIssueScheduleService;
	@NonNull private final ManufacturingJobLoaderAndSaverSupportingServices loadingSupportServices;
	@NonNull private final MobileUIManufacturingConfigRepository mobileUIManufacturingConfigRepository;

	// Params
	@NonNull private final PPOrderId ppOrderId;
	@NonNull private final UserId responsibleId;

	// State
	private ManufacturingJobLoaderAndSaver loader;
	private I_PP_Order ppOrder;

	@Builder
	private ManufacturingJobCreateCommand(
			@NonNull final ITrxManager trxManager,
			@NonNull final IHUPPOrderBL ppOrderBL,
			@NonNull final HUReservationService huReservationService,
			@NonNull final PPOrderSourceHUService ppOrderSourceHUService,
			@NonNull final PPOrderIssueScheduleService ppOrderIssueScheduleService,
			@NonNull final ManufacturingJobLoaderAndSaverSupportingServices loadingSupportServices,
			@NonNull final MobileUIManufacturingConfigRepository mobileUIManufacturingConfigRepository,
			//
			@NonNull final PPOrderId ppOrderId,
			@NonNull final UserId responsibleId)
	{
		this.trxManager = trxManager;
		this.ppOrderBL = ppOrderBL;
		this.huReservationService = huReservationService;
		this.ppOrderSourceHUService = ppOrderSourceHUService;
		this.ppOrderIssueScheduleService = ppOrderIssueScheduleService;
		this.loadingSupportServices = loadingSupportServices;
		this.mobileUIManufacturingConfigRepository = mobileUIManufacturingConfigRepository;

		this.ppOrderId = ppOrderId;
		this.responsibleId = responsibleId;
	}

	public ManufacturingJob execute()
	{
		return trxManager.callInThreadInheritedTrx(this::executeInTrx);
	}

	private ManufacturingJob executeInTrx()
	{
		loader = new ManufacturingJobLoaderAndSaver(loadingSupportServices);

		ppOrder = ppOrderBL.getById(ppOrderId);
		loader.addToCache(ppOrder);

		setResponsible();

		final ClientId clientId = ClientId.ofRepoId(ppOrder.getAD_Client_ID());
		final MobileUIManufacturingConfig config = mobileUIManufacturingConfigRepository.getConfig(responsibleId, clientId);
		final boolean isCreatePlan = !config.getIsAllowIssuingAnyHU().isTrue();
		if (isCreatePlan)
		{
			final PPOrderIssuePlan plan = createIssuePlan();
			createIssueSchedules(plan);
		}

		if (updateReceivingPackings(ppOrder, config.getReceiveUnitTypeEffective(), loadingSupportServices))
		{
			ppOrderBL.save(ppOrder);
		}

		return loader.load(ppOrderId);
	}

	/**
	 * In TU receive mode, fixes on the order the packing it is received with, so that later changes of the packing data don't change its unit.
	 * An empty field gets the packing found now, resp. "No Packing Item"; a packing of another product counts as empty.
	 *
	 * @return {@code true} if the order was changed and needs to be saved
	 */
	@VisibleForTesting
	static boolean updateReceivingPackings(
			@NonNull final I_PP_Order ppOrder,
			@NonNull final ReceiveUnitType receiveUnitType,
			@NonNull final ManufacturingJobLoaderAndSaverSupportingServices loadingSupportServices)
	{
		if (!receiveUnitType.isTU())
		{
			return false;
		}

		final boolean orderPackingChanged = updateOrderPacking(ppOrder, loadingSupportServices);
		final boolean receivingPackingChanged = updateReceivingTUPacking(ppOrder, loadingSupportServices);
		return orderPackingChanged || receivingPackingChanged;
	}

	private static boolean updateOrderPacking(
			@NonNull final I_PP_Order ppOrder,
			@NonNull final ManufacturingJobLoaderAndSaverSupportingServices loadingSupportServices)
	{
		final HUPIItemProductId orderPackingId = HUPIItemProductId.ofRepoIdOrNull(ppOrder.getM_HU_PI_Item_Product_ID());
		if (orderPackingId != null && !isOfOtherProduct(orderPackingId, ppOrder, loadingSupportServices))
		{
			return false;
		}

		// empty it first: the lookup reads this field
		ppOrder.setM_HU_PI_Item_Product_ID(-1);
		final HUPIItemProductId foundPackingId = loadingSupportServices.getOrderTUPacking(ppOrder)
				.map(HUPIItemProduct::getId)
				.orElse(HUPIItemProductId.VIRTUAL_HU);
		// not HUPIItemProductId.toRepoId: it turns "No Packing Item" into an empty value
		ppOrder.setM_HU_PI_Item_Product_ID(foundPackingId.getRepoId());
		return true;
	}

	private static boolean updateReceivingTUPacking(
			@NonNull final I_PP_Order ppOrder,
			@NonNull final ManufacturingJobLoaderAndSaverSupportingServices loadingSupportServices)
	{
		final HUPIItemProductId storedPackingId = HUPIItemProductId.ofRepoIdOrNull(ppOrder.getCurrent_Receiving_TU_PI_Item_Product_ID());
		final boolean isStoredOfOtherProduct = storedPackingId != null && isOfOtherProduct(storedPackingId, ppOrder, loadingSupportServices);
		// Already set (e.g., from a previous job creation or receipt)
		final boolean isStoredUsable = storedPackingId != null && !isStoredOfOtherProduct;
		if (isStoredUsable && loadingSupportServices.getTUPIItemProduct(storedPackingId).isFiniteTU())
		{
			return false;
		}

		final HUPIItemProduct orderPacking = loadingSupportServices.getOrderTUPacking(ppOrder).orElse(null);
		// A stored packing without a finite capacity keeps the order in pieces. Only a finite one replaces it, because a receipt in pieces stores the pallet's packing on purpose.
		if (isStoredUsable && (orderPacking == null || !orderPacking.isFiniteTU()))
		{
			return false;
		}

		if (orderPacking == null)
		{
			log.debug("PP_Order_ID={} has no packing, so it counts pieces", ppOrder.getPP_Order_ID());
		}

		final HUPIItemProductId tuPIItemProductId = orderPacking != null ? orderPacking.getId() : null;
		ppOrder.setCurrent_Receiving_TU_PI_Item_Product_ID(HUPIItemProductId.toRepoId(tuPIItemProductId));
		return tuPIItemProductId != null || isStoredOfOtherProduct;
	}

	private static boolean isOfOtherProduct(
			@NonNull final HUPIItemProductId packingId,
			@NonNull final I_PP_Order ppOrder,
			@NonNull final ManufacturingJobLoaderAndSaverSupportingServices loadingSupportServices)
	{
		// a packing without product is valid for any product
		final ProductId orderProductId = ProductId.ofRepoId(ppOrder.getM_Product_ID());
		return loadingSupportServices.getTUPIItemProduct(packingId)
				.getProductId()
				.filter(packingProductId -> !packingProductId.equals(orderProductId))
				.isPresent();
	}

	private void setResponsible()
	{
		final UserId previousResponsibleId = ManufacturingJobLoaderAndSaver.extractResponsibleId(ppOrder);
		if (UserId.equals(previousResponsibleId, responsibleId))
		{
			//noinspection UnnecessaryReturnStatement
			return;
		}
		else if (previousResponsibleId != null)
		{
			throw new AdempiereException("Order is already assigned");
		}
		else
		{
			ppOrder.setAD_User_Responsible_ID(responsibleId.getRepoId());
			ppOrderBL.save(ppOrder);
		}
	}

	private PPOrderIssuePlan createIssuePlan()
	{
		return PPOrderIssuePlanCreateCommand.builder()
				.huReservationService(huReservationService)
				.ppOrderSourceHUService(ppOrderSourceHUService)
				.ppOrderId(ppOrderId)
				.build()
				.execute();
	}

	private void createIssueSchedules(@NonNull final PPOrderIssuePlan plan)
	{
		final ArrayListMultimap<PPOrderBOMLineId, PPOrderIssueSchedule> allExistingSchedules = ppOrderIssueScheduleService.getByOrderId(plan.getOrderId())
				.stream()
				.collect(GuavaCollectors.toArrayListMultimapByKey(PPOrderIssueSchedule::getPpOrderBOMLineId));

		final ArrayList<PPOrderIssueSchedule> schedules = new ArrayList<>();

		final SeqNoProvider seqNoProvider = SeqNoProvider.ofInt(10);
		for (final PPOrderIssuePlanStep planStep : plan.getSteps())
		{
			final PPOrderBOMLineId orderBOMLineId = planStep.getOrderBOMLineId();
			final ArrayList<PPOrderIssueSchedule> bomLineExistingSchedules = new ArrayList<>(allExistingSchedules.removeAll(orderBOMLineId));
			bomLineExistingSchedules.sort(Comparator.comparing(PPOrderIssueSchedule::getSeqNo));

			for (final PPOrderIssueSchedule existingSchedule : bomLineExistingSchedules)
			{
				if (existingSchedule.isIssued())
				{
					final PPOrderIssueSchedule existingScheduleChanged = ppOrderIssueScheduleService.changeSeqNo(existingSchedule, seqNoProvider.getAndIncrement());
					schedules.add(existingScheduleChanged);
				}
				else
				{
					ppOrderIssueScheduleService.delete(existingSchedule);
				}
			}

			final PPOrderIssueSchedule schedule = ppOrderIssueScheduleService.createSchedule(
					PPOrderIssueScheduleCreateRequest.builder()
							.ppOrderId(ppOrderId)
							.ppOrderBOMLineId(orderBOMLineId)
							.seqNo(seqNoProvider.getAndIncrement())
							.productId(planStep.getProductId())
							.qtyToIssue(planStep.getQtyToIssue())
							.issueFromHUId(planStep.getPickFromTopLevelHUId())
							.issueFromLocatorId(planStep.getPickFromLocatorId())
							.isAlternativeIssue(planStep.isAlternative())
							.build());

			schedules.add(schedule);
		}

		loader.addToCache(schedules);
	}

}
