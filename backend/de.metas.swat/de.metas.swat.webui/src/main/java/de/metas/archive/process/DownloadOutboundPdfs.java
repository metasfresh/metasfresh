/*
 * #%L
 * de.metas.swat.webui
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

package de.metas.archive.process;

import de.metas.organization.ClientAndOrgId;
import de.metas.process.IProcessPrecondition;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.ui.web.process.adprocess.ViewBasedProcessTemplate;
import de.metas.ui.web.window.datatypes.DocumentIdsSelection;
import lombok.NonNull;
import org.compiere.SpringContextHolder;
import org.compiere.util.Env;

/**
 * Offers the last archived PDF of each selected {@code C_Doc_Outbound_Log} row for download,
 * as separate files or (above a threshold) as one zip.
 */
public class DownloadOutboundPdfs extends ViewBasedProcessTemplate implements IProcessPrecondition
{
	@NonNull private final DownloadOutboundPdfsService downloadOutboundPdfsService = SpringContextHolder.instance.getBean(DownloadOutboundPdfsService.class);

	@Override
	public ProcessPreconditionsResolution checkPreconditionsApplicable()
	{
		final DocumentIdsSelection selectedRowIds = getSelectedRowIds();
		if (selectedRowIds.isEmpty())
		{
			return ProcessPreconditionsResolution.rejectBecauseNoSelection();
		}

		// do not use isMoreThanAllowedSelected(): it throws on select-all
		final long count = selectedRowIds.isAll() ? getView().size() : selectedRowIds.size();
		final int max = downloadOutboundPdfsService.getMaxSelectionSize(getClientAndOrgId());
		if (max > 0 && count > max)
		{
			return ProcessPreconditionsResolution.rejectBecauseTooManyRecordsSelected(max);
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt() throws Exception
	{
		final DownloadOutboundPdfsCommand.Result result = downloadOutboundPdfsService.download(DownloadOutboundPdfsService.Request.builder()
				.view(getView())
				.selectedRowIds(getSelectedRowIds())
				.viewOrderBys(getViewOrderBys())
				.zipFileNamePrefix(getName())
				.pinstanceId(getPinstanceId())
				.clientAndOrgId(getClientAndOrgId())
				.build());

		if (!result.getDownloadFiles().isEmpty())
		{
			getResult().setDownloadFiles(result.getDownloadFiles());
		}
		return result.getSummaryMessage().translate(Env.getADLanguageOrBaseLanguage(getCtx()));
	}

	private ClientAndOrgId getClientAndOrgId()
	{
		return ClientAndOrgId.ofClientAndOrg(Env.getAD_Client_ID(getCtx()), Env.getAD_Org_ID(getCtx()));
	}
}
