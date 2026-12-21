/*
 * #%L
 * de-metas-camel-scriptedadapter
 * %%
 * Copyright (C) 2025 metas GmbH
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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.camel.externalsystems.common.JsonObjectMapperHolder;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.apache.camel.RuntimeCamelException;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The outcome envelope of a failed {@code FormToken} upload, handed to the backend as the message of the posted
 * {@code JsonError}: {@code {"ctUpload":1,"kind":"HTTP"|"TIMEOUT"|"TRANSPORT","httpCode":<int or null>,"body":"<response body>"}}.
 * <ul>
 *     <li>{@code HTTP}: a response with a status other than 2xx arrived.</li>
 *     <li>{@code TIMEOUT}: the request was sent completely and no response came within the read timeout.</li>
 *     <li>{@code TRANSPORT}: no connection, or the upload was not completed.</li>
 * </ul>
 */
@UtilityClass
public class CTUploadEnvelope
{
	public static final int VERSION = 1;

	/** The response body is cut here, so one envelope stays a sane size for the error log. */
	public static final int MAX_BODY_LENGTH = 200_000;

	private static final ObjectMapper objectMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();

	public enum Kind
	{
		HTTP,
		TIMEOUT,
		TRANSPORT
	}

	@NonNull
	public static String ofHttp(final int httpCode, @Nullable final String responseBody)
	{
		final String body = responseBody == null ? "" : responseBody;
		return toJson(Kind.HTTP, httpCode, body.length() > MAX_BODY_LENGTH ? body.substring(0, MAX_BODY_LENGTH) : body);
	}

	@NonNull
	public static String ofTimeout()
	{
		return toJson(Kind.TIMEOUT, null, "");
	}

	@NonNull
	public static String ofTransport()
	{
		return toJson(Kind.TRANSPORT, null, "");
	}

	@NonNull
	public static RuntimeCamelException exceptionOf(@NonNull final String envelope)
	{
		return new RuntimeCamelException(envelope);
	}

	@NonNull
	private static String toJson(@NonNull final Kind kind, @Nullable final Integer httpCode, @NonNull final String body)
	{
		final Map<String, Object> envelope = new LinkedHashMap<>();
		envelope.put("ctUpload", VERSION);
		envelope.put("kind", kind.name());
		envelope.put("httpCode", httpCode);
		envelope.put("body", body);
		try
		{
			return objectMapper.writeValueAsString(envelope);
		}
		catch (final JsonProcessingException e)
		{
			throw new RuntimeCamelException("Unable to serialize the upload outcome envelope", e);
		}
	}
}
