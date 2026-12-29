package de.metas.handlingunits.pporder.api.impl;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.ImmutableSet;
import de.metas.common.util.time.SystemTime;
import de.metas.document.sequence.DocSequenceId;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUAssignmentBL;
import de.metas.handlingunits.IHUAssignmentDAO;
import de.metas.handlingunits.IHUQueryBuilder;
import de.metas.handlingunits.IHUStatusBL;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.IHandlingUnitsDAO;
import de.metas.handlingunits.allocation.IAllocationSource;
import de.metas.handlingunits.allocation.impl.GenericAllocationSourceDestination;
import de.metas.handlingunits.allocation.impl.LUTUConfigurationPackingInstructionChecker;
import de.metas.handlingunits.attribute.HUAttributeConstants;
import de.metas.handlingunits.attribute.IHUAttributesBL;
import de.metas.handlingunits.impl.DocumentLUTUConfigurationManager;
import de.metas.handlingunits.impl.IDocumentLUTUConfigurationManager;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Assignment;
import de.metas.handlingunits.model.I_PP_Order;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.pporder.api.HUPPOrderIssueProducer;
import de.metas.handlingunits.pporder.api.HUPPOrderIssueReceiptCandidatesProcessor;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.IPPOrderReceiptHUProducer;
import de.metas.handlingunits.pporder.api.PPOrderIssueServiceProductRequest;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import de.metas.handlingunits.qrcodes.service.HUQRCodesService;
import de.metas.handlingunits.sourcehu.SourceHUsService;
import de.metas.handlingunits.storage.IHUProductStorage;
import de.metas.manufacturing.generatedcomponents.ManufacturingComponentGeneratorService;
import de.metas.material.maturing.MaturingConfigLine;
import de.metas.material.maturing.MaturingConfigRepository;
import de.metas.material.planning.IProductPlanningDAO;
import de.metas.material.planning.ProductPlanning;
import de.metas.material.planning.pporder.IPPOrderBOMDAO;
import de.metas.product.ProductId;
import de.metas.quantity.Quantitys;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Check;
import de.metas.util.Services;
import de.metas.util.collections.CollectionUtils;
import lombok.NonNull;
import org.adempiere.ad.trx.api.ITrx;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeSetInstanceId;
import org.adempiere.mm.attributes.api.AttributeConstants;
import org.adempiere.mm.attributes.api.IAttributeSetInstanceBL;
import org.adempiere.mm.attributes.api.ILotNumberBL;
import org.adempiere.mm.attributes.api.ImmutableAttributeSet;
import org.adempiere.mm.attributes.api.LotNoContext;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.warehouse.LocatorId;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.IWarehouseDAO;
import org.adempiere.warehouse.groups.WarehouseGroupAssignmentType;
import org.apache.commons.lang3.StringUtils;
import org.compiere.SpringContextHolder;
import org.compiere.model.I_C_UOM;
import org.compiere.util.Env;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.IPPOrderDAO;
import org.eevolution.api.ManufacturingOrderQuery;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderPlanningStatus;
import org.eevolution.model.I_PP_Order_BOM;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.I_PP_Order_Candidate;
import org.eevolution.productioncandidate.model.dao.PPOrderCandidateDAO;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

