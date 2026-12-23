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

package de.metas.cucumber.stepdefs.apiauditfilter;

import de.metas.cucumber.stepdefs.DataTableUtil;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.And;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_API_Audit_Config;

import java.util.List;
import java.util.Map;

import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;

public class API_Audit_Config_StepDef
{
	@NonNull private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final API_Audit_Config_StepDefData apiAuditConfigTable;

	public API_Audit_Config_StepDef(@NonNull final API_Audit_Config_StepDefData apiAuditConfigTable)
	{
		this.apiAuditConfigTable = apiAuditConfigTable;
	}

	@And("the following API_Audit_Config records are created:")
	public void API_Audit_Config_insert(@NonNull final DataTable table)
	{
		final List<Map<String, String>> tableRows = table.asMaps();
		for (final Map<String, String> tableRow : tableRows)
		{
			final int seqNo = DataTableUtil.extractIntForColumnName(tableRow, I_API_Audit_Config.COLUMNNAME_SeqNo);
			final String method = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_API_Audit_Config.COLUMNNAME_Method);
			final String pathPrefix = DataTableUtil.extractStringOrNullForColumnName(tableRow, "OPT." + I_API_Audit_Config.COLUMNNAME_PathPrefix);
			final boolean isForceProcessedAsync = DataTableUtil.extractBooleanForColumnNameOr(tableRow, I_API_Audit_Config.COLUMNNAME_IsForceProcessedAsync, false);
			final boolean isSynchronousAuditLoggingEnabled = DataTableUtil.extractBooleanForColumnName(tableRow, I_API_Audit_Config.COLUMNNAME_IsSynchronousAuditLoggingEnabled);
			final boolean isWrapApiResponse = DataTableUtil.extractBooleanForColumnName(tableRow, I_API_Audit_Config.COLUMNNAME_IsWrapApiResponse);

			final I_API_Audit_Config auditConfig = InterfaceWrapperHelper.newInstance(I_API_Audit_Config.class);

			auditConfig.setSeqNo(seqNo);
			auditConfig.setMethod(method);
			auditConfig.setPathPrefix(pathPrefix);
			auditConfig.setIsForceProcessedAsync(isForceProcessedAsync);
			auditConfig.setIsSynchronousAuditLoggingEnabled(isSynchronousAuditLoggingEnabled);
			auditConfig.setIsWrapApiResponse(isWrapApiResponse);
						
			saveRecord(auditConfig);

			final String recordIdentifier = DataTableUtil.extractRecordIdentifier(tableRow, I_API_Audit_Config.Table_Name);
			apiAuditConfigTable.put(recordIdentifier, auditConfig);
		}
	}

	/**
	 * Deactivates the API_Audit_Config records with the given SeqNo (the records a scenario created, and leftovers of a failed run). They are not
	 * deleted because stored API requests may reference them. Records shipped by migrations are not touched as long as their SeqNo differs, so use a SeqNo of your own.
	 * The records are saved through the model, so the cache of the audit configs is reset (the running server would otherwise keep matching them).
	 *
	 * <p><b>Gherkin usage example</b>:
	 * <pre>{@code
	 * And the API_Audit_Config records with SeqNo 9970 are deactivated
	 * }</pre>
	 */
	@And("the API_Audit_Config records with SeqNo {int} are deactivated")
	public void API_Audit_Config_deactivate(final int seqNo)
	{
		final List<I_API_Audit_Config> configs = queryBL.createQueryBuilder(I_API_Audit_Config.class)
				.addEqualsFilter(I_API_Audit_Config.COLUMNNAME_SeqNo, seqNo)
				.addOnlyActiveRecordsFilter()
				.create()
				.list();
		for (final I_API_Audit_Config config : configs)
		{
			config.setIsActive(false);
			saveRecord(config);
		}
	}
}
