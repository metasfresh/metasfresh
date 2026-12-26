/*
 * #%L
 * de-metas-common-externalsystem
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

package de.metas.common.externalsystem.endpoint;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

@Builder
@Value
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonExternalSystemEndpoint
{
	@NonNull String value;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String transportType;  // "HTTP", "SFTP", or "LOCAL_FILE"

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String endpointUrl;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String method;

	@JsonInclude(JsonInclude.Include.NON_NULL)
	JsonEndpointAuthType authType;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String clientId;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String clientSecret;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String token;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String user;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String password;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sasSignature;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String contentType;

	// SFTP transport fields

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sftpHost;

	@JsonInclude(JsonInclude.Include.NON_NULL)
	Integer sftpPort;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sftpUsername;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sftpAuthType;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sshPrivateKey;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sftpRemotePath;

	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sftpFilenamePattern;

	/** Optional charset (e.g. "cp1252") the outbound SFTP file is written in; unset = Camel's default. */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String sftpCharset;

	/**
	 * If TRUE and the upstream scripted-adapter conversion returns a JSON array, the downstream
	 * Camel route dispatches one HTTP/SFTP request per array element. If null/FALSE or the payload
	 * is a single object, the endpoint runs once as today.
	 *
	 * Boxed Boolean so the field is omitted from the wire format when unset — older Camel routes
	 * that don't know about the flag ignore it transparently.
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	Boolean arrayFanOut;

	/** Token endpoint URL the OAuth2 password-grant request is POSTed to. */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String oauthTokenUrl;

	/** Optional OAuth2 scope, e.g. "docuware.platform". */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String oauthScope;

	/** If TRUE, the request body is sent as multipart/form-data (document + binary file). */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	Boolean isFileUpload;

	/** Seconds to wait for the response to a {@code FormToken} upload (only that authentication type uses it); unset = the client's default. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	Integer formTokenReadTimeoutSec;

	/** Pattern for the name of the file a {@code FormToken} upload sends, with the placeholders of {@link #sftpFilenamePattern}; unset = the client's default. */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String httpFilenamePattern;

	/** Charset (e.g. "windows-1252") the file of a {@code FormToken} upload is written in; unset = the client's default. */
	@JsonInclude(JsonInclude.Include.NON_EMPTY)
	String httpCharset;
}
