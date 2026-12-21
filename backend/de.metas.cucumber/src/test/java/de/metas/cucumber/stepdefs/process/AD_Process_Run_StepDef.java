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

package de.metas.cucumber.stepdefs.process;

import com.google.common.collect.ImmutableSet;
import de.metas.cucumber.stepdefs.DataTableUtil;
import de.metas.cucumber.stepdefs.StepDefDataIdentifier;
import de.metas.cucumber.stepdefs.util.IdentifiersResolver;
import de.metas.process.AdProcessId;
import de.metas.process.IADProcessDAO;
import de.metas.process.ProcessInfo;
import de.metas.security.IRoleDAO;
import de.metas.security.Role;
import de.metas.security.RoleId;
import de.metas.user.UserId;
import de.metas.util.Services;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.When;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.util.lang.impl.TableRecordReference;
import org.adempiere.util.lang.impl.TableRecordReferenceSet;
import org.compiere.util.DB;
import org.compiere.util.Env;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Generic step definition that runs any {@code AD_Process} by its {@code Value}, the same way the
 * {@code Scheduler} runs it: under the test's client context and the {@code WebUI} role (the default
 * cucumber System client/role context would match no business records). Works for SQL processes
 * (e.g. {@code de.metas.process.ExecuteUpdateSQL}) as well as Java processes that take no parameters.
 *
 * <p>Rationale for direct invocation: in production this process is triggered by an {@code AD_Scheduler}
 * at a configurable interval. Invoking it directly via {@code ProcessInfo.executeSync()} keeps the test
 * deterministic — no dependency on scheduler timing or async queues.
 */
@RequiredArgsConstructor
public class AD_Process_Run_StepDef
{
	@NonNull private final IADProcessDAO adProcessDAO = Services.get(IADProcessDAO.class);
	@NonNull private final IRoleDAO roleDAO = Services.get(IRoleDAO.class);

	@NonNull private final IdentifiersResolver identifiersResolver;

	/**
	 * Runs the {@code AD_Process} identified by its {@code Value}, synchronously, and fails the step if the
	 * process reports an error. The process is executed under the logged-in client and the {@code WebUI}
	 * role, mirroring how the {@code AD_Scheduler} invokes it.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the AD_Process with value 'My_AD_Process_Value' is run
	 * </pre>
	 *
	 * @param processValue the {@code AD_Process.Value}
	 */
	@When("the AD_Process with value {string} is run")
	public void run_ad_process_by_value(@NonNull final String processValue)
	{
		executeProcess(newProcessInfoBuilder(processValue));
	}

	/**
	 * Runs the {@code AD_Process} identified by its {@code Value} over the given records, resolving a single
	 * identifier to a directly-addressed record ({@code setRecord}) and two or more to a where-clause selection
	 * ({@code setTableName}/{@code setWhereClause}) -- because a process reading its target via {@code
	 * JavaProcess#getRecord(Class)} (a window's single-record action) cannot see a where-clause selection and
	 * would fail with {@code @NoSelection@}, while a process expecting a user selection (a WebUI view quick
	 * action) needs the where clause. All identifiers must resolve to the same table.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the AD_Process with value 'PP_Order_CloseSelection' is run on the records identified by 'order_1,order_2'
	 * </pre>
	 *
	 * @param processValue the {@code AD_Process.Value}
	 * @param commaSeparatedIdentifiers identifiers of the records the process runs against
	 */
	@When("the AD_Process with value {string} is run on the records identified by {string}")
	public void run_ad_process_on_selection(
			@NonNull final String processValue,
			@NonNull final String commaSeparatedIdentifiers)
	{
		final TableRecordReferenceSet recordRefSet = identifiersResolver.getTableRecordReferenceSetOfCommaSeparatedIdentifiers(commaSeparatedIdentifiers);
		assertThat(recordRefSet).as("records identified by `%s`", commaSeparatedIdentifiers).isNotEmpty();
		assertThat(recordRefSet.getTableNames()).as("all records of one selection must belong to the same table").hasSize(1);

		final ProcessInfo.ProcessInfoBuilder processInfo = newProcessInfoBuilder(processValue);
		if (recordRefSet.size() == 1)
		{
			processInfo.setRecord(recordRefSet.iterator().next());
		}
		else
		{
			final String tableName = recordRefSet.getSingleTableName();
			processInfo.setTableName(tableName)
					.setWhereClause(DB.buildSqlList(tableName + "_ID", recordRefSet.toIntSet()));
		}
		executeProcess(processInfo);
	}

