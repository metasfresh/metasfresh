/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2026 metas GmbH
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

package de.metas.cucumber.stepdefs.pporder;

import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.document.engine.IDocument;
import de.metas.document.engine.IDocumentBL;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.pporder.api.HUPPOrderIssueReceiptCandidatesProcessor;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.X12DE355;
import de.metas.util.Services;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.warehouse.LocatorId;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Steps that close a manufacturing order the way the picking and the maturing code do: the raw material issue, the receipt of the finished good and
 * {@code IPPOrderBL#closeOrder} run in <b>one</b> transaction ({@code ProcessPickingCandidatesCommand}, {@code HUPPOrderBL#issueAndReceiveMaturingHUs}), so the cost
 * collectors they create are not posted yet when the order is closed.
 */
@RequiredArgsConstructor
public class PP_Order_CloseInOneTrx_StepDef
{
	private final ITrxManager trxManager = Services.get(ITrxManager.class);
	private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);
	private final IPPOrderBL ppOrderBL = Services.get(IPPOrderBL.class);
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final IDocumentBL documentBL = Services.get(IDocumentBL.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;
	@NonNull private final M_HU_StepDefData huTable;

	/**
	 * In one transaction: issues the whole handling unit to the BOM line, receives the given quantity of the finished good (virtual HU, into the order's locator)
	 * and closes the order through {@link IPPOrderBL#closeOrder(PPOrderId)}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the HU inputHU is issued to PP_Order_BOMLine inputBomLine, the order ppOrder receives 3 PCE and is closed in one transaction
	 * </pre>
	 *
	 * @param quantityAndUom the quantity of the finished good and its UOM ({@code X12DE355}), e.g. {@code 3 PCE}
	 */
	@And("^the HU (.*) is issued to PP_Order_BOMLine (.*), the order (.*) receives (.*) and is closed in one transaction$")
	public void issue_receive_and_close_in_one_trx(
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier,
			@NonNull final String orderIdentifier,
			@NonNull final String quantityAndUom)
	{
		final I_M_HU hu = huTable.get(huIdentifier);
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);
		final I_PP_Order ppOrder = ppOrderTable.get(orderIdentifier);
		final PPOrderId ppOrderId = PPOrderId.ofRepoId(ppOrder.getPP_Order_ID());
		final Quantity qtyToReceive = parseQuantity(quantityAndUom);
		final LocatorId locatorId = LocatorId.ofRepoId(ppOrder.getM_Warehouse_ID(), ppOrder.getM_Locator_ID());

		trxManager.runInThreadInheritedTrx(() -> {
			huPPOrderBL.createIssueProducer(ppOrderId)
					.considerIssueMethodForQtyToIssueCalculation(false)
					.targetOrderBOMLine(bomLine)
					.createIssue(hu);

			huPPOrderBL.receivingMainProduct(ppOrderId)
					.locatorId(locatorId)
					.receiveVHU(qtyToReceive);

			// the receipt and the issue are processed in this transaction, as the picking and the maturing code do: the cost collectors are created, but not posted yet
			HUPPOrderIssueReceiptCandidatesProcessor.newInstance()
					.setCandidatesToProcessByPPOrderId(ppOrderId)
					.process();

			ppOrderBL.closeOrder(ppOrderId);
		});
	}

	/**
	 * Asserts that the document action Close of the order is refused and that the refusal names the given {@code AD_Message.Value} (the line {@code AD_Message: <value>} of the
	 * exception message): a posting error of the co-product cost distribution has no {@code AD_Message.ErrorCode}. Without the message the step would also pass when the close
	 * failed for an unrelated reason.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And closing the manufacturing order identified by ppOrder fails with AD_Message de.metas.manufacturing.CoProductCostDistributionPercentSum_ExceedsMax
	 * </pre>
	 */
	@And("^closing the manufacturing order identified by (.*) fails with AD_Message (.*)$")
	public void closing_fails_with_AD_Message(
			@NonNull final String orderIdentifier,
			@NonNull final String expectedAdMessage)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(orderIdentifier);
		ppOrder.setDocAction(IDocument.ACTION_Close);

		// the exception message lists the parameter "AD_Message: <AD_Message.Value>" in every language
		assertThatThrownBy(() -> documentBL.processEx(ppOrder, IDocument.ACTION_Close, IDocument.STATUS_Closed))
				.as("closing PP_Order %s must be refused", orderIdentifier)
				.hasMessageContaining("AD_Message: " + expectedAdMessage);
	}

	private Quantity parseQuantity(@NonNull final String quantityAndUom)
	{
		final String[] parts = quantityAndUom.trim().split("\\s+");
		if (parts.length != 2)
		{
			throw new IllegalArgumentException("Expected '<qty> <UOM X12DE355>', e.g. '3 PCE', but got: " + quantityAndUom);
		}
		return Quantity.of(new BigDecimal(parts[0]), uomDAO.getByX12DE355(X12DE355.ofCode(parts[1])));
	}
}
