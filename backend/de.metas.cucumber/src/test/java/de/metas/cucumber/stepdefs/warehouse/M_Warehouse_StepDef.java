/*
 * #%L
 * de.metas.cucumber
 * %%
 * Copyright (C) 2023 metas GmbH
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

package de.metas.cucumber.stepdefs.warehouse;

import com.google.common.collect.ImmutableSet;
import de.metas.bpartner.BPartnerId;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.common.util.CoalesceUtil;
import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.C_BPartner_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.M_Locator_StepDefData;
import de.metas.cucumber.stepdefs.StepDefConstants;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.cucumber.stepdefs.context.TestContext;
import de.metas.cucumber.stepdefs.distribution.DD_NetworkDistribution_StepDefData;
import de.metas.cucumber.stepdefs.resource.S_Resource_StepDefData;
import de.metas.handlingunits.model.I_M_Warehouse;
import de.metas.product.ResourceId;
import de.metas.util.OptionalBoolean;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.ICompositeQueryUpdater;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.ad.dao.IQueryBuilder;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.warehouse.WarehouseId;
import org.adempiere.warehouse.api.CreateWarehousePickingGroupRequest;
import org.adempiere.warehouse.api.IWarehouseBL;
import org.compiere.model.I_C_BPartner_Location;
import org.compiere.model.I_M_Locator;
import org.compiere.model.I_M_Warehouse_PickingGroup;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.adempiere.model.InterfaceWrapperHelper.COLUMNNAME_IsActive;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.compiere.model.I_M_Warehouse.COLUMNNAME_IsIssueWarehouse;
import static org.compiere.model.I_M_Warehouse.COLUMNNAME_IsPickingWarehouse;
import static org.compiere.model.I_M_Warehouse.COLUMNNAME_M_Warehouse_ID;
import static org.compiere.model.I_M_Warehouse.COLUMNNAME_Value;

@RequiredArgsConstructor
public class M_Warehouse_StepDef
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IWarehouseBL warehouseBL = Services.get(IWarehouseBL.class);

	/** Shared seed-DB state per exclusive flag: ids cleared by this scenario (restored true) vs. ids this
	 * scenario itself set (cleared back to false) — both undone in {@link #restoreExclusiveWarehouseFlags()}. */
	private final List<Integer> clearedIssueWarehouseIds = new ArrayList<>();
	private final Set<Integer> ownIssueWarehouseIds = new LinkedHashSet<>();
	private final List<Integer> clearedQualityReturnWarehouseIds = new ArrayList<>();
	private final Set<Integer> ownQualityReturnWarehouseIds = new LinkedHashSet<>();

	@NonNull private final M_Warehouse_StepDefData warehouseTable;
	@NonNull private final M_Locator_StepDefData locatorTable;
	@NonNull private final C_BPartner_StepDefData bpartnerTable;
	@NonNull private final C_BPartner_Location_StepDefData bpartnerLocationTable;
	@NonNull private final S_Resource_StepDefData resourceTable;
	@NonNull private final DD_NetworkDistribution_StepDefData ddNetworkTable;
	@NonNull private final TestContext restTestContext;

	/**
	 * Loads existing warehouses by their {@code Value}, optionally also registering each warehouse's default locator.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>M_Warehouse_ID</b> — (required) identifier the loaded warehouse is stored under<br>
	 *   <b>Value</b> — (required) the existing warehouse's Value<br>
	 *   <b>M_Locator_ID</b> — (optional) identifier to store the warehouse's default locator under<br>
	 * @cucumber.depends StepDefData: M_Warehouse_StepDefData, M_Locator_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And load M_Warehouse:
	 *   | M_Warehouse_ID | Value        | M_Locator_ID |
	 *   | warehouseStd   | StdWarehouse | locatorStd   |
	 * </pre>
	 */
	@And("load M_Warehouse:")
	public void load_M_Warehouse(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_M_Warehouse_ID)
				.forEach(row -> {
					final String value = row.getAsString(COLUMNNAME_Value);

					final I_M_Warehouse warehouseRecord = queryBL.createQueryBuilder(I_M_Warehouse.class)
							.addEqualsFilter(COLUMNNAME_Value, value)
							.create()
							.firstOnlyNotNull(I_M_Warehouse.class);

					// Resolve the locator only when the caller asked for it: this step LOADS existing master data, and
					// getOrCreateDefaultLocator() may create a locator / flip IsDefault flags.
					row.getAsOptionalIdentifier(I_M_Locator.COLUMNNAME_M_Locator_ID)
							.ifPresent(locatorIdentifier -> locatorTable.put(
									locatorIdentifier,
									warehouseBL.getOrCreateDefaultLocator(WarehouseId.ofRepoId(warehouseRecord.getM_Warehouse_ID()))));

					row.getAsIdentifier().put(warehouseTable, warehouseRecord);

					// Optionally register the warehouse's BPartner location under the given identifier,
					// so later steps can reference it (e.g. as the loading/delivery location of a delivery instruction).
					row.getAsOptionalIdentifier(org.compiere.model.I_M_Warehouse.COLUMNNAME_C_BPartner_Location_ID)
							.ifPresent(bpartnerLocationIdentifier -> {
								final I_C_BPartner_Location bPartnerLocation = InterfaceWrapperHelper.load(warehouseRecord.getC_BPartner_Location_ID(), I_C_BPartner_Location.class);
								bpartnerLocationTable.putOrReplace(bpartnerLocationIdentifier, bPartnerLocation);
							});
				});
	}

	/**
	 * Creates one {@code M_Warehouse_PickingGroup} and assigns every listed warehouse to it
	 * (sets {@code M_Warehouse.M_Warehouse_PickingGroup_ID}).
	 *
	 * <p>Warehouses sharing a picking group are treated as a single picking scope: a picker working at a
	 * workplace in one warehouse of the group may pick demand and stock located in any warehouse of the
	 * same group. This mirrors the real-life setup where a storage warehouse and a packing/workplace
	 * warehouse belong to the same physical picking area.
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code Name} — the picking group's name (one group is created for the whole DataTable;
	 *       the {@code Name} of the first row is used).</li>
	 *   <li>{@code M_Warehouse_ID} — (identifier-ref) a previously created/loaded warehouse to assign to the
	 *       group. One row per warehouse.</li>
	 * </ul>
	 *
	 * <p>Gherkin usage:
	 * <pre>
	 * And the following warehouses share one M_Warehouse_PickingGroup:
	 *   | Name        | M_Warehouse_ID |
	 *   | pickingArea | warehouseStock |
	 *   | pickingArea | warehouseWork  |
	 * </pre>
	 */
	@And("the following warehouses share one M_Warehouse_PickingGroup:")
	public void assign_warehouses_to_picking_group(@NonNull final DataTable dataTable)
	{
		final DataTableRows rows = DataTableRows.of(dataTable);

		final String groupName = rows.stream()
				.map(row -> row.getAsString(I_M_Warehouse_PickingGroup.COLUMNNAME_Name))
				.findFirst()
				.orElseThrow(() -> new AdempiereException("At least one row with a Name is required"));

		final ImmutableSet<WarehouseId> warehouseIds = rows.stream()
				.map(row -> warehouseTable.getId(row.getAsIdentifier(COLUMNNAME_M_Warehouse_ID)))
				.collect(ImmutableSet.toImmutableSet());

		// Create the group AND assign the warehouses to it in one BL call (the BL/DAO owns the record load+save).
		// A per-run-unique Name keeps reusing the same group label across tests in the shared DB from colliding.
		warehouseBL.createWarehousePickingGroup(
				CreateWarehousePickingGroupRequest.builder()
						.orgId(StepDefConstants.ORG_ID)
						.name(groupName + "_" + System.currentTimeMillis())
						.warehouseIds(warehouseIds)
						.build());
	}

	/**
	 * Upserts {@code M_Warehouse} records by {@code Value} (suggested from the row's identifier when no explicit
	 * {@code Value} is given), then assigns a default locator and stores the warehouse in the StepDefData table.
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code M_Warehouse_ID.Identifier} (or {@code M_Warehouse_ID}) — the identifier used to reference the
	 *       warehouse from later step rows; the {@code Value} / {@code Name} are derived from it via
	 *       {@link de.metas.cucumber.stepdefs.DataTableRow#suggestValueAndName()}.</li>
	 * </ul>
	 *
	 * <p>Optional columns (any missing column leaves the column at its default / unset value):
	 * <ul>
	 *   <li>{@code IsIssueWarehouse} — {@code Y} / {@code N}. When {@code Y}, all other warehouses are first
	 *       updated to {@code IsIssueWarehouse=N} (only one issue warehouse is allowed at a time); those other
	 *       warehouses' flags are restored again after this scenario.</li>
	 *   <li>{@code IsQualityReturnWarehouse} — {@code Y} / {@code N}. When {@code Y}, all other warehouses are
	 *       first updated to {@code IsQualityReturnWarehouse=N} (only one quality-return warehouse is allowed
	 *       at a time); those other warehouses' flags are restored again after this scenario.</li>
	 *   <li>{@code IsDropShipWarehouse} — {@code Y} / {@code N}.</li>
	 *   <li>{@code C_BPartner_ID} / {@code C_BPartner_Location_ID} — identifiers of a previously loaded
	 *       BPartner / location; default to the metasfresh-AG defaults when absent.</li>
	 *   <li>{@code IsInTransit}, {@code IsQuarantineWarehouse} — boolean flags.</li>
	 *   <li>{@code MRP_Exclude} — Yes/No reference stored on the warehouse record. Accepts {@code "Y"} (warehouse is
	 *       excluded from material disposition; no {@code MD_Candidate} rows are created for events on this
	 *       warehouse), {@code "N"} (explicitly included; overrides legacy {@code IsDropShipWarehouse}), or blank /
	 *       omitted (column stays unset; {@code IsDropShipWarehouse} acts as the fallback). See
	 *       {@code WarehouseBL.isIgnoreInMaterialDispo} for the precedence rule.</li>
	 *   <li>{@code PP_Plant_ID} — identifier of a previously loaded {@code S_Resource}.</li>
	 *   <li>{@code CarrierPlaceId} — the warehouse as a place (depot) in the carrier system, e.g. Connect-Transport.</li>
	 *   <li>{@code M_Locator_ID.Identifier} — when present, the default locator created for this warehouse is
	 *       stored under this identifier in the locator StepDefData table.</li>
	 * </ul>
	 *
	 * <p>Gherkin usage:
	 * <pre>
	 * And metasfresh contains M_Warehouse:
	 *   | M_Warehouse_ID | MRP_Exclude | IsDropShipWarehouse |
	 *   | wh_ok          |             |                     |
	 *   | wh_excl        | Y           |                     |
	 *   | wh_dropship    |             | Y                   |
	 * </pre>
	 */
	@And("metasfresh contains M_Warehouse:")
	public void create_M_Warehouse(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_M_Warehouse_ID)
				.forEach((row) -> {
					final ValueAndName valueAndName = row.suggestValueAndName();

					final I_M_Warehouse warehouseRecord = CoalesceUtil.coalesceSuppliers(
							() -> queryBL.createQueryBuilder(I_M_Warehouse.class)
									.addEqualsFilter(COLUMNNAME_Value, valueAndName.getValue())
									.create()
									.firstOnlyOrNull(I_M_Warehouse.class),
							() -> InterfaceWrapperHelper.newInstance(I_M_Warehouse.class));

					assertThat(warehouseRecord).isNotNull();

					// captured BEFORE any mutation below: whether this row already carried the flag going into this
					// scenario — see the own-set bookkeeping after saveRecord() further down
					final boolean wasAlreadyIssueWarehouse = warehouseRecord.isIssueWarehouse();
					final boolean wasAlreadyQualityReturnWarehouse = warehouseRecord.isQualityReturnWarehouse();

					final boolean isIssueWarehouse = row.getAsOptionalBoolean(COLUMNNAME_IsIssueWarehouse).orElse(false);
					if (isIssueWarehouse)
					{ // we can have just one issue-warehouse, so make sure that all other WHs are not issue-warehouses
						enforceExclusiveWarehouseFlag(COLUMNNAME_IsIssueWarehouse, warehouseRecord, ownIssueWarehouseIds, clearedIssueWarehouseIds);
					}

					final boolean isPickingWarehouse = row.getAsOptionalBoolean(COLUMNNAME_IsPickingWarehouse).orElse(false);

					final boolean isDropShipWarehouse = row.getAsOptionalBoolean(I_M_Warehouse.COLUMNNAME_IsDropShipWarehouse).orElse(false);
					warehouseRecord.setIsDropShipWarehouse(isDropShipWarehouse);

					final BPartnerId bpartnerId = row.getAsOptionalIdentifier(I_M_Warehouse.COLUMNNAME_C_BPartner_ID)
							.map(bpartnerTable::getId)
							.orElse(StepDefConstants.METASFRESH_AG_BPARTNER_ID);

					final int bpartnerLocationRepoId = row.getAsOptionalIdentifier(I_M_Warehouse.COLUMNNAME_C_BPartner_Location_ID)
							.map(bpartnerLocationTable::get)
							.map(I_C_BPartner_Location::getC_BPartner_Location_ID)
							.orElse(-1);

					final BPartnerLocationId bpartnerLocationId = bpartnerLocationRepoId > 0
							? BPartnerLocationId.ofRepoIdOrNull(bpartnerId, bpartnerLocationRepoId)
							: StepDefConstants.METASFRESH_AG_BPARTNER_LOCATION_ID;

					final boolean isInTransit = row.getAsOptionalBoolean(I_M_Warehouse.COLUMNNAME_IsInTransit).orElse(false);
					final boolean isQuarantineWarehouse = row.getAsOptionalBoolean(I_M_Warehouse.COLUMNNAME_IsQuarantineWarehouse).orElse(false);

					final boolean isQualityReturnWarehouse = row.getAsOptionalBoolean(I_M_Warehouse.COLUMNNAME_IsQualityReturnWarehouse).orElse(false);
					if (isQualityReturnWarehouse)
					{ // we can have just one quality-return warehouse, so make sure that all other WHs are not quality-return warehouses
						enforceExclusiveWarehouseFlag(I_M_Warehouse.COLUMNNAME_IsQualityReturnWarehouse, warehouseRecord, ownQualityReturnWarehouseIds, clearedQualityReturnWarehouseIds);
					}

					warehouseRecord.setValue(valueAndName.getValue());
					warehouseRecord.setName(valueAndName.getName());
					warehouseRecord.setSeparator("*");
					warehouseRecord.setC_BPartner_ID(BPartnerId.toRepoId(bpartnerId));
					warehouseRecord.setC_BPartner_Location_ID(BPartnerLocationId.toRepoId(bpartnerLocationId));
					warehouseRecord.setIsIssueWarehouse(isIssueWarehouse);
					warehouseRecord.setIsPickingWarehouse(isPickingWarehouse);
					warehouseRecord.setIsInTransit(isInTransit);
					warehouseRecord.setIsQuarantineWarehouse(isQuarantineWarehouse);
					warehouseRecord.setIsQualityReturnWarehouse(isQualityReturnWarehouse);

					// MRP_Exclude is a Yes/No reference stored as "Y" / "N" / null on the warehouse record.
					// "Y" → warehouse is excluded from material disposition (no MD_Candidate rows are created
					// for events on this warehouse); "N" → explicitly included (overrides IsDropShipWarehouse);
					// null / omitted → fall back to IsDropShipWarehouse semantics. See WarehouseBL.isIgnoreInMaterialDispo.
					row.getAsOptionalString(I_M_Warehouse.COLUMNNAME_MRP_Exclude)
							.map(de.metas.util.StringUtils::trimBlankToNull)
							.filter(java.util.Objects::nonNull)
							.ifPresent(warehouseRecord::setMRP_Exclude);

					row.getAsOptionalIdentifier(I_M_Warehouse.COLUMNNAME_PP_Plant_ID)
							.map(identifier -> resourceTable.getIdOptional(identifier).orElseGet(() -> identifier.getAsId(ResourceId.class)))
							.ifPresent(resourceId -> warehouseRecord.setPP_Plant_ID(resourceId.getRepoId()));

					// DD_NetworkDistribution_ID resolves the source warehouse for the packing warehouse via the
					// distribution network (target -> source). Referenced by identifier from a previously created
					// DD_NetworkDistribution.
					applyAutoDistributionOrderFields(row, warehouseRecord);

					row.getAsOptionalString(I_M_Warehouse.COLUMNNAME_CarrierPlaceId).ifPresent(warehouseRecord::setCarrierPlaceId);

					saveRecord(warehouseRecord);

					// Track which warehouse THIS scenario itself flipped false->true (only possible to know the id
					// after save, for a newly-created row) — never a row that already carried the flag going in,
					// since that is pre-existing/ambient state this scenario did not actually change, and @After
					// would otherwise wrongly clear it. See the class-level Javadoc on clearedIssueWarehouseIds /
					// clearedQualityReturnWarehouseIds.
					if (isIssueWarehouse && !wasAlreadyIssueWarehouse)
					{
						ownIssueWarehouseIds.add(warehouseRecord.getM_Warehouse_ID());
					}
					if (isQualityReturnWarehouse && !wasAlreadyQualityReturnWarehouse)
					{
						ownQualityReturnWarehouseIds.add(warehouseRecord.getM_Warehouse_ID());
					}

					final I_M_Locator locator = warehouseBL.getOrCreateDefaultLocator(WarehouseId.ofRepoId(warehouseRecord.getM_Warehouse_ID()));
					row.getAsOptionalIdentifier(I_M_Locator.COLUMNNAME_M_Locator_ID)
							.ifPresent(locatorIdentifier -> locatorTable.put(locatorIdentifier, locator));

					row.getAsIdentifier().put(warehouseTable, warehouseRecord);

					row.getAsOptionalIdentifier("REST.Context.Value")
							.ifPresent(id -> restTestContext.setVariable(id.getAsString(), warehouseRecord.getValue()));
				});
	}

	/**
	 * Attempts to save an {@code M_Warehouse} and asserts that the save is rejected by a model interceptor.
	 *
	 * <p>Used to verify the "DD_NetworkDistribution_ID is mandatory when IsAutoDistributionOrder=Y" rule
	 * (enforced by {@code M_Warehouse_DDOrderPickingInterceptor}): setting {@code IsAutoDistributionOrder=Y}
	 * without a {@code DD_NetworkDistribution_ID} must throw on save.
	 *
	 * <p>Required columns:
	 * <ul>
	 *   <li>{@code M_Warehouse_ID.Identifier} (or {@code M_Warehouse_ID}) — identifier; {@code Value} / {@code Name}
	 *       are derived from it.</li>
	 * </ul>
	 * Optional columns:
	 * <ul>
	 *   <li>{@code IsAutoDistributionOrder} — {@code Y} / {@code N}.</li>
	 *   <li>{@code DD_NetworkDistribution_ID} — identifier of a previously created DD_NetworkDistribution.</li>
	 * </ul>
	 *
	 * <p>Gherkin usage:
	 * <pre>
	 * Then saving M_Warehouse is rejected:
	 *   | M_Warehouse_ID | IsAutoDistributionOrder |
	 *   | wh_pack        | Y                  |
	 * </pre>
	 */
	@And("saving M_Warehouse is rejected:")
	public void saving_M_Warehouse_is_rejected(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_M_Warehouse_ID)
				.forEach(row -> {
					final ValueAndName valueAndName = row.suggestValueAndName();
					final I_M_Warehouse warehouseRecord = buildWarehouseRecord(row, valueAndName);

					final OptionalBoolean isAutoDistributionOrder = row.getAsOptionalBoolean(I_M_Warehouse.COLUMNNAME_IsAutoDistributionOrder);
					assertThatThrownBy(() -> saveRecord(warehouseRecord))
							.as("Saving M_Warehouse %s with IsAutoDistributionOrder=%s and no DD_NetworkDistribution_ID must be rejected",
									valueAndName.getValue(), isAutoDistributionOrder.toBooleanString())
							.isInstanceOf(AdempiereException.class)
							.hasMessageContaining("Verteilungsnetz");
				});
	}

	/**
	 * Builds a new (unsaved) {@code M_Warehouse} record from the given row, applying the mandatory
	 * fields (Value, Name, Separator, default BPartner / BPartnerLocation) and the optional
	 * {@code IsAutoDistributionOrder} / {@code DD_NetworkDistribution_ID} columns.
	 *
	 * <p>Used by {@link #saving_M_Warehouse_is_rejected}. The full upsert step
	 * ({@link #create_M_Warehouse}) calls {@link #applyAutoDistributionOrderFields} directly
	 * because it resolves BPartner from the row (not from the metasfresh-AG default).</p>
	 */
	private I_M_Warehouse buildWarehouseRecord(
			@NonNull final DataTableRow row,
			@NonNull final ValueAndName valueAndName)
	{
		final I_M_Warehouse warehouseRecord = InterfaceWrapperHelper.newInstance(I_M_Warehouse.class);
		warehouseRecord.setValue(valueAndName.getValue());
		warehouseRecord.setName(valueAndName.getName());
		warehouseRecord.setSeparator("*");
		warehouseRecord.setC_BPartner_ID(BPartnerId.toRepoId(StepDefConstants.METASFRESH_AG_BPARTNER_ID));
		warehouseRecord.setC_BPartner_Location_ID(BPartnerLocationId.toRepoId(StepDefConstants.METASFRESH_AG_BPARTNER_LOCATION_ID));

		applyAutoDistributionOrderFields(row, warehouseRecord);

		return warehouseRecord;
	}

	/**
	 * Applies the {@code IsAutoDistributionOrder} and {@code DD_NetworkDistribution_ID} columns from the
	 * row to the given warehouse record. Both columns are optional; absent columns leave the record
	 * fields unchanged.
	 *
	 * <p>Shared by {@link #create_M_Warehouse} and {@link #buildWarehouseRecord} to keep the
	 * auto-distribution-order field-population in one place.</p>
	 */
	private void applyAutoDistributionOrderFields(
			@NonNull final DataTableRow row,
			@NonNull final I_M_Warehouse warehouseRecord)
	{
		row.getAsOptionalBoolean(I_M_Warehouse.COLUMNNAME_IsAutoDistributionOrder)
				.ifPresent(warehouseRecord::setIsAutoDistributionOrder);

		row.getAsOptionalIdentifier(I_M_Warehouse.COLUMNNAME_DD_NetworkDistribution_ID)
				.map(identifier -> identifier.lookupIdIn(ddNetworkTable))
				.ifPresent(networkId -> warehouseRecord.setDD_NetworkDistribution_ID(networkId.getRepoId()));
	}

	/** Clears the flag on every OTHER active warehouse (excluding THIS row by id, to avoid desyncing its
	 * in-memory cache from the clear) so only one warehouse ends up carrying it. */
	private void enforceExclusiveWarehouseFlag(
			@NonNull final String columnName,
			@NonNull final I_M_Warehouse warehouseRecord,
			@NonNull final Set<Integer> ownFlaggedWarehouseIds,
			@NonNull final List<Integer> clearedWarehouseIds)
	{
		final IQueryBuilder<I_M_Warehouse> otherFlaggedWarehousesQuery = queryBL.createQueryBuilder(I_M_Warehouse.class)
				.addEqualsFilter(columnName, true)
				.addEqualsFilter(COLUMNNAME_IsActive, true);
		if (warehouseRecord.getM_Warehouse_ID() > 0)
		{
			otherFlaggedWarehousesQuery.addNotEqualsFilter(COLUMNNAME_M_Warehouse_ID, warehouseRecord.getM_Warehouse_ID());
		}

		// Record which OTHER warehouses we're about to clear (incl. the seed DB's own one) so
		// restoreExclusiveWarehouseFlags() can put them back after this scenario — shared seed-DB state must not
		// leak into the rest of the executor. Ids this scenario itself flagged earlier are skipped: restoring
		// those after the scenario would just recreate the "two active flags" bug this method exists to prevent.
		otherFlaggedWarehousesQuery.create().listIds().stream()
				.filter(id -> !ownFlaggedWarehouseIds.contains(id))
				.forEach(clearedWarehouseIds::add);

		// Same query-builder instance for the read (listIds, above) and the write (updateDirectly, below), so
		// both target the identical row set.
		final ICompositeQueryUpdater<I_M_Warehouse> updater = queryBL.createCompositeQueryUpdater(I_M_Warehouse.class).addSetColumnValue(columnName, false);
		otherFlaggedWarehousesQuery.create().updateDirectly(updater);
	}

	/** Undoes this scenario's touch on both exclusive flags regardless of pass/fail: clears its own warehouse(s)
	 * back to false, then restores the seed warehouse(s) it cleared — that order matters for {@code IsIssueWarehouse},
	 * which (unlike {@code IsQualityReturnWarehouse}) is enforced by a real DB unique index. */
	@After
	public void restoreExclusiveWarehouseFlags()
	{
		restoreExclusiveWarehouseFlag(COLUMNNAME_IsIssueWarehouse, ownIssueWarehouseIds, clearedIssueWarehouseIds);
		restoreExclusiveWarehouseFlag(I_M_Warehouse.COLUMNNAME_IsQualityReturnWarehouse, ownQualityReturnWarehouseIds, clearedQualityReturnWarehouseIds);
	}

	private void restoreExclusiveWarehouseFlag(
			@NonNull final String columnName,
			@NonNull final Set<Integer> ownWarehouseIds,
			@NonNull final List<Integer> clearedWarehouseIds)
	{
		if (!ownWarehouseIds.isEmpty())
		{
			// undo what THIS scenario itself set, BEFORE restoring the seed warehouse below — see the class
			// Javadoc on why order matters for a hard-unique flag like IsIssueWarehouse
			final ICompositeQueryUpdater<I_M_Warehouse> clearOwnUpdater = queryBL.createCompositeQueryUpdater(I_M_Warehouse.class).addSetColumnValue(columnName, false);
			queryBL.createQueryBuilder(I_M_Warehouse.class)
					.addInArrayFilter(COLUMNNAME_M_Warehouse_ID, ownWarehouseIds)
					.create()
					.updateDirectly(clearOwnUpdater);
			ownWarehouseIds.clear();
		}

		if (clearedWarehouseIds.isEmpty())
		{
			return;
		}

		final ICompositeQueryUpdater<I_M_Warehouse> updater = queryBL.createCompositeQueryUpdater(I_M_Warehouse.class).addSetColumnValue(columnName, true);
		queryBL.createQueryBuilder(I_M_Warehouse.class)
				.addInArrayFilter(COLUMNNAME_M_Warehouse_ID, clearedWarehouseIds)
				.create()
				.updateDirectly(updater);

		clearedWarehouseIds.clear();
	}
}
