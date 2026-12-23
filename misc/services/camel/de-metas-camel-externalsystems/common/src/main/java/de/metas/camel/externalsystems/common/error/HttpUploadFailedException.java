/*
 * #%L
 * de-metas-camel-externalsystems-common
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

package de.metas.camel.externalsystems.common.error;

import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import de.metas.common.util.Check;
import de.metas.common.util.StringUtils;
import lombok.Getter;
import lombok.NonNull;
import org.apache.camel.RuntimeCamelException;

import javax.annotation.Nullable;
import java.net.SocketTimeoutException;

/**
 * An outbound HTTP upload that failed: the message is readable, {@link #getFailure()} is the structured outcome that
 * {@link ErrorProcessor#getErrorItem} hands to metasfresh with the error item. The cause (if any) is kept for the stack trace.
 */
public class HttpUploadFailedException extends RuntimeCamelException
{
	/** The response body is cut here for the message only: the message becomes the {@code AD_Issue} summary (2000 characters). */
	private static final int MAX_BODY_LENGTH_IN_MESSAGE = 1000;

	@Getter @NonNull private final JsonHttpUploadFailure failure;

	public HttpUploadFailedException(@NonNull final JsonHttpUploadFailure failure, @Nullable final Throwable cause)
	{
		super(buildMessage(failure, cause), cause);
		this.failure = failure;
	}

	@NonNull
	private static String buildMessage(@NonNull final JsonHttpUploadFailure failure, @Nullable final Throwable cause)
	{
		switch (failure.getKind())
		{
			case HTTP_STATUS:
				final String body = failure.getResponseBody();
				return "HTTP " + failure.getHttpStatus() + (Check.isBlank(body) ? "" : ": " + StringUtils.trunc(body, MAX_BODY_LENGTH_IN_MESSAGE));
			case TIMEOUT:
				// the request went out completely: either the answer did not come within the read timeout, or the connection closed before it came
				return cause == null || isReadTimeout(cause)
						? "The upload got no response within the read timeout"
						: "The upload was sent completely, but got no response: " + cause.getMessage();
			default:
				return "The upload failed without a response" + (cause != null ? ": " + cause.getMessage() : "");
		}
	}

	private static boolean isReadTimeout(@NonNull final Throwable throwable)
	{
		for (Throwable t = throwable; t != null; t = t.getCause() == t ? null : t.getCause())
		{
			if (t instanceof SocketTimeoutException)
			{
				return true;
			}
		}
		return false;
	}
}
