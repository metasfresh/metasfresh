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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf;

import com.google.common.annotations.VisibleForTesting;
import de.metas.camel.externalsystems.common.ProcessorHelper;
import de.metas.camel.externalsystems.common.error.HttpUploadFailedException;
import de.metas.camel.externalsystems.scriptedadapter.filename.FilenamePatternResolver;
import de.metas.common.externalsystem.endpoint.JsonEndpointAuthType;
import de.metas.common.externalsystem.endpoint.JsonExternalSystemEndpoint;
import de.metas.common.externalsystem.error.JsonHttpUploadFailure;
import de.metas.common.util.Check;
import de.metas.common.util.StringUtils;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.InvalidPayloadException;
import org.apache.camel.RuntimeCamelException;
import org.apache.camel.http.common.HttpMethods;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.HttpEntityWrapper;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.google.common.net.HttpHeaders.AUTHORIZATION;
import static de.metas.camel.externalsystems.scriptedadapter.ScriptedAdapterConstants.ROUTE_MSG_FROM_MF_CONTEXT;

/**
 * The upload of the authentication type {@code FormToken}: {@code multipart/form-data} with the form field {@code token} (never a header)
 * and the file field {@code upload} (the script's output, UTF-8, named {@value #UPLOAD_FILENAME_PATTERN}).
 * <p>
 * The call does not throw on a non-2xx response ({@code throwExceptionOnFailure=false}): {@link #raiseFailureIfAny} turns such a response
 * into an {@link HttpUploadFailedException} with the status and body, and {@link #wrapFailure} turns an exception of the call itself (no
 * response) into one of kind {@code TIMEOUT} or {@code TRANSPORT}. The receiver interprets the failure; nothing here is specific to it.
 * <p>
 * Single-request path only: the fan-out sub-route refuses this authentication type with a message that names the cause (one upload is one file).
 */
@Slf4j
@Component
public class FormTokenUploadProcessor
{
	/** Set while the upload awaits its response, so that only a failure of exactly that call is classified as TIMEOUT / TRANSPORT. */
	@VisibleForTesting static final String EXCHANGE_PROPERTY_UPLOAD_IN_FLIGHT = "formTokenUploadInFlight";

	/** Holds an {@link AtomicBoolean} that the request entity sets once the whole request body was written to the connection. */
	private static final String EXCHANGE_PROPERTY_UPLOAD_SENT = "formTokenUploadSent";

	@VisibleForTesting static final String UPLOAD_FILENAME_PATTERN = "{table}_{recordid}_{timestamp}.csv";

	/** The response body handed to metasfresh is cut here, so one error stays a sane size. */
	@VisibleForTesting static final int MAX_RESPONSE_BODY_LENGTH = 200_000;

	/**
	 * Builds the request. {@code bridgeEndpoint} keeps the request on the endpoint URL (incl. its own query such as {@code output=json}), so
	 * the Camel options appended here are not sent.
	 */
	public void prepareRequest(@NonNull final Exchange exchange)
	{
		final MsgFromMfContext msgFromMfContext = getMsgFromMfContext(exchange);

		final JsonExternalSystemEndpoint endpoint = msgFromMfContext.getEndpointParameters();
		Check.assumeEquals(endpoint.getAuthType(), JsonEndpointAuthType.FormToken);
		Check.assumeNotEmpty(endpoint.getEndpointUrl(), "endpointUrl must not be empty for FormToken auth");
		Check.assumeNotEmpty(endpoint.getToken(), "token must not be empty for FormToken auth");
		if (Boolean.TRUE.equals(endpoint.getIsFileUpload()))
		{
			// the endpoint window does not offer IsFileUpload for FormToken; this guards an endpoint configured otherwise (e.g. by a migration):
			// the generic file-upload body (JSON document + base64 file) would replace the multipart body built here
			throw new RuntimeCamelException("IsFileUpload cannot be combined with authentication type FormToken: the FormToken upload builds its own multipart body. Clear IsFileUpload on the endpoint");
		}

		final String fileName = FilenamePatternResolver.resolve(UPLOAD_FILENAME_PATTERN, SftpDeliveryProcessor.buildFilenameVariables(msgFromMfContext, null));
		FileUploadProcessor.setMultipartBody(exchange, MultipartEntityBuilder.create()
				.addTextBody("token", endpoint.getToken(), ContentType.TEXT_PLAIN)
				.addBinaryBody("upload",
						Objects.requireNonNull(msgFromMfContext.getScriptReturnValue(), "scriptReturnValue").getBytes(StandardCharsets.UTF_8),
						ContentType.create("text/plain"),
						fileName)
				.build());

		final String url = endpoint.getEndpointUrl();
		final StringBuilder uri = new StringBuilder(url)
				.append(url.contains("?") ? '&' : '?')
				.append("throwExceptionOnFailure=false&bridgeEndpoint=true");
		if (endpoint.getFormTokenReadTimeoutSec() != null)
		{
			uri.append("&responseTimeout=").append(TimeUnit.SECONDS.toMillis(endpoint.getFormTokenReadTimeoutSec()));
		}

		exchange.getIn().removeHeaders("CamelHttp*");
		exchange.getIn().removeHeader(AUTHORIZATION);
		exchange.getIn().setHeader(Exchange.HTTP_URI, uri.toString());
		exchange.getIn().setHeader(Exchange.HTTP_METHOD, HttpMethods.valueOf(endpoint.getMethod()));
	}

