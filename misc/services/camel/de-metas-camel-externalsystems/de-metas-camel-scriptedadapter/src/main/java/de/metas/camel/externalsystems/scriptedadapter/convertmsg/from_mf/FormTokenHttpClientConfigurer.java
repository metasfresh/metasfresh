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
 * The HTTP client of a {@code FormToken} upload does not resend a request by itself (httpclient5 resends a 503 / 429, a POST included, after
 * Retry-After). A resend could outlast metasfresh's wait for the upload's answer (read timeout plus a margin) and would send a file again while
 * its answer is unknown; metasfresh retries in its own send slots instead. Set on the upload endpoint only
 * ({@link FormTokenUploadProcessor#prepareRequest}), not on the HTTP component.
 */
public class FormTokenHttpClientConfigurer implements HttpClientConfigurer
{
	@Override
	public void configureHttpClient(final HttpClientBuilder clientBuilder)
	{
		clientBuilder.disableAutomaticRetries();
	}
}
