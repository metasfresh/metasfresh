/*
 * #%L
 * de-metas-common-externalsystem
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

package de.metas.common.externalsystem.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.common.rest_api.v2.JsonError;
import de.metas.common.rest_api.v2.JsonErrorItem;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JsonHttpUploadFailureTest
{
	private final ObjectMapper objectMapper = new ObjectMapper();

	/** The failure travels as a parameter of the error item that the error route posts; the receiver gets it back unchanged. */
	@Test
	void travelsInTheErrorItem() throws Exception
	{
		final JsonHttpUploadFailure failure = JsonHttpUploadFailure.ofHttpStatus(400, "{\"reason\":\"Invalid token\"}");
		final JsonError sent = JsonError.ofSingleItem(failure.toErrorItem().message("HTTP 400").build());

		final JsonError received = objectMapper.readValue(objectMapper.writeValueAsString(sent), JsonError.class);

		final JsonErrorItem item = received.getErrors().get(0);
		assertThat(item.getErrorCode()).isEqualTo(JsonHttpUploadFailure.ERROR_CODE);
		assertThat(JsonHttpUploadFailure.ofErrorItemOrNull(item, objectMapper)).isEqualTo(failure);
	}

	@Test
	void timeoutAndTransportHaveNoHttpStatus()
	{
		assertThat(JsonHttpUploadFailure.ofTimeout().getKind()).isEqualTo(JsonHttpUploadFailure.Kind.TIMEOUT);
		assertThat(JsonHttpUploadFailure.ofTimeout().getHttpStatus()).isNull();
		assertThat(JsonHttpUploadFailure.ofTransport().getKind()).isEqualTo(JsonHttpUploadFailure.Kind.TRANSPORT);
		assertThat(JsonHttpUploadFailure.ofTransport().getHttpStatus()).isNull();
	}

	@Test
	void anItemWithoutTheFailureHasNone()
	{
		assertThat(JsonHttpUploadFailure.ofErrorItemOrNull(JsonErrorItem.builder().message("SFTP down").build(), objectMapper)).isNull();
	}
}
