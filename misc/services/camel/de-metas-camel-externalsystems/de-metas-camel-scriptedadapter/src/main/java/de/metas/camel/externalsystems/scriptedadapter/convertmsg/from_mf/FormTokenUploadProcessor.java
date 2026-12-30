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
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.InvalidPayloadException;
import org.apache.camel.RuntimeCamelException;
import org.apache.camel.http.base.HttpOperationFailedException;
import org.apache.camel.http.common.HttpMethods;
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.HttpEntityWrapper;
import org.springframework.stereotype.Component;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.google.common.net.HttpHeaders.AUTHORIZATION;
import static de.metas.camel.externalsystems.scriptedadapter.ScriptedAdapterConstants.ROUTE_MSG_FROM_MF_CONTEXT;

/**
 * The upload of the authentication type {@code FormToken}: {@code multipart/form-data} with the form field {@code token} (never a header) and
 * the file field {@code upload} carrying the script's output. These two field names are what defines the authentication type, so they are
 * fixed. The file itself follows the endpoint's settings: its name ({@code httpFilenamePattern}), its charset ({@code httpCharset}) and the
 * content type of its part ({@code contentType}); an empty setting takes its default from {@link UploadSettings}.
 * <p>
 * The upload is in flight from {@link #markInFlight} to {@link #endInFlight}; {@link #wrapFailure} turns an exception of exactly that call into an
 * {@link HttpUploadFailedException}: a non-2xx response into one of kind {@code HTTP_STATUS} with the status and body, a call without response
 * into one of kind {@code TIMEOUT} or {@code TRANSPORT}. The receiver interprets the failure; nothing here is specific to it.
 * <p>
 * Single-request path only: the fan-out sub-route refuses this authentication type with a message that names the cause (one upload is one file).
 */
@Slf4j
@Component
public class FormTokenUploadProcessor
{
	/** Set while the upload awaits its response, so that only a failure of exactly that call becomes an upload failure. */
	private static final String EXCHANGE_PROPERTY_UPLOAD_IN_FLIGHT = "formTokenUploadInFlight";

	/** Holds an {@link AtomicBoolean} that the request entity sets once the whole request body was written to the connection. */
	private static final String EXCHANGE_PROPERTY_UPLOAD_SENT = "formTokenUploadSent";

	/**
	 * The charset the HTTP client writes the part headers in (its default "strict" multipart mode), so the file name too: an umlaut goes out as one
	 * ISO-8859-1 byte, a character beyond ISO-8859-1 cannot go out at all. The UTF-8 modes of the client either percent-encode the name or drop
	 * the content type of the token part, which would change what every receiver gets.
	 */
	private static final Charset FILE_NAME_CHARSET = StandardCharsets.ISO_8859_1;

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

		final UploadSettings settings = UploadSettings.of(endpoint);
		final String fileName = FilenamePatternResolver.resolve(settings.getFilenamePattern(), OutboundFileHelper.buildFilenameVariables(msgFromMfContext, null));
		if (!FILE_NAME_CHARSET.newEncoder().canEncode(fileName))
		{
			throw new RuntimeCamelException("The upload file name " + fileName + " has a character that cannot be sent: the part headers of the upload are written in "
					+ FILE_NAME_CHARSET.name() + ". Change the upload file name pattern of the endpoint");
		}
		OutboundFileHelper.setMultipartBody(exchange, MultipartEntityBuilder.create()
				.addTextBody("token", endpoint.getToken(), ContentType.TEXT_PLAIN)
				.addBinaryBody("upload",
						settings.encode(Objects.requireNonNull(msgFromMfContext.getScriptReturnValue(), "scriptReturnValue")),
						settings.getContentType(),
						fileName)
				.build());

		final String url = endpoint.getEndpointUrl();
		final StringBuilder uri = new StringBuilder(url)
				.append(url.contains("?") ? '&' : '?')
				.append("bridgeEndpoint=true")
				.append("&httpClientConfigurer=#class:").append(FormTokenHttpClientConfigurer.class.getName());
		if (endpoint.getFormTokenReadTimeoutSec() != null)
		{
			uri.append("&responseTimeout=").append(TimeUnit.SECONDS.toMillis(endpoint.getFormTokenReadTimeoutSec()));
		}

