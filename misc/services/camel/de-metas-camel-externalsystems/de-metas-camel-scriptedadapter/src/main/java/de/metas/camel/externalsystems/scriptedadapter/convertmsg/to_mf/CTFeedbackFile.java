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
import lombok.ToString;
import lombok.Value;

import java.time.Instant;

/** A downloaded feedback file. */
@Value
public class CTFeedbackFile
{
	@NonNull CTFeedbackFileKey key;
	@NonNull @ToString.Exclude byte[] content;

	/** @throws IllegalArgumentException if the content does not have the listed size (a short read must never be archived or deleted) */
	public CTFeedbackFile(@NonNull final CTFeedbackFileKey key, @NonNull final byte[] content)
	{
		if (content.length != key.getSize())
		{
			throw new IllegalArgumentException("Downloaded " + content.length + " bytes of " + key + " but the server lists " + key.getSize());
		}
		this.key = key;
		this.content = content;
	}

	public static CTFeedbackFile of(@NonNull final CTFeedbackFolder folder, @NonNull final String name, @NonNull final byte[] content, @NonNull final Instant modified)
	{
		return new CTFeedbackFile(new CTFeedbackFileKey(folder, name, modified, content.length), content);
	}

	@NonNull
	public CTFeedbackFolder getFolder()
	{
		return key.getFolder();
	}

	@NonNull
	public String getName()
	{
		return key.getName();
	}
}
