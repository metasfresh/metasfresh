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

/**
 * A feedback file could not be imported. The sink reports it to metasfresh itself, once per file (again at the next attempt if that report failed),
 * so the poller does not report it a second time.
 */
public class CTFeedbackImportFailedException extends RuntimeException
{
	public CTFeedbackImportFailedException(@NonNull final String message, @NonNull final Throwable cause)
	{
		super(message, cause);
	}
}
