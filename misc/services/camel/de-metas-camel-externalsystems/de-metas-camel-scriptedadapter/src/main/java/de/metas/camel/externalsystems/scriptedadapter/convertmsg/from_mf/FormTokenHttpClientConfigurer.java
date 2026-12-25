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

package de.metas.camel.externalsystems.scriptedadapter.convertmsg.from_mf;

import org.apache.camel.component.http.HttpClientConfigurer;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;

/**
 * Configures an HTTP client that does not resend a request by itself (httpclient5 resends a 503 / 429, a POST included, after Retry-After): every
 * answer is reported as it is, and the sender of the upload decides whether to send it again. A resend by the client could outlast the sender's
 * wait for the answer and send a file again while its answer is unknown.
 */
public class FormTokenHttpClientConfigurer implements HttpClientConfigurer
{
	@Override
	public void configureHttpClient(final HttpClientBuilder clientBuilder)
	{
		clientBuilder.disableAutomaticRetries();
	}
}
