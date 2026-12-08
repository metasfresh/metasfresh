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

import de.metas.ui.web.config.WebConfig;
import de.metas.ui.web.exceptions.EntityNotFoundException;
import de.metas.ui.web.session.UserSession;
import lombok.NonNull;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * Serves a file that was registered in {@link DownloadFileProxyService}, addressed by its random token.
 */
@RestController
@RequestMapping(DownloadFileRestController.ENDPOINT)
public class DownloadFileRestController
{
	public static final String ENDPOINT = WebConfig.ENDPOINT_ROOT + "/files";

	private final UserSession userSession;
	private final DownloadFileProxyService downloadFileProxyService;

	public DownloadFileRestController(
			@NonNull final UserSession userSession,
			@NonNull final DownloadFileProxyService downloadFileProxyService)
	{
		this.userSession = userSession;
		this.downloadFileProxyService = downloadFileProxyService;
	}

	@GetMapping("/{token}")
	public ResponseEntity<Resource> getFile(@PathVariable("token") final String token)
	{
		userSession.assertLoggedIn();

		final DownloadFileProxyService.DownloadFile file = downloadFileProxyService.getFile(token, userSession.getLoggedUserId())
				.orElseThrow(() -> new EntityNotFoundException("File not found or expired"));

		return ResponseEntity.ok()
				.headers(createHeaders(file.getFilename(), file.getContentType()))
				.body(file.getData());
	}

	static HttpHeaders createHeaders(@NonNull final String filename, @NonNull final String contentType)
	{
		final HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.CONTENT_TYPE, contentType);
		headers.set(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.builder("attachment").filename(filename, StandardCharsets.UTF_8).build().toString());
		return headers;
	}
}
