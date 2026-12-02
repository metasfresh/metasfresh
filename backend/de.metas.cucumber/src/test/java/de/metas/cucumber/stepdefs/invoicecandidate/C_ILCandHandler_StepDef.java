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


package de.metas.cucumber.stepdefs.invoicecandidate;

import de.metas.cucumber.stepdefs.DataTableRow;
import de.metas.cucumber.stepdefs.DataTableRows;
import de.metas.invoicecandidate.model.I_C_ILCandHandler;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Changes the invoice candidate handler configuration ({@code C_ILCandHandler}).
 *
 * <p>A handler record is system-wide master data, so on a shared executor DB whatever a scenario leaves behind outlives it.
 * {@link #restoreAfterScenario()} puts every changed value back from an {@code @After} hook - a trailing Gherkin step would not,
 * since Cucumber skips the remaining steps once one fails.
 */
public class C_ILCandHandler_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);

	/**
	 * Original {@code IsAllowDifferentShipmentsInSameInvoiceLine} per handler table name, as found before this scenario changed it.
	 */
	private final Map<String, Boolean> originalAllowDifferentShipmentsByTableName = new LinkedHashMap<>();

	/**
	 * Updates the active handler of the given source table. The original values are restored after the scenario.
	 *
	 * @cucumber.stepdef
	 * @cucumber.columns
	 *   <b>TableName</b> — (required) the handler's source table, e.g. {@code C_OrderLine}<br>
	 *   <b>IsAllowDifferentShipmentsInSameInvoiceLine</b> — (required) {@code true}: a sales invoice candidate's shipment lines of
	 *     different shipments go into one invoice line; {@code false} (default): one invoice line per shipment<br>
	 * @cucumber.example
	 * <pre>
	 * Given update C_ILCandHandler:
	 *   | TableName   | IsAllowDifferentShipmentsInSameInvoiceLine |
	 *   | C_OrderLine | true                                       |
	 * </pre>
	 */
	@Given("update C_ILCandHandler:")
	public void update_C_ILCandHandler(@NonNull final DataTable dataTable)
	{
		DataTableRows.of(dataTable).forEach(this::updateHandler);
	}

	private void updateHandler(@NonNull final DataTableRow row)
	{
		final String tableName = row.getAsString(I_C_ILCandHandler.COLUMNNAME_TableName);
		final I_C_ILCandHandler handler = retrieveHandler(tableName);

		originalAllowDifferentShipmentsByTableName.putIfAbsent(tableName, handler.isAllowDifferentShipmentsInSameInvoiceLine());

		handler.setIsAllowDifferentShipmentsInSameInvoiceLine(row.getAsBoolean(I_C_ILCandHandler.COLUMNNAME_IsAllowDifferentShipmentsInSameInvoiceLine));
		InterfaceWrapperHelper.saveRecord(handler);
	}

	/**
	 * Guaranteed-execution cleanup - see the class Javadoc. A no-op for every scenario that never called {@link #update_C_ILCandHandler}.
	 */
	@After
	public void restoreAfterScenario()
	{
		originalAllowDifferentShipmentsByTableName.forEach((tableName, originalValue) -> {
			final I_C_ILCandHandler handler = retrieveHandler(tableName);
			handler.setIsAllowDifferentShipmentsInSameInvoiceLine(originalValue);
			InterfaceWrapperHelper.saveRecord(handler);
		});
		originalAllowDifferentShipmentsByTableName.clear();
	}

	@NonNull
	private I_C_ILCandHandler retrieveHandler(@NonNull final String tableName)
	{
		return queryBL.createQueryBuilder(I_C_ILCandHandler.class)
				.addOnlyActiveRecordsFilter()
				.addEqualsFilter(I_C_ILCandHandler.COLUMNNAME_TableName, tableName)
				.create()
				.firstOnlyNotNull(I_C_ILCandHandler.class);
	}
}
