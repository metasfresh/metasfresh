/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2021 metas GmbH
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
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.hu.M_HU_StepDefData;
import de.metas.cucumber.stepdefs.pporder.PP_Order_BOMLine_StepDefData;
import de.metas.cucumber.stepdefs.pporder.PP_Order_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.M_ShipmentSchedule_StepDefData;
import de.metas.cucumber.stepdefs.shipmentschedule.ShipmentScheduleRecomputeRaceHarness;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import de.metas.handlingunits.HuId;
import de.metas.handlingunits.inventory.InventoryService;
import de.metas.handlingunits.model.I_M_HU;
import de.metas.handlingunits.model.I_M_Picking_Candidate;
import de.metas.handlingunits.model.I_M_ShipmentSchedule_QtyPicked;
import de.metas.handlingunits.picking.PackToSpec;
import de.metas.handlingunits.picking.PickFrom;
import de.metas.handlingunits.picking.PickingCandidate;
import de.metas.handlingunits.picking.PickingCandidateId;
import de.metas.handlingunits.picking.PickingCandidateIssueToBOMLine;
import de.metas.handlingunits.picking.PickingCandidateRepository;
import de.metas.handlingunits.picking.PickingCandidateService;
import de.metas.handlingunits.picking.PickingCandidateStatus;
import de.metas.handlingunits.picking.candidate.commands.ProcessPickingCandidatesCommand;
import de.metas.handlingunits.picking.candidate.commands.ProcessPickingCandidatesRequest;
import de.metas.handlingunits.picking.slot.IHUPickingSlotBL;
import de.metas.inout.ShipmentScheduleId;
import de.metas.product.ProductId;
import de.metas.uom.IUOMDAO;
import de.metas.uom.UomId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.SpringContextHolder;
import org.eevolution.api.PPOrderBOMLineId;
import org.eevolution.api.PPOrderId;
import org.eevolution.model.I_PP_Order;
import org.eevolution.model.I_PP_Order_BOMLine;
import com.google.common.collect.ImmutableSet;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static de.metas.cucumber.stepdefs.StepDefConstants.TABLECOLUMN_IDENTIFIER;
import static de.metas.handlingunits.model.I_M_Picking_Candidate.COLUMNNAME_M_HU_ID;
import static de.metas.handlingunits.model.I_M_Picking_Candidate.COLUMNNAME_M_ShipmentSchedule_ID;
import static de.metas.handlingunits.model.X_M_Picking_Candidate.APPROVALSTATUS_Approved;
import static de.metas.handlingunits.model.X_M_Picking_Candidate.PICKSTATUS_Picked;
import static de.metas.handlingunits.model.X_M_Picking_Candidate.STATUS_InProgress;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class Picking_Terminal_StepDef
{
	private final M_ShipmentSchedule_StepDefData shipmentScheduleTable;
	private final M_HU_StepDefData huTable;
	private final ShipmentScheduleRecomputeRaceHarness recomputeRaceHarness;
	private final PP_Order_StepDefData ppOrderTable;
	private final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable;

	private final IUOMDAO uomDAO = Services.get(IUOMDAO.class);
	private final PickingCandidateRepository pickingCandidateRepository = SpringContextHolder.instance.getBean(PickingCandidateRepository.class);
	private final PickingCandidateService pickingCandidateService = SpringContextHolder.instance.getBean(PickingCandidateService.class);
	private final IHUPickingSlotBL huPickingSlotBL = Services.get(IHUPickingSlotBL.class);
	private final InventoryService inventoryService = SpringContextHolder.instance.getBean(InventoryService.class);
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	public Picking_Terminal_StepDef(
			@NonNull final M_ShipmentSchedule_StepDefData shipmentScheduleTable,
			@NonNull final M_HU_StepDefData huTable,
			@NonNull final ShipmentScheduleRecomputeRaceHarness recomputeRaceHarness,
			@NonNull final PP_Order_StepDefData ppOrderTable,
			@NonNull final PP_Order_BOMLine_StepDefData ppOrderBOMLineTable)
	{
		this.shipmentScheduleTable = shipmentScheduleTable;
		this.huTable = huTable;
		this.recomputeRaceHarness = recomputeRaceHarness;
		this.ppOrderTable = ppOrderTable;
		this.ppOrderBOMLineTable = ppOrderBOMLineTable;
	}

	@And("the following qty is picked")
	public void pickQty(@NonNull final DataTable dataTable)
	{
		pickQty(dataTable.asMaps().get(0));
	}

	/**
	 * Picks like {@code the following qty is picked}, but keeps the pick's transaction open while the pending shipment schedule recompute pass runs;
	 * the transaction is committed after the pass. Requires the paused recompute queues.
	 * While the transaction is open, asserts that the pick is not visible outside: the schedule has no new {@code M_ShipmentSchedule_QtyPicked} row.
	 * <p>
	 * The real trigger: a regular pick of an HU for a shipment schedule ({@code ProcessPickingCandidatesCommand}) saves the
	 * {@code M_ShipmentSchedule_QtyPicked} row in the pick's transaction; the transaction commits at an arbitrary moment in relation
	 * to a recompute pass. The held transaction makes that moment deterministic.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns Same as {@code the following qty is picked}<br>
	 *   <b>M_ShipmentSchedule_ID.Identifier</b> -- (required) the shipment schedule to pick for<br>
	 *   <b>M_HU_ID.Identifier</b> -- (required) the HU to pick from<br>
	 *   <b>QtyPicked</b> -- (required) picked quantity
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, M_HU_StepDefData<br>
	 *   Given the shipment schedule recompute queues are paused
	 * @cucumber.example
	 * <pre>
	 * And the following qty is picked while the pending shipment schedule recompute runs before the pick is committed
	 *   | M_ShipmentSchedule_ID.Identifier | M_HU_ID.Identifier | QtyPicked |
	 *   | ss_1                             | hu_1               | 10        |
	 * </pre>
	 */
	@And("the following qty is picked while the pending shipment schedule recompute runs before the pick is committed")
	public void pickQtyWhilePendingRecomputeRuns(@NonNull final DataTable dataTable) throws InterruptedException
	{
		final Map<String, String> row = dataTable.asMaps().get(0);
		final String shipmentScheduleIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + "." + TABLECOLUMN_IDENTIFIER);
		final int shipmentScheduleId = shipmentScheduleTable.get(shipmentScheduleIdentifier).getM_ShipmentSchedule_ID();
		final int qtyPickedCountBefore = countQtyPickedOutOfTrx(shipmentScheduleId);

		recomputeRaceHarness.runInTransactionCommittedAfterRecompute(
				() -> {
					pickQty(row);
					return null;
				},
				() -> assertThat(countQtyPickedOutOfTrx(shipmentScheduleId))
						.as("M_ShipmentSchedule_QtyPicked of %s visible outside the pick's transaction (the pick must not commit before the recompute pass ran)", shipmentScheduleIdentifier)
						.isEqualTo(qtyPickedCountBefore));
	}

	private int countQtyPickedOutOfTrx(final int shipmentScheduleId)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_M_ShipmentSchedule_QtyPicked.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_M_ShipmentSchedule_QtyPicked.COLUMNNAME_M_ShipmentSchedule_ID, shipmentScheduleId)
				.create()
				.count();
	}

	private void pickQty(@NonNull final Map<String, String> row)
	{
		final String shipmentScheduleIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + "." + TABLECOLUMN_IDENTIFIER);
		final de.metas.inoutcandidate.model.I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);

		final String huIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_HU.COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);
		final I_M_HU hu = huTable.get(huIdentifier);

		final BigDecimal qtyPicked = DataTableUtil.extractBigDecimalForColumnName(row, I_M_Picking_Candidate.COLUMNNAME_QtyPicked);

		final I_M_Picking_Candidate pickingCandidate = InterfaceWrapperHelper.newInstance(I_M_Picking_Candidate.class);
		pickingCandidate.setStatus(STATUS_InProgress);
		pickingCandidate.setPickStatus(PICKSTATUS_Picked);
		pickingCandidate.setApprovalStatus(APPROVALSTATUS_Approved);
		pickingCandidate.setPickFrom_HU_ID(hu.getM_HU_ID());
		pickingCandidate.setQtyPicked(qtyPicked);
		pickingCandidate.setM_ShipmentSchedule_ID(shipmentSchedule.getM_ShipmentSchedule_ID());
		pickingCandidate.setC_UOM_ID(UomId.EACH.getRepoId());
		pickingCandidate.setPackTo_HU_PI_ID(101);

		saveRecord(pickingCandidate);

		final ProcessPickingCandidatesCommand processPickingCandidatesCommand = ProcessPickingCandidatesCommand.builder()
				.pickingCandidateRepository(pickingCandidateRepository)
				.inventoryService(inventoryService)
				.request(ProcessPickingCandidatesRequest.builder()
								 .pickingCandidateId(PickingCandidateId.ofRepoId(pickingCandidate.getM_Picking_Candidate_ID()))
								 .build())
				.build();

		processPickingCandidatesCommand.execute();
	}

	/**
	 * Creates a picking candidate that picks from the given <b>picking order</b> (a manufacturing order that is produced while picking) and processes it with the real
	 * {@link ProcessPickingCandidatesCommand}: the HU is issued to the BOM line, the picked quantity of the finished good is received (virtual HU) and the order is closed,
	 * all in one transaction.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the shipment schedule of the finished good<br>
	 * <b>PP_Order_ID</b> — (required, identifier-ref) the picking order<br>
	 * <b>PP_Order_BOMLine_ID</b> — (required, identifier-ref) the BOM line the raw material is issued to<br>
	 * <b>M_HU_ID</b> — (required, identifier-ref) the HU the raw material is issued from<br>
	 * <b>QtyPicked</b> — (required) quantity of the finished good and its UOM (X12DE355), e.g. {@code 3 PCE}<br>
	 * <b>QtyToIssue</b> — (required) quantity of the raw material and its UOM (X12DE355), e.g. {@code 90 KGM}<br>
	 * @cucumber.depends StepDefData: M_ShipmentSchedule_StepDefData, M_HU_StepDefData, PP_Order_StepDefData, PP_Order_BOMLine_StepDefData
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
					.qtyPicked(row.getAsQuantity("QtyPicked", null, uomDAO::getByX12DE355))
					.packToSpec(PackToSpec.VIRTUAL)
					.issueToPickingOrder(PickingCandidateIssueToBOMLine.builder()
							.issueToOrderBOMLineId(PPOrderBOMLineId.ofRepoId(bomLine.getPP_Order_BOMLine_ID()))
							.issueFromHUId(HuId.ofRepoId(hu.getM_HU_ID()))
							.productId(ProductId.ofRepoId(bomLine.getM_Product_ID()))
							.qtyToIssue(row.getAsQuantity("QtyToIssue", null, uomDAO::getByX12DE355))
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

	/**
	 * Creates one {@code M_Picking_Candidate} per row, picking from the given HU for the given shipment schedule.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_HU_ID</b> — (required, identifier-ref) the HU to pick from<br>
	 * <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the shipment schedule to pick for<br>
	 * <b>QtyPicked</b> — (required) picked quantity<br>
	 * <b>Status</b> — (required) candidate status, e.g. IP<br>
	 * <b>PickStatus</b> — (required) pick status, e.g. P<br>
	 * <b>ApprovalStatus</b> — (required) approval status, e.g. ?<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_ShipmentSchedule_StepDefData
	 * @cucumber.example <pre>
	 * And create M_PickingCandidate for M_HU
	 *   | M_HU_ID | M_ShipmentSchedule_ID | QtyPicked | Status | PickStatus | ApprovalStatus |
	 *   | hu_1    | shipmentSchedule_1    | 10        | IP     | P          | ?              |
	 * </pre>
	 */
	@And("create M_PickingCandidate for M_HU")
	public void create_M_PickingCandidate_for_M_HU(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final I_M_ShipmentSchedule shipmentSchedule = row.getAsIdentifier(I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID).lookupNotNullIn(shipmentScheduleTable);
			final I_M_HU hu = row.getAsIdentifier(I_M_HU.COLUMNNAME_M_HU_ID).lookupNotNullIn(huTable);

			final I_M_Picking_Candidate pickingCandidate = InterfaceWrapperHelper.newInstance(I_M_Picking_Candidate.class);
			pickingCandidate.setStatus(row.getAsString(I_M_Picking_Candidate.COLUMNNAME_Status));
			pickingCandidate.setPickStatus(row.getAsString(I_M_Picking_Candidate.COLUMNNAME_PickStatus));
			pickingCandidate.setApprovalStatus(row.getAsString(I_M_Picking_Candidate.COLUMNNAME_ApprovalStatus));
			pickingCandidate.setPickFrom_HU_ID(hu.getM_HU_ID());
			pickingCandidate.setQtyPicked(row.getAsBigDecimal(I_M_Picking_Candidate.COLUMNNAME_QtyPicked));
			pickingCandidate.setM_ShipmentSchedule_ID(shipmentSchedule.getM_ShipmentSchedule_ID());
			pickingCandidate.setC_UOM_ID(UomId.EACH.getRepoId());

			saveRecord(pickingCandidate);
		});
	}

	/**
	 * Processes the picking of each row's HU for the row's shipment schedule.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns <b>M_HU_ID</b> — (required, identifier-ref) the picked HU<br>
	 * <b>M_ShipmentSchedule_ID</b> — (required, identifier-ref) the shipment schedule it was picked for<br>
	 * <b>ErrorMessage</b> — (optional) expected error message; the processing must fail with it<br>
	 * @cucumber.depends StepDefData: M_HU_StepDefData, M_ShipmentSchedule_StepDefData
	 * @cucumber.example <pre>
	 * And process picking
	 *   | M_HU_ID | M_ShipmentSchedule_ID |
	 *   | hu_1    | shipmentSchedule_1    |
	 * </pre>
	 */
	@And("process picking")
	public void process_picking(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(row -> {
			final ImmutableSet<HuId> huIds = row.getAsIdentifier(COLUMNNAME_M_HU_ID)
					.toCommaSeparatedList()
					.stream()
					.map(id -> HuId.ofRepoId(id.lookupNotNullIn(huTable).getM_HU_ID()))
					.collect(ImmutableSet.toImmutableSet());

			final String errorMessage = row.getAsOptionalString("ErrorMessage").orElse(null);

			row.getAsIdentifier(COLUMNNAME_M_ShipmentSchedule_ID)
					.toCommaSeparatedList()
					.forEach(ssId -> {
						final I_M_ShipmentSchedule ss = ssId.lookupNotNullIn(shipmentScheduleTable);
						try
						{
							pickingCandidateService.processForHUIds(huIds, ShipmentScheduleId.ofRepoId(ss.getM_ShipmentSchedule_ID()));
							assertThat(errorMessage).as("ErrorMessage should be null if processForHUIds() finished with no error!").isNull();
						}
						catch (final Exception e)
						{
							if (errorMessage == null)
							{
								throw new AdempiereException(e);
							}
							assertThat(e.getMessage()).contains(errorMessage);
						}
					});
		});
	}

	@And("^validate M_HUs are available to pick for shipmentSchedule identified by (.*)$")
	public void validate_M_HUs_available_to_pick_for_SS(@NonNull final String shipmentScheduleIdentifier, @NonNull final DataTable table)
	{
		final I_M_ShipmentSchedule shipmentSchedule = InterfaceWrapperHelper.create(shipmentScheduleTable.get(shipmentScheduleIdentifier), I_M_ShipmentSchedule.class);
		assertThat(shipmentSchedule).isNotNull();

		final IHUPickingSlotBL.PickingHUsQuery query = IHUPickingSlotBL.PickingHUsQuery.builder()
				.onlyTopLevelHUs(false)
				.onlyIfAttributesMatchWithShipmentSchedules(true)
				.shipmentSchedule(shipmentSchedule)
				.build();

		final List<I_M_HU> availableHUsToPick = huPickingSlotBL.retrieveAvailableHUsToPick(query);
		assertThat(availableHUsToPick).isNotNull();

		final List<Map<String, String>> rows = table.asMaps();
		assertThat(availableHUsToPick).hasSameSizeAs(rows);

		for (int huIndex = 0; huIndex < availableHUsToPick.size(); huIndex++)
		{
			final I_M_HU actualHU = availableHUsToPick.get(huIndex);
			final Map<String, String> expectedHU = rows.get(huIndex);

			final String huIdentifier = DataTableUtil.extractStringForColumnName(expectedHU, I_M_HU.COLUMNNAME_M_HU_ID + "." + TABLECOLUMN_IDENTIFIER);
			final I_M_HU hu = huTable.get(huIdentifier);
			assertThat(hu).isNotNull();

			assertThat(actualHU.getM_HU_ID()).isEqualTo(hu.getM_HU_ID());
		}
	}

	@And("^validate that there are no M_HUs available to pick for shipmentSchedule identified by (.*)$")
	public void validate_no_M_HUs_available_to_pick_for_ShipmentSchedule(@NonNull final String shipmentScheduleIdentifier)
	{
		final I_M_ShipmentSchedule shipmentSchedule = InterfaceWrapperHelper.create(shipmentScheduleTable.get(shipmentScheduleIdentifier), I_M_ShipmentSchedule.class);
		assertThat(shipmentSchedule).isNotNull();

		final IHUPickingSlotBL.PickingHUsQuery query = IHUPickingSlotBL.PickingHUsQuery.builder()
				.onlyTopLevelHUs(false)
				.onlyIfAttributesMatchWithShipmentSchedules(true)
				.shipmentSchedule(shipmentSchedule)
				.build();

		final List<I_M_HU> availableHUsToPick = huPickingSlotBL.retrieveAvailableHUsToPick(query);
		assertThat(availableHUsToPick).isEmpty();
	}

	@And("unprocess picking candidates for shipment schedule")
	public void unprocess_picking_candidates(@NonNull final DataTable dataTable)
	{
		final List<Map<String, String>> rows = dataTable.asMaps();
		for (final Map<String, String> row : rows)
		{
			final String shipmentScheduleIdentifier = DataTableUtil.extractStringForColumnName(row, I_M_ShipmentSchedule.COLUMNNAME_M_ShipmentSchedule_ID + "." + TABLECOLUMN_IDENTIFIER);
			final de.metas.inoutcandidate.model.I_M_ShipmentSchedule shipmentSchedule = shipmentScheduleTable.get(shipmentScheduleIdentifier);

			final ShipmentScheduleId shipmentScheduleId = ShipmentScheduleId.ofRepoId(shipmentSchedule.getM_ShipmentSchedule_ID());

			final List<PickingCandidate> pickingCandidates = pickingCandidateRepository.getByShipmentScheduleIdsAndStatus(
					ImmutableSet.of(shipmentScheduleId),
					PickingCandidateStatus.Processed);

			assertThat(pickingCandidates)
					.as("Expected processed picking candidates for shipment schedule " + shipmentScheduleIdentifier)
					.isNotEmpty();

			final ImmutableSet<PickingCandidateId> pickingCandidateIds = pickingCandidates.stream()
					.map(PickingCandidate::getId)
					.collect(ImmutableSet.toImmutableSet());

			pickingCandidateService.unprocess(pickingCandidateIds);
		}
	}
}
