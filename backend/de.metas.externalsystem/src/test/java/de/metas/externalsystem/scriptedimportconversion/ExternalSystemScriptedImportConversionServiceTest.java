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

package de.metas.externalsystem.scriptedimportconversion;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import de.metas.externalsystem.ExternalSystemConfigRepository;
import de.metas.externalsystem.ExternalSystemParentConfigId;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointId;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointRepository;
import de.metas.externalsystem.model.I_ExternalSystem_Config_ScriptedImportConversion;
import de.metas.externalsystem.model.I_ExternalSystem_Endpoint;
import de.metas.externalsystem.model.X_ExternalSystem_Endpoint;
import de.metas.organization.OrgId;
import de.metas.security.RoleId;
import de.metas.security.UserAuthTokenRepository;
import de.metas.security.requests.CreateUserAuthTokenRequest;
import de.metas.user.UserId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import org.adempiere.exceptions.AdempiereException;

import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ENDPOINT_NAME;
import static de.metas.common.externalsystem.ExternalSystemConstants.SCRIPTEDADAPTER_CONNECT_TRANSPORT_FEEDBACK_SCRIPT_IDENTIFIER;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_HOST;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_ENDPOINT_PORT;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_SFTP_POLLING_INTERVAL_MS;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_LOCAL_FILE_POLLING_ENDPOINT_ROOT_LOCATION;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_LOCAL_FILE_POLLING_ENDPOINT_FILE_NAME_PATTERN;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_LOCAL_FILE_POLLING_ENDPOINT_FREQUENCY_MS;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_PROCESSED_DIR;
import static de.metas.common.externalsystem.ExternalSystemConstants.PARAM_ERROR_DIR;
import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExternalSystemScriptedImportConversionServiceTest
{
	private ExternalSystemScriptedImportConversionService service;
	private UserAuthTokenRepository userAuthTokenRepository;
	private ExternalSystemConfigRepository externalSystemConfigRepo;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();

		userAuthTokenRepository = new UserAuthTokenRepository();
		externalSystemConfigRepo = ExternalSystemConfigRepository.newInstanceForUnitTesting();
		service = new ExternalSystemScriptedImportConversionService(userAuthTokenRepository, new ExternalSystemEndpointRepository(), externalSystemConfigRepo);
	}

	@Test
	void resolveCommands_parentWithSftpAndHttpChildren_derivesCommandPerEndpoint()
	{
		// given a parent with two active children: one bound to an SFTP endpoint, one to an HTTP endpoint
		final ExternalSystemParentConfigId parentId = ExternalSystemParentConfigId.ofRepoId(1);
		final UserId userImportId = createUserId();

		final ExternalSystemEndpointId sftpEndpointId = createEndpoint("eddyson-sftp", X_ExternalSystem_Endpoint.TRANSPORTTYPE_SFTP);
		final ExternalSystemEndpointId httpEndpointId = createEndpoint("eddyson-rest", X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);

		final ExternalSystemScriptedImportConversionConfigId sftpChildId = createChild(parentId, "ORDERS-SFTP", sftpEndpointId, userImportId);
		final ExternalSystemScriptedImportConversionConfigId httpChildId = createChild(parentId, "ORDERS-REST", httpEndpointId, userImportId);

		// when: a single Start run on the parent
		final Map<Integer, ScriptedImportConversionCommand> started = service.resolveCommands(parentId, null, ScriptedImportConversionIntent.Start)
				.stream()
				.collect(ImmutableMap.toImmutableMap(rc -> rc.getConfig().getId().getRepoId(), ExternalSystemScriptedImportConversionService.ResolvedChildCommand::getCommand));

		// then: transport is derived per child from its own endpoint
		assertThat(started).hasSize(2);
		assertThat(started.get(sftpChildId.getRepoId())).isEqualTo(ScriptedImportConversionCommand.EnableSftpPolling);
		assertThat(started.get(httpChildId.getRepoId())).isEqualTo(ScriptedImportConversionCommand.EnableRestAPI);

		// and Stop yields the disable variants
		final Map<Integer, ScriptedImportConversionCommand> stopped = service.resolveCommands(parentId, null, ScriptedImportConversionIntent.Stop)
				.stream()
				.collect(ImmutableMap.toImmutableMap(rc -> rc.getConfig().getId().getRepoId(), ExternalSystemScriptedImportConversionService.ResolvedChildCommand::getCommand));
		assertThat(stopped.get(sftpChildId.getRepoId())).isEqualTo(ScriptedImportConversionCommand.DisableSftpPolling);
		assertThat(stopped.get(httpChildId.getRepoId())).isEqualTo(ScriptedImportConversionCommand.DisableRestAPI);
	}

	@Test
	void resolveCommands_singleChildById_derivesFromThatChildEndpoint()
	{
		final ExternalSystemParentConfigId parentId = ExternalSystemParentConfigId.ofRepoId(1);
		final UserId userImportId = createUserId();
		final ExternalSystemEndpointId sftpEndpointId = createEndpoint("eddyson-sftp", X_ExternalSystem_Endpoint.TRANSPORTTYPE_SFTP);
		final ExternalSystemScriptedImportConversionConfigId sftpChildId = createChild(parentId, "ORDERS-SFTP", sftpEndpointId, userImportId);

		final ImmutableList<ExternalSystemScriptedImportConversionService.ResolvedChildCommand> resolved =
				service.resolveCommands(null, sftpChildId, ScriptedImportConversionIntent.Start);

		assertThat(resolved).hasSize(1);
		assertThat(resolved.get(0).getCommand()).isEqualTo(ScriptedImportConversionCommand.EnableSftpPolling);
	}

	@Test
	void resolveCommands_sftpChildWithTheConnectTransportFeedbackScript_getsTheFeedbackPollingCommands()
	{
		final ExternalSystemParentConfigId parentId = ExternalSystemParentConfigId.ofRepoId(1);
		final UserId userImportId = createUserId();
		final ExternalSystemEndpointId sftpEndpointId = createEndpoint("ct-feedback-sftp", X_ExternalSystem_Endpoint.TRANSPORTTYPE_SFTP);
		final ExternalSystemScriptedImportConversionConfigId feedbackChildId = createChild(parentId, "CT-FEEDBACK", sftpEndpointId, userImportId, SCRIPTEDADAPTER_CONNECT_TRANSPORT_FEEDBACK_SCRIPT_IDENTIFIER);
		final ExternalSystemScriptedImportConversionConfigId ordersChildId = createChild(parentId, "ORDERS-SFTP", sftpEndpointId, userImportId);

		final Map<Integer, ScriptedImportConversionCommand> started = service.resolveCommands(parentId, null, ScriptedImportConversionIntent.Start)
				.stream()
				.collect(ImmutableMap.toImmutableMap(rc -> rc.getConfig().getId().getRepoId(), ExternalSystemScriptedImportConversionService.ResolvedChildCommand::getCommand));
		final ImmutableList<ExternalSystemScriptedImportConversionService.ResolvedChildCommand> stopped =
				service.resolveCommands(null, feedbackChildId, ScriptedImportConversionIntent.Stop);

		assertThat(started.get(feedbackChildId.getRepoId())).isEqualTo(ScriptedImportConversionCommand.EnableConnectTransportFeedbackPolling);
		assertThat(started.get(ordersChildId.getRepoId())).isEqualTo(ScriptedImportConversionCommand.EnableSftpPolling);
		assertThat(stopped).extracting(ExternalSystemScriptedImportConversionService.ResolvedChildCommand::getCommand)
				.containsExactly(ScriptedImportConversionCommand.DisableConnectTransportFeedbackPolling);
	}

	@Test
	void getParameters_endpointNameParam_comesFromLinkedEndpointValue()
	{
		// given
		final UserId userImportId = createUserId();
		userAuthTokenRepository.createNew(CreateUserAuthTokenRequest.builder()
				.userId(userImportId)
				.clientId(ClientId.METASFRESH)
				.orgId(OrgId.MAIN)
				.roleId(RoleId.WEBUI)
				.build());

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("eddyson-orders");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_Token);
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when
		final Map<String, String> parameters = service.getParameters(config);

		// then
		assertThat(parameters.get(PARAM_SCRIPTEDADAPTER_TO_MF_ENDPOINT_NAME)).isEqualTo("eddyson-orders");
		// and the stable per-child route key is derived from the child config id (NOT the endpoint value),
		// so a later endpoint change cannot orphan the previously-started camel poll route.
		assertThat(parameters.get(PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY)).isEqualTo("ScriptedImportConversion-1");
	}

	@Test
	void getParameters_sftpPollingSettings_comeFromLinkedEndpoint()
	{
		// given: the SFTP polling settings live on the ENDPOINT
		final UserId userImportId = createUserId();
		userAuthTokenRepository.createNew(CreateUserAuthTokenRequest.builder()
				.userId(userImportId)
				.clientId(ClientId.METASFRESH)
				.orgId(OrgId.MAIN)
				.roleId(RoleId.WEBUI)
				.build());

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("eddyson-sftp");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_SFTP);
		endpointRecord.setSftpPollingIntervalMs(30000);
		endpointRecord.setProcessedDirectory("/inbound/processed");
		endpointRecord.setErrorDirectory("/inbound/error");
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when
		final Map<String, String> parameters = service.getParameters(config);

		// then: the poll interval + processed/error directories are sourced from the endpoint
		assertThat(parameters.get(PARAM_SFTP_POLLING_INTERVAL_MS)).isEqualTo("30000");
		assertThat(parameters.get(PARAM_PROCESSED_DIR)).isEqualTo("/inbound/processed");
		assertThat(parameters.get(PARAM_ERROR_DIR)).isEqualTo("/inbound/error");
	}

	@Test
	void getParameters_sftpEndpointWithoutPort_omitsPortParameter()
	{
		// given: an SFTP endpoint whose SftpPort column was never set. PO.get_ValueAsInt reads SQL NULL back
		// as 0, and ScriptedImportConversionSftpRouteBuilder appends any non-empty port to the poller URI
		// verbatim -- so a "0" here would key the camel endpoint on sftp://host:0.
		final UserId userImportId = createUserId();
		userAuthTokenRepository.createNew(CreateUserAuthTokenRequest.builder()
				.userId(userImportId)
				.clientId(ClientId.METASFRESH)
				.orgId(OrgId.MAIN)
				.roleId(RoleId.WEBUI)
				.build());

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("eddyson-sftp");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_SFTP);
		endpointRecord.setSftpHost("sftp.example.com");
		endpointRecord.setSftpUsername("sftpuser");
		endpointRecord.setSftpAuthType(X_ExternalSystem_Endpoint.SFTPAUTHTYPE_PASSWORD);
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when
		final Map<String, String> parameters = service.getParameters(config);

		// then: the port key is absent altogether. The rest of the SFTP block is still emitted, so the
		// absence is the port's alone.
		assertThat(parameters).doesNotContainKey(PARAM_SFTP_POLLING_ENDPOINT_PORT);
		assertThat(parameters.get(PARAM_SFTP_POLLING_ENDPOINT_HOST)).isEqualTo("sftp.example.com");
	}

	@Test
	void getParameters_localFileEndpoint_producesLocalFileParameters()
	{
		// given: the LOCAL_FILE polling settings live on the ENDPOINT
		final UserId userImportId = createUserId();
		userAuthTokenRepository.createNew(CreateUserAuthTokenRequest.builder()
				.userId(userImportId)
				.clientId(ClientId.METASFRESH)
				.orgId(OrgId.MAIN)
				.roleId(RoleId.WEBUI)
				.build());

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("packzettel-local-file");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_LOCAL_FILE);
		endpointRecord.setLocalRootLocation("/data/packzettel/watch");
		endpointRecord.setFrequency(15000);
		endpointRecord.setImportFileNamePattern("Packzettel_{filename}_{timestamp}");
		endpointRecord.setProcessedDirectory("/data/packzettel/processed");
		endpointRecord.setErrorDirectory("/data/packzettel/error");
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when
		final Map<String, String> parameters = service.getParameters(config);

		// then: the local-file root location, polling frequency and import filename pattern are
		// sourced from the endpoint, plus the transport-agnostic processed/error dirs
		assertThat(parameters.get(PARAM_LOCAL_FILE_POLLING_ENDPOINT_ROOT_LOCATION)).isEqualTo("/data/packzettel/watch");
		assertThat(parameters.get(PARAM_LOCAL_FILE_POLLING_ENDPOINT_FREQUENCY_MS)).isEqualTo("15000");
		assertThat(parameters.get(PARAM_LOCAL_FILE_POLLING_ENDPOINT_FILE_NAME_PATTERN)).isEqualTo("Packzettel_{filename}_{timestamp}");
		assertThat(parameters.get(PARAM_PROCESSED_DIR)).isEqualTo("/data/packzettel/processed");
		assertThat(parameters.get(PARAM_ERROR_DIR)).isEqualTo("/data/packzettel/error");
	}

	@Test
	void getParameters_sftpEndpoint_doesNotIncludeLocalFileParameters()
	{
		// given: a fully-configured SFTP endpoint. The three LOCAL_FILE columns are set on purpose:
		// nothing in the schema stops an SFTP row from carrying a LocalRootLocation, so ONLY the
		// service's own `transportType == LOCAL_FILE` guard keeps them out of the SFTP output. Left
		// unset, each `if (endpoint.getXxx() != null)` would suppress its key on its own and the
		// assertions below would pass with that guard deleted.
		final UserId userImportId = createUserId();
		userAuthTokenRepository.createNew(CreateUserAuthTokenRequest.builder()
				.userId(userImportId)
				.clientId(ClientId.METASFRESH)
				.orgId(OrgId.MAIN)
				.roleId(RoleId.WEBUI)
				.build());

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("eddyson-sftp");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_SFTP);
		endpointRecord.setSftpHost("sftp.example.com");
		endpointRecord.setSftpPort(2222);
		endpointRecord.setSftpPollingIntervalMs(30000);
		endpointRecord.setProcessedDirectory("/inbound/processed");
		endpointRecord.setErrorDirectory("/inbound/error");
		endpointRecord.setLocalRootLocation("/data/should-not-leak/watch");
		endpointRecord.setImportFileNamePattern("should-not-leak_{filename}");
		endpointRecord.setFrequency(15000);
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when
		final Map<String, String> parameters = service.getParameters(config);

		// then: the SFTP parameters are present, and none of the LOCAL_FILE keys leak in
		assertThat(parameters.get(PARAM_SFTP_POLLING_ENDPOINT_HOST)).isEqualTo("sftp.example.com");
		assertThat(parameters.get(PARAM_SFTP_POLLING_ENDPOINT_PORT)).isEqualTo("2222");
		assertThat(parameters.get(PARAM_SFTP_POLLING_INTERVAL_MS)).isEqualTo("30000");
		assertThat(parameters).doesNotContainKey(PARAM_LOCAL_FILE_POLLING_ENDPOINT_ROOT_LOCATION);
		assertThat(parameters).doesNotContainKey(PARAM_LOCAL_FILE_POLLING_ENDPOINT_FILE_NAME_PATTERN);
		assertThat(parameters).doesNotContainKey(PARAM_LOCAL_FILE_POLLING_ENDPOINT_FREQUENCY_MS);
	}

	@Test
	void getParameters_processedErrorDirs_includedRegardlessOfTransport()
	{
		// given: an HTTP (REST) endpoint with the LOCAL processed/error dirs set — these are
		// transport-agnostic (the SFTP, LOCAL_FILE and REST import flows all archive locally), not SFTP-only
		final UserId userImportId = createUserId();
		userAuthTokenRepository.createNew(CreateUserAuthTokenRequest.builder()
				.userId(userImportId)
				.clientId(ClientId.METASFRESH)
				.orgId(OrgId.MAIN)
				.roleId(RoleId.WEBUI)
				.build());

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("eddyson-rest");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_Token);
		endpointRecord.setProcessedDirectory("/local/rest/processed");
		endpointRecord.setErrorDirectory("/local/rest/error");
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when
		final Map<String, String> parameters = service.getParameters(config);

		// then: the local archive dirs are present even though the endpoint is HTTP, not SFTP
		assertThat(parameters.get(PARAM_PROCESSED_DIR)).isEqualTo("/local/rest/processed");
		assertThat(parameters.get(PARAM_ERROR_DIR)).isEqualTo("/local/rest/error");
	}

	@Test
	void getParameters_importeurWithoutWebuiToken_throwsClearError()
	{
		// given: an Importeur that has NO WEBUI auth token
		final UserId userImportId = createUserId();

		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue("eddyson-orders");
		endpointRecord.setTransportType(X_ExternalSystem_Endpoint.TRANSPORTTYPE_HTTP);
		endpointRecord.setAuthType(X_ExternalSystem_Endpoint.AUTHTYPE_Token);
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);

		final ExternalSystemScriptedImportConversionConfig config = ExternalSystemScriptedImportConversionConfig.builder()
				.id(ExternalSystemScriptedImportConversionConfigId.ofRepoId(1))
				.parentId(ExternalSystemParentConfigId.ofRepoId(1))
				.value("scriptedImportValue")
				.scriptIdentifier("scriptId")
				.userImportId(userImportId)
				.externalSystemEndpointId(ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID()))
				.build();

		// when / then: a clear, actionable error naming the Importeur + the missing WEBUI token
		// (not the obscure "Invalid token (1)" the token repo would otherwise raise)
		assertThatThrownBy(() -> service.getParameters(config))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("WEBUI")
				.hasMessageContaining(String.valueOf(userImportId.getRepoId()));
	}

	private static UserId createUserId()
	{
		final I_AD_User record = InterfaceWrapperHelper.newInstance(I_AD_User.class);
		record.setAD_Language("de_DE");
		InterfaceWrapperHelper.save(record);
		return UserId.ofRepoId(record.getAD_User_ID());
	}

	private static ExternalSystemEndpointId createEndpoint(final String value, final String transportType)
	{
		final I_ExternalSystem_Endpoint endpointRecord = newInstance(I_ExternalSystem_Endpoint.class);
		endpointRecord.setValue(value);
		endpointRecord.setTransportType(transportType);
		endpointRecord.setIsArrayFanOut(false);
		saveRecord(endpointRecord);
		return ExternalSystemEndpointId.ofRepoId(endpointRecord.getExternalSystem_Endpoint_ID());
	}

	private static ExternalSystemScriptedImportConversionConfigId createChild(
			final ExternalSystemParentConfigId parentId,
			final String value,
			final ExternalSystemEndpointId endpointId,
			final UserId userImportId)
	{
		return createChild(parentId, value, endpointId, userImportId, "echo");
	}

	private static ExternalSystemScriptedImportConversionConfigId createChild(
			final ExternalSystemParentConfigId parentId,
			final String value,
			final ExternalSystemEndpointId endpointId,
			final UserId userImportId,
			final String scriptIdentifier)
	{
		final I_ExternalSystem_Config_ScriptedImportConversion childRecord = newInstance(I_ExternalSystem_Config_ScriptedImportConversion.class);
		childRecord.setExternalSystem_Config_ID(parentId.getRepoId());
		childRecord.setExternalSystemValue(value);
		childRecord.setScriptIdentifier(scriptIdentifier);
		childRecord.setAD_User_Import_ID(userImportId.getRepoId());
		childRecord.setExternalSystem_Endpoint_ID(endpointId.getRepoId());
		childRecord.setIsActive(true);
		saveRecord(childRecord);
		return ExternalSystemScriptedImportConversionConfigId.ofRepoId(childRecord.getExternalSystem_Config_ScriptedImportConversion_ID());
	}
}
