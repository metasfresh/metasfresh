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
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.archive.ArchiveId;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;

/**
 * One file a process offers for download. Exactly one source is set: an archive or a temporary file.
 */
@Value
public class ProcessResultFile
{
	@NonNull String filename;
	@NonNull String contentType;
	@JsonInclude(JsonInclude.Include.NON_NULL) @Nullable ArchiveId archiveId;
	@JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String tempFilePath;

	@Builder
	@JsonCreator
	private ProcessResultFile(
			@JsonProperty("filename") @NonNull final String filename,
			@JsonProperty("contentType") @NonNull final String contentType,
			@JsonProperty("archiveId") @Nullable final ArchiveId archiveId,
			@JsonProperty("tempFilePath") @Nullable final String tempFilePath)
	{
		if ((archiveId == null) == (tempFilePath == null))
		{
			throw new AdempiereException("Exactly one of archiveId and tempFilePath must be set: archiveId=" + archiveId + ", tempFilePath=" + tempFilePath);
		}
		this.filename = filename;
		this.contentType = contentType;
		this.archiveId = archiveId;
		this.tempFilePath = tempFilePath;
	}
}
