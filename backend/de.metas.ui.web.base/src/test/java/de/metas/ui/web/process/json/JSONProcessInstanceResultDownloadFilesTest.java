/*
 * #%L
 * de.metas.ui.web.base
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

package de.metas.ui.web.process.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import de.metas.ui.web.process.ProcessInstanceResult;
import de.metas.ui.web.process.ProcessInstanceResult.DownloadFileRef;
import de.metas.ui.web.process.ProcessInstanceResult.DownloadFilesAction;
import de.metas.ui.web.process.download.DownloadFileToken;
import de.metas.ui.web.window.datatypes.DocumentId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JSONProcessInstanceResultDownloadFilesTest
{
	@Test
	void downloadFilesAction_serializesTypeAndFilesInOrder() throws Exception
	{
		final ProcessInstanceResult result = ProcessInstanceResult.builder(DocumentId.of(1))
				.action(new DownloadFilesAction(ImmutableList.of(
						new DownloadFileRef(DownloadFileToken.ofString("tok1"), "a.pdf", "application/pdf"),
						new DownloadFileRef(DownloadFileToken.ofString("tok2"), "b.zip", "application/zip"))))
				.build();

		final JsonNode json = JsonObjectMapperHolder.newJsonObjectMapper()
				.readTree(JsonObjectMapperHolder.newJsonObjectMapper().writeValueAsString(JSONProcessInstanceResult.of(result)));

		final JsonNode action = json.get("action");
		assertThat(action.get("type").asText()).isEqualTo("downloadFiles");
		assertThat(action.get("files")).hasSize(2);
		assertThat(action.get("files").get(0).get("token").asText()).isEqualTo("tok1");
		assertThat(action.get("files").get(0).get("filename").asText()).isEqualTo("a.pdf");
		assertThat(action.get("files").get(0).get("contentType").asText()).isEqualTo("application/pdf");
		assertThat(action.get("files").get(1).get("token").asText()).isEqualTo("tok2");
		assertThat(action.get("files").get(1).get("filename").asText()).isEqualTo("b.zip");
		assertThat(action.get("files").get(1).get("contentType").asText()).isEqualTo("application/zip");
	}
}
