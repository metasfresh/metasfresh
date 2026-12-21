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

package de.metas.cucumber.stepdefs.shipment.pickingterminal;

import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.cucumber.stepdefs.pporder.PP_Order_BOMLine_StepDefData;
import de.metas.cucumber.stepdefs.pporder.PP_Order_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.picking.PackToSpec;
import de.metas.handlingunits.picking.PickFrom;
import de.metas.handlingunits.picking.PickingCandidate;
import de.metas.handlingunits.picking.PickingCandidateIssueToBOMLine;
import de.metas.handlingunits.picking.PickingCandidateRepository;
import de.metas.handlingunits.picking.candidate.commands.ProcessPickingCandidatesCommand;
import de.metas.handlingunits.picking.candidate.commands.ProcessPickingCandidatesRequest;
import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.product.ProductId;
import de.metas.quantity.Quantity;
import de.metas.uom.IUOMDAO;
import de.metas.uom.X12DE355;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.SpringContextHolder;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;

import java.math.BigDecimal;

/**
 * Picks a finished good from a <b>picking order</b> (a manufacturing order that is produced while picking) with the real {@link ProcessPickingCandidatesCommand}:
 * it issues the raw material, receives the finished good and closes the order, all in one transaction.
 */
@RequiredArgsConstructor
public class PickingFromPickingOrder_StepDef
{
	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final PickingCandidateRepository pickingCandidateRepository = SpringContextHolder.instance.getBean(PickingCandidateRepository.class);
	private final InventoryService inventoryService = SpringContextHolder.instance.getBean(InventoryService.class);

	@NonNull private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	@NonNull private final M_HU_StepDefData huTable;
	@NonNull private final PP_Order_StepDefData ppOrderTable;
	@NonNull private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;

	/**
	 * Creates a picking candidate that picks from the given picking order and processes it: the HU is issued to the BOM line, the picked quantity of the
	 * finished good is received (virtual HU) and the order is closed.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the shipment schedule of the finished good<br>
	 * <b>PP_Order_ID</b> — (required, identifier-ref) the picking order<br>
	 * <b>PP_Order_BOMLine_ID</b> — (required, identifier-ref) the BOM line the raw material is issued to<br>
	 * <b>M_HU_ID</b> — (required, identifier-ref) the HU the raw material is issued from<br>
	 * <b>QtyPicked</b> — (required) quantity of the finished good and its UOM (X12DE355), e.g. {@code 3 PCE}<br>
	 * <b>QtyToIssue</b> — (required) quantity of the raw material and its UOM (X12DE355), e.g. {@code 90 KGM}<br>
	 * @cucumber.example <pre>
	 * And the following qty is picked from the picking order
	 *   | M_ShipmentSchedule_ID | PP_Order_ID | PP_Order_BOMLine_ID | M_HU_ID | QtyPicked | QtyToIssue |
	 *   | sched1                | ppOrder     | inputBomLine        | inputHU | 3 PCE     | 90 KGM     |
	 * </pre>
	 */
	@And("the following qty is picked from the picking order")
	public void pick_from_picking_order(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_M_ShipmentSchedule shipmentSchedule = row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID).lookupNotNullIn(shipmentScheduleTable);
			final I_PP_Order pickingOrder = row.getAsIdentifier(I_PP_Order.COLUMNNAME_PP_Order_ID).lookupNotNullIn(ppOrderTable);
			final I_PP_Order_BOMLine bomLine = row.getAsIdentifier(I_PP_Order_BOMLine.COLUMNNAME_PP_Order_BOMLine_ID).lookupNotNullIn(ppOrderBOMLineTable);
			final I_M_HU hu = row.getAsIdentifier(I_M_HU.COLUMNNAME_M_HU_ID).lookupNotNullIn(huTable);

			final PickingCandidate pickingCandidate = PickingCandidate.builder()
					.shipmentScheduleId(ShipmentScheduleId.ofRepoId(shipmentSchedule.getM_ShipmentSchedule_ID()))
					.pickFrom(PickFrom.ofPickingOrderId(PPOrderId.ofRepoId(pickingOrder.getPP_Order_ID())))
					.qtyPicked(parseQuantity(row.getAsString("QtyPicked")))
					.packToSpec(PackToSpec.VIRTUAL)
					.issueToPickingOrder(PickingCandidateIssueToBOMLine.builder()
							.issueToOrderBOMLineId(PPOrderBOMLineId.ofRepoId(bomLine.getPP_Order_BOMLine_ID()))
							.issueFromHUId(HuId.ofRepoId(hu.getM_HU_ID()))
							.productId(ProductId.ofRepoId(bomLine.getM_Product_ID()))
							.qtyToIssue(parseQuantity(row.getAsString("QtyToIssue")))
							.build())
					.build();
			pickingCandidateRepository.save(pickingCandidate);

			ProcessPickingCandidatesCommand.builder()
					.pickingCandidateRepository(pickingCandidateRepository)
					.inventoryService(inventoryService)
					.request(ProcessPickingCandidatesRequest.builder()
							.pickingCandidateId(pickingCandidate.getId())
							.build())
					.build()
					.execute();
		});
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
