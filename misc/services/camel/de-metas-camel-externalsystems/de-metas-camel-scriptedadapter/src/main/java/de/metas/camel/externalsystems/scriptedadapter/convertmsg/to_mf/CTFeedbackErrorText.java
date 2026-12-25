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
import lombok.experimental.UtilityClass;

/** The error text sent to metasfresh for a failed fetch or import: the message only (never file content), bounded in length. */
@UtilityClass
class CTFeedbackErrorText
{
	static final int MAX_LENGTH = 500;

	@NonNull
	static String of(@NonNull final Throwable failure)
	{
		final String message = failure.getMessage();
		return shorten(message == null || message.isBlank() ? failure.getClass().getSimpleName() : message);
	}

	@NonNull
	static String shorten(final String text)
	{
		final String result = text == null || text.isBlank() ? "unknown error" : text;
		return result.length() <= MAX_LENGTH ? result : result.substring(0, MAX_LENGTH);
	}
}
