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

package de.metas.cucumber.stepdefs.resource;

import de.metas.cucumber.stepdefs.AD_User_StepDefData;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.cucumber.stepdefs.resourcetype.S_ResourceType_StepDefData;
import de.metas.material.planning.IResourceDAO;
import de.metas.material.planning.ManufacturingResourceType;
import de.metas.material.planning.ResourceTypeId;
import de.metas.product.ResourceId;
import de.metas.uom.IUOMDAO;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_S_Resource;

import java.math.BigDecimal;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.compiere.model.I_S_Resource.COLUMNNAME_S_Resource_ID;

@RequiredArgsConstructor
public class S_Resource_StepDef
{
	@NonNull private final IUOMDAO uomDao = Services.get(IUOMDAO.class);
	@NonNull private final IResourceDAO resourceDAO = Services.get(IResourceDAO.class);
	@NonNull private final S_Resource_StepDefData resourceTable;
	@NonNull private final AD_User_StepDefData userTable;
	@NonNull private final S_ResourceType_StepDefData resourceTypeTable;

	@And("load S_Resource:")
	public void load_S_Resource(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName("S_Resource_ID.Identifier")
				.forEach(row -> {
					final ResourceId resourceId = ResourceId.ofRepoId(row.getAsInt(COLUMNNAME_S_Resource_ID));
					final I_S_Resource resource = resourceDAO.getById(resourceId);
					assertThat(resource).isNotNull();

					resourceTable.put(row.getAsIdentifier(), resource);
				});
	}

	@And("update S_Resource:")
	public void update_S_Resource(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(COLUMNNAME_S_Resource_ID)
				.forEach(row -> {
					final StepDefDataIdentifier identifier = row.getAsIdentifier();
					final I_S_Resource resource = resourceTable.get(identifier);
					assertThat(resource).isNotNull();

					row.getAsOptionalQuantity(I_S_Resource.COLUMNNAME_CapacityPerProductionCycle, I_S_Resource.COLUMNNAME_CapacityPerProductionCycle + "UOMCode", uomDao::getByX12DE355)
							.ifPresent(capacityPerProductionCycle -> {
								resource.setCapacityPerProductionCycle(capacityPerProductionCycle.toBigDecimal());
								resource.setCapacityPerProductionCycle_UOM_ID(capacityPerProductionCycle.getUomId().getRepoId());
							});

					saveRecord(resource);

					resourceTable.putOrReplace(identifier, resource);
				});
	}

	/**
	 * Creates {@code S_Resource} record(s) from the DataTable.
	 * <p>
	 * Required columns: {@code Identifier} and {@code S_ResourceType_ID}; the value/name pair is derived via
	 * {@code row.suggestValueAndName()}. {@code S_ResourceType_ID} is the identifier of an {@code S_ResourceType}
	 * created by {@code metasfresh contains S_ResourceType:}, or the numeric {@code S_ResourceType_ID} of an
	 * existing record (e.g. {@code 1000000}, which exists in the core DB but need not exist in a customer DB).
	 * <p>
	 * Optional columns:
	 * <ul>
	 *     <li>{@code IsManufacturingResource}</li>
	 *     <li>{@code ManufacturingResourceType} — e.g. {@code PT} (plant) or {@code WS} (workstation)</li>
	 *     <li>{@code LotNumberCode} — the per-resource code a lot-number provider appends as the production-line
	 *     segment, reached via {@code PP_Order.WorkStation_ID -> S_Resource.LotNumberCode}</li>
	 *     <li>{@code PlanningHorizon}</li>
	 *     <li>{@code CapacityPerProductionCycle} (+ its UOM column)</li>
	 *     <li>{@code AD_User_ID} — identifier of an {@code AD_User}: the resource's responsible user (for a plant: the user
	 *     the Plant order checkup (PL) is printed for; without one its printing-queue item is cancelled)</li>
	 * </ul>
	 * <pre>
	 * And create S_Resource:
	 *   | Identifier  | S_ResourceType_ID | IsManufacturingResource | ManufacturingResourceType | LotNumberCode | PlanningHorizon |
	 *   | wsLineFive  | 1000000           | Y                       | WS                        | 5             | 999             |
	 *   | wsLineSeven | 1000000           | Y                       | WS                        | 7             | 999             |
	 * </pre>
	 * Two workstations differing only in {@code LotNumberCode}, so a scenario can prove the lot number's
	 * line segment follows the order's workstation.
	 */
	@And("create S_Resource:")
	public void createResources(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::createResource);
	}

	private void createResource(@NonNull final DataTableRow row)
	{
		final ResourceTypeId resourceTypeId = resourceTypeTable.getIdOrParse(row.getAsIdentifier(I_S_Resource.COLUMNNAME_S_ResourceType_ID));
		final ValueAndName valueAndName = row.suggestValueAndName();

		final I_S_Resource record = InterfaceWrapperHelper.newInstance(I_S_Resource.class);
		record.setValue(valueAndName.getValue());
		record.setName(valueAndName.getName());
		record.setS_ResourceType_ID(resourceTypeId.getRepoId());
		record.setIsAvailable(true);
		record.setPercentUtilization(BigDecimal.valueOf(100));

		row.getAsOptionalBoolean(I_S_Resource.COLUMNNAME_IsManufacturingResource).ifPresent(record::setIsManufacturingResource);
		row.getAsOptionalEnum(I_S_Resource.COLUMNNAME_ManufacturingResourceType, ManufacturingResourceType.class)
				.map(ManufacturingResourceType::getCode)
				.ifPresent(record::setManufacturingResourceType);
		row.getAsOptionalString(I_S_Resource.COLUMNNAME_LotNumberCode).ifPresent(record::setLotNumberCode);
		row.getAsOptionalInt(I_S_Resource.COLUMNNAME_PlanningHorizon).ifPresent(record::setPlanningHorizon);
		row.getAsOptionalIdentifier(I_S_Resource.COLUMNNAME_AD_User_ID)
				.map(identifier -> identifier.lookupNotNullIdIn(userTable))
				.ifPresent(userId -> record.setAD_User_ID(userId.getRepoId()));

		row.getAsOptionalQuantity(
						I_S_Resource.COLUMNNAME_CapacityPerProductionCycle,
						I_S_Resource.COLUMNNAME_CapacityPerProductionCycle_UOM_ID,
						uomDao::getByX12DE355
				)
				.ifPresent(capacityPerProductionCycle -> {
					record.setCapacityPerProductionCycle(capacityPerProductionCycle.toBigDecimal());
					record.setCapacityPerProductionCycle_UOM_ID(capacityPerProductionCycle.getUomId().getRepoId());
				});

		InterfaceWrapperHelper.save(record);

		resourceTable.put(row.getAsIdentifier(), record);
	}

}
