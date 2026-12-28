/*
 * #%L
 * de.metas.externalsystem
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

package de.metas.externalsystem.endpoint;

import de.metas.audit.apirequest.HttpMethod;
import de.metas.common.externalsystem.endpoint.JsonExternalSystemEndpoint;
import lombok.Builder;
import lombok.Builder.Default;
import lombok.NonNull;
import lombok.Value;
import org.springframework.http.MediaType;

import javax.annotation.Nullable;
import java.time.Duration;

@Builder
@Value
public class ExternalSystemEndpoint
{
	@NonNull ExternalSystemEndpointId id;

	@NonNull String value;

	@NonNull TransportType transportType;

	// HTTP transport fields
	@Nullable String endpointUrl;

	@Nullable HttpMethod method;

	@Nullable MediaType contentType;

	// HTTP authentication fields
	@Nullable EndpointAuthType authType;

	@Nullable String clientId;

	@Nullable String clientSecret;

	@Nullable String token;

	@Nullable String user;

	@Nullable String password;

	@Nullable String sasSignature;

	// SFTP transport fields
	@Nullable String sftpHost;

	// Boxed so "not configured" survives PO.get_ValueAsInt, which collapses SQL NULL onto 0.
	@Nullable Integer sftpPort;

	@Nullable String sftpUsername;

	@Nullable SftpAuthType sftpAuthType;

	@Nullable String sshPrivateKey;

	@Nullable String sftpRemotePath;

	@Nullable String sftpFilenamePattern;

	/** Charset the outbound SFTP file is written in (e.g. "cp1252"); null = default. */
	@Nullable String sftpCharset;

	// SFTP inbound-polling settings (poll interval -- SFTP-only).
	@Nullable Integer sftpPollingIntervalMs;

	// LOCAL_FILE transport fields
	@Nullable String localRootLocation;

	@Nullable Integer frequency;

	@Nullable String importFileNamePattern;

	// Local, transport-agnostic archive folders (used across all three transports: HTTP, SFTP, and LOCAL_FILE).
	@Nullable String processedDirectory;

	@Nullable String errorDirectory;

	/**
	 * If TRUE and the upstream scripted-adapter conversion returns a JSON array, the downstream
	 * Camel route dispatches one HTTP/SFTP request per array element. FALSE: one request carries the
	 * whole payload.
	 */
	@Default boolean isArrayFanOut = false;

	/** OAuth2 token endpoint URL the password-grant request is POSTed to. */
	@Nullable String oauthTokenUrl;

	/** Optional OAuth2 scope, e.g. "docuware.platform". */
	@Nullable String oauthScope;

	/** If TRUE the payload is uploaded as multipart/form-data. */
	@Default boolean isFileUpload = false;

	/** The read timeout of a {@code FormToken} endpoint that has none of its own: 15 minutes */
	public static final Duration DEFAULT_FORM_TOKEN_READ_TIMEOUT = Duration.ofSeconds(900);

	/**
	 * How long to wait for the response to a {@code FormToken} upload (only that authentication type uses it); {@link #DEFAULT_FORM_TOKEN_READ_TIMEOUT}
	 * for a {@code FormToken} endpoint that has none of its own; null for any other endpoint without one.
	 */
	@Nullable Duration formTokenReadTimeout;

	/**
	 * Pattern for the name of the file a {@code FormToken} upload sends (only that authentication type uses it); null = the integration's
	 * default. The content type of that file is {@link #contentType}.
	 */
	@Nullable String httpFilenamePattern;

	/** Charset the file of a {@code FormToken} upload is written in (only that authentication type uses it); null = the integration's default. */
	@Nullable String httpCharset;

	/**
	 * Converts this endpoint to a JSON DTO. The transport type (HTTP, SFTP, or LOCAL_FILE) is always
	 * included; only the HTTP and SFTP outbound-dispatch fields are carried, as LOCAL_FILE endpoints
	 * have no outbound-relevant fields to serialize.
	 */
	@NonNull
	public JsonExternalSystemEndpoint toJson()
	{
		return JsonExternalSystemEndpoint.builder()
				.value(value)
				.transportType(transportType.getCode())
				.endpointUrl(endpointUrl)
				.method(method != null ? method.getCode() : null)
				.authType(authType != null ? authType.toJson() : null)
				.clientId(clientId)
				.clientSecret(clientSecret)
				.token(token)
				.user(user)
				.password(password)
				.sasSignature(sasSignature)
				.contentType(contentType != null ? contentType.toString() : null)
				.sftpHost(sftpHost)
				// sftpPort is @JsonInclude(NON_NULL), so a 0 would go out as "sftpPort": 0 rather than be omitted.
				.sftpPort(sftpPort != null && sftpPort > 0 ? sftpPort : null)
				.sftpUsername(sftpUsername)
				.sftpAuthType(sftpAuthType != null ? sftpAuthType.getCode() : null)
				.sshPrivateKey(sshPrivateKey)
				.sftpRemotePath(sftpRemotePath)
				.sftpFilenamePattern(sftpFilenamePattern)
				.sftpCharset(sftpCharset)
				.arrayFanOut(isArrayFanOut ? Boolean.TRUE : null)
				.oauthTokenUrl(oauthTokenUrl)
				.oauthScope(oauthScope)
				.isFileUpload(isFileUpload ? Boolean.TRUE : null)
				.formTokenReadTimeoutSec(formTokenReadTimeout != null ? Math.toIntExact(formTokenReadTimeout.getSeconds()) : null)
				.httpFilenamePattern(httpFilenamePattern)
				.httpCharset(httpCharset)
				.build();
	}
}
