package de.metas.handlingunits.pporder.api.impl;

import de.metas.handlingunits.model.I_M_HU_Attribute_Snapshot;
import de.metas.handlingunits.model.I_M_HU_Storage_Snapshot;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.pporder.api.IPPOrderReceiptHUProducer;
import de.metas.material.planning.pporder.DraftPPOrderQuantities;
import de.metas.uom.UOMPrecision;
import org.mockito.ArgumentCaptor;
import java.util.ArrayList;
import java.util.List;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSetMultimap;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.IHUAssignmentDAO;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.attribute.IHUAttributesDAO;
import de.metas.handlingunits.attribute.weightable.Weightables;
import de.metas.i18n.TranslatableStrings;
import de.metas.handlingunits.model.I_M_HU_Attribute;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyBL;
import de.metas.handlingunits.snapshot.IHUSnapshotDAO;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.OrderBOMLineQuantities;
import de.metas.material.planning.pporder.ReceiveAsIssuedService;
import de.metas.product.IProductBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.mm.attributes.AttributeId;
import org.adempiere.mm.attributes.AttributeValueType;
import org.adempiere.mm.attributes.api.Attribute;
import org.adempiere.mm.attributes.api.IAttributeDAO;
import org.adempiere.test.AdempiereTestHelper;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.BOMComponentType;
import org.eevolution.api.CostCollectorType;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.QtyCalculationsBOM;
import org.eevolution.api.QtyCalculationsBOMLine;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.assertj.core.api.Assertions.assertThat;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The weight of the earlier issues comes from the HU snapshot of each issue. A weight that must exist but cannot be read refuses the issue,
 * instead of silently counting the nominal quantity; a wheel that was never weighed counts with the nominal quantity.
 */
class ReceiveAsIssuedCoProductReceiverSnapshotWeightTest
{
	private static final PPOrderId ORDER_ID = PPOrderId.ofRepoId(1000);
	private static final ProductId RAW_PRODUCT_ID = ProductId.ofRepoId(10);
	private static final ProductId CO_PRODUCT_ID = ProductId.ofRepoId(11);
	private static final ProductId PACKING_PRODUCT_ID = ProductId.ofRepoId(12);
	private static final int RAW_LINE_ID = 101;
	private static final int VARIANT_LINE_ID = 103;
	private static final int PACKING_LINE_ID = 104;
	private static final int PACKING_VARIANT_LINE_ID = 105;
	private static final String VARIANT_GROUP = "01";
	private static final String PACKING_VARIANT_GROUP = "02";
	private static final AttributeId WEIGHT_NET_ID = AttributeId.ofRepoId(60);

	private IHUPPOrderBL huPPOrderBL;
	private IPPOrderReceiptHUProducer receiptProducer;
	private ReceiveAsIssuedCoProductReceiver receiver;
	private I_C_UOM kg;
	private I_C_UOM each;

	private final List<I_PP_Cost_Collector> issues = new ArrayList<>();
	private final ImmutableSetMultimap.Builder<TableRecordReference, HuId> assignments = ImmutableSetMultimap.builder();
	private final List<I_M_HU_Attribute_Snapshot> weightSnapshots = new ArrayList<>();
	private final List<I_M_HU_Storage_Snapshot> storageSnapshots = new ArrayList<>();
	private final List<I_PP_Order_Qty> orderQtys = new ArrayList<>();
	private final List<I_M_HU_Attribute> huAttributes = new ArrayList<>();

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		kg = uom();
		each = uom();

		final IPPOrderBOMBL ppOrderBOMBL = mock(IPPOrderBOMBL.class);
		final IPPOrderBL ppOrderBL = mock(IPPOrderBL.class);
		final IAttributeDAO attributeDAO = mock(IAttributeDAO.class);
		final IHUAttributesDAO huAttributesDAO = mock(IHUAttributesDAO.class);
		final IHUPPOrderQtyBL huPPOrderQtyBL = mock(IHUPPOrderQtyBL.class);
		final IHUSnapshotDAO huSnapshotDAO = mock(IHUSnapshotDAO.class);
		final IHUAssignmentDAO huAssignmentDAO = mock(IHUAssignmentDAO.class);
		final IUOMConversionBL uomConversionBL = mock(IUOMConversionBL.class);
		final IUOMDAO uomDAO = mock(IUOMDAO.class);
		final IPPCostCollectorDAO ppCostCollectorDAO = mock(IPPCostCollectorDAO.class);
		huPPOrderBL = mock(IHUPPOrderBL.class);
		receiptProducer = mock(IPPOrderReceiptHUProducer.class, RETURNS_SELF);