public class HUPPOrderBL implements IHUPPOrderBL
{
	private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	private final IPPOrderDAO ppOrderDAO = Services.get(IPPOrderDAO.class);
	private final IHUAssignmentBL huAssignmentBL = Services.get(IHUAssignmentBL.class);
	private final IHUAssignmentDAO huAssignmentDAO = Services.get(IHUAssignmentDAO.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IPPOrderBOMDAO ppOrderBOMsRepo = Services.get(IPPOrderBOMDAO.class);
	private final IHandlingUnitsDAO handlingUnitsDAO = Services.get(IHandlingUnitsDAO.class);
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IWarehouseDAO warehouseDAO = Services.get(IWarehouseDAO.class);
	private final IAttributeSetInstanceBL attributeSetInstanceBL = Services.get(IAttributeSetInstanceBL.class);
	private final IHUStatusBL huStatusBL = Services.get(IHUStatusBL.class);
	private final IHandlingUnitsBL handlingUnitsBL = Services.get(IHandlingUnitsBL.class);
	private final IHUAttributesBL attributesBL = Services.get(IHUAttributesBL.class);
	private final IProductPlanningDAO productPlanningDAO = Services.get(IProductPlanningDAO.class);
	private final ILotNumberBL lotNumberBL = Services.get(ILotNumberBL.class);

	private final SpringContextHolder.Lazy<HUQRCodesService> huqrCodesService = SpringContextHolder.lazyBean(HUQRCodesService.class);
	private final SpringContextHolder.Lazy<MaturingConfigRepository> maturingConfigRepository = SpringContextHolder.lazyBean(MaturingConfigRepository.class);
	private final SpringContextHolder.Lazy<PPOrderCandidateDAO> ppOrderCandidateDAO = SpringContextHolder.lazyBean(PPOrderCandidateDAO.class);
	@NonNull private final SpringContextHolder.Lazy<LUTUConfigurationPackingInstructionChecker> packingInstructionChecker = SpringContextHolder.lazyBean(LUTUConfigurationPackingInstructionChecker.class);

	@Override
	public I_PP_Order getById(@NonNull final PPOrderId ppOrderId)
	{
		return ppOrderDAO.getById(ppOrderId, I_PP_Order.class);
	}

	@Override
	public List<I_PP_Order> getByIds(@NonNull final Set<PPOrderId> ppOrderIds)
	{
		return ppOrderDAO.getByIds(ppOrderIds, I_PP_Order.class);
	}

	@Override
	public IDocumentLUTUConfigurationManager createReceiptLUTUConfigurationManager(@NonNull final org.eevolution.model.I_PP_Order ppOrder)
	{
		final de.metas.handlingunits.model.I_PP_Order documentLine = InterfaceWrapperHelper.create(ppOrder, de.metas.handlingunits.model.I_PP_Order.class);
		return new DocumentLUTUConfigurationManager<>(documentLine, PPOrderDocumentLUTUConfigurationHandler.instance);
	}

	@Override
	public IDocumentLUTUConfigurationManager createReceiptLUTUConfigurationManager(@NonNull final org.eevolution.model.I_PP_Order_BOMLine ppOrderBOMLine)
	{
		final de.metas.handlingunits.model.I_PP_Order_BOMLine documentLine = InterfaceWrapperHelper.create(ppOrderBOMLine, de.metas.handlingunits.model.I_PP_Order_BOMLine.class);
		return new DocumentLUTUConfigurationManager<>(documentLine, PPOrderBOMLineDocumentLUTUConfigurationHandler.instance);
	}

	@Override
	public IAllocationSource createAllocationSourceForPPOrder(final I_PP_Order ppOrder)
	{
		final PPOrderProductStorage ppOrderProductStorage = new PPOrderProductStorage(ppOrder);
		return new GenericAllocationSourceDestination(
				ppOrderProductStorage,
				ppOrder // referenced model
		);
	}

	@Override
	public HUPPOrderIssueProducer createIssueProducer(@NonNull final PPOrderId ppOrderId)
	{
		return new HUPPOrderIssueProducer(ppOrderId);
	}

	@Override
	public IPPOrderReceiptHUProducer receivingMainProduct(@NonNull final PPOrderId ppOrderId)
	{
		final I_PP_Order ppOrder = getById(ppOrderId);
		return new CostCollectorCandidateFinishedGoodsHUProducer(ppOrder, packingInstructionChecker::get);
	}

	@Override
	public IPPOrderReceiptHUProducer receivingByOrCoProduct(@NonNull final PPOrderBOMLineId orderBOMLineId)
	{
		final I_PP_Order_BOMLine orderBOMLine = ppOrderBOMsRepo.getOrderBOMLineById(orderBOMLineId);
		return new CostCollectorCandidateCoProductHUProducer(orderBOMLine, packingInstructionChecker::get);
	}

	@Override
	public void issueServiceProduct(final PPOrderIssueServiceProductRequest request)
	{
		final ManufacturingComponentGeneratorService manufacturingComponentGeneratorService = SpringContextHolder.instance.getBean(ManufacturingComponentGeneratorService.class);

		PPOrderIssueServiceProductCommand.builder()
				.manufacturingComponentGeneratorService(manufacturingComponentGeneratorService)
				.request(request)
				.build()
				.execute();
	}

	@Override
	public IHUQueryBuilder createHUsAvailableToIssueQuery(@NonNull final I_PP_Order_BOMLine ppOrderBomLine)
	{
		final WarehouseId warehouseId = WarehouseId.ofRepoId(ppOrderBomLine.getM_Warehouse_ID());
		final Set<WarehouseId> issueFromWarehouseIds = warehouseDAO.getWarehouseIdsOfSameGroup(warehouseId, WarehouseGroupAssignmentType.MANUFACTURING);

		final IHUQueryBuilder huQueryBuilder = handlingUnitsDAO
				.createHUQueryBuilder()
				.addOnlyInWarehouseIds(issueFromWarehouseIds)
				.addHUStatusToInclude(X_M_HU.HUSTATUS_Active)
				.setExcludeReserved()
				.setOnlyTopLevelHUs()
				.setNotEmptyStorageOnly()
				.onlyNotLocked();

		if (!ppOrderBomLine.isAllowIssuingAnyProduct())
		{
			final AttributeSetInstanceId expectedASI = AttributeSetInstanceId.ofRepoIdOrNone(ppOrderBomLine.getM_AttributeSetInstance_ID());
			final ImmutableAttributeSet storageRelevantAttributeSet = attributeSetInstanceBL.getImmutableAttributeSetById(expectedASI)
					.filterOnlyStorageRelevantAttributes();
			huQueryBuilder.addOnlyWithAttributes(storageRelevantAttributeSet);

			huQueryBuilder.addOnlyWithProductId(ProductId.ofRepoId(ppOrderBomLine.getM_Product_ID()));
		}

		return huQueryBuilder;
	}

	private static final ImmutableMultimap<PPOrderPlanningStatus, PPOrderPlanningStatus> fromPlanningStatus2toPlanningStatusAllowed = ImmutableMultimap.<PPOrderPlanningStatus, PPOrderPlanningStatus>builder()
			.put(PPOrderPlanningStatus.PLANNING, PPOrderPlanningStatus.REVIEW)
			.put(PPOrderPlanningStatus.PLANNING, PPOrderPlanningStatus.COMPLETE)
			.put(PPOrderPlanningStatus.REVIEW, PPOrderPlanningStatus.PLANNING)
			.put(PPOrderPlanningStatus.REVIEW, PPOrderPlanningStatus.COMPLETE)
			// .put(PPOrderPlanningStatus.COMPLETE, PPOrderPlanningStatus.PLANNING) // don't allow this transition unless https://github.com/metasfresh/metasfresh/issues/2708 is done
			.build();

	@Override
	public boolean canChangePlanningStatus(final PPOrderPlanningStatus fromPlanningStatus, final PPOrderPlanningStatus toPlanningStatus)
	{
		return fromPlanningStatus2toPlanningStatusAllowed.get(fromPlanningStatus).contains(toPlanningStatus);
	}

	@Override
	public void processPlanning(@NonNull final PPOrderPlanningStatus targetPlanningStatus, @NonNull final PPOrderId ppOrderId)
	{
		trxManager.assertThreadInheritedTrxExists();

		final I_PP_Order ppOrder = getById(ppOrderId);
		final PPOrderPlanningStatus planningStatus = PPOrderPlanningStatus.ofCode(ppOrder.getPlanningStatus());
		if (Objects.equals(planningStatus, targetPlanningStatus))
		{
			throw new IllegalStateException("Already " + targetPlanningStatus);
		}
		if (!canChangePlanningStatus(planningStatus, targetPlanningStatus))
		{
			throw new IllegalStateException("Cannot change planning status from " + planningStatus + " to " + targetPlanningStatus);
		}

		if (PPOrderPlanningStatus.PLANNING.equals(targetPlanningStatus))
		{
			// nothing
		}
		else if (PPOrderPlanningStatus.REVIEW.equals(targetPlanningStatus))
		{
			// nothing
		}
		else if (PPOrderPlanningStatus.COMPLETE.equals(targetPlanningStatus))
		{
			HUPPOrderIssueReceiptCandidatesProcessor.newInstance()
					.setCandidatesToProcessByPPOrderId(ppOrderId)
					.process();
		}
		else
		{
			throw new IllegalArgumentException("Unknown target planning status: " + targetPlanningStatus);
		}

		//
		// Update ppOrder's planning status
		ppOrder.setPlanningStatus(targetPlanningStatus.getCode());
		InterfaceWrapperHelper.save(ppOrder);
	}

	@Override
	public void addAssignedHandlingUnits(@NonNull final I_PP_Order ppOrder, @NonNull final Collection<I_M_HU> hus)
	{
		huAssignmentBL.addAssignedHandlingUnits(ppOrder, hus);
		setAssignmentQtyFromHUStorage(ppOrder, hus);
	}

	/**
	 * The generic assignment takes its quantity from the document, i.e. the order's ordered quantity.
	 * For a receipt, each assignment shall show what its HU holds, in the order's UOM.
	 */
	private void setAssignmentQtyFromHUStorage(@NonNull final I_PP_Order ppOrder, @NonNull final Collection<I_M_HU> hus)
	{
		final ProductId productId = ProductId.ofRepoId(ppOrder.getM_Product_ID());
		final I_C_UOM uom = uomDAO.getById(UomId.ofRepoId(ppOrder.getC_UOM_ID()));

		// same query as the generic assignment uses; earlier receipts have rows of their own, which stay as they are
		final ImmutableSet<Integer> huIds = hus.stream().map(I_M_HU::getM_HU_ID).collect(ImmutableSet.toImmutableSet());
		final ImmutableMap<Integer, I_M_HU_Assignment> assignmentsByHuId = huAssignmentDAO.retrieveHUAssignmentsForModel(
						Env.getCtx(),
						InterfaceWrapperHelper.getModelTableId(ppOrder),
						ppOrder.getPP_Order_ID(),
						ITrx.TRXNAME_ThreadInherited)
				.stream()
				.filter(assignment -> huIds.contains(assignment.getM_HU_ID()))
				.collect(ImmutableMap.toImmutableMap(I_M_HU_Assignment::getM_HU_ID, Function.identity()));

		for (final I_M_HU hu : hus)
		{
			final I_M_HU_Assignment assignment = assignmentsByHuId.get(hu.getM_HU_ID());
			Check.assumeNotNull(assignment, "M_HU_Assignment exists for M_HU_ID={} and {}", hu.getM_HU_ID(), ppOrder);

			assignment.setQty(handlingUnitsBL.getStorageFactory().getStorage(hu).getQty(productId, uom));
			InterfaceWrapperHelper.save(assignment);
		}
	}

	@Override
	public void addAssignedHandlingUnits(@NonNull final I_PP_Order_BOMLine ppOrderBOMLine, @NonNull final Collection<I_M_HU> hus)
	{
		huAssignmentBL.addAssignedHandlingUnits(ppOrderBOMLine, hus);
	}

	@Override
	public void closeOrder(@NonNull final PPOrderId ppOrderId)
	{
		ppOrderBL.closeOrder(ppOrderId);
	}

	@Override
	public Stream<I_PP_Order> streamManufacturingOrders(final ManufacturingOrderQuery query)
	{
		return ppOrderBL.streamManufacturingOrders(query)
				.map(ppOrder -> InterfaceWrapperHelper.create(ppOrder, I_PP_Order.class));
	}

	@Override
	public void save(final org.eevolution.model.I_PP_Order ppOrder)
	{
		ppOrderBL.save(ppOrder);
	}

	@Override
	public List<HuId> retrieveAvailableToIssue(final I_PP_Order_BOMLine ppOrderBomLine)
	{
		final IHUQueryBuilder huIdsToAvailableToIssueQuery = createHUsAvailableToIssueQuery(ppOrderBomLine);

		return huIdsToAvailableToIssueQuery.createQuery()
				.listIds()
				.stream()
				.map(HuId::ofRepoId)
				.filter(this::isEligibleHuToIssue)
				.collect(ImmutableList.toImmutableList());
	}

	@Override
	public void issueAndReceiveMaturingHUs(@NonNull final I_PP_Order ppOrder)
	{
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
		final I_M_HU huToBeIssued = getMaturingHU(ppOrder);

		createIssueProducer(ppOrderId)
				.considerIssueMethodForQtyToIssueCalculation(false) // issue exactly the HUs selected for maturing
				.createIssues(ImmutableList.of(huToBeIssued));

		receiveMaturedHU(ppOrder, huToBeIssued);

		ppOrderBL.closeOrder(ppOrderId);
	}

	public boolean isAtLeastOneCandidateMaturing(@NonNull final List<I_PP_Order_Candidate> candidates)
	{
		return candidates
				.stream()
				.anyMatch(I_PP_Order_Candidate::isMaturing);
	}

	private boolean isEligibleHuToIssue(final HuId huId)
	{
		if (SourceHUsService.get().isHuOrAnyParentSourceHu(huId) || !handlingUnitsBL.isHUHierarchyCleared(huId))
		{
			return false;
		}

		return !huStatusBL.isStatusIssued(huId);
	}

	private boolean isHUEligibleForMaturing(
			@NonNull final I_M_HU hu,
			@NonNull final ProductId maturedProductId)
	{
		if (!hu.isActive() || hu.isReserved() || hu.isLocked() || !huStatusBL.isStatusActiveOrIssued(hu))
		{
			return false;
		}

		final LocatorId locatorId = warehouseDAO.getLocatorIdByRepoId(hu.getM_Locator_ID());
		if (locatorId == null)
		{
			return false;
		}

		final IHUProductStorage productStorage = handlingUnitsBL.getSingleHUProductStorage(hu);

		final List<MaturingConfigLine> maturingConfigLines = maturingConfigRepository.get().getByFromProductId(productStorage.getProductId());

		if (maturingConfigLines.isEmpty())
		{
			return false;
		}

		final MaturingConfigLine maturingConfigLine = CollectionUtils.singleElement(maturingConfigLines);

		return productPlanningDAO.find(IProductPlanningDAO.ProductPlanningQuery.builder()
						.productId(maturedProductId)
						.warehouseId(locatorId.getWarehouseId())
						.maturingConfigLineId(maturingConfigLine.getId())
						.orgId(maturingConfigLine.getOrgId())
						.build())
				.map(ProductPlanning::isMatured)
				.orElse(false);
	}

	@NonNull
	private I_PP_Order_Candidate getSingleMaturingCandidate(@NonNull final PPOrderId ppOrderId)
	{
		final ImmutableList<I_PP_Order_Candidate> maturingCandidates = ppOrderCandidateDAO.get().getByOrderId(ppOrderId);
		if (!isAtLeastOneCandidateMaturing(maturingCandidates))
		{
			throw new AdempiereException("No maturing candidates found for PPOrderId!")
					.appendParametersToMessage()
					.setParameter("PPOrderId", ppOrderId);
		}

		return CollectionUtils.singleElement(maturingCandidates);
	}

	@NonNull
	private I_M_HU getMaturingHU(@NonNull final I_PP_Order ppOrder)
	{
		final I_PP_Order_Candidate maturingCandidate = getSingleMaturingCandidate(PPOrderId.ofRepoId(ppOrder.getPP_Order_ID()));
		final HuId maturingHUId = HuId.ofRepoId(maturingCandidate.getIssue_HU_ID());

		final I_M_HU maturingHU = handlingUnitsBL.getById(maturingHUId);

		final ProductId maturedProductId = ProductId.ofRepoId(ppOrder.getM_Product_ID());

		if (!isHUEligibleForMaturing(maturingHU, maturedProductId))
		{
			throw new AdempiereException("Issue HU is not eligible for maturing!")
					.appendParametersToMessage()
					.setParameter("maturingHUId", maturingHUId)
					.setParameter("maturedProductId", maturedProductId);
		}

		return maturingHU;
	}

	private void receiveMaturedHU(
			@NonNull final I_PP_Order ppOrder,
			@NonNull final I_M_HU huToBeIssued)
	{
		final LocatorId locatorId = LocatorId.ofRepoId(ppOrder.getM_Warehouse_ID(), ppOrder.getM_Locator_ID());

		final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
		final I_M_HU receivedHu = receivingMainProduct(ppOrderId)
				.locatorId(locatorId)
				.receiveVHU(Quantitys.of(ppOrder.getQtyOrdered(), UomId.ofRepoId(ppOrder.getC_UOM_ID())));

		attributesBL.transferAttributesForSingleProductHUs(huToBeIssued, receivedHu);
		final HuId receivedHuId = HuId.ofRepoId(receivedHu.getM_HU_ID());
		attributesBL.updateHUAttribute(receivedHuId, AttributeConstants.ProductionDate, SystemTime.asTimestamp());
		// When maturing, the new HU's ProductionDate is set to NOW(), which would reset its calculated age to 0.
		// To preserve the original aging timeline, we copy the source HU's current Age as AgeOffset.
		// The AgeOffset is then used in PP_Maturing_Candidate_v to adjust the DateStartSchedule calculation.
		final String ageString = attributesBL.getHUAttributeValue(huToBeIssued, HUAttributeConstants.ATTR_Age);
		if (StringUtils.isNumeric(ageString))
		{

			attributesBL.updateHUAttribute(receivedHuId, HUAttributeConstants.ATTR_AgeOffset, ageString);
		}

		final HUQRCodesService qrCodeService = huqrCodesService.get();
		final HuId huToBeIssuedId = HuId.ofRepoId(huToBeIssued.getM_HU_ID());
		final HUQRCode huqrCode = qrCodeService.getQRCodeByHuId(huToBeIssuedId);
		if (huqrCode != null)
		{
			qrCodeService.assign(huqrCode, ImmutableSet.of(receivedHuId));
			try
			{
				qrCodeService.removeAssignment(huqrCode, ImmutableSet.of(huToBeIssuedId));
			}
			catch (final Exception e)
			{
				// Compensating action: remove the assignment we just made
				qrCodeService.removeAssignment(huqrCode, ImmutableSet.of(receivedHuId));
				throw AdempiereException.wrapIfNeeded(e)
						.appendParametersToMessage()
						.setParameter("huqrCode", huqrCode.toDisplayableQRCode())
						.setParameter("sourceHuId", huToBeIssuedId)
						.setParameter("targetHuId", receivedHuId);
			}
		}

		processPlanning(PPOrderPlanningStatus.COMPLETE, ppOrderId);
	}

	@Override
	public Optional<String> getAndIncrementLotNumberFromSequence(@NonNull final PPOrderId ppOrderId, @NonNull final LocalDate receiptDate)
	{
		return getLotNoContext(ppOrderId, receiptDate).flatMap(lotNumberBL::getAndIncrementLotNo);
	}

	@Override
	public Optional<String> previewLotNumberFromSequence(@NonNull final PPOrderId ppOrderId, @NonNull final LocalDate receiptDate)
	{
		return getLotNoContext(ppOrderId, receiptDate).flatMap(lotNumberBL::previewLotNo);
	}

	/**
	 * @return the context of the lot-number sequence of the given order's BOM (<code>PP_Order_BOM.LotNo_Sequence_ID</code>), or empty if there is none
	 */
	private Optional<LotNoContext> getLotNoContext(@NonNull final PPOrderId ppOrderId, @NonNull final LocalDate receiptDate)
	{
		final I_PP_Order_BOM ppOrderBOM = ppOrderBOMsRepo.getByOrderIdOrNull(ppOrderId);
		if (ppOrderBOM == null)
		{
			return Optional.empty();
		}

		final DocSequenceId lotNoSequenceId = DocSequenceId.ofRepoIdOrNull(ppOrderBOM.getLotNo_Sequence_ID());
		if (lotNoSequenceId == null)
		{
			return Optional.empty();
		}

		return Optional.of(LotNoContext.builder()
				.sequenceId(lotNoSequenceId)
				.clientId(ClientId.ofRepoId(ppOrderBOM.getAD_Client_ID()))
				.ppOrderId(ppOrderId)
				.date(receiptDate)
				.build());
	}
}
