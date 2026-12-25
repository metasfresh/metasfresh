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

import de.metas.camel.externalsystems.common.CamelRoutesGroup;
import lombok.NonNull;
import org.apache.camel.builder.RouteBuilder;

import java.time.Duration;

import static de.metas.camel.externalsystems.common.ExternalSystemCamelConstants.MF_ERROR_ROUTE_ID;
import static org.apache.camel.builder.endpoint.StaticEndpointBuilders.direct;

/**
 * Runs a {@link CTFeedbackPoller} on a timer. Not an option of the shared scripted-import routes; started and stopped by
 * {@link ConnectTransportFeedbackPollingRouteBuilder}.
 * <p>
 * A failed poll goes to the error route like the failures of the other polling routes; the poller itself tells metasfresh (see
 * {@link CTFeedbackPoller#poll()}). The route keeps polling.
 */
public class ConnectTransportFeedbackRouteBuilder extends RouteBuilder
{
	static final Duration MIN_PERIOD = Duration.ofMinutes(1);

	@NonNull private final String routeId;
	@NonNull private final CTFeedbackPoller poller;
	@NonNull private final Duration period;

	public ConnectTransportFeedbackRouteBuilder(
			@NonNull final String routeId,
			@NonNull final CTFeedbackPoller poller,
			@NonNull final Duration period)
	{
		this(routeId, poller, period, MIN_PERIOD);
	}

	ConnectTransportFeedbackRouteBuilder(
			@NonNull final String routeId,
			@NonNull final CTFeedbackPoller poller,
			@NonNull final Duration period,
			@NonNull final Duration minPeriod)
	{
		if (period.compareTo(minPeriod) < 0)
		{
			throw new IllegalArgumentException("The feedback poll period must be at least " + minPeriod + " but was " + period);
		}
		this.routeId = routeId;
		this.poller = poller;
		this.period = period;
	}

	@Override
	public void configure()
	{
		errorHandler(defaultErrorHandler());
		onException(Exception.class)
				.handled(true)
				.to(direct(MF_ERROR_ROUTE_ID));

		// no fixedRate: a slow poll must delay the next one, never trigger a catch-up burst of logins
		from("timer:" + routeId + "?period=" + period.toMillis())
				.routeId(routeId)
				.group(CamelRoutesGroup.START_ON_DEMAND.getCode())
				.process(exchange -> poller.poll());
	}
}
