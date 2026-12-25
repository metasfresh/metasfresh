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

import de.metas.common.externalsystem.ExternalSystemConstants;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.apache.camel.RuntimeCamelException;

import javax.annotation.Nullable;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

import static de.metas.camel.externalsystems.scriptedadapter.ScriptedAdapterConstants.DEFAULT_LOCAL_PROCESSED_DIR;

@Value
@Builder
public class CTFeedbackPollerConfig
{
	@NonNull String host;
	int port;
	@NonNull String username;
	/** Set for password authentication only. */
	@Nullable String password;
	/** Set for key authentication only. */
	@Nullable String privateKey;
	@NonNull String remoteBaseDir;
	@NonNull Path archiveDir;
	@Builder.Default int timeoutMs = 120_000;
	/** Upper bound for one whole poll; the session is dropped when it is exceeded (a stalled transfer does not time out by itself). */
	@Builder.Default int pollTimeoutMs = 600_000;

	/** The endpoint's authentication type decides which credential is used, as for the generic SFTP route; the other one is never offered. */
	@NonNull
	public static CTFeedbackPollerConfig ofParameters(@NonNull final Map<String, String> params)
	{
		final boolean keyAuthentication = ExternalSystemConstants.SFTP_AUTH_TYPE_SSH_KEY.equals(requireParameter(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE));
		final String remoteBaseDir = params.getOrDefault(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_REMOTE_PATH, "/");
		final String port = params.get(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PORT);

		return CTFeedbackPollerConfig.builder()
				.host(requireParameter(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST))
				.port(port == null || port.isBlank() ? 22 : Integer.parseInt(port.trim()))
				.username(requireParameter(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME))
				.password(keyAuthentication ? null : requireParameter(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD))
				.privateKey(keyAuthentication ? requireParameter(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PRIVATE_KEY) : null)
				.remoteBaseDir(remoteBaseDir.startsWith("/") ? remoteBaseDir : "/" + remoteBaseDir)
				.archiveDir(archiveDirOf(params, remoteBaseDir))
				.build();
	}

	/** A folder of its own per configuration, below the configured (or default) processed folder, so no other route's archive is shared. */
	private static Path archiveDirOf(final Map<String, String> params, final String remoteBaseDir)
	{
		final String configured = params.get(ExternalSystemConstants.PARAM_PROCESSED_DIR);
		final String baseDir = configured != null && !configured.isBlank() ? configured : DEFAULT_LOCAL_PROCESSED_DIR;
		final String routeKey = params.get(ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY);
		final String discriminator = routeKey != null && !routeKey.isBlank()
				? routeKey
				: params.get(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST) + "_" + remoteBaseDir;
		return Paths.get(baseDir, "connecttransport", discriminator.replaceAll("[^A-Za-z0-9._-]", "_"));
	}

	/** @return the non-blank value of the parameter; shared with the route builder of the poller */
	@NonNull
	static String requireParameter(@NonNull final Map<String, String> params, @NonNull final String name)
	{
		final String value = params.get(name);
		if (value == null || value.isBlank())
		{
			throw new RuntimeCamelException("Parameter '" + name + "' is required!");
		}
		return value;
	}
}
