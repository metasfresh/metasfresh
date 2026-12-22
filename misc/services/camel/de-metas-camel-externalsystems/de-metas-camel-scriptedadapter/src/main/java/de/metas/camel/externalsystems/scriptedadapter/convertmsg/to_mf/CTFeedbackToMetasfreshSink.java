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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.camel.externalsystems.common.JsonObjectMapperHolder;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptExecutorService;
import de.metas.camel.externalsystems.scriptedadapter.JavaScriptRepo;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Hands the files the poller found to metasfresh: a CSV is decoded from ISO-8859-1, run through {@code ct2m_events.js} and its events are
 * posted; a PDF is posted as proof of delivery; a ZIP is archived only (the poller does that) and posted nowhere.
 * <p>
 * A file that cannot be imported (script error, unreadable script output) is reported to metasfresh once per file identity
 * ({@code <folder>/<name>@<mtime>-<size>}, the poller's key) and then fails, so the poller leaves it on the server: the poller calls the sink
 * again at every poll, the notice is not repeated. A failing call to metasfresh is no import error: it only fails and is retried.
 */
@Slf4j
public class CTFeedbackToMetasfreshSink implements CTFeedbackFileSink
{
	static final String SCRIPT_IDENTIFIER = "ct2m_events";
	private static final int MAX_NOTIFIED_FILES = 5000;
	private static final int MAX_ERROR_TEXT_LENGTH = 500;

	@NonNull private final CTMetasfreshFeedbackClient client;
	@NonNull private final JavaScriptRepo javaScriptRepo;
	@NonNull private final JavaScriptExecutorService javaScriptExecutorService;
	@NonNull private final String endpointName;
	private final ObjectMapper objectMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();

	/** Files whose import error was reported already; bounded, oldest first out (a restart forgets it: one more notice per file). */
	private final Set<String> notifiedFiles = Collections.newSetFromMap(new LinkedHashMap<String, Boolean>()
	{
		@Override
		protected boolean removeEldestEntry(final Map.Entry<String, Boolean> eldest)
		{
			return size() > MAX_NOTIFIED_FILES;
		}
	});

	public CTFeedbackToMetasfreshSink(
			@NonNull final CTMetasfreshFeedbackClient client,
			@NonNull final JavaScriptRepo javaScriptRepo,
			@NonNull final JavaScriptExecutorService javaScriptExecutorService,
			@NonNull final String endpointName)
	{
		this.client = client;
		this.javaScriptRepo = javaScriptRepo;
		this.javaScriptExecutorService = javaScriptExecutorService;
		this.endpointName = endpointName;
	}

	@Override
	public synchronized void accept(@NonNull final CTFeedbackFile file)
	{
		switch (file.getFolder())
		{
			case "CSV":
				acceptCsv(file);
				break;
			case "PDF":
				client.postPod(file.getName(), file.getContent());
				break;
			case "ZIP":
				// archived by the poller, nothing to import
				break;
			default:
				throw new IllegalStateException("Unexpected feedback folder " + file.getFolder());
		}
	}

	private void acceptCsv(final CTFeedbackFile file)
	{
		final String eventsJson;
		try
		{
			eventsJson = toEventsJson(file);
		}
		catch (final RuntimeException e)
		{
			reportImportErrorOnce(file, e);
			throw new IllegalStateException("Cannot import " + identityOf(file) + ": " + shorten(e.getMessage()), e);
		}

		if (eventsJson != null)
		{
			client.postEvents(eventsJson);
		}
	}

	/** @return the script output, or null if it holds no events */
	private String toEventsJson(final CTFeedbackFile file)
	{
		final String csv = new String(file.getContent(), StandardCharsets.ISO_8859_1);
		final String output = javaScriptExecutorService.executeScript(SCRIPT_IDENTIFIER, javaScriptRepo.get(SCRIPT_IDENTIFIER), csv);
		final JsonNode events;
		try
		{
			events = objectMapper.readTree(output).get("events");
		}
		catch (final IOException e)
		{
			throw new IllegalStateException("The import script did not return JSON", e);
		}
		if (events == null || !events.isArray())
		{
			throw new IllegalStateException("The import script output has no 'events' array");
		}
		return events.isEmpty() ? null : output;
	}

	private void reportImportErrorOnce(final CTFeedbackFile file, final RuntimeException cause)
	{
		final String identity = identityOf(file);
		if (notifiedFiles.contains(identity))
		{
			return;
		}
		// the file content never goes into the text; the exception message names the script and its error only
		client.postImportError(endpointName, file.getFolder() + "/" + file.getName(), shorten(cause.getMessage()));
		notifiedFiles.add(identity);
		log.warn("Import of {} failed; metasfresh was notified once: {}", identity, shorten(cause.getMessage()));
	}

	private static String identityOf(final CTFeedbackFile file)
	{
		return file.getFolder() + "/" + file.getName() + "@" + file.getModified().getEpochSecond() + "-" + file.getContent().length;
	}

	private static String shorten(final String text)
	{
		final String result = text == null || text.isBlank() ? "unknown error" : text;
		return result.length() <= MAX_ERROR_TEXT_LENGTH ? result : result.substring(0, MAX_ERROR_TEXT_LENGTH);
	}
}
