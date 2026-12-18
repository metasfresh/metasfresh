package de.metas.ui.web.pporder.process;

import com.google.common.collect.ImmutableList;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.model.I_PP_Order_Qty;
import de.metas.handlingunits.model.X_M_HU;
import de.metas.quantity.Quantity;
import de.metas.ui.web.handlingunits.HUEditorRowType;
import de.metas.ui.web.pporder.PPOrderLineRow;
import de.metas.ui.web.pporder.PPOrderLineRowId;
import de.metas.ui.web.window.datatypes.DocumentId;
import de.metas.ui.web.window.datatypes.json.JSONLookupValue;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_C_UOM;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.save;
import static org.assertj.core.api.Assertions.assertThat;

/*
 * #%L
 * metasfresh-webui-api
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

/**
 * «HU entfernen» on the receipt candidate rows of the «Produzieren» dialog.
 */
class WEBUI_PP_Order_ReverseCandidateTest
{
	private I_C_UOM uom;

	@BeforeEach
	void init()
	{
		AdempiereTestHelper.get().init();

		uom = newInstance(I_C_UOM.class);
		uom.setUOMSymbol("Ea");
		save(uom);
	}

	private PPOrderLineRow receiptCandidateRow(final boolean candidateProcessed)
	{
		final I_PP_Order_Qty ppOrderQty = newInstance(I_PP_Order_Qty.class);
		ppOrderQty.setPP_Order_ID(1); // dummy; main product receipt, i.e. no BOM line
		ppOrderQty.setM_HU_ID(10);
		ppOrderQty.setProcessed(candidateProcessed);
		save(ppOrderQty);

		return PPOrderLineRow.builderForIssuedOrReceivedHU()
				.attributesSupplier(() -> null)
				.code("code")
				.includedRows(ImmutableList.of())
				.packingInfo("packingInfo")
				.ppOrderQty(ppOrderQty)
				.product(JSONLookupValue.of(35, "product"))
				.quantity(new Quantity(BigDecimal.TEN, uom))
				.rowId(PPOrderLineRowId.ofIssuedOrReceivedHU(DocumentId.of(40), HuId.ofRepoId(10)))
				.type(HUEditorRowType.LU)
				.topLevelHU(true)
				.huStatus(JSONLookupValue.of(candidateProcessed ? X_M_HU.HUSTATUS_Active : X_M_HU.HUSTATUS_Planning, "status"))
				.build();
	}

	@Test
	void notProcessedCandidate_isOffered()
	{
		assertThat(WEBUI_PP_Order_ReverseCandidate.checkPreconditionsApplicable(receiptCandidateRow(false)).isAccepted()).isTrue();
	}

	@Test
	void processedCandidate_isNotOffered()
	{
		assertThat(WEBUI_PP_Order_ReverseCandidate.checkPreconditionsApplicable(receiptCandidateRow(true)).isAccepted()).isFalse();
	}
}
