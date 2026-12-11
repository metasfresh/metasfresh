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

package de.metas.cucumber.stepdefs.shipper;

import de.metas.common.util.CoalesceUtil;
import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.cucumber.stepdefs.ValueAndName;
import de.metas.organization.OrgId;
import de.metas.shipping.IShipperDAO;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Shipper;
import org.compiere.util.Env;
import org.compiere.util.TimeUtil;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;

@RequiredArgsConstructor
public class M_Shipper_StepDef
{
	private final static LocalTime DEFAULT_PICKUP_TIME_FROM = LocalTime.of(8, 0);
	private final static LocalTime DEFAULT_PICKUP_TIME_TO = LocalTime.of(17, 0);
	private final IShipperDAO shipperDAO = Services.get(IShipperDAO.class);

	@NonNull private final M_Shipper_StepDefData shipperTable;

	@And("load M_Shipper:")
	public void load_M_Shipper(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::loadM_Shipper);
	}

	private void loadM_Shipper(@NonNull final DataTableRow row)
	{

		final String name = row.getAsString(I_M_Shipper.COLUMNNAME_Name);
		final I_M_Shipper shipperRecord = shipperDAO.getByName(name).orElseThrow(() -> new AdempiereException("No shipper found for " + name));
		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_InternalName).ifPresent(shipperRecord::setInternalName);
		InterfaceWrapperHelper.saveRecord(shipperRecord);

		shipperTable.put(row.getAsIdentifier(), shipperRecord);
	}

	/**
	 * Creates or updates {@code M_Shipper} records.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (optional) alias to store the shipper under<br>
	 *   <b>PickupTimeFrom</b> — (optional) defaults to 08:00<br>
	 *   <b>PickupTimeTo</b> — (optional) defaults to 17:00<br>
	 *   <b>InternalName</b> — (optional)<br>
	 *   <b>ShipperGateway</b> — (optional)<br>
	 *   <b>IsApiCarrierAdvise</b> — (optional)<br>
	 *   <b>IsCreateDeliveryPlanning</b> — (optional)<br>
	 *   <b>PriorityRule</b> — (optional) the shipper's priority rule code (1=Urgent, 3=High, 5=Medium,
	 *     7=Low, 9=Minor); left empty (the AD column default) when omitted<br>
	 * @cucumber.depends StepDefData: M_Shipper_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And contains M_Shippers
	 *   | Identifier | PriorityRule |
	 *   | express    | 1            |
	 * </pre>
	 */
	@And("contains M_Shippers")
	public void createOrUpdateShippers(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable)
				.setAdditionalRowIdentifierColumnName(I_M_Shipper.COLUMNNAME_M_Shipper_ID)
				.forEach(this::createOrUpdateShipper);
	}

	public void createOrUpdateShipper(@NonNull final DataTableRow row)
	{
		final ValueAndName valueAndName = row.suggestValueAndName();
		final OrgId orgId = Env.getOrgId();

		final I_M_Shipper record = CoalesceUtil.coalesceSuppliersNotNull(
				() -> shipperDAO.getShipperIdByValue(valueAndName.getValue(), orgId).map(shipperDAO::getById).orElse(null),
				() -> shipperDAO.getByName(valueAndName.getName()).orElse(null),
				() -> InterfaceWrapperHelper.newInstance(I_M_Shipper.class)
		);

		record.setAD_Org_ID(orgId.getRepoId());
		record.setValue(valueAndName.getValue());
		record.setName(valueAndName.getName());
		final LocalTime pickupTimeFrom = row.getAsOptionalLocalTime(I_M_Shipper.COLUMNNAME_PickupTimeFrom)
				.orElse(DEFAULT_PICKUP_TIME_FROM);
		record.setPickupTimeFrom(TimeUtil.asTimestamp(pickupTimeFrom));

		final LocalTime pickupTimeTo = row.getAsOptionalLocalTime(I_M_Shipper.COLUMNNAME_PickupTimeTo)
				.orElse(DEFAULT_PICKUP_TIME_TO);
		record.setPickupTimeTo(TimeUtil.asTimestamp(pickupTimeTo));

		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_InternalName)
				.map(StringUtils::trimBlankToNull)
				.ifPresent(record::setInternalName);

		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_ShipperGateway)
				.map(StringUtils::trimBlankToNull)
				.ifPresent(record::setShipperGateway);

		row.getAsOptionalBoolean(I_M_Shipper.COLUMNNAME_IsApiCarrierAdvise)
				.ifPresent(record::setIsApiCarrierAdvise);

		row.getAsOptionalBoolean(I_M_Shipper.COLUMNNAME_IsCreateDeliveryPlanning)
				.ifPresent(record::setIsCreateDeliveryPlanning);

		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_PriorityRule)
				.map(StringUtils::trimBlankToNull)
				.ifPresent(record::setPriorityRule);
		row.getAsOptionalBoolean(I_M_Shipper.COLUMNNAME_IsCT_Enabled).ifPresent(record::setIsCT_Enabled);
		row.getAsOptionalLocalTime(I_M_Shipper.COLUMNNAME_CT_SendStartTime).map(M_Shipper_StepDef::toTimeOfDay).ifPresent(record::setCT_SendStartTime);
		row.getAsOptionalLocalTime(I_M_Shipper.COLUMNNAME_CT_CutOffTime).map(M_Shipper_StepDef::toTimeOfDay).ifPresent(record::setCT_CutOffTime);
		row.getAsOptionalInt(I_M_Shipper.COLUMNNAME_CT_FinalSendDelayMin).ifPresent(record::setCT_FinalSendDelayMin);
		row.getAsOptionalInt(I_M_Shipper.COLUMNNAME_CT_FinalSendRetryMin).ifPresent(record::setCT_FinalSendRetryMin);
		row.getAsOptionalInt(I_M_Shipper.COLUMNNAME_CT_FinalSendDeadlineMin).ifPresent(record::setCT_FinalSendDeadlineMin);
		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_CT_DeliveryAgreementText).ifPresent(record::setCT_DeliveryAgreementText);

		InterfaceWrapperHelper.save(record);

		row.getAsOptionalIdentifier()
				.ifPresent(identifier -> shipperTable.put(identifier, record));
	}

	/**
	 * Updates an already-known {@code M_Shipper} record — e.g. a carrier-service employee changing the
	 * shipper's priority in the *Lieferweg* window.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>Identifier</b> — (required, identifier-ref) alias from a prior {@code contains M_Shippers}<br>
	 *   <b>PriorityRule</b> — (optional) the shipper's new priority rule code (1=Urgent, 3=High, 5=Medium,
	 *     7=Low, 9=Minor)<br>
	 *   <b>IsCT_Enabled</b> — (optional) whether the shipper sends its orders to Connect-Transport<br>
	 *   <b>CT_SendStartTime</b>, <b>CT_CutOffTime</b> — (optional) Connect-Transport send start and cut-off, time of day {@code HH:mm}<br>
	 *   <b>CT_FinalSendDelayMin</b>, <b>CT_FinalSendRetryMin</b>, <b>CT_FinalSendDeadlineMin</b> — (optional) Connect-Transport final send
	 *     delay after the cut-off, retry interval and deadline after the cut-off, in minutes<br>
	 *   <b>CT_DeliveryAgreementText</b> — (optional) the shipper's delivery agreement text sent to Connect-Transport<br>
	 * @cucumber.depends StepDefData: M_Shipper_StepDefData
	 * @cucumber.example
	 * <pre>
	 * And update M_Shipper:
	 *   | Identifier | PriorityRule |
	 *   | express    | 1            |
	 * </pre>
	 */
	@And("update M_Shipper:")
	public void updateShipper(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::updateShipper);
	}

	private void updateShipper(@NonNull final DataTableRow row)
	{
		final I_M_Shipper record = row.getAsIdentifier().lookupNotNullIn(shipperTable);

		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_PriorityRule)
				.map(StringUtils::trimBlankToNull)
				.ifPresent(record::setPriorityRule);
		row.getAsOptionalBoolean(I_M_Shipper.COLUMNNAME_IsCT_Enabled).ifPresent(record::setIsCT_Enabled);
		row.getAsOptionalLocalTime(I_M_Shipper.COLUMNNAME_CT_SendStartTime).map(M_Shipper_StepDef::toTimeOfDay).ifPresent(record::setCT_SendStartTime);
		row.getAsOptionalLocalTime(I_M_Shipper.COLUMNNAME_CT_CutOffTime).map(M_Shipper_StepDef::toTimeOfDay).ifPresent(record::setCT_CutOffTime);
		row.getAsOptionalInt(I_M_Shipper.COLUMNNAME_CT_FinalSendDelayMin).ifPresent(record::setCT_FinalSendDelayMin);
		row.getAsOptionalInt(I_M_Shipper.COLUMNNAME_CT_FinalSendRetryMin).ifPresent(record::setCT_FinalSendRetryMin);
		row.getAsOptionalInt(I_M_Shipper.COLUMNNAME_CT_FinalSendDeadlineMin).ifPresent(record::setCT_FinalSendDeadlineMin);
		row.getAsOptionalString(I_M_Shipper.COLUMNNAME_CT_DeliveryAgreementText).ifPresent(record::setCT_DeliveryAgreementText);

		InterfaceWrapperHelper.save(record);

		shipperTable.putOrReplace(row.getAsIdentifier(), record);
	}

	/** A time-of-day column stores its time on the date 1970-01-01. */
	private static Timestamp toTimeOfDay(@NonNull final LocalTime time)
	{
		return Timestamp.valueOf(LocalDate.of(1970, 1, 1).atTime(time));
	}
}
