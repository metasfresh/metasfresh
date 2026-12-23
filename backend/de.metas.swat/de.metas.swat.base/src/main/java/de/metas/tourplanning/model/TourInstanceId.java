/*
 * #%L
 * de.metas.swat.base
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

package de.metas.tourplanning.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.util.Check;
import de.metas.util.lang.RepoIdAware;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;

/** The id of an {@code M_Tour_Instance}. */
@Value
public class TourInstanceId implements RepoIdAware
{
	int repoId;

	private TourInstanceId(final int repoId)
	{
		this.repoId = Check.assumeGreaterThanZero(repoId, I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID);
	}

	@NonNull
	@JsonCreator
	public static TourInstanceId ofRepoId(final int repoId)
	{
		return new TourInstanceId(repoId);
	}

	@Nullable
	public static TourInstanceId ofRepoIdOrNull(final int repoId)
	{
		return repoId > 0 ? new TourInstanceId(repoId) : null;
	}

	public static int toRepoId(@Nullable final TourInstanceId tourInstanceId)
	{
		return tourInstanceId != null ? tourInstanceId.getRepoId() : -1;
	}

	@JsonValue
	@Override
	public int getRepoId()
	{
		return repoId;
	}
}
