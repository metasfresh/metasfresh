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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.camel.externalsystems.common.ExternalSystemCamelConstants;
import de.metas.camel.externalsystems.common.JsonObjectMapperHolder;
import de.metas.common.externalsystem.connecttransport.JsonCTFetchConfig;
import de.metas.common.externalsystem.connecttransport.JsonCTFileVerdictRequest;
import de.metas.common.externalsystem.connecttransport.JsonCTFileVerdictResponse;
import de.metas.common.externalsystem.connecttransport.JsonCTImportError;
import de.metas.common.externalsystem.connecttransport.JsonCTPodRequest;
import de.metas.common.rest_api.v2.JsonApiResponse;
import lombok.NonNull;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.component.http.HttpMethods;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * The metasfresh REST endpoints of the Connect-Transport feedback ({@code <api v2 base>/connecttransport/...}).
 * <p>
 * The calls go through Camel's HTTP component and carry the configured Importeur's token, so metasfresh records the results under that user
 * and not under Camel's service user (the Camel core turns the token into the authorization of the call). File contents are sent but never
 * logged here.
 */
public class CTMetasfreshFeedbackClient implements CTFeedbackBackend
{
	private static final String PATH = "/connecttransport";

	@NonNull private final ProducerTemplate producerTemplate;
	@NonNull private final String baseUrl;
	@NonNull private final String endpointName;
	@NonNull private final String mfAuthToken;
	private final ObjectMapper objectMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();

	/**
	 * @param apiV2BaseUrl the value of {@code metasfresh.api.v2.baseurl}, e.g. {@code http://localhost:8282/api/v2}
	 * @param endpointName the configured endpoint, named in the reports of failed fetches
	 * @param mfAuthToken  the API token of the configuration's Importeur
	 */
	public CTMetasfreshFeedbackClient(
			@NonNull final ProducerTemplate producerTemplate,
			@NonNull final String apiV2BaseUrl,
			@NonNull final String endpointName,
			@NonNull final String mfAuthToken)
	{
		this.producerTemplate = producerTemplate;
		this.baseUrl = apiV2BaseUrl.replaceAll("/+$", "") + PATH;
		this.endpointName = endpointName;
		this.mfAuthToken = mfAuthToken;
	}

	/** @return {@link Instant#MAX} when the backend has no (valid) value: then nothing is fetched */
	@Override
	@NonNull
	public Instant getFetchFrom()
	{
		final JsonNode answer = readAnswer(send(HttpMethods.GET, "/fetchConfig", null));
		// the key must be there (null = "not configured" is an answer): a missing key is a changed or foreign answer, not "never fetch"
		if (!answer.has("fetchFrom"))
		{
			throw new IllegalStateException("The fetchConfig answer of metasfresh has no 'fetchFrom'");
		}
		final String fetchFrom = convert(answer, JsonCTFetchConfig.class).getFetchFrom();
		if (fetchFrom == null || fetchFrom.isBlank())
		{
			return Instant.MAX;
		}
		return OffsetDateTime.parse(fetchFrom).toInstant();
	}

	@Override
	@NonNull
	public CTFeedbackVerdict getVerdict(@NonNull final CTFeedbackFile file)
	{
		final JsonCTFileVerdictRequest request = new JsonCTFileVerdictRequest(file.getFolder().name(), file.getName(), file.getContent());
		final JsonCTFileVerdictResponse response = convert(readAnswer(send(HttpMethods.POST, "/fileVerdict", request)), JsonCTFileVerdictResponse.class);
		// anything but a clear answer must never lead to a delete on the server
		return CTFeedbackVerdict.valueOf(response.getVerdict());
	}

	/** @param eventsJson the output of the import script: {@code {"events":[...]}} */
	public void postEvents(@NonNull final String eventsJson)
	{
		sendRaw(HttpMethods.POST, "/events", eventsJson);
	}

	public void postPod(@NonNull final String fileName, @NonNull final byte[] content)
	{
		send(HttpMethods.POST, "/pod", new JsonCTPodRequest(fileName, content));
	}

	@Override
	public void reportFetchFailure(@Nullable final String fileName, @NonNull final String errorText)
	{
		send(HttpMethods.POST, "/importError", new JsonCTImportError(endpointName, fileName, errorText));
	}

	private String send(final HttpMethods method, final String path, final Object request)
	{
		try
		{
			return sendRaw(method, path, request != null ? objectMapper.writeValueAsString(request) : null);
		}
		catch (final IOException e)
		{
			throw new IllegalStateException("Cannot serialize the request to " + path, e);
		}
	}

	private String sendRaw(final HttpMethods method, final String path, final String body)
	{
		final Exchange result = producerTemplate.request(baseUrl + path, exchange -> {
			exchange.setProperty(ExternalSystemCamelConstants.PROPERTY_MF_AUTH_TOKEN, mfAuthToken);
			exchange.getIn().setHeader(Exchange.HTTP_METHOD, method);
			exchange.getIn().setHeader(Exchange.CONTENT_TYPE, "application/json;charset=UTF-8");
			if (body != null)
			{
				exchange.getIn().setBody(body.getBytes(StandardCharsets.UTF_8));
			}
		});
		if (result.getException() != null)
		{
			// the exception names the URL and the status, never the request body
			throw new IllegalStateException("Call to metasfresh " + method + " " + PATH + path + " failed: " + result.getException().getMessage(), result.getException());
		}
		final String response = result.getMessage().getBody(String.class);
		return response != null ? response : "";
	}

	/**
	 * The answer object. A configuration of the metasfresh API audit may wrap it into a {@link JsonApiResponse}: that is unwrapped.
	 * Anything that is not a JSON object is an error.
	 */
	private JsonNode readAnswer(final String json)
	{
		JsonNode answer = readTree(json);
		if (answer != null && answer.has("endpointResponse"))
		{
			answer = objectMapper.valueToTree(convert(answer, JsonApiResponse.class).getEndpointResponse());
		}
		if (answer == null || !answer.isObject())
		{
			throw new IllegalStateException("Unexpected answer of metasfresh: not a JSON object");
		}
		return answer;
	}

	private <T> T convert(final JsonNode answer, final Class<T> type)
	{
		try
		{
			return objectMapper.treeToValue(answer, type);
		}
		catch (final IOException | IllegalArgumentException e)
		{
			throw new IllegalStateException("Unexpected answer of metasfresh: not a " + type.getSimpleName() + ": " + e.getMessage(), e);
		}
	}

	private JsonNode readTree(final String json)
	{
		try
		{
			return objectMapper.readTree(json);
		}
		catch (final IOException e)
		{
			throw new IllegalStateException("Unreadable answer of metasfresh: " + e.getMessage(), e);
		}
	}
}
