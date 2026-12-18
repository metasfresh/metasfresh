package de.metas.handlingunits.pporder.api.impl;

import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_HU_Item;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.model.X_M_HU_Item;
import de.metas.handlingunits.pporder.api.FinishedGoodsReceivedHUsToLabel;
import lombok.NonNull;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.annotation.Nullable;
import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mobile manufacturing step "Print Received HU QR-Codes": each partial receipt shall print only the labels of the HUs
 * that were not printed yet, not every HU received on the production order so far.
 */
class HUPPOrderQtyBL_HULabelPrinted_Test
{
	private HUPPOrderQtyBL huPPOrderQtyBL;
	private PPOrderId ppOrderId;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();
		huPPOrderQtyBL = new HUPPOrderQtyBL();

		final I_PP_Order ppOrder = newInstance(I_PP_Order.class);
		saveRecord(ppOrder);
		ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
	}

	@Test
	void threePartialReceipts_eachPrintReturnsOnlyTheNewLU()
	{
		final HuId lu1 = receive(newTopLevelHU());
		assertThat(printLabels()).containsExactly(lu1);

		final HuId lu2 = receive(newTopLevelHU());
		assertThat(printLabels()).containsExactly(lu2);

		final HuId lu3 = receive(newTopLevelHU());
		assertThat(printLabels()).containsExactly(lu3);
	}

	@Test
	void printAgainWithoutNewReceipt_returnsNothing()
	{
		receive(newTopLevelHU());
		printLabels();

		assertThat(huPPOrderQtyBL.getFinishedGoodsReceivedHUsToLabel(ppOrderId).getHuIds()).isEmpty();
	}

	@Test
	void receivedTU_alsoReturnsItsTopLevelLU()
	{
		final I_M_HU lu = newTopLevelHU();
		final HuId tu = receive(newIncludedHU(lu));

		assertThat(huPPOrderQtyBL.getFinishedGoodsReceivedHUsToLabel(ppOrderId).getHuIds())
				.containsExactlyInAnyOrder(tu, HuId.ofRepoId(lu.getM_HU_ID()));
	}

	@Test
	void draftReceiptsAndIssueLines_areIgnored()
	{
		createCandidate(newTopLevelHU(), false, null); // draft receipt, not processed yet

		final I_PP_Order_BOMLine issueLine = newInstance(I_PP_Order_BOMLine.class);
		saveRecord(issueLine);
		createCandidate(newTopLevelHU(), true, issueLine); // processed issue of a component

		assertThat(huPPOrderQtyBL.getFinishedGoodsReceivedHUsToLabel(ppOrderId).getHuIds()).isEmpty();
	}

	/**
	 * Like the print step: take the HUs to label, then mark them as printed.
	 */
	private Iterable<HuId> printLabels()
	{
		final FinishedGoodsReceivedHUsToLabel husToLabel = huPPOrderQtyBL.getFinishedGoodsReceivedHUsToLabel(ppOrderId);
		huPPOrderQtyBL.markHULabelPrinted(husToLabel);
		return husToLabel.getHuIds();
	}

	private HuId receive(@NonNull final I_M_HU hu)
	{
		createCandidate(hu, true, null);
		return HuId.ofRepoId(hu.getM_HU_ID());
	}

	private void createCandidate(@NonNull final I_M_HU hu, final boolean processed, @Nullable final I_PP_Order_BOMLine bomLine)
	{
		final I_PP_Order_Qty candidate = newInstance(I_PP_Order_Qty.class);
		candidate.setPP_Order_ID(ppOrderId.getRepoId());
		candidate.setPP_Order_BOMLine_ID(bomLine != null ? bomLine.getPP_Order_BOMLine_ID() : -1);
		candidate.setM_HU_ID(hu.getM_HU_ID());
		candidate.setQty(BigDecimal.TEN);
		candidate.setProcessed(processed);
		saveRecord(candidate);
	}

	private static I_M_HU newTopLevelHU()
	{
		final I_M_HU hu = newInstance(I_M_HU.class);
		saveRecord(hu);
		return hu;
	}

	private static I_M_HU newIncludedHU(@NonNull final I_M_HU parent)
	{
		final I_M_HU_Item parentItem = newInstance(I_M_HU_Item.class);
		parentItem.setM_HU_ID(parent.getM_HU_ID());
		parentItem.setItemType(X_M_HU_Item.ITEMTYPE_HandlingUnit);
		saveRecord(parentItem);

		final I_M_HU hu = newInstance(I_M_HU.class);
		hu.setM_HU_Item_Parent_ID(parentItem.getM_HU_Item_ID());
		saveRecord(hu);
		return hu;
	}
}
