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

import de.metas.common.util.Check;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.apache.camel.Exchange;
import org.apache.camel.RuntimeCamelException;
import org.apache.hc.core5.http.HttpEntity;

import javax.annotation.Nullable;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** What the outbound file deliveries (SFTP, HTTP file upload) share: the variables of a file name pattern and the multipart request body. */
@UtilityClass
class OutboundFileHelper
{
	/**
	 * @param fanOutIndex the index of the array element of a fan-out, else {@code null}
	 * @return the variables a file name pattern can use: {@code documentno} (if the record has one), {@code table}, {@code recordid}, {@code index}
	 * (fan-out only)
	 */
	@NonNull
	static Map<String, String> buildFilenameVariables(@NonNull final MsgFromMfContext context, @Nullable final Integer fanOutIndex)
	{
		final Map<String, String> variables = new HashMap<>();
		if (!Check.isBlank(context.getOutboundDocumentNo()))
		{
			variables.put("documentno", context.getOutboundDocumentNo());
		}
		variables.put("table", context.getOutboundRecordTableName());
		variables.put("recordid", context.getOutboundRecordId());
		if (fanOutIndex != null)
		{
			variables.put("index", String.valueOf(fanOutIndex));
		}
		return variables;
	}

	/**
	 * Serialises the given multipart entity to bytes (so Camel's HTTP component can send it) and makes it the request body, with its
	 * {@code Content-Type} header (which includes the boundary).
	 */
	static void setMultipartBody(@NonNull final Exchange exchange, @NonNull final HttpEntity multipartEntity)
	{
		final byte[] multipartBytes;
		try (final ByteArrayOutputStream baos = new ByteArrayOutputStream())
		{
			multipartEntity.writeTo(baos);
			multipartBytes = baos.toByteArray();
		}
		catch (final IOException e)
		{
			throw new RuntimeCamelException("Failed to serialise multipart entity", e);
		}

		exchange.getIn().setBody(multipartBytes);
		exchange.getIn().setHeader(Exchange.CONTENT_TYPE, multipartEntity.getContentType());
	}
}
