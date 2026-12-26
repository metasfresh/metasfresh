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

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.audit.apirequest.HttpMethod;
import de.metas.cache.CCache;
import de.metas.externalsystem.model.I_ExternalSystem_Endpoint;
import de.metas.util.Check;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Repository;

import javax.annotation.Nullable;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

/**
 * Repository Tables: ExternalSystem_Endpoint
 * Repository Cluster: sole owner of {@code ExternalSystem_Endpoint}.
 */
@Repository
public class ExternalSystemEndpointRepository
{
	private final CCache<ExternalSystemEndpointId, ExternalSystemEndpoint> endpointsCache = CCache.<ExternalSystemEndpointId, ExternalSystemEndpoint>builder().tableName(I_ExternalSystem_Endpoint.Table_Name)
			.build();

	@NonNull
	public ExternalSystemEndpoint getById(@NonNull final ExternalSystemEndpointId id)
	{
		return endpointsCache.getOrLoad(id, this::retrieveById);
	}

	/**
	 * Batch-load endpoints in a single query, to avoid a {@link #getById(ExternalSystemEndpointId)}-per-item N+1
	 * when resolving endpoints for a collection of items (e.g. inside a stream).
	 */
	@NonNull
	public ImmutableMap<ExternalSystemEndpointId, ExternalSystemEndpoint> getByIds(@NonNull final Collection<ExternalSystemEndpointId> ids)
	{
		final ImmutableSet<ExternalSystemEndpointId> distinctIds = ImmutableSet.copyOf(ids);
		if (distinctIds.isEmpty())
		{
			return ImmutableMap.of();
		}

		final List<I_ExternalSystem_Endpoint> endpointRecords = InterfaceWrapperHelper.loadByRepoIdAwares(distinctIds, I_ExternalSystem_Endpoint.class);

		return endpointRecords.stream()
				.map(ExternalSystemEndpointRepository::fromRecord)
				.collect(ImmutableMap.toImmutableMap(ExternalSystemEndpoint::getId, Function.identity()));
	}

	/**
	 * Writes the given values onto the record, a {@code null} value taking the column's value away.
	 * Goes through {@link InterfaceWrapperHelper#setValue}, since no typed setter can be selected from an
	 * {@code Object} -- and a typed setter cannot express "clear it" and "put the column default back" alike.
	 * <p>
	 * Does NOT save: the caller is a {@code TYPE_BEFORE_CHANGE} handler, and the save it runs inside stores
	 * these values.
	 */
	public void setColumnValues(
			@NonNull final I_ExternalSystem_Endpoint endpoint,
			@NonNull final List<ColumnValue> values)
	{
		values.forEach(columnValue -> InterfaceWrapperHelper.setValue(endpoint, columnValue.getColumnName(), columnValue.getValue()));
	}

	/**
	 * The content type the endpoint is stored with, read out of transaction and not from {@link #getById}'s cache: for the window, whose
	 * record holds unsaved values.
	 */
	@Nullable
	public String getStoredContentType(@NonNull final ExternalSystemEndpointId id)
	{
		return InterfaceWrapperHelper.loadOutOfTrx(id, I_ExternalSystem_Endpoint.class).getContentType();
	}

	@NonNull
	private ExternalSystemEndpoint retrieveById(@NonNull final ExternalSystemEndpointId id)
	{
		final I_ExternalSystem_Endpoint endpointRecord = InterfaceWrapperHelper.load(id, I_ExternalSystem_Endpoint.class);
		if (endpointRecord == null)
		{
			throw new AdempiereException("No Endpoint found for " + id);
		}
		return fromRecord(endpointRecord);
	}