	/**
	 * Runs the {@code AD_Process} identified by its {@code Value} on a window record together with the rows
	 * the user selected in one of its included tabs (e.g. a document and the selected lines of its line tab),
	 * for a process reading them via {@code JavaProcess#getSelectedIncludedRecords(Class)}.
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the AD_Process with value 'C_Order_CreateCompensationMultiGroups' is run on the record identified by 'order_1' with the selected included records 'ol_1,ol_2'
	 * </pre>
	 *
	 * @param processValue the {@code AD_Process.Value}
	 * @param recordIdentifier identifier of the window record the process runs against
	 * @param commaSeparatedIncludedIdentifiers identifiers of the selected rows of the included tab
	 */
	@When("the AD_Process with value {string} is run on the record identified by {string} with the selected included records {string}")
	public void run_ad_process_on_record_with_selected_included_records(
			@NonNull final String processValue,
			@NonNull final String recordIdentifier,
			@NonNull final String commaSeparatedIncludedIdentifiers)
	{
		final TableRecordReference recordRef = identifiersResolver.getTableRecordReference(StepDefDataIdentifier.ofString(recordIdentifier));
		final ImmutableSet<TableRecordReference> includedRecordRefs = identifiersResolver.getTableRecordReferencesOfCommaSeparatedIdentifiers(commaSeparatedIncludedIdentifiers);
		assertThat(includedRecordRefs).as("records identified by `%s`", commaSeparatedIncludedIdentifiers).isNotEmpty();

		executeProcess(newProcessInfoBuilder(processValue)
				.setRecord(recordRef)
				.setSelectedIncludedRecords(includedRecordRefs));
	}

	/**
	 * Runs the {@code AD_Process} identified by its {@code Value} on one window record, passing process parameters
	 * whose value is the repo id of another record (e.g. the {@code PP_Order_BOMLine_ID} a process asks for).
	 *
	 * @cucumber.stepdef
	 * @cucumber.example
	 * <pre>
	 * When the AD_Process with value 'My_AD_Process_Value' is run on the record identified by 'order_1' with parameters:
	 *   | ParameterName | Value.Identifier |
	 *   | PP_Order_BOMLine_ID | bomLine_1 |
	 * </pre>
	 *
	 * @param processValue the {@code AD_Process.Value}
	 * @param recordIdentifier identifier of the window record the process runs against
	 * @param dataTable columns {@code ParameterName} and {@code Value.Identifier} (the value passed is the repo id of that identifier's record)
	 */
	@When("the AD_Process with value {string} is run on the record identified by {string} with parameters:")
	public void run_ad_process_on_record_with_parameters(
			@NonNull final String processValue,
			@NonNull final String recordIdentifier,
			@NonNull final DataTable dataTable)
	{
		final TableRecordReference recordRef = identifiersResolver.getTableRecordReference(StepDefDataIdentifier.ofString(recordIdentifier));

		final ProcessInfo.ProcessInfoBuilder processInfo = newProcessInfoBuilder(processValue).setRecord(recordRef);
		for (final Map<String, String> row : dataTable.asMaps())
		{
			final String parameterName = DataTableUtil.extractStringForColumnName(row, "ParameterName");
			final String valueIdentifier = DataTableUtil.extractStringForColumnName(row, "Value.Identifier");
			final TableRecordReference valueRef = identifiersResolver.getTableRecordReference(StepDefDataIdentifier.ofString(valueIdentifier));
			processInfo.addParameter(parameterName, valueRef.getRecord_ID());
		}
		executeProcess(processInfo);
	}

	/**
	 * Builds the {@code ProcessInfo} common to both run-modes above: the {@code AD_Process} resolved by
	 * {@code Value}, executed under the test's client context and the {@code WebUI} role. Callers add whichever
	 * target the process needs -- nothing (no-selection), {@code setTableName}/{@code setWhereClause} (a
	 * where-clause selection), or {@code setRecord} (a single directly-addressed record) -- and then hand the
	 * result to {@link #executeProcess(ProcessInfo.ProcessInfoBuilder)}.
	 * <p>
	 * Gotcha: never call {@code setTableName(null)} on the returned builder for the no-selection case -- that is
	 * NOT the same as never calling it: it pins {@code AD_Table_ID} to {@code -1} and kills the {@code
	 * AD_PInstance} fallback the no-selection path relies on. Leave {@code setTableName}/{@code setWhereClause}
	 * uncalled entirely when the process needs no target.
	 */
	private ProcessInfo.ProcessInfoBuilder newProcessInfoBuilder(@NonNull final String processValue)
	{
		final AdProcessId processId = adProcessDAO.retrieveProcessIdByValue(processValue);
		assertThat(processId).as("AD_Process with Value=%s must exist", processValue).isNotNull();
		return newProcessInfoBuilder(processId);
	}

	/**
	 * Same as {@link #newProcessInfoBuilder(String)} for an already resolved process, so other step-defs running a
	 * process the way a user's session would (client context + {@code WebUI} role) share this one implementation.
	 */
	public ProcessInfo.ProcessInfoBuilder newProcessInfoBuilder(@NonNull final AdProcessId processId)
	{
		final ClientId clientId = Env.getClientId();
		final UserId loggedUserId = Env.getLoggedUserId();
		final RoleId roleId = roleDAO.getUserRoles(loggedUserId)
				.stream()
				.filter(r -> "WebUI".equals(r.getName()))
				.map(Role::getId)
				.findFirst()
				.orElseThrow(() -> new AdempiereException("WebUI role not found for user " + loggedUserId));

		return ProcessInfo.builder()
				.setAD_Process_ID(processId.getRepoId())
				.setClientId(clientId)
				.setRoleId(roleId)
				.setCreateTemporaryCtx();
	}

	private void executeProcess(@NonNull final ProcessInfo.ProcessInfoBuilder processInfo)
	{
		processInfo.buildAndPrepareExecution()
				.switchContextWhenRunning()
				.executeSync()
				.getResult()
				.propagateErrorIfAny();
	}
}
