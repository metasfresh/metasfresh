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
	@Nullable String password;
	@Nullable String privateKey;
	@NonNull String remoteBaseDir;
	@NonNull Path archiveDir;

	@NonNull
	public static CTFeedbackPollerConfig ofParameters(@NonNull final Map<String, String> params)
	{
		final String remoteBaseDir = params.getOrDefault(
				ExternalSystemConstants.PARAM_CT_FEEDBACK_REMOTE_BASE_DIR,
				params.getOrDefault(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_REMOTE_PATH, "/"));
		final String port = params.get(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PORT);

		return CTFeedbackPollerConfig.builder()
				.host(require(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST))
				.port(port == null || port.isBlank() ? 22 : Integer.parseInt(port.trim()))
				.username(require(params, ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_USERNAME))
				.password(params.get(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PASSWORD))
				.privateKey(params.get(ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PRIVATE_KEY))
				.remoteBaseDir(remoteBaseDir.startsWith("/") ? remoteBaseDir : "/" + remoteBaseDir)
				.archiveDir(Paths.get(params.getOrDefault(ExternalSystemConstants.PARAM_PROCESSED_DIR, DEFAULT_LOCAL_PROCESSED_DIR)))
				.build();
	}

	private static String require(final Map<String, String> params, final String name)
	{
		final String value = params.get(name);
		if (value == null || value.isBlank())
		{
			throw new RuntimeCamelException("Parameter '" + name + "' is required!");
		}
		return value;
	}
}
