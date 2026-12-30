/*
 * #%L
 * de.metas.externalsystem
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

package de.metas.externalsystem;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.springframework.http.HttpStatus;

import javax.annotation.Nullable;
import java.util.Optional;

/** How an outbound HTTP upload failed; the receiving system's meaning of the answer is up to the listener that knows the system. */
@Value
@Builder
public class HttpUploadFailure
{
	public enum Kind
	{
		/** A response with a status other than 2xx arrived. */
		HTTP_STATUS,
		/** The request was sent completely and no response came within the read timeout. */
		TIMEOUT,
		/** No connection, or the request was not sent completely. */
		TRANSPORT
	}

	@NonNull Kind kind;

	/** The status of the response; only for {@link Kind#HTTP_STATUS}. */
	@Nullable Integer httpStatus;

	/** The body of the response; empty without a response. */
	@NonNull @Builder.Default String responseBody = "";

	/** @return the status of the response, if it is a known HTTP status */
	@NonNull
	public Optional<HttpStatus> getKnownHttpStatus()
	{
		return httpStatus != null ? Optional.ofNullable(HttpStatus.resolve(httpStatus)) : Optional.empty();
	}
}
