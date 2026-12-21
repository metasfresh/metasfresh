package de.metas.handlingunits.pporder.api.impl;

import de.metas.handlingunits.IHUAssignmentDAO;
import de.metas.handlingunits.IHandlingUnitsBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.pporder.api.IHUPPOrderQtyBL;
import de.metas.material.planning.pporder.IPPOrderBOMBL;
import de.metas.material.planning.pporder.ReceiveAsIssuedService;
import de.metas.product.IProductBL;
import de.metas.uom.IUOMConversionBL;
import de.metas.uom.IUOMDAO;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.eevolution.api.BOMComponentIssueMethod;
import org.eevolution.api.IPPCostCollectorDAO;
import org.eevolution.api.IPPOrderBL;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Cost_Collector;
import org.eevolution.model.I_PP_Order_BOMLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * An issue on an order that has no BOM line with issue method "Receive as issued" (all orders of all customers that do not use the feature)
 * must not load the order or compute the quantities per finished good: that read can throw (e.g. a missing UOM conversion of a percentage line).
 */
class ReceiveAsIssuedCoProductReceiverTest
{
	private static final int ORDER_ID = 1000;
	private static final int ISSUED_LINE_ID = 2000;

	private IPPOrderBOMBL ppOrderBOMBL;
	private IPPOrderBL ppOrderBL;
	private IHUPPOrderBL huPPOrderBL;
	private IPPCostCollectorDAO ppCostCollectorDAO;
	private ReceiveAsIssuedCoProductReceiver receiver;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		ppOrderBOMBL = mock(IPPOrderBOMBL.class);
		ppOrderBL = mock(IPPOrderBL.class);
		huPPOrderBL = mock(IHUPPOrderBL.class);
		ppCostCollectorDAO = mock(IPPCostCollectorDAO.class);
		Services.registerService(IPPOrderBOMBL.class, ppOrderBOMBL);
		Services.registerService(IPPOrderBL.class, ppOrderBL);
		Services.registerService(IHUPPOrderBL.class, huPPOrderBL);
		Services.registerService(IHUPPOrderQtyBL.class, mock(IHUPPOrderQtyBL.class));
		Services.registerService(IHandlingUnitsBL.class, mock(IHandlingUnitsBL.class));
		Services.registerService(IHUAssignmentDAO.class, mock(IHUAssignmentDAO.class));
		Services.registerService(IProductBL.class, mock(IProductBL.class));
		Services.registerService(IUOMConversionBL.class, mock(IUOMConversionBL.class));
		Services.registerService(IUOMDAO.class, mock(IUOMDAO.class));
		Services.registerService(IPPCostCollectorDAO.class, ppCostCollectorDAO);
		receiver = new ReceiveAsIssuedCoProductReceiver(mock(ReceiveAsIssuedService.class));
	}

	private static I_PP_Cost_Collector issue()
	{
		final I_PP_Cost_Collector cc = mock(I_PP_Cost_Collector.class);
		when(cc.getPP_Order_ID()).thenReturn(ORDER_ID);
		when(cc.getPP_Order_BOMLine_ID()).thenReturn(ISSUED_LINE_ID);
		return cc;
	}

	private static I_PP_Order_BOMLine bomLine(final String issueMethod)
	{
		final I_PP_Order_BOMLine line = mock(I_PP_Order_BOMLine.class);
		when(line.getIssueMethod()).thenReturn(issueMethod);
		return line;
	}

	@Test
	void orderWithoutReceiveAsIssuedLine_doesNotLoadOrderNorQuantities()
	{
		final List<I_PP_Order_BOMLine> bomLines = Arrays.asList(bomLine(BOMComponentIssueMethod.Issue.getCode()), bomLine(null));
		when(ppOrderBOMBL.getOrderBOMLines(PPOrderId.ofRepoId(ORDER_ID))).thenReturn(bomLines);

		receiver.receiveForIssue(issue());

		verify(ppOrderBL, never()).getById(any(PPOrderId.class));
		verify(ppOrderBOMBL, never()).getQtyCalculationsBOM(any());
		verifyNoInteractions(huPPOrderBL, ppCostCollectorDAO);
	}
}
