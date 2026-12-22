/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2022 metas GmbH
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
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.allocation.transfer.HUTransformService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.pporder.api.HUPPOrderIssueProducer;
import de.metas.handlingunits.pporder.api.IHUPPOrderBL;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.X12DE355;
import de.metas.util.Services;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.trx.api.ITrxManager;
import org.adempiere.exceptions.AdempiereException;

import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order_BOMLine;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

/** Steps for issuing handling units to a manufacturing order's BOM lines. */
@RequiredArgsConstructor
public class ProductionIssue_StepDef
{
	private final IHUPPOrderBL huPPOrderBL = Services.get(IHUPPOrderBL.class);
	@NonNull private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	@NonNull private final ITrxManager trxManager = Services.get(ITrxManager.class);

	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;
	@NonNull private final M_HU_StepDefData huTable;

	@And("^validate no M_HUs available to be issued for bomLine identified by (.*)$")
	public void validate_no_hu_available_to_issue(@NonNull final String bomLineIdentifier)
	{
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);

		final List<HuId> availableHUs = huPPOrderBL.retrieveAvailableToIssue(bomLine);

		assertThat(availableHUs.size()).isEqualTo(0);
	}

	/**
	 * Whole-HU issue as the production desktop does it: {@code considerIssueMethodForQtyToIssueCalculation(false)}
	 * takes the HU's on-hand quantity as-is, so the BOM line's requirement does not cap it.
	 */
	@And("^the handling unit identified by (.*) is issued whole to PP_Order_BOMLine (.*)$")
	public void issue_whole_hu_to_bom_line(
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier)
	{
		issueToBOMLine(huIdentifier, bomLineIdentifier, null);
	}

	/**
	 * Whole-HU issue that is refused: asserts the error code (the {@code AD_Message.ErrorCode}, else the {@code AD_Message.Value}) of the refusal.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And issuing the handling unit identified by cheeseHU to PP_Order_BOMLine cheeseBomLine fails with error code RECEIVE_AS_ISSUED_NO_UOM_CONVERSION
	 * </pre>
	 */
	@And("^issuing the handling unit identified by (.*) to PP_Order_BOMLine (.*) fails with error code (.*)$")
	public void issue_whole_hu_to_bom_line_fails(
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier,
			@NonNull final String expectedErrorCode)
	{
		assertThatThrownBy(() -> issueToBOMLine(huIdentifier, bomLineIdentifier, null))
				.as("issue of %s to %s must be refused", huIdentifier, bomLineIdentifier)
				.satisfies(ex -> assertThat(AdempiereException.extractErrorCodeOrNull(ex)).as("error code of %s", ex).isEqualTo(expectedErrorCode));
	}

	/**
	 * Issues only the given quantity (in the given UOM, by X12DE355) of the handling unit to the order line; the rest stays in the HU.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And 4 KGM of the handling unit identified by reworkHU1 are issued to PP_Order_BOMLine reworkInputLine
	 * </pre>
	 */
	@And("^(\\S+) (\\S+) of the handling unit identified by (\\S+) are issued to PP_Order_BOMLine (\\S+)$")
	public void issue_part_of_hu_to_bom_line(
			@NonNull final String qty,
			@NonNull final String uomCode,
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier)
	{
		final Quantity qtyToIssue = Quantity.of(new BigDecimal(qty), uomDAO.getByX12DE355(X12DE355.ofCode(uomCode)));
		issueToBOMLine(huIdentifier, bomLineIdentifier, qtyToIssue);
	}

	/**
	 * Issues the given quantity as the mobile manufacturing app does it ({@code PPOrderIssueScheduleService#issue}): the quantity is split off to a new CU, which is then issued whole.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * And 2 PCE are split off the handling unit identified by wheelHU1 and issued to PP_Order_BOMLine wheelBomLine
	 * </pre>
	 */
	@And("^(\\S+) (\\S+) are split off the handling unit identified by (\\S+) and issued to PP_Order_BOMLine (\\S+)$")
	public void split_off_and_issue_to_bom_line(
			@NonNull final String qty,
			@NonNull final String uomCode,
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier)
	{
		final Quantity qtyToIssue = Quantity.of(new BigDecimal(qty), uomDAO.getByX12DE355(X12DE355.ofCode(uomCode)));
		final I_M_HU hu = huTable.get(huIdentifier);
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);

		trxManager.runInThreadInheritedTrx(() -> huPPOrderBL.createIssueProducer(PPOrderId.ofRepoId(bomLine.getPP_Order_ID()))
				.fixedQtyToIssue(qtyToIssue)
				.processCandidates(HUPPOrderIssueProducer.ProcessIssueCandidatesPolicy.ALWAYS)
				.createIssues(HUTransformService.newInstance()
						.husToNewCUs(HUTransformService.HUsToNewCUsRequest.builder()
								.sourceHU(hu)
								.productId(ProductId.ofRepoId(bomLine.getM_Product_ID()))
								.qtyCU(qtyToIssue)
								.build())
						.getNewCUs()));
	}

	/** @param qtyToIssue the quantity to issue; {@code null} issues the whole HU */
	private void issueToBOMLine(
			@NonNull final String huIdentifier,
			@NonNull final String bomLineIdentifier,
			@Nullable final Quantity qtyToIssue)
	{
		final I_M_HU hu = huTable.get(huIdentifier);
		final I_PP_Order_BOMLine bomLine = ppOrderBOMLineTable.get(bomLineIdentifier);

		final HUPPOrderIssueProducer issueProducer = huPPOrderBL.createIssueProducer(PPOrderId.ofRepoId(bomLine.getPP_Order_ID()))
				.considerIssueMethodForQtyToIssueCalculation(false)
				.fixedQtyToIssue(qtyToIssue)
				.targetOrderBOMLine(bomLine);

		issueProducer.createIssue(hu);
	}
}
