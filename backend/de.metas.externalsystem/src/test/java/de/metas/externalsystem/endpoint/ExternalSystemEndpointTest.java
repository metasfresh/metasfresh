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

import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.JsonObjectMapperHolder;
import de.metas.audit.apirequest.HttpMethod;
import de.metas.common.externalsystem.endpoint.JsonExternalSystemEndpoint;
import de.metas.externalsystem.model.I_ExternalSystem_Endpoint;
import de.metas.externalsystem.model.X_ExternalSystem_Endpoint;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Duration;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

class ExternalSystemEndpointTest
{
	private ExternalSystemEndpointRepository externalSystemEndpointRepository;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		externalSystemEndpointRepository = new ExternalSystemEndpointRepository();
	}

	@Test
	void toJson_withAllFields()
	{
		// given
		final ExternalSystemEndpoint endpoint = ExternalSystemEndpoint.builder()
				.id(ExternalSystemEndpointId.ofRepoId(1))
				.value("TestEndpoint")
				.transportType(TransportType.HTTP)
				.endpointUrl("https://example.com/api")
				.method(HttpMethod.POST)
				.authType(EndpointAuthType.OAuth)
				.clientId("test-client-id")
				.clientSecret("test-client-secret")
				.token("test-token")
				.user("test@example.com")
				.password("test-password")
				.sasSignature("test-signature")
				.contentType(MediaType.parseMediaType("application/json"))
				.build();

		// when
		final JsonExternalSystemEndpoint json = endpoint.toJson();

		// then
		assertThat(json.getValue()).isEqualTo("TestEndpoint");
		assertThat(json.getTransportType()).isEqualTo("HTTP");
		assertThat(json.getEndpointUrl()).isEqualTo("https://example.com/api");
		assertThat(json.getMethod()).isEqualTo("POST");
		assertThat(json.getAuthType()).isEqualTo(EndpointAuthType.OAuth.toJson());
		assertThat(json.getClientId()).isEqualTo("test-client-id");
		assertThat(json.getClientSecret()).isEqualTo("test-client-secret");
		assertThat(json.getToken()).isEqualTo("test-token");
		assertThat(json.getUser()).isEqualTo("test@example.com");
		assertThat(json.getPassword()).isEqualTo("test-password");
	}

	@Test
	void build_sftpEndpoint_withAllSftpFields()
	{
		// given / when
		final ExternalSystemEndpoint endpoint = ExternalSystemEndpoint.builder()
				.id(ExternalSystemEndpointId.ofRepoId(2))
				.value("SftpEndpoint")
				.transportType(TransportType.SFTP)
				.sftpHost("sftp.example.com")
				.sftpPort(22)
				.sftpUsername("sftpuser")
				.sftpAuthType(SftpAuthType.PASSWORD)
				.sftpRemotePath("/upload/edi")
				.sftpFilenamePattern("order_{date}.edi")
				.sftpCharset("cp1252")
				.build();

		// then
		assertThat(endpoint.getTransportType()).isEqualTo(TransportType.SFTP);
		assertThat(endpoint.getSftpHost()).isEqualTo("sftp.example.com");
		assertThat(endpoint.getSftpPort()).isEqualTo(22);
		assertThat(endpoint.getSftpUsername()).isEqualTo("sftpuser");
		assertThat(endpoint.getSftpAuthType()).isEqualTo(SftpAuthType.PASSWORD);
		assertThat(endpoint.getSftpRemotePath()).isEqualTo("/upload/edi");
		assertThat(endpoint.getSftpFilenamePattern()).isEqualTo("order_{date}.edi");
		assertThat(endpoint.getSftpCharset()).isEqualTo("cp1252");
		assertThat(endpoint.toJson().getSftpCharset()).isEqualTo("cp1252");
		// the HTTP fields were never set on this builder -- TransportType.SFTP does not null them
		assertThat(endpoint.getEndpointUrl()).isNull();
		assertThat(endpoint.getMethod()).isNull();
		assertThat(endpoint.getContentType()).isNull();
	}

	@Test
	void toJson_sftpEndpoint_mapsCorrectly()
	{
		// given
		final ExternalSystemEndpoint endpoint = ExternalSystemEndpoint.builder()
				.id(ExternalSystemEndpointId.ofRepoId(3))
				.value("SftpEndpoint")
				.transportType(TransportType.SFTP)
				.sftpHost("sftp.example.com")
				.sftpPort(22)
				.sftpUsername("sftpuser")
				.sftpAuthType(SftpAuthType.PASSWORD)
				.password("secret")
				.sftpRemotePath("/outbound")
				.sftpFilenamePattern("DESADV_{documentno}.json")
				.build();

		// when
		final JsonExternalSystemEndpoint json = endpoint.toJson();

		// then
		assertThat(json.getValue()).isEqualTo("SftpEndpoint");
		assertThat(json.getTransportType()).isEqualTo("SFTP");
		assertThat(json.getSftpHost()).isEqualTo("sftp.example.com");
		assertThat(json.getSftpPort()).isEqualTo(22);
		assertThat(json.getSftpUsername()).isEqualTo("sftpuser");
		assertThat(json.getSftpAuthType()).isEqualTo("PASSWORD");
		assertThat(json.getPassword()).isEqualTo("secret");
		assertThat(json.getSftpRemotePath()).isEqualTo("/outbound");
		assertThat(json.getSftpFilenamePattern()).isEqualTo("DESADV_{documentno}.json");
		// the HTTP fields were never set on the source builder -- toJson copies them through unconditionally
		assertThat(json.getEndpointUrl()).isNull();
		assertThat(json.getMethod()).isNull();
		assertThat(json.getAuthType()).isNull();
	}

	@Test
	void getById_localFileEndpoint_roundTripsLocalFileFields()
	{
		// given
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("LocalFileEndpoint");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_LOCAL_FILE);
		endpointRecord.setLocalRootLocation("/data/in");
		endpointRecord.setFrequency(5000);
		endpointRecord.setImportFileNamePattern("{filename}_{timestamp}");
		saveRecord(endpointRecord);

		final ExternalSystemEndpointId id = ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID());

		// when
		final ExternalSystemEndpoint endpoint = externalSystemEndpointRepository.getById(id);

		// then
		assertThat(endpoint.getTransportType()).isEqualTo(TransportType.LOCAL_FILE);
		assertThat(endpoint.getLocalRootLocation()).isEqualTo("/data/in");
		assertThat(endpoint.getFrequency()).isEqualTo(5000);
		assertThat(endpoint.getImportFileNamePattern()).isEqualTo("{filename}_{timestamp}");
	}

	/**
	 * A zero port must never reach the wire: {@code JsonExternalSystemEndpoint.sftpPort} is
	 * {@code @JsonInclude(NON_NULL)}, so a {@code 0} would be serialized as {@code "sftpPort": 0} -- a wrong
	 * value on the wire and in the delivery log. Camel happens to discard a zero port and keep 22, but no
	 * consumer is obliged to.
	 */
	@Test
	void toJson_sftpPortZero_isNotSerialized() throws Exception
	{
		// given
		final ExternalSystemEndpoint endpoint = ExternalSystemEndpoint.builder()
				.id(ExternalSystemEndpointId.ofRepoId(4))
				.value("SftpEndpointWithoutPort")
				.transportType(TransportType.SFTP)
				.sftpHost("sftp.example.com")
				.sftpPort(0)
				.build();

		// when
		final JsonExternalSystemEndpoint json = endpoint.toJson();

		// then
		assertThat(json.getSftpPort()).isNull();

		final ObjectMapper objectMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();
		assertThat(objectMapper.writeValueAsString(json)).doesNotContain("sftpPort");
	}

	@Test
	void getById_formTokenReadTimeout_roundTripsToJson()
	{
		// given
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("FormTokenEndpoint");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_FormToken);
		endpointRecord.setFormTokenReadTimeoutSec(900);
		saveRecord(endpointRecord);

		// when
		final ExternalSystemEndpoint endpoint = externalSystemEndpointRepository.getById(
				ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()));

		// then
		assertThat(endpoint.getAuthType()).isEqualTo(EndpointAuthType.FormToken);
		assertThat(endpoint.getFormTokenReadTimeout()).isEqualTo(Duration.ofSeconds(900));
		assertThat(endpoint.toJson().getFormTokenReadTimeoutSec()).isEqualTo(900);
	}

	/** Client timeout 900 s: a FormToken endpoint without a read timeout of its own waits 900 s, not the HTTP client's default */
	@Test
	void getById_formTokenEndpointWithoutReadTimeout_waits900Seconds()
	{
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("FormTokenEndpointWithoutTimeout");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_FormToken);
		saveRecord(endpointRecord);

		final ExternalSystemEndpoint endpoint = externalSystemEndpointRepository.getById(
				ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()));

		assertThat(endpoint.getFormTokenReadTimeout()).isEqualTo(Duration.ofSeconds(900));
		assertThat(endpoint.toJson().getFormTokenReadTimeoutSec()).as("sent to the integration explicitly").isEqualTo(900);
	}

	@Test
	void getById_formTokenReadTimeoutNotSet_isNull()
	{
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("NoTimeoutEndpoint");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		saveRecord(endpointRecord);

		final ExternalSystemEndpoint endpoint = externalSystemEndpointRepository.getById(
				ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()));

		assertThat(endpoint.getFormTokenReadTimeout()).isNull();
		assertThat(endpoint.toJson().getFormTokenReadTimeoutSec()).isNull();
	}

	/** The upload settings of an HTTP endpoint reach the integration as they are stored, the content type among them. */
	@Test
	void getById_formTokenUploadSettings_reachTheIntegration()
	{
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("FormTokenEndpointWithUploadSettings");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_FormToken);
		endpointRecord.setHttpFilenamePattern("orders_{recordid}.txt");
		endpointRecord.setHttpCharset("windows-1252");
		endpointRecord.setContentType("text/csv");
		saveRecord(endpointRecord);

		final ExternalSystemEndpoint endpoint = externalSystemEndpointRepository.getById(
				ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()));

		final JsonExternalSystemEndpoint json = endpoint.toJson();
		assertThat(json.getHttpFilenamePattern()).isEqualTo("orders_{recordid}.txt");
		assertThat(json.getHttpCharset()).isEqualTo("windows-1252");
		assertThat(json.getContentType()).isEqualTo("text/csv");
	}

	/** Empty upload settings stay empty on the way out: the integration applies its own defaults. */
	@Test
	void getById_formTokenUploadSettingsNotSet_areNotSent()
	{
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("FormTokenEndpointWithoutUploadSettings");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_FormToken);
		endpointRecord.setContentType(null);
		saveRecord(endpointRecord);

		final JsonExternalSystemEndpoint json = externalSystemEndpointRepository.getById(
				ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID())).toJson();

		assertThat(json.getHttpFilenamePattern()).isNull();
		assertThat(json.getHttpCharset()).isNull();
		assertThat(json.getContentType()).isNull();
	}
}
