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

import de.metas.camel.externalsystems.common.ExternalSystemCamelConstants;
import de.metas.camel.externalsystems.common.v2.ExternalStatusCreateCamelRequest;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptExecutorService;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptRepo;
import de.metas.common.externalsystem.ExternalSystemConstants;
import de.metas.common.externalsystem.IExternalSystemService;
import de.metas.common.externalsystem.JsonExternalSystemRequest;
import de.metas.common.externalsystem.status.JsonExternalStatus;
import de.metas.common.externalsystem.status.JsonStatusRequest;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.RuntimeCamelException;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

import static de.metas.camel.externalsystems.common.ExternalSystemCamelConstants.MF_ERROR_ROUTE_ID;
import static de.metas.camel.externalsystems.scriptedadapter.ScriptedAdapterConstants.SCRIPTED_IMPORT_CONVERSION_SYSTEM_NAME;
import static de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf.ScriptedAdapterConvertMsgFromMFRouteBuilder.PROPERTY_SCRIPTING_REPO_BASE_DIR;
import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.direct;

/**
 * Starts and stops the Connect-Transport feedback poller ({@link ConnectTransportFeedbackRouteBuilder}) of a scripted-import child.
 * <p>
 * metasfresh sends these commands instead of the generic SFTP polling commands for an SFTP child with the Connect-Transport feedback script
 * ({@link ExternalSystemConstants#SCRIPTEDADAPTER_CONNECT_TRANSPORT_FEEDBACK_SCRIPT_IDENTIFIER}). The poller route is keyed on the child's
 * stable route key, so a re-enable after an endpoint change replaces it and a disable finds it.
 */
@Component
@RequiredArgsConstructor
public class ConnectTransportFeedbackPollingRouteBuilder extends RouteBuilder implements IExternalSystemService
{
	private static final String ENABLE_COMMAND = "enableConnectTransportFeedbackPolling";
	private static final String DISABLE_COMMAND = "disableConnectTransportFeedbackPolling";

	public static final String ENABLE_ROUTE_ID = SCRIPTED_IMPORT_CONVERSION_SYSTEM_NAME + "-" + ENABLE_COMMAND;
	public static final String DISABLE_ROUTE_ID = SCRIPTED_IMPORT_CONVERSION_SYSTEM_NAME + "-" + DISABLE_COMMAND;

	private static final String PROPERTY_METASFRESH_API_V2_BASE_URL = "metasfresh.api.v2.baseurl";
	private static final Duration DEFAULT_POLL_PERIOD = Duration.ofMinutes(1);

	@NonNull private final ProducerTemplate producerTemplate;

	private final JavaScriptExecutorService javaScriptExecutorService = new JavaScriptExecutorService();

	@Override
	public void configure()
	{
		errorHandler(defaultErrorHandler());
		onException(Exception.class)
				.to(direct(MF_ERROR_ROUTE_ID));

		from(direct(ENABLE_ROUTE_ID))
				.routeId(ENABLE_ROUTE_ID)
				.log("Route invoked!")
				.process(this::enablePolling)
				.process(exchange -> prepareExternalStatusCreateRequest(exchange, JsonExternalStatus.Active))
				.to("{{" + ExternalSystemCamelConstants.MF_CREATE_EXTERNAL_SYSTEM_STATUS_V2_CAMEL_URI + "}}");

		from(direct(DISABLE_ROUTE_ID))
				.routeId(DISABLE_ROUTE_ID)
				.log("Route invoked!")
				.process(this::disablePolling)
				.process(exchange -> prepareExternalStatusCreateRequest(exchange, JsonExternalStatus.Inactive))
				.to("{{" + ExternalSystemCamelConstants.MF_CREATE_EXTERNAL_SYSTEM_STATUS_V2_CAMEL_URI + "}}");
	}

