package de.metas.manufacturing.issue.plan;

import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.allocation.impl.HUProducerDestination;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.pporder.source_hu.PPOrderSourceHUService;
import de.metas.handlingunits.reservation.HUReservationRepository;
import de.metas.handlingunits.reservation.HUReservationService;
import de.metas.material.planning.pporder.PPRoutingActivityType;
import de.metas.product.ProductId;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.uom.UomId;
import org.adempiere.test.AdempiereTestWatcher;
import org.adempiere.warehouse.LocatorId;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderRoutingActivityStatus;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.eevolution.model.I_PP_Order_Node;
import org.eevolution.model.I_PP_Order_Workflow;
import org.eevolution.model.X_PP_Order_Workflow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/** Wheels: stocked in pieces of 6 kg, required in kg. */
@ExtendWith(AdempiereTestWatcher.class)
class PPOrderIssuePlanCreateCommandTest
{
	private HUTestHelper helper;
	private I_C_UOM uomStk;
	private LocatorId locatorId;
	private PPOrderId ppOrderId;

	@BeforeEach
	void beforeEach()
	{
		helper = HUTestHelper.newInstanceOutOfTrx();
		uomStk = BusinessTestHelper.createUOM("Stk", 0);
		locatorId = LocatorId.ofRecord(BusinessTestHelper.createLocator("locator", BusinessTestHelper.createWarehouse("warehouse")));
		ppOrderId = createOrder();
		createRawMaterialsIssueNode();
	}

	@Test
	void variantWithoutQty_wheelsAreAlternativesInPieces()
	{
		createWheels(createBOMLine(BOMComponentType.Component, "12"), "2");
		final I_PP_Order_BOMLine variant = createBOMLine(BOMComponentType.Variant, "0");
		final HuId wheel1 = createWheels(variant, "1");
		final HuId wheel2 = createWheels(variant, "1");

		final List<PPOrderIssuePlanStep> steps = getPlanSteps(variant);
		assertThat(steps).extracting(step -> HuId.ofRepoId(step.getPickFromTopLevelHU().getM_HU_ID())).containsExactlyInAnyOrder(wheel1, wheel2);
		assertThat(steps).allSatisfy(step -> assertAlternativeIn(step, uomStk));
	}

	/** As before: only a Variant without quantity is planned in the unit of the HU. */
	@Test
	void component_wheelsNotNeededAreAlternativesInTheUnitOfTheLine()
	{
		final I_PP_Order_BOMLine component = createBOMLine(BOMComponentType.Component, "6");
		createWheels(component, "1");
		createWheels(component, "1");

		final List<PPOrderIssuePlanStep> steps = getPlanSteps(component);
		assertThat(steps).hasSize(2);
		assertThat(steps.get(0).isAlternative()).isFalse();
		assertThat(steps.get(0).getQtyToIssue().toBigDecimal()).isEqualByComparingTo("1");
		assertThat(steps.get(0).getQtyToIssue().getUOMId()).isEqualTo(uomStk.getC_UOM_ID());
		assertAlternativeIn(steps.get(1), helper.uomKg);
	}

	private static void assertAlternativeIn(final PPOrderIssuePlanStep step, final I_C_UOM expectedUOM)
	{
		assertThat(step.isAlternative()).isTrue();
		assertThat(step.getQtyToIssue().signum()).isZero();
		assertThat(step.getQtyToIssue().getUOMId()).isEqualTo(expectedUOM.getC_UOM_ID());
	}

	private List<PPOrderIssuePlanStep> getPlanSteps(final I_PP_Order_BOMLine bomLine)
	{
		final PPOrderBOMLineId bomLineId = PPOrderBOMLineId.ofRepoId(bomLine.getPP_Order_BOMLine_ID());
		return PPOrderIssuePlanCreateCommand.builder()
				.ppOrderSourceHUService(PPOrderSourceHUService.newInstanceForUnitTesting())
				.huReservationService(new HUReservationService(new HUReservationRepository()))
				.ppOrderId(ppOrderId)
				.build()
				.execute()
				.getSteps()
				.stream()
				.filter(step -> PPOrderBOMLineId.equals(step.getOrderBOMLineId(), bomLineId))
				.collect(Collectors.toList());
	}

	private HuId createWheels(final I_PP_Order_BOMLine bomLine, final String qtyStk)
	{
		final HUProducerDestination producer = HUProducerDestination.ofVirtualPI();
		producer.setLocatorId(locatorId);
		producer.setHUStatus(X_M_HU.HUSTATUS_Active);
		helper.load(producer, ProductId.ofRepoId(bomLine.getM_Product_ID()), new BigDecimal(qtyStk), uomStk);
		return HuId.ofRepoId(producer.getSingleCreatedHU().orElseThrow(() -> new IllegalStateException("no HU")).getM_HU_ID());
	}

	private I_PP_Order_BOMLine createBOMLine(final BOMComponentType componentType, final String qtyRequiredKg)
	{
		final ProductId productId = BusinessTestHelper.createProductId(componentType.name(), uomStk);
		BusinessTestHelper.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(productId)
				.fromUomId(UomId.ofRepoId(uomStk.getC_UOM_ID()))
				.toUomId(UomId.ofRepoId(helper.uomKg.getC_UOM_ID()))
				.fromToMultiplier(new BigDecimal("6"))
				.build());

		final I_PP_Order_BOMLine bomLine = newInstance(I_PP_Order_BOMLine.class);
		bomLine.setPP_Order_ID(ppOrderId.getRepoId());
		bomLine.setComponentType(componentType.getCode());
		bomLine.setVariantGroup("01");
		bomLine.setM_Product_ID(productId.getRepoId());
		bomLine.setC_UOM_ID(helper.uomKg.getC_UOM_ID());
		bomLine.setQtyRequiered(new BigDecimal(qtyRequiredKg));
		bomLine.setM_Warehouse_ID(locatorId.getWarehouseId().getRepoId());
		bomLine.setM_Locator_ID(locatorId.getRepoId());
		saveRecord(bomLine);
		return bomLine;
	}

	private PPOrderId createOrder()
	{
		final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
		ppOrder.setDocumentNo("PP1");
		saveRecord(ppOrder);
		return PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
	}

	private void createRawMaterialsIssueNode()
	{
		final I_PP_Order_Workflow workflow = newInstance(I_PP_Order_Workflow.class);
		workflow.setPP_Order_ID(ppOrderId.getRepoId());
		workflow.setDurationUnit(X_PP_Order_Workflow.DURATIONUNIT_Second);
		workflow.setAD_Workflow_ID(1);
		saveRecord(workflow);

		final I_PP_Order_Node node = newInstance(I_PP_Order_Node.class);
		node.setPP_Order_ID(ppOrderId.getRepoId());
		node.setPP_Order_Workflow_ID(workflow.getPP_Order_Workflow_ID());
		node.setAD_Workflow_ID(1);
		node.setAD_WF_Node_ID(1);
		node.setValue("issue");
		node.setName("Issue");
		node.setS_Resource_ID(BusinessTestHelper.createManufacturingResource("workstation", helper.uomKg).getRepoId());
		node.setC_UOM_ID(helper.uomKg.getC_UOM_ID());
		node.setPP_Activity_Type(PPRoutingActivityType.RawMaterialsIssue.getCode());
		node.setDocStatus(PPOrderRoutingActivityStatus.NOT_STARTED.getDocStatus());
		saveRecord(node);

		workflow.setPP_Order_Node_ID(node.getPP_Order_Node_ID());
		saveRecord(workflow);
	}
}