		Services.registerService(IPPOrderBL.class, ppOrderBL);
		Services.registerService(IHUPPOrderBL.class, huPPOrderBL);
		Services.registerService(IHUPPOrderQtyBL.class, huPPOrderQtyBL);
		Services.registerService(IHUSnapshotDAO.class, huSnapshotDAO);
		Services.registerService(IHandlingUnitsBL.class, mock(IHandlingUnitsBL.class));
		Services.registerService(IHUAssignmentDAO.class, huAssignmentDAO);
		Services.registerService(IHUAttributesDAO.class, huAttributesDAO);
		Services.registerService(IAttributeDAO.class, attributeDAO);
		Services.registerService(IProductBL.class, mock(IProductBL.class));
		Services.registerService(IUOMConversionBL.class, uomConversionBL);
		Services.registerService(IUOMDAO.class, uomDAO);
		Services.registerService(IPPCostCollectorDAO.class, ppCostCollectorDAO);

		when(uomDAO.getById(UomId.ofRepoId(kg.getC_UOM_ID()))).thenReturn(kg);
		when(uomDAO.getById(UomId.ofRepoId(each.getC_UOM_ID()))).thenReturn(each);
		when(uomDAO.getStandardPrecision(any(UomId.class))).thenReturn(UOMPrecision.ofInt(3));
		// all quantities of these tests are already in the target UOM
		when(uomConversionBL.convertQuantityTo(any(Quantity.class), any(ProductId.class), any(UomId.class))).thenAnswer(invocation -> invocation.getArgument(0));

		final I_PP_Order_BOMLine rawLine = bomLine(RAW_LINE_ID, RAW_PRODUCT_ID, BOMComponentType.Component, BOMComponentIssueMethod.Issue);
		rawLine.setVariantGroup(VARIANT_GROUP);
		// a Variant line without quantity, as maintained in practice: the quantity stands on the Component line only
		final I_PP_Order_BOMLine variantLine = bomLine(VARIANT_LINE_ID, RAW_PRODUCT_ID, BOMComponentType.Variant, BOMComponentIssueMethod.Issue);
		variantLine.setVariantGroup(VARIANT_GROUP);
		final I_PP_Order_BOMLine packingLine = bomLine(PACKING_LINE_ID, PACKING_PRODUCT_ID, BOMComponentType.Packing, BOMComponentIssueMethod.IssueOnlyForReceived);
		packingLine.setVariantGroup(PACKING_VARIANT_GROUP);
		final I_PP_Order_BOMLine packingVariantLine = bomLine(PACKING_VARIANT_LINE_ID, PACKING_PRODUCT_ID, BOMComponentType.Variant, BOMComponentIssueMethod.Issue);
		packingVariantLine.setVariantGroup(PACKING_VARIANT_GROUP);
		final ImmutableList<I_PP_Order_BOMLine> bomLines = ImmutableList.of(
				rawLine,
				bomLine(102, CO_PRODUCT_ID, BOMComponentType.CoProduct, BOMComponentIssueMethod.ReceiveAsIssued),
				variantLine,
				packingLine,
				packingVariantLine);
		when(ppOrderBOMBL.getOrderBOMLines(ORDER_ID)).thenReturn(bomLines);
		final I_PP_Order order = newInstance(I_PP_Order.class);
		when(ppOrderBL.getById(ORDER_ID)).thenReturn(order);
		when(ppOrderBOMBL.getQtyCalculationsBOM(order)).thenReturn(QtyCalculationsBOM.builder()
				.line(calculationLine(RAW_LINE_ID, RAW_PRODUCT_ID, BOMComponentType.Component, "1.2"))
				.line(calculationLine(102, CO_PRODUCT_ID, BOMComponentType.CoProduct, "-0.2"))
				.line(calculationLine(VARIANT_LINE_ID, RAW_PRODUCT_ID, BOMComponentType.Variant, "0"))
				.line(calculationLine(PACKING_LINE_ID, PACKING_PRODUCT_ID, BOMComponentType.Packing, "1"))
				.line(calculationLine(PACKING_VARIANT_LINE_ID, PACKING_PRODUCT_ID, BOMComponentType.Variant, "0"))
				.build());
		when(ppOrderBOMBL.getQuantities(any(I_PP_Order_BOMLine.class))).thenReturn(OrderBOMLineQuantities.ofQtyRequired(Quantity.zero(kg)));

