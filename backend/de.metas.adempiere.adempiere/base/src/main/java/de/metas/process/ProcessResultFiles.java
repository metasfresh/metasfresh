/*
 * #%L
 * de.metas.adempiere.adempiere.base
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

package de.metas.process;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.google.common.collect.ImmutableList;
import de.metas.report.ReportResultData;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.util.List;

/**
 * What a process hands to the user: either one report to open (OPEN) or one or more files to download (DOWNLOAD).
 */
@Value
public class ProcessResultFiles
{
	public enum Disposition
	{
		OPEN, DOWNLOAD
	}

	@NonNull Disposition disposition;

	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonProperty("openReport")
	@Nullable ReportResultData openReportOrNull;

	@NonNull ImmutableList<ProcessResultFile> downloadFiles;

	public static ProcessResultFiles ofOpen(@NonNull final ReportResultData report)
	{
		return new ProcessResultFiles(Disposition.OPEN, report, ImmutableList.of());
	}

	public static ProcessResultFiles ofDownload(@NonNull final List<ProcessResultFile> files)
	{
		return new ProcessResultFiles(Disposition.DOWNLOAD, null, ImmutableList.copyOf(files));
	}

	@JsonCreator
	private ProcessResultFiles(
			@JsonProperty("disposition") @NonNull final Disposition disposition,
			@JsonProperty("openReport") @Nullable final ReportResultData openReportOrNull,
			@JsonProperty("downloadFiles") @Nullable final List<ProcessResultFile> downloadFiles)
	{
		final ImmutableList<ProcessResultFile> files = downloadFiles != null ? ImmutableList.copyOf(downloadFiles) : ImmutableList.of();
		if (disposition == Disposition.OPEN)
		{
			if (openReportOrNull == null || !files.isEmpty())
			{
				throw new AdempiereException("OPEN needs exactly one report and no download files");
			}
		}
		else if (openReportOrNull != null || files.isEmpty())
		{
			throw new AdempiereException("DOWNLOAD needs a non-empty list of files and no report");
		}
		this.disposition = disposition;
		this.openReportOrNull = openReportOrNull;
		this.downloadFiles = files;
	}

	@JsonIgnore
	public boolean isDownload()
	{
		return disposition == Disposition.DOWNLOAD;
	}
}
