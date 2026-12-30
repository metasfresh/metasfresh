/*
 * #%L
 * de-metas-common-externalsystem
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

package de.metas.common.externalsystem.error;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.common.rest_api.v2.JsonErrorItem;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;

/**
 * How an outbound HTTP upload failed, as structured data: the camel error route sends it as the parameter {@value #PARAMETER_NAME} of the
 * {@link JsonErrorItem} (with the error code {@value #ERROR_CODE}), next to the readable message, so the receiver needs not parse a message.
 */
@Value
@Builder
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonHttpUploadFailure
{
	public static final String ERROR_CODE = "HttpUploadFailed";
	public static final String PARAMETER_NAME = "httpUploadFailure";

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
	@JsonInclude(JsonInclude.Include.NON_NULL)
	@Nullable Integer httpStatus;

	/** The body of the response; empty without a response. */
	@NonNull @Builder.Default String responseBody = "";

	@NonNull
	public static JsonHttpUploadFailure ofHttpStatus(final int httpStatus, @Nullable final String responseBody)
	{
		return builder().kind(Kind.HTTP_STATUS).httpStatus(httpStatus).responseBody(responseBody != null ? responseBody : "").build();
	}

	@NonNull
	public static JsonHttpUploadFailure ofTimeout()
	{
		return builder().kind(Kind.TIMEOUT).build();
	}

	@NonNull
	public static JsonHttpUploadFailure ofTransport()
	{
		return builder().kind(Kind.TRANSPORT).build();
	}

	/** @return an error item builder that carries this failure; the caller adds the message and the rest */
	@NonNull
	public JsonErrorItem.JsonErrorItemBuilder toErrorItem()
	{
		return JsonErrorItem.builder()
				.errorCode(ERROR_CODE)
				.parameter(PARAMETER_NAME, this);
	}

	/** @return the failure the given (received) error item carries; {@code null} if it carries none */
	@Nullable
	public static JsonHttpUploadFailure ofErrorItemOrNull(@NonNull final JsonErrorItem errorItem, @NonNull final ObjectMapper objectMapper)
	{
		final Object parameter = errorItem.getParameters().get(PARAMETER_NAME);
		return parameter != null ? objectMapper.convertValue(parameter, JsonHttpUploadFailure.class) : null;
	}
}