		final Attribute weightNet = Attribute.builder()
				.attributeId(WEIGHT_NET_ID)
				.attributeCode(Weightables.ATTR_WeightNet)
				.valueType(AttributeValueType.NUMBER)
				.displayName(TranslatableStrings.anyLanguage("WeightNet"))
				.uomId(UomId.ofRepoId(kg.getC_UOM_ID()))
				.build();
		when(attributeDAO.getAttributeIdByCode(any())).thenReturn(WEIGHT_NET_ID);
		when(attributeDAO.getAttributeById(WEIGHT_NET_ID)).thenReturn(weightNet);

		when(huPPOrderQtyBL.getDraftPPOrderQuantities(ORDER_ID)).thenReturn(DraftPPOrderQuantities.NONE);
		when(ppCostCollectorDAO.getCompletedOrClosedByOrderId(ORDER_ID)).thenReturn(issues);
		when(huAssignmentDAO.retrieveHUsByRecordRefs(any())).thenAnswer(invocation -> assignments.build());
		when(huSnapshotDAO.retrieveHUAttributeSnapshots(any(), any(), any())).thenReturn(weightSnapshots);
		when(huSnapshotDAO.retrieveHUStorageSnapshots(any(), any())).thenReturn(storageSnapshots);
		when(huPPOrderQtyBL.retrieveOrderQtys(ORDER_ID)).thenReturn(orderQtys);
		when(huAttributesDAO.retrieveAllAttributesNoCache(any())).thenReturn(huAttributes);
		when(huPPOrderBL.receivingByOrCoProduct(any())).thenReturn(receiptProducer);

		final ReceiveAsIssuedService receiveAsIssuedService = spy(ReceiveAsIssuedService.newInstanceForUnitTesting());
		doReturn(Optional.of(UomId.ofRepoId(kg.getC_UOM_ID()))).when(receiveAsIssuedService).getWeighedCatchUomId(RAW_PRODUCT_ID);

