package de.metas.handlingunits.pporder.api.impl;

import de.metas.business.BusinessTestHelper;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Assignment;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.pporder.api.UpdateDraftReceiptCandidateRequest;
import de.metas.product.ProductId;
import de.metas.uom.CreateUOMConversionRequest;
import de.metas.quantity.Quantity;
import de.metas.uom.UomId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Picking from a draft receipt lowers the receipt candidate. The quantity of the order's HU assignment shall follow,
 * because that's the quantity which will be booked.
 */
class HUPPOrderQtyBL_DraftReceiptQty_Test
{
	private HUPPOrderQtyBL huPPOrderQtyBL;
	private I_C_UOM uomEach;
	private I_C_UOM uomBox;
	private ProductId productId;
	private PPOrderId ppOrderId;
	private int huId;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		huPPOrderQtyBL = new HUPPOrderQtyBL();

		uomEach = BusinessTestHelper.createUomEach();
		uomBox = BusinessTestHelper.createUOM("Box");
		productId = BusinessTestHelper.createProductId("product", uomEach);
		BusinessTestHelper.createUOMConversion(CreateUOMConversionRequest.builder()
				.productId(productId)
				.fromUomId(UomId.ofRepoId(uomEach.getC_UOM_ID()))
				.toUomId(UomId.ofRepoId(uomBox.getC_UOM_ID()))
				.fromToMultiplier(new BigDecimal("0.2"))
				.build());

		final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
		ppOrder.setM_Product_ID(productId.getRepoId());
		ppOrder.setC_UOM_ID(uomEach.getC_UOM_ID());
		saveRecord(ppOrder);
		ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());

		final I_M_HU hu = newInstance(I_M_HU.class);
		saveRecord(hu);
		huId = hu.getM_HU_ID();
	}

	@Test
	void assignmentFollowsTheLoweredDraft()
	{
		createDraftCandidate(uomEach, "45");
		final I_M_HU_Assignment assignment = createAssignment(ppOrderId.getRepoId(), "45");

		pickFromDraft(uomEach, "35");

		assertQty(assignment, "35");
	}

	@Test
	void draftInAnotherUOM_convertedToTheOrdersUOM()
	{
		createDraftCandidate(uomBox, "9");
		final I_M_HU_Assignment assignment = createAssignment(ppOrderId.getRepoId(), "45");

		pickFromDraft(uomBox, "7");

		assertQty(assignment, "35");
	}

	/**
	 * E.g. the candidate of goods picked from a receipt has no assignment to the order; picking from it must work.
	 */
	@Test
	void noAssignmentOfThisOrder_draftLoweredAnyway()
	{
		final I_PP_Order_Qty candidate = createDraftCandidate(uomEach, "45");
		final I_M_HU_Assignment otherOrdersAssignment = createAssignment(ppOrderId.getRepoId() + 1, "45");

		pickFromDraft(uomEach, "35");

		refresh(candidate);
		assertThat(candidate.getQty()).isEqualByComparingTo("35");
		assertQty(otherOrdersAssignment, "45");
	}

	private I_PP_Order_Qty createDraftCandidate(final I_C_UOM uom, final String qty)
	{
		final I_PP_Order_Qty candidate = newInstance(I_PP_Order_Qty.class);
		candidate.setPP_Order_ID(ppOrderId.getRepoId());
		candidate.setM_HU_ID(huId);
		candidate.setM_Product_ID(productId.getRepoId());
		candidate.setC_UOM_ID(uom.getC_UOM_ID());
		candidate.setQty(new BigDecimal(qty));
		saveRecord(candidate);
		return candidate;
	}

	private I_M_HU_Assignment createAssignment(final int recordId, final String qty)
	{
		final I_M_HU_Assignment assignment = newInstance(I_M_HU_Assignment.class);
		assignment.setAD_Table_ID(InterfaceWrapperHelper.getTableId(I_PP_Order.class));
		assignment.setRecord_ID(recordId);
		assignment.setM_HU_ID(huId);
		assignment.setQty(new BigDecimal(qty));
		saveRecord(assignment);
		return assignment;
	}

	private void pickFromDraft(final I_C_UOM uom, final String remainingQty)
	{
		huPPOrderQtyBL.updateDraftReceiptCandidate(UpdateDraftReceiptCandidateRequest.builder()
				.pickingOrderId(ppOrderId)
				.huID(HuId.ofRepoId(huId))
				.qtyReceived(Quantity.of(new BigDecimal(remainingQty), uom))
				.build());
	}

	private static void assertQty(final I_M_HU_Assignment assignment, final String expected)
	{
		refresh(assignment);
		assertThat(assignment.getQty()).isEqualByComparingTo(expected);
	}
}
