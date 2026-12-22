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

import lombok.NonNull;
import org.apache.camel.builder.RouteBuilder;

import java.time.Duration;

/** Runs a {@link CTFeedbackPoller} on a timer. Not an option of the shared scripted-import routes. */
public class ConnectTransportFeedbackRouteBuilder extends RouteBuilder
{
	static final Duration MIN_PERIOD = Duration.ofMinutes(1);

	private final String routeId;
	private final CTFeedbackPoller poller;
	private final Duration period;
	private final String afterPollUri;

	public ConnectTransportFeedbackRouteBuilder(
			@NonNull final String routeId,
			@NonNull final CTFeedbackPoller poller,
			@NonNull final Duration period,
			@NonNull final String afterPollUri)
	{
		if (period.compareTo(MIN_PERIOD) < 0)
		{
			throw new IllegalArgumentException("The feedback poll period must be at least " + MIN_PERIOD + " but was " + period);
		}
		this.routeId = routeId;
		this.poller = poller;
		this.period = period;
		this.afterPollUri = afterPollUri;
	}

	@Override
	public void configure()
	{
		from("timer:" + routeId + "?period=" + period.toMillis() + "&fixedRate=true")
				.routeId(routeId)
				.process(exchange -> poller.poll())
				.to(afterPollUri);
	}
}
