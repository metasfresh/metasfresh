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

package de.metas.ui.web.process.download;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class DownloadFileRestControllerTest
{
	private static final String FILENAME = "Müller GmbH-Ausgangsrechnung-\"1\".pdf";

	@Nested
	class CreateHeaders
	{
		@Test
		void pinsUtf8ContentDisposition()
		{
			final HttpHeaders headers = DownloadFileRestController.createHeaders(FILENAME, "application/pdf");

			final String contentDisposition = headers.getFirst(HttpHeaders.CONTENT_DISPOSITION);

			// RFC 6266 section 4.3 / RFC 5987: filename*=UTF-8''<percent-encoded>
			assertThat(contentDisposition)
					.isEqualTo("attachment; filename*=UTF-8''M%C3%BCller%20GmbH-Ausgangsrechnung-%221%22.pdf");
			assertThat(headers.getFirst(HttpHeaders.CONTENT_TYPE)).isEqualTo("application/pdf");
		}

		@Test
		void filenameRoundTrips()
		{
			final HttpHeaders headers = DownloadFileRestController.createHeaders(FILENAME, "application/pdf");

			final String contentDisposition = headers.getFirst(HttpHeaders.CONTENT_DISPOSITION);
			assertThat(contentDisposition).startsWith("attachment;");
			assertThat(contentDisposition).contains("filename*=UTF-8''");

			final ContentDisposition parsed = ContentDisposition.parse(contentDisposition);
			assertThat(parsed.getType()).isEqualTo("attachment");
			assertThat(parsed.getFilename()).isEqualTo(FILENAME);
			assertThat(parsed.getCharset()).isEqualTo(StandardCharsets.UTF_8);
		}
	}
}