	private void enablePolling(@NonNull final Exchange exchange) throws Exception
	{
		final Map<String, String> params = exchange.getIn().getBody(JsonExternalSystemRequest.class).getParameters();
		final String routeKey = requireParameter(params, ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY);
		final String endpointName = requireParameter(params, ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ENDPOINT_NAME);
		final String scriptIdentifier = requireParameter(params, ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_SCRIPT_IDENTIFIER);
		final String mfAuthToken = AbstractScriptedImportConversionArchivingRouteBuilder.requireImporteurToken(params);
		final Duration period = pollPeriodOf(params);
		final CTFeedbackPollerConfig config = CTFeedbackPollerConfig.ofParameters(params);

		removePollingRoute(routeKey);

		final CTMetasfreshFeedbackClient client = new CTMetasfreshFeedbackClient(
				producerTemplate,
				getCamelContext().resolvePropertyPlaceholders("{{" + PROPERTY_METASFRESH_API_V2_BASE_URL + "}}"),
				endpointName,
				mfAuthToken);
		final JavaScriptRepo javaScriptRepo = new JavaScriptRepo(getCamelContext().resolvePropertyPlaceholders("{{" + PROPERTY_SCRIPTING_REPO_BASE_DIR + "}}"));
		final CTFeedbackToMetasfreshSink sink = new CTFeedbackToMetasfreshSink(client, javaScriptRepo, javaScriptExecutorService, scriptIdentifier, config.getArchiveDir());
		final CTFeedbackPoller poller = new CTFeedbackPoller(config, client, sink, Clock.systemUTC());

		getCamelContext().addRoutes(new ConnectTransportFeedbackRouteBuilder(routeKey, poller, period));
		getCamelContext().getRouteController().startRoute(routeKey);
		log.info("Connect-Transport feedback polling route '{}' started, every {}", routeKey, period);
	}

	private void disablePolling(@NonNull final Exchange exchange) throws Exception
	{
		final Map<String, String> params = exchange.getIn().getBody(JsonExternalSystemRequest.class).getParameters();
		final String routeKey = requireParameter(params, ExternalSystemConstants.PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY);

		removePollingRoute(routeKey);
		log.info("Connect-Transport feedback polling route '{}' stopped and removed", routeKey);
	}

	/** The endpoint's polling interval, at least {@link ConnectTransportFeedbackRouteBuilder#MIN_PERIOD} (the carrier allows one login per minute). */
	@NonNull
	static Duration pollPeriodOf(@NonNull final Map<String, String> params)
	{
		final String intervalMs = params.get(ExternalSystemConstants.PARAM_SFTP_POLLING_INTERVAL_MS);
		final Duration period = intervalMs == null || intervalMs.isBlank() ? DEFAULT_POLL_PERIOD : Duration.ofMillis(Long.parseLong(intervalMs.trim()));
		if (period.compareTo(ConnectTransportFeedbackRouteBuilder.MIN_PERIOD) < 0)
		{
			throw new IllegalArgumentException("The feedback poll period must be at least " + ConnectTransportFeedbackRouteBuilder.MIN_PERIOD + " but was " + period);
		}
		return period;
	}

	private void removePollingRoute(@NonNull final String routeKey) throws Exception
	{
		if (getCamelContext().getRoute(routeKey) != null)
		{
			getCamelContext().getRouteController().stopRoute(routeKey);
			getCamelContext().removeRoute(routeKey);
		}
	}

	@NonNull
	private static String requireParameter(@NonNull final Map<String, String> params, @NonNull final String name)
	{
		final String value = params.get(name);
		if (value == null || value.isBlank())
		{
			throw new RuntimeCamelException("Parameter '" + name + "' is required!");
		}
		return value;
	}

	private void prepareExternalStatusCreateRequest(@NonNull final Exchange exchange, @NonNull final JsonExternalStatus externalStatus)
	{
		final JsonExternalSystemRequest request = exchange.getIn().getBody(JsonExternalSystemRequest.class);

		final JsonStatusRequest jsonStatusRequest = JsonStatusRequest.builder()
				.status(externalStatus)
				.pInstanceId(request.getAdPInstanceId())
				.build();

		exchange.getIn().setBody(ExternalStatusCreateCamelRequest.builder()
				.jsonStatusRequest(jsonStatusRequest)
				.externalSystemConfigType(getExternalSystemTypeCode())
				.externalSystemChildConfigValue(request.getExternalSystemChildConfigValue())
				.serviceValue(getServiceValue())
				.build());
	}

	@Override
	public String getServiceValue()
	{
		return "connectTransportFeedbackPollingScriptedImportConversion";
	}

	@Override
	public String getExternalSystemTypeCode()
	{
		return SCRIPTED_IMPORT_CONVERSION_SYSTEM_NAME;
	}

	@Override
	public String getEnableCommand()
	{
		return ENABLE_COMMAND;
	}

	@Override
	public String getDisableCommand()
	{
		return DISABLE_COMMAND;
	}
}