		receiver = new ReceiveAsIssuedCoProductReceiver(ppOrderBOMBL, receiveAsIssuedService);
	}

	@Test
	void thirtyPartIssues_areRoundedOnceAtTheEnd()
	{
		// one of 3 wheels weighing 100.001 kg from each of 30 HUs: 30 x 100.001 / 3 = 1000.01 kg raw, x 0.2 / 1.2 = 166.668 kg
		// (166.670 kg if each issue were rounded to 33.334 kg)
		I_PP_Cost_Collector last = null;
		for (int i = 1; i <= 30; i++)
		{
			last = issue(i, "snapshot-" + i);
			weightSnapshot(i, "snapshot-" + i, "100.001");
			storageSnapshot(i, "snapshot-" + i, "3");
			orderQty(last, "1");
		}

		receiver.receiveForIssue(last);

		assertReceived("166.668");
	}

	@Test
	void neverWeighedWheel_countsWithTheNominalQuantity()
	{
		final I_PP_Cost_Collector issue = issue(1, "snapshot-1");
		weightSnapshot(1, "snapshot-1", "0");
		storageSnapshot(1, "snapshot-1", "1");
		orderQty(issue, "1");

		receiver.receiveForIssue(issue);

		assertReceived("5"); // nominal 30 kg x 0.2 / 1.2
	}

	@Test
	void huWithoutWeightNetAttribute_countsWithTheNominalQuantity()
	{
		receiver.receiveForIssue(issue(1, "snapshot-1"));

		assertReceived("5");
	}

	@Test
	void issueWithoutSnapshot_isRefused()
	{
		assertRefused(issue(1, null), "The issue has no HU snapshot");
	}

	@Test
	void snapshotWithoutWeightNet_isRefused()
	{
		final I_M_HU_Attribute huWeightNet = newInstance(I_M_HU_Attribute.class);
		huWeightNet.setM_HU_ID(50 + 1);
		huWeightNet.setM_Attribute_ID(WEIGHT_NET_ID.getRepoId());
		huAttributes.add(huWeightNet);

		assertRefused(issue(1, "snapshot-1"), "The HU snapshot has no WeightNet");
	}

	@Test
	void issueWithoutOrderQty_isRefused()
	{
		final I_PP_Cost_Collector issue = issue(1, "snapshot-1");
		weightSnapshot(1, "snapshot-1", "30.5");
		storageSnapshot(1, "snapshot-1", "1");

		assertRefused(issue, "The issue has no PP_Order_Qty");
	}

	@Test
	void snapshotWithoutQuantity_isRefused()
	{
		final I_PP_Cost_Collector issue = issue(1, "snapshot-1");
		weightSnapshot(1, "snapshot-1", "30.5");
		orderQty(issue, "1");

		assertRefused(issue, "The HU snapshot has no quantity");
	}

	/**
	 * The issue on a BOM line without quantity gets the cost collector type {@link CostCollectorType#MethodChangeVariance} (see {@code PPOrderUtil#isMethodChangeVariance}).
	 */
	@Test
	void issueOnVariantLineWithoutQuantity_countsWithItsRealWeight()
	{
		weighedIssue(1, "6.42", RAW_LINE_ID, CostCollectorType.ComponentIssue);
		final I_PP_Cost_Collector variantIssue = weighedIssue(2, "5.88", VARIANT_LINE_ID, CostCollectorType.MethodChangeVariance);

		receiver.receiveForIssue(variantIssue);

		assertReceived("2.05"); // (6.42 kg + 5.88 kg) x 0.2 / 1.2
	}

	@Test
	void issueOnVariantOfPackingLine_doesNotCount()
	{
		issue(1, "snapshot-1", PACKING_VARIANT_LINE_ID, CostCollectorType.ComponentIssue);
		final I_PP_Cost_Collector rawIssue = weighedIssue(2, "6.42", RAW_LINE_ID, CostCollectorType.ComponentIssue);

		receiver.receiveForIssue(rawIssue);

		assertReceived("1.07"); // 6.42 kg x 0.2 / 1.2
	}

	/**
	 * A usage variance is no issue: it books the open quantity of the line and has no HU.
	 */
	@Test
	void usageVarianceOnRawLine_doesNotCount()
	{
		issue(1, null, RAW_LINE_ID, CostCollectorType.UsageVariance);
		final I_PP_Cost_Collector rawIssue = weighedIssue(2, "6.42", RAW_LINE_ID, CostCollectorType.ComponentIssue);

		receiver.receiveForIssue(rawIssue);

		assertReceived("1.07"); // 6.42 kg x 0.2 / 1.2
	}

	private void assertRefused(final I_PP_Cost_Collector issue, final String expectedMessage)
	{
		assertThatThrownBy(() -> receiver.receiveForIssue(issue))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(expectedMessage);
		verifyNoInteractions(huPPOrderBL);
	}

	private void assertReceived(final String expectedKg)
	{
		final ArgumentCaptor<Quantity> qty = ArgumentCaptor.forClass(Quantity.class);
		verify(receiptProducer).receiveVHU(qty.capture());
		assertThat(qty.getValue().toBigDecimal()).isEqualByComparingTo(expectedKg);
	}

	/** an issue of nominal 30 kg from the HU {@code 50 + index} */
	private I_PP_Cost_Collector issue(final int index, final String snapshotId)
	{
		return issue(index, snapshotId, RAW_LINE_ID, CostCollectorType.ComponentIssue);
	}

	/** an issue of the whole HU {@code 50 + index}, one wheel of the given weight */
	private I_PP_Cost_Collector weighedIssue(final int index, final String weightNet, final int orderBOMLineId, final CostCollectorType costCollectorType)
	{
		final String snapshotId = "snapshot-" + index;
		final I_PP_Cost_Collector issue = issue(index, snapshotId, orderBOMLineId, costCollectorType);
		weightSnapshot(index, snapshotId, weightNet);
		storageSnapshot(index, snapshotId, "1");
		orderQty(issue, "1");
		return issue;
	}

	private I_PP_Cost_Collector issue(final int index, final String snapshotId, final int orderBOMLineId, final CostCollectorType costCollectorType)
	{
		final de.metas.handlingunits.model.I_PP_Cost_Collector issue = newInstance(de.metas.handlingunits.model.I_PP_Cost_Collector.class);
		issue.setPP_Order_ID(ORDER_ID.getRepoId());
		issue.setPP_Order_BOMLine_ID(orderBOMLineId);
		issue.setM_Product_ID(RAW_PRODUCT_ID.getRepoId());
		issue.setC_UOM_ID(kg.getC_UOM_ID());
		issue.setMovementQty(new BigDecimal("30"));
		issue.setCostCollectorType(costCollectorType.getCode());
		issue.setSnapshot_UUID(snapshotId);
		saveRecord(issue);

		issues.add(issue);
		assignments.put(TableRecordReference.of(I_PP_Cost_Collector.Table_Name, issue.getPP_Cost_Collector_ID()), HuId.ofRepoId(50 + index));
		return issue;
	}

	private void weightSnapshot(final int index, final String snapshotId, final String weightNet)
	{
		final I_M_HU_Attribute_Snapshot record = newInstance(I_M_HU_Attribute_Snapshot.class);
		record.setM_HU_ID(50 + index);
		record.setSnapshot_UUID(snapshotId);
		record.setM_Attribute_ID(WEIGHT_NET_ID.getRepoId());
		record.setValueNumber(new BigDecimal(weightNet));
		weightSnapshots.add(record);
	}

	private void storageSnapshot(final int index, final String snapshotId, final String qty)
	{
		final I_M_HU_Storage_Snapshot record = newInstance(I_M_HU_Storage_Snapshot.class);
		record.setM_HU_ID(50 + index);
		record.setSnapshot_UUID(snapshotId);
		record.setM_Product_ID(RAW_PRODUCT_ID.getRepoId());
		record.setC_UOM_ID(each.getC_UOM_ID());
		record.setQty(new BigDecimal(qty));
		storageSnapshots.add(record);
	}

	private void orderQty(final I_PP_Cost_Collector issue, final String qty)
	{
		final I_PP_Order_Qty record = newInstance(I_PP_Order_Qty.class);
		record.setPP_Cost_Collector_ID(issue.getPP_Cost_Collector_ID());
		record.setC_UOM_ID(each.getC_UOM_ID());
		record.setQty(new BigDecimal(qty));
		orderQtys.add(record);
	}

	private static I_C_UOM uom()
	{
		final I_C_UOM uom = newInstance(I_C_UOM.class);
		uom.setStdPrecision(3);
		saveRecord(uom);
		return uom;
	}

	private static I_PP_Order_BOMLine bomLine(
			final int id,
			final ProductId productId,
			final BOMComponentType componentType,
			final BOMComponentIssueMethod issueMethod)
	{
		final I_PP_Order_BOMLine line = newInstance(I_PP_Order_BOMLine.class);
		line.setPP_Order_BOMLine_ID(id);
		line.setM_Product_ID(productId.getRepoId());
		line.setComponentType(componentType.getCode());
		line.setIssueMethod(issueMethod.getCode());
		return line;
	}

	private QtyCalculationsBOMLine calculationLine(
			final int orderBOMLineId,
			final ProductId productId,
			final BOMComponentType componentType,
			final String qtyForOneFinishedGood)
	{
		return QtyCalculationsBOMLine.builder()
				.bomProductId(ProductId.ofRepoId(1))
				.bomProductUOM(kg)
				.componentType(componentType)
				.productId(productId)
				.uom(kg)
				.qtyForOneFinishedGood(new BigDecimal(qtyForOneFinishedGood))
				.orderBOMLineId(PPOrderBOMLineId.ofRepoId(orderBOMLineId))
				.build();
	}
}
