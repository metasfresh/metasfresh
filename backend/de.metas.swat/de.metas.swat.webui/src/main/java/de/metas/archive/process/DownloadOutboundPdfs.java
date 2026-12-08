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

import de.metas.document.archive.api.ArchiveFileNameService;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.process.IProcessPrecondition;
import de.metas.process.ProcessPreconditionsResolution;
import de.metas.ui.web.process.adprocess.ViewBasedProcessTemplate;
import de.metas.ui.web.window.datatypes.DocumentIdsSelection;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.service.ISysConfigBL;
import org.compiere.SpringContextHolder;
import org.compiere.util.Env;

/**
 * Offers the last archived PDF of each selected {@code C_Doc_Outbound_Log} row for download,
 * as separate files or (above a threshold) as one zip.
 */
public class DownloadOutboundPdfs extends ViewBasedProcessTemplate implements IProcessPrecondition
{
	private static final String SYSCONFIG_MaxSelectionSize = "de.metas.archive.download.MaxSelectionSize";
	private static final String SYSCONFIG_ZipIfMoreThan = "de.metas.archive.download.ZipIfMoreThan";
	private static final int DEFAULT_MaxSelectionSize = 500;
	private static final int DEFAULT_ZipIfMoreThan = 500;

	@NonNull private final IArchiveBL archiveBL = Services.get(IArchiveBL.class);
	@NonNull private final IDocOutboundDAO docOutboundDAO = Services.get(IDocOutboundDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final ArchiveFileNameService archiveFileNameService = SpringContextHolder.instance.getBean(ArchiveFileNameService.class);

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
		final int max = getMaxSelectionSize();
		if (max > 0 && count > max)
		{
			return ProcessPreconditionsResolution.rejectBecauseTooManyRecordsSelected(max);
		}

		return ProcessPreconditionsResolution.accept();
	}

	@Override
	protected String doIt() throws Exception
	{
		final DownloadOutboundPdfsCommand.Result result = DownloadOutboundPdfsCommand.builder()
				.archiveBL(archiveBL)
				.archiveFileNameService(archiveFileNameService)
				.logs(OutboundLogSelection.streamLogs(getView(), getSelectedRowIds(), getViewOrderBys(), docOutboundDAO))
				.zipIfMoreThan(getZipIfMoreThan())
				.zipFileNamePrefix(getName())
				.pinstanceId(getPinstanceId())
				.build()
				.execute();

		if (!result.getDownloadFiles().isEmpty())
		{
			getResult().setDownloadFiles(result.getDownloadFiles());
		}
		return result.getSummaryMessage().translate(Env.getADLanguageOrBaseLanguage(getCtx()));
	}

	private int getMaxSelectionSize()
	{
		return getSysConfigInt(SYSCONFIG_MaxSelectionSize, DEFAULT_MaxSelectionSize);
	}

	private int getZipIfMoreThan()
	{
		return getSysConfigInt(SYSCONFIG_ZipIfMoreThan, DEFAULT_ZipIfMoreThan);
	}

	private int getSysConfigInt(final String name, final int defaultValue)
	{
		return sysConfigBL.getIntValue(name, defaultValue, Env.getAD_Client_ID(getCtx()), Env.getAD_Org_ID(getCtx()));
	}
}
