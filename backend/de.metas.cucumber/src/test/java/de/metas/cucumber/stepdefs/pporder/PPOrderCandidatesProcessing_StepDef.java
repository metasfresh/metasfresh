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

import de.metas.handlingunits.pporder.api.HUPPOrderIssueReceiptCandidatesProcessor;
import de.metas.util.Services;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;

/**
 * Processes the receipts and issues of a manufacturing order that were received or issued by hand and are still waiting as candidates
 * ({@code HUPPOrderIssueReceiptCandidatesProcessor}): this creates their {@code PP_Cost_Collector} rows.
 * <p>
 * Steps take no DataTable. Example:
 * <pre>
 * And the not yet processed receipts and issues of PP_Order ppOrder are processed
 * </pre>
 */
@RequiredArgsConstructor
public class PPOrderCandidatesProcessing_StepDef
{
	private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final PP_Order_StepDefData ppOrderTable;

	/**
	 * Processes the receipts and issues that were received or issued by hand but not processed yet, of an order whose planning status is already
	 * Complete (the step {@code complete planning for PP_Order} cannot run a second time: "Already COMPLETE"). Use it to receive again after a cost collector was reversed.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And the not yet processed receipts and issues of PP_Order ppOrder are processed
	 * </pre>
	 */
	@And("^the not yet processed receipts and issues of PP_Order (.*) are processed$")
	public void process_pending_receipts_and_issues(@NonNull final String ppOrderIdentifier)
	{
		final I_PP_Order ppOrder = ppOrderTable.get(ppOrderIdentifier);

		trxManager.runInThreadInheritedTrx(() -> HUPPOrderIssueReceiptCandidatesProcessor.newInstance()
				.setCandidatesToProcessByPPOrderId(PPOrderId.ofRepoId(ppOrder.getPP_Order_ID()))
				.process());
	}
}