	/** Called right before the HTTP call, so that only that call is classified as TIMEOUT / TRANSPORT and not the preparation or any other step. */
	public void markInFlight(@NonNull final Exchange exchange) throws InvalidPayloadException
	{
		if (JsonEndpointAuthType.FormToken.equals(getMsgFromMfContext(exchange).getEndpointParameters().getAuthType()))
		{
			exchange.setProperty(EXCHANGE_PROPERTY_UPLOAD_IN_FLIGHT, Boolean.TRUE);

			// the HTTP client writes this entity as it is: once it was written completely, a failure without response is no transport failure
			final AtomicBoolean sent = new AtomicBoolean(false);
			exchange.setProperty(EXCHANGE_PROPERTY_UPLOAD_SENT, sent);
			exchange.getIn().setBody(new SentTrackingEntity(
					exchange.getIn().getMandatoryBody(byte[].class),
					ContentType.parse(exchange.getIn().getHeader(Exchange.CONTENT_TYPE, String.class)),
					sent));
		}
	}

	/** Called right after the HTTP call: a response that is not 2xx becomes the failure of kind {@code HTTP_STATUS}. */
	public void raiseFailureIfAny(@NonNull final Exchange exchange)
	{
		if (!takeInFlight(exchange))
		{
			return;
		}

		final Integer responseCode = exchange.getIn().getHeader(Exchange.HTTP_RESPONSE_CODE, Integer.class);
		if (responseCode != null && responseCode >= 200 && responseCode < 300)
		{
			return;
		}
		throw new HttpUploadFailedException(
				JsonHttpUploadFailure.ofHttpStatus(responseCode != null ? responseCode : 0, cut(exchange.getIn().getBody(String.class))),
				null);
	}

	/**
	 * For the route's exception handler: an exception thrown while the upload was in flight (no response at all) becomes the failure of kind
	 * {@code TIMEOUT} or {@code TRANSPORT}, with the original exception as its cause. Any other exception is left as it is.
	 * <ul>
	 * <li>{@code TIMEOUT} (result unknown, not resent): no answer within the read timeout, or the connection closed after the whole request was
	 * sent. The receiver's import runs to its end in that case; its spec asks not to send the file again right away.</li>
	 * <li>{@code TRANSPORT} (retried): no connection (this wins, also when the HTTP client resent the request by itself after a 503 / 429 and that
	 * resend could not connect: nothing of it reached the receiver), or the upload was not completed.</li>
	 * </ul>
	 */
	public void wrapFailure(@NonNull final Exchange exchange)
	{
		if (!takeInFlight(exchange))
		{
			return;
		}

		final Exception caught = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
		final AtomicBoolean sent = exchange.getProperty(EXCHANGE_PROPERTY_UPLOAD_SENT, AtomicBoolean.class);
		final boolean isUploadSent = sent != null && sent.get();
		final HttpUploadFailedException wrapped;
		if (caught == null || HttpUploadFailureCauses.isConnectFailure(caught))
		{
			// nothing of the last attempt reached the receiver (also when the client's own resend after a 503 / 429 cannot connect): retried
			wrapped = new HttpUploadFailedException(JsonHttpUploadFailure.ofTransport(), caught);
		}
		else if (HttpUploadFailureCauses.isReadTimeout(caught))
		{
			wrapped = new HttpUploadFailedException(JsonHttpUploadFailure.ofTimeout(), caught);
		}
		else if (isUploadSent)
		{
			// the last attempt's request was sent completely and the connection closed before its answer: the receiver may be importing it,
			// so it is not resent
			wrapped = new HttpUploadFailedException(JsonHttpUploadFailure.ofTimeout(), "The upload was sent completely, but got no response: " + caught.getMessage(), caught);
		}
		else
		{
			wrapped = new HttpUploadFailedException(JsonHttpUploadFailure.ofTransport(), caught);
		}
		log.warn("FormToken upload failed without a response ({})", wrapped.getFailure().getKind(), caught);

		exchange.setProperty(Exchange.EXCEPTION_CAUGHT, wrapped);
	}

	/** @return {@code true} if the upload was in flight; it is not in flight anymore afterwards */
	private static boolean takeInFlight(@NonNull final Exchange exchange)
	{
		return Boolean.TRUE.equals(exchange.removeProperty(EXCHANGE_PROPERTY_UPLOAD_IN_FLIGHT));
	}

	/** The request body; it records whether the current attempt wrote it completely into the connection (after the request head) */
	private static final class SentTrackingEntity extends HttpEntityWrapper
	{
		private final AtomicBoolean sent;

		private SentTrackingEntity(@NonNull final byte[] body, @NonNull final ContentType contentType, @NonNull final AtomicBoolean sent)
		{
			super(new ByteArrayEntity(body, contentType));
			this.sent = sent;
		}

		@Override
		public void writeTo(final OutputStream outStream) throws IOException
		{
			// per attempt: the HTTP client may resend the request by itself (e.g. after a 503), and only the last attempt counts
			sent.set(false);
			super.writeTo(outStream);
			outStream.flush();
			sent.set(true);
		}
	}

	@NonNull
	private static String cut(@Nullable final String responseBody)
	{
		return responseBody == null ? "" : StringUtils.trunc(responseBody, MAX_RESPONSE_BODY_LENGTH);
	}

	@NonNull
	private static MsgFromMfContext getMsgFromMfContext(@NonNull final Exchange exchange)
	{
		return ProcessorHelper.getPropertyOrThrowError(exchange, ROUTE_MSG_FROM_MF_CONTEXT, MsgFromMfContext.class);
	}
}
