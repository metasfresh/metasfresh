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

import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.apache.hc.client5.http.ConnectTimeoutException;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * Tells apart why an HTTP upload got no response, from the exception's cause chain.
 */
@UtilityClass
class HttpUploadFailureCauses
{
	/**
	 * A failure to connect: nothing of the request reached the receiver. This holds also for a resend the HTTP client makes by itself (e.g. after a 503),
	 * so it wins over anything an earlier attempt sent.
	 */
	static boolean isConnectFailure(@NonNull final Throwable throwable)
	{
		for (Throwable t = throwable; t != null; t = t.getCause() == t ? null : t.getCause())
		{
			if (t instanceof ConnectException || t instanceof ConnectTimeoutException || t instanceof NoRouteToHostException || t instanceof UnknownHostException)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * A read timeout: the connection was made, the answer did not come in time. A {@link ConnectTimeoutException} <b>is</b> a {@link SocketTimeoutException}
	 * (httpclient5), so a connect failure is checked first.
	 */
	static boolean isReadTimeout(@NonNull final Throwable throwable)
	{
		if (isConnectFailure(throwable))
		{
			return false;
		}
		for (Throwable t = throwable; t != null; t = t.getCause() == t ? null : t.getCause())
		{
			if (t instanceof SocketTimeoutException)
			{
				return true;
			}
		}
		return false;
	}
}
