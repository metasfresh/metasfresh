/*
 * #%L
 * de.metas.ui.web.base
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

package de.metas.ui.web.process.download;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.google.common.io.BaseEncoding;
import de.metas.util.Check;
import lombok.EqualsAndHashCode;
import lombok.NonNull;
import lombok.ToString;

import java.security.SecureRandom;

/**
 * The random token by which a user fetches one file registered in {@link DownloadFileProxyService}.
 */
@EqualsAndHashCode
@ToString
public final class DownloadFileToken
{
	private static final int RANDOM_BYTES = 16;

	private final String value;

	private DownloadFileToken(@NonNull final String value)
	{
		Check.assumeNotEmpty(value, "token shall not be empty");
		this.value = value;
	}

	@JsonCreator
	public static DownloadFileToken ofString(@NonNull final String value)
	{
		return new DownloadFileToken(value);
	}

	/**
	 * @return 128 random bits as 32 lower-case hex characters
	 */
	static DownloadFileToken newRandom(@NonNull final SecureRandom secureRandom)
	{
		final byte[] bytes = new byte[RANDOM_BYTES];
		secureRandom.nextBytes(bytes);
		return new DownloadFileToken(BaseEncoding.base16().lowerCase().encode(bytes));
	}

	@JsonValue
	public String getAsString()
	{
		return value;
	}
}
