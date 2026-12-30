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

import javax.annotation.Nullable;
import java.time.Instant;

/** The backend's REST contract the poller depends on: fetch configuration, file verdict and the report of a failed fetch. */
public interface CTFeedbackBackend
{
	/** @return the instant before which no file is fetched */
	@NonNull Instant getFetchFrom();

	@NonNull CTFeedbackVerdict getVerdict(@NonNull CTFeedbackFile file);

	/**
	 * Reports a failure of the fetch to metasfresh, which records an issue and notifies the dispatchers.
	 *
	 * @param fileName the poller's key of the file that could not be processed; {@code null} if the poll as a whole failed
	 */
	void reportFetchFailure(@Nullable String fileName, @NonNull String errorText);
}
