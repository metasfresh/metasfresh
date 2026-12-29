/*
 * #%L
 * de.metas.util.web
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

package de.metas.util.web.management;

import com.google.common.base.CharMatcher;
import com.google.common.hash.Hashing;
import de.metas.logging.LogManager;
import de.metas.util.StringUtils;
import lombok.NonNull;
import org.slf4j.Logger;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;

import javax.annotation.Nullable;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Decides whether a request may use the management endpoints that are not public.
 * <p>
 * The endpoints are for the people who operate the instance. They configure one token per instance ({@value #PROPERTY_TOKEN}) and send it in the {@code Authorization} header; only that header is read.
 * If no token is configured, then nobody has access.
 * <p>
 * The check does not use the database, so the endpoints can also be used to analyze an instance whose database does not respond.
 */
public class ManagementEndpointsAuthenticator
{
	private static final Logger logger = LogManager.getLogger(ManagementEndpointsAuthenticator.class);

	/** Can also be set as environment variable {@code METASFRESH_MANAGEMENT_TOKEN}. The {@code env} endpoint masks values whose name ends with "token". */
	static final String PROPERTY_TOKEN = "metasfresh.management.token";

	/** {@code null} if there is no usable token */
	@Nullable private final byte[] configuredTokenHash;

	/**
	 * Reads the token from the environment and not via {@code @Value}: this component is already created when the web server starts, and depending on the application, {@code @Value} placeholders are not resolved at that time.
	 */
	public ManagementEndpointsAuthenticator(@NonNull final Environment environment)
	{
		final String token = StringUtils.trimBlankToNull(environment.getProperty(PROPERTY_TOKEN));
		if (token == null)
		{
			this.configuredTokenHash = null;
			logger.info("{} is not configured; only the public management endpoints can be used", PROPERTY_TOKEN);
		}
		else if (!CharMatcher.ascii().matchesAllOf(token))
		{
			this.configuredTokenHash = null;
			logger.warn("{} is ignored because it contains characters that are not ASCII; only the public management endpoints can be used", PROPERTY_TOKEN);
		}
		else
		{
			this.configuredTokenHash = hash(token);
		}
	}

	/**
	 * @return {@code true} if the request may proceed; if {@code false}, then the error 401 was already sent
	 */
	public boolean checkAccess(@NonNull final HttpServletRequest request, @NonNull final HttpServletResponse response) throws IOException
	{
		final String token = extractToken(request.getHeader(HttpHeaders.AUTHORIZATION));
		if (configuredTokenHash != null && token != null && MessageDigest.isEqual(configuredTokenHash, hash(token)))
		{
			return true;
		}

		response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "The management token is required in the `" + HttpHeaders.AUTHORIZATION + "` HTTP header");
		return false;
	}

	/**
	 * Supports {@code Bearer <token>}, {@code Token <token>} and just {@code <token>}.
	 */
	@Nullable
	private static String extractToken(@Nullable final String authorizationHeader)
	{
		final String authorization = StringUtils.trimBlankToNull(authorizationHeader);
		if (authorization == null)
		{
			return null;
		}

		final int schemeEnd = authorization.indexOf(' ');
		if (schemeEnd < 0)
		{
			return authorization;
		}

		final String scheme = authorization.substring(0, schemeEnd);
		return "Bearer".equalsIgnoreCase(scheme) || "Token".equalsIgnoreCase(scheme)
				? StringUtils.trimBlankToNull(authorization.substring(schemeEnd + 1))
				: null;
	}

	/**
	 * The hashes are compared instead of the tokens, because they always have the same length.
	 */
	private static byte[] hash(@NonNull final String token)
	{
		return Hashing.sha256().hashString(token, StandardCharsets.UTF_8).asBytes();
	}
}
