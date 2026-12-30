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

import org.apache.camel.RuntimeCamelException;
import org.apache.hc.client5.http.ConnectTimeoutException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;

class HttpUploadFailureCausesTest
{
	@Test
	void aConnectTimeout_isAConnectFailure_notAReadTimeout()
	{
		final Exception failure = new RuntimeCamelException(new ConnectTimeoutException("Connect timed out"));

		assertThat(HttpUploadFailureCauses.isConnectFailure(failure)).isTrue();
		assertThat(HttpUploadFailureCauses.isReadTimeout(failure)).as("a ConnectTimeoutException is a SocketTimeoutException").isFalse();
	}

	@Test
	void connectionRefusedAndUnknownHost_areConnectFailures()
	{
		assertThat(HttpUploadFailureCauses.isConnectFailure(new RuntimeCamelException(new ConnectException("Connection refused")))).isTrue();
		assertThat(HttpUploadFailureCauses.isConnectFailure(new UnknownHostException("nowhere"))).isTrue();
	}

	@Test
	void aSocketTimeout_isAReadTimeout()
	{
		final Exception failure = new RuntimeCamelException(new SocketTimeoutException("Read timed out"));

		assertThat(HttpUploadFailureCauses.isReadTimeout(failure)).isTrue();
		assertThat(HttpUploadFailureCauses.isConnectFailure(failure)).isFalse();
	}

	@Test
	void aConnectionClosedWithoutResponse_isNeither()
	{
		final Exception failure = new IOException("The target server failed to respond");

		assertThat(HttpUploadFailureCauses.isReadTimeout(failure)).isFalse();
		assertThat(HttpUploadFailureCauses.isConnectFailure(failure)).isFalse();
	}
}
