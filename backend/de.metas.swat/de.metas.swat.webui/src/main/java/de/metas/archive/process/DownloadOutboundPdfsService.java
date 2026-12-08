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
import de.metas.organization.ClientAndOrgId;
import de.metas.organization.OrgId;
import de.metas.process.PInstanceId;
import de.metas.ui.web.view.IView;
import de.metas.ui.web.window.datatypes.DocumentIdsSelection;
import de.metas.ui.web.window.model.DocumentQueryOrderByList;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.archive.api.IArchiveBL;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * Settings and execution of "Download PDF" on {@code C_Doc_Outbound_Log} view rows.
 */
@Service
@RequiredArgsConstructor
public class DownloadOutboundPdfsService
{
	private static final String SYSCONFIG_MaxSelectionSize = "de.metas.archive.download.MaxSelectionSize";
	private static final String SYSCONFIG_ZipIfMoreThan = "de.metas.archive.download.ZipIfMoreThan";
	private static final int DEFAULT_MaxSelectionSize = 500;
	private static final int DEFAULT_ZipIfMoreThan = 500;

	@NonNull private final IArchiveBL archiveBL = Services.get(IArchiveBL.class);
	@NonNull private final IDocOutboundDAO docOutboundDAO = Services.get(IDocOutboundDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);
	@NonNull private final ArchiveFileNameService archiveFileNameService;

	@Value
	@Builder
	public static class Request
	{
		@NonNull IView view;
		@NonNull DocumentIdsSelection selectedRowIds;
		@NonNull DocumentQueryOrderByList viewOrderBys;
		@NonNull String zipFileNamePrefix;
		@NonNull PInstanceId pinstanceId;
		@NonNull ClientId clientId;
	}

	/**
	 * @return 0 or below means no limit
	 */
	public int getMaxSelectionSize(@NonNull final ClientId clientId)
	{
		return sysConfigBL.getIntValue(SYSCONFIG_MaxSelectionSize, DEFAULT_MaxSelectionSize, toClientAndOrgId(clientId));
	}

	/** The settings are overridable per client only (ConfigurationLevel C), so they are read with org 0, never the login org. */
	private static ClientAndOrgId toClientAndOrgId(@NonNull final ClientId clientId)
	{
		return ClientAndOrgId.ofClientAndOrg(clientId, OrgId.ANY);
	}

	private int getZipIfMoreThan(@NonNull final ClientId clientId)
	{
		return sysConfigBL.getIntValue(SYSCONFIG_ZipIfMoreThan, DEFAULT_ZipIfMoreThan, toClientAndOrgId(clientId));
	}

	DownloadOutboundPdfsCommand.Result download(@NonNull final Request request) throws IOException
	{
		return DownloadOutboundPdfsCommand.builder()
				.archiveBL(archiveBL)
				.archiveFileNameService(archiveFileNameService)
				.logs(OutboundLogSelection.streamLogs(request.getView(), request.getSelectedRowIds(), request.getViewOrderBys(), docOutboundDAO))
				.zipIfMoreThan(getZipIfMoreThan(request.getClientId()))
				.zipFileNamePrefix(request.getZipFileNamePrefix())
				.pinstanceId(request.getPinstanceId())
				.build()
				.execute();
	}
}
