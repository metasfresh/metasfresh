/*
 * #%L
 * de-metas-camel-scriptedadapter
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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.to_mf;

import lombok.NonNull;
import lombok.Value;

import java.time.Instant;

/**
 * Identifies a file on the server as the poller saw it listed: a file with the same name but another modification time or size is another
 * file. {@link #getAsString()} is the key of the poll state, of the import-error notices and of the reports to metasfresh.
 */
@Value
public class CTFeedbackFileKey
{
	@NonNull CTFeedbackFolder folder;
	@NonNull String name;
	@NonNull Instant modified;
	long size;

	/** {@code <folder>/<name>@<mtime>-<size>} */
	@NonNull
	public String getAsString()
	{
		return folder + "/" + getArchiveFileName();
	}

	/** {@code <name>@<mtime>-<size>}: the name of the archived copy in the archive's subfolder of {@link #getFolder()} */
	@NonNull
	public String getArchiveFileName()
	{
		return name + "@" + modified.getEpochSecond() + "-" + size;
	}

	@Override
	public String toString()
	{
		return getAsString();
	}
}