	@NonNull
	private static ExternalSystemEndpoint fromRecord(@NonNull final I_ExternalSystem_Endpoint endpointRecord)
	{
		final EndpointAuthType authType = EndpointAuthType.ofNullableCode(endpointRecord.getAuthType());
		return ExternalSystemEndpoint.builder()
				.id(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.value(endpointRecord.getValue())
				.transportType(TransportType.ofCode(endpointRecord.getTransportType()))
				// HTTP transport fields
				.endpointUrl(endpointRecord.getHttpEndPoint())
				.method(parseHttpMethod(endpointRecord.getOutboundHttpMethod()))
				.contentType(parseMediaType(endpointRecord.getContentType()))
				// HTTP authentication fields
				.authType(authType)
				.clientId(endpointRecord.getClientId())
				.clientSecret(endpointRecord.getClientSecret())
				.token(endpointRecord.getAuthToken())
				.user(endpointRecord.getLoginUsername())
				.password(endpointRecord.getPassword())
				.sasSignature(endpointRecord.getSasSignature())
				// SFTP transport fields
				.sftpHost(endpointRecord.getSftpHost())
				.sftpPort(endpointRecord.getSftpPort() > 0 ? endpointRecord.getSftpPort() : null)
				.sftpUsername(endpointRecord.getSftpUsername())
				.sftpAuthType(parseSftpAuthType(endpointRecord.getSftpAuthType()))
				.sshPrivateKey(endpointRecord.getSshPrivateKey())
				.sftpRemotePath(endpointRecord.getSftpRemotePath())
				.sftpFilenamePattern(endpointRecord.getSftpFilenamePattern())
				.sftpCharset(endpointRecord.getSftpCharset())
				.sftpPollingIntervalMs(endpointRecord.getSftpPollingIntervalMs() > 0 ? endpointRecord.getSftpPollingIntervalMs() : null)
				// LOCAL_FILE transport fields
				.localRootLocation(endpointRecord.getLocalRootLocation())
				.frequency(endpointRecord.getFrequency() > 0 ? endpointRecord.getFrequency() : null)
				.importFileNamePattern(endpointRecord.getImportFileNamePattern())
				.processedDirectory(endpointRecord.getProcessedDirectory())
				.errorDirectory(endpointRecord.getErrorDirectory())
				.isArrayFanOut(endpointRecord.isArrayFanOut())
				// OAuth2 + file-upload fields
				.oauthTokenUrl(endpointRecord.getOAuthTokenUrl())
				.oauthScope(endpointRecord.getOAuthScope())
				.isFileUpload(endpointRecord.isFileUpload())
				.formTokenReadTimeout(formTokenReadTimeoutOf(endpointRecord.getFormTokenReadTimeoutSec(), authType))
				.httpFilenamePattern(StringUtils.trimBlankToNull(endpointRecord.getHttpFilenamePattern()))
				.httpCharset(StringUtils.trimBlankToNull(endpointRecord.getHttpCharset()))
				.build();
	}

	/** Not set (0) and a non-positive value both mean: no timeout of its own; a {@code FormToken} endpoint then waits the default */
	@Nullable
	private static Duration formTokenReadTimeoutOf(final int formTokenReadTimeoutSec, @Nullable final EndpointAuthType authType)
	{
		if (formTokenReadTimeoutSec > 0)
		{
			return Duration.ofSeconds(formTokenReadTimeoutSec);
		}
		return authType == EndpointAuthType.FormToken ? ExternalSystemEndpoint.DEFAULT_FORM_TOKEN_READ_TIMEOUT : null;
	}

	@Nullable
	private static HttpMethod parseHttpMethod(@Nullable final String code)
	{
		if (Check.isBlank(code))
		{
			return null;
		}
		return HttpMethod.ofCode(code);
	}

	@Nullable
	private static MediaType parseMediaType(@Nullable final String contentType)
	{
		if (Check.isBlank(contentType))
		{
			return null;
		}
		return MediaType.parseMediaType(contentType);
	}

	@Nullable
	private static SftpAuthType parseSftpAuthType(@Nullable final String code)
	{
		if (Check.isBlank(code))
		{
			return null;
		}
		return SftpAuthType.ofCode(code);
	}

	/** One column of {@code ExternalSystem_Endpoint} and the value to write into it; {@code null} clears it. */
	@Value(staticConstructor = "of")
	public static class ColumnValue
	{
		@NonNull String columnName;

		@Nullable Object value;
	}
}