		exchange.getIn().removeHeaders("CamelHttp*");
		exchange.getIn().removeHeader(AUTHORIZATION);
		exchange.getIn().setHeader(Exchange.HTTP_URI, uri.toString());
		exchange.getIn().setHeader(Exchange.HTTP_METHOD, HttpMethods.valueOf(endpoint.getMethod()));
	}

	/** Marks a {@code FormToken} upload as in flight and makes its request body record whether it was sent completely. */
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

	/** Ends the in-flight mark of a successful upload, so that a failure of a later step is not taken for a failure of the upload. */
	public void endInFlight(@NonNull final Exchange exchange)
	{
		exchange.removeProperty(EXCHANGE_PROPERTY_UPLOAD_IN_FLIGHT);
	}

	/**
	 * For the route's exception handler: an exception thrown while the upload was in flight becomes an {@link HttpUploadFailedException}, with the
	 * original exception as its cause. Any other exception is left as it is.
	 * <ul>
	 * <li>{@code HTTP_STATUS}: a response that is not 2xx, with its status and body.</li>
	 * <li>{@code TIMEOUT}: no response within the read timeout, or the connection closed after the whole request was sent; the receiver may still
	 * process the upload, so its result is unknown.</li>
	 * <li>{@code TRANSPORT}: no connection (also a TLS handshake that breaks off), or the upload was not sent completely: nothing reached the
	 * receiver.</li>
	 * </ul>
	 */
	public void wrapFailure(@NonNull final Exchange exchange)
	{
		if (!takeInFlight(exchange))
		{
			return;
		}

		final Exception caught = exchange.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
		if (caught instanceof HttpOperationFailedException)
		{
			final HttpOperationFailedException httpFailure = (HttpOperationFailedException)caught;
			exchange.setProperty(Exchange.EXCEPTION_CAUGHT, new HttpUploadFailedException(
					JsonHttpUploadFailure.ofHttpStatus(httpFailure.getStatusCode(), cut(httpFailure.getResponseBody())),
					httpFailure));
			return;
		}

		final AtomicBoolean sent = exchange.getProperty(EXCHANGE_PROPERTY_UPLOAD_SENT, AtomicBoolean.class);
		final boolean isUploadSent = sent != null && sent.get();
		final HttpUploadFailedException wrapped;
		if (caught == null || HttpUploadFailureCauses.isConnectFailure(caught))
		{
			// nothing of the upload reached the receiver
			wrapped = new HttpUploadFailedException(JsonHttpUploadFailure.ofTransport(), caught);
		}
		else if (HttpUploadFailureCauses.isReadTimeout(caught))
		{
			wrapped = new HttpUploadFailedException(JsonHttpUploadFailure.ofTimeout(), caught);
		}
		else if (isUploadSent)
		{
			// the request was sent completely and the connection closed before its answer: the receiver may be processing it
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

	/** The request body; it records whether it was written completely into the connection (after the request head). There is one attempt only, see {@link FormTokenHttpClientConfigurer} */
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
			super.writeTo(outStream);
			outStream.flush();
			sent.set(true);
		}
	}

	/** The settings of the uploaded file: the endpoint's own, and the defaults for the ones it leaves empty. */
	@Value
	private static class UploadSettings
	{
		private static final String DEFAULT_FILENAME_PATTERN = "{table}_{recordid}_{timestamp}.csv";
		private static final Charset DEFAULT_CHARSET = StandardCharsets.UTF_8;
		private static final ContentType DEFAULT_CONTENT_TYPE = ContentType.create("text/plain");

		@NonNull String filenamePattern;
		@NonNull Charset charset;
		/** as configured, without a charset parameter of its own unless the configured value has one */
		@NonNull ContentType contentType;

		@NonNull
		static UploadSettings of(@NonNull final JsonExternalSystemEndpoint endpoint)
		{
			final String filenamePattern = StringUtils.trimBlankToNull(endpoint.getHttpFilenamePattern());
			final String charsetName = StringUtils.trimBlankToNull(endpoint.getHttpCharset());
			final String contentType = StringUtils.trimBlankToNull(endpoint.getContentType());
			return new UploadSettings(
					filenamePattern != null ? filenamePattern : DEFAULT_FILENAME_PATTERN,
					charsetName != null ? toCharset(charsetName) : DEFAULT_CHARSET,
					contentType != null ? ContentType.parse(contentType) : DEFAULT_CONTENT_TYPE);
		}

		/** @throws RuntimeCamelException if the charset cannot write a character of the file -- it would be sent as '?' otherwise */
		@NonNull
		byte[] encode(@NonNull final String file)
		{
			try
			{
				final ByteBuffer bytes = charset.newEncoder()
						.onMalformedInput(CodingErrorAction.REPORT)
						.onUnmappableCharacter(CodingErrorAction.REPORT)
						.encode(CharBuffer.wrap(file));
				final byte[] result = new byte[bytes.remaining()];
				bytes.get(result);
				return result;
			}
			catch (final CharacterCodingException e)
			{
				throw new RuntimeCamelException("The file to upload has a character the upload charset " + charset.name() + " of the endpoint cannot write. Choose a charset that can (e.g. UTF-8)", e);
			}
		}

		@NonNull
		private static Charset toCharset(@NonNull final String charsetName)
		{
			try
			{
				return Charset.forName(charsetName);
			}
			catch (final IllegalArgumentException e)
			{
				throw new RuntimeCamelException("The upload charset " + charsetName + " of the endpoint is no charset this system knows. Correct it on the endpoint (e.g. UTF-8 or windows-1252)", e);
			}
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
