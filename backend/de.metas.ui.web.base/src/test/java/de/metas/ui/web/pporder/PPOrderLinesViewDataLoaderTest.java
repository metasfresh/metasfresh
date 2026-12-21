package de.metas.ui.web.pporder;

import de.metas.handlingunits.HUTestHelper;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.handlingunits.reservation.HUReservationService;
import de.metas.quantity.Quantity;
import de.metas.ui.web.view.ASIViewRowAttributesProvider;
import de.metas.ui.web.view.descriptor.SqlViewBinding;
import de.metas.ui.web.window.datatypes.WindowId;
import de.metas.i18n.TranslatableStrings;
import de.metas.util.Services;
import de.metas.ad_reference.ADReferenceService;
import org.compiere.model.I_C_UOM;
import org.compiere.model.I_M_Warehouse;
import org.eevolution.api.PPOrderId;
import org.eevolution.api.PPOrderPlanningStatus;
import org.eevolution.model.I_PP_Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Loader-level test: for a PP_Order with planning status Complete, {@link PPOrderLinesViewDataLoader} must yield the
 * main product's receipt candidate rows (PP_Order_Qty) with the candidate's OWN processed flag, so that a not processed
 * candidate is recognisable and «HU entfernen» ({@link de.metas.ui.web.pporder.process.WEBUI_PP_Order_ReverseCandidate})
 * is offered for it.
 */
public class PPOrderLinesViewDataLoaderTest
{
	private HUTestHelper helper;
	private I_PP_Order ppOrder;

	@BeforeEach
	void init()
	{
		helper = HUTestHelper.newInstanceOutOfTrx();

		// The receipt LU/TU configuration is irrelevant here (it only feeds the packing info text); stub the collaborator.
		final IHUPPOrderBL huPPOrderBL = Mockito.mock(IHUPPOrderBL.class, Mockito.RETURNS_DEEP_STUBS);
		Services.registerService(IHUPPOrderBL.class, huPPOrderBL);

		final I_M_Warehouse warehouse = newInstance(I_M_Warehouse.class);
		save(warehouse);

		ppOrder = newInstance(I_PP_Order.class);
		ppOrder.setM_Product_ID(helper.pTomatoProductId.getRepoId());
		ppOrder.setC_UOM_ID(helper.uomEach.getC_UOM_ID());
		ppOrder.setM_Warehouse_ID(warehouse.getM_Warehouse_ID());
		ppOrder.setPlanningStatus(PPOrderPlanningStatus.COMPLETE.getCode());
		save(ppOrder);
	}

	private PPOrderLineRow loadMainProductCandidateRow(final boolean candidateProcessed)
	{
		final I_M_HU hu = helper.createSingleHU(helper.huDefVirtual, helper.pTomatoProductId, Quantity.of(BigDecimal.TEN, helper.uomEach)).orElseThrow(() -> new AssertionError("no HU created"));
		hu.setHUStatus(candidateProcessed ? X_M_HU.HUSTATUS_Active : X_M_HU.HUSTATUS_Planning);
		save(hu);

		final I_PP_Order_Qty candidate = newInstance(I_PP_Order_Qty.class); // main product => no PP_Order_BOMLine
		candidate.setPP_Order_ID(ppOrder.getPP_Order_ID());
		candidate.setM_HU_ID(hu.getM_HU_ID());
		candidate.setM_Product_ID(helper.pTomatoProductId.getRepoId());
		candidate.setC_UOM_ID(helper.uomEach.getC_UOM_ID());
		candidate.setQty(BigDecimal.TEN);
		candidate.setProcessed(candidateProcessed);
		save(candidate);

		final ADReferenceService adReferenceService = Mockito.mock(ADReferenceService.class);
		Mockito.when(adReferenceService.retrieveListNameTrl(Mockito.anyInt(), Mockito.anyString())).thenReturn("status");
		Mockito.when(adReferenceService.retrieveListNameTranslatableString(Mockito.anyInt(), Mockito.anyString())).thenReturn(TranslatableStrings.constant("status"));

		final PPOrderLinesViewDataLoader loader = PPOrderLinesViewDataLoader.builder(WindowId.of(1))
				.asiAttributesProvider(Mockito.mock(ASIViewRowAttributesProvider.class))
				.huSQLViewBinding(Mockito.mock(SqlViewBinding.class))
				.huReservationService(Mockito.mock(HUReservationService.class))
				.adReferenceService(adReferenceService)
				.build();

		final PPOrderLinesViewData data = loader.retrieveData(PPOrderId.ofRepoId(ppOrder.getPP_Order_ID()));

		assertThat(data.getPlanningStatus()).isEqualTo(PPOrderPlanningStatus.COMPLETE);
		final List<PPOrderLineRow> candidateRows = data.getFinishedGoodRow().getIncludedRows();
		assertThat(candidateRows).hasSize(1);
		return candidateRows.get(0);
	}

	@Test
	void completeOrder_notProcessedCandidate_isNotProcessed()
	{
		assertThat(loadMainProductCandidateRow(false).isProcessed()).isFalse();
	}

	@Test
	void completeOrder_processedCandidate_isProcessed()
	{
		assertThat(loadMainProductCandidateRow(true).isProcessed()).isTrue();
	}
}
