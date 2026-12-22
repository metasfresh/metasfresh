package de.metas.cucumber.stepdefs.connecttransport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.io.ByteStreams;
import de.metas.JsonObjectMapperHolder;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;

import javax.script.Invocable;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * A feedback file of the carrier (spec 1.9) from the fixtures under {@value #FIXTURE_DIR}, turned into the request the feedback poller posts to the REST endpoint
 * by the poller's own import script {@value #IMPORT_SCRIPT} (run here by the JVM's JavaScript engine, in production by the camel route).
 * The fixtures carry the keys of their own invented orders; the steps put the keys of the stops of the scenario into the events the script returns.
 */
@UtilityClass
class CTFeedbackFile
{
	static final String FIXTURE_DIR = "/de/metas/cucumber/connecttransport/ct19/";
	/** Relative to the module directory; {@code docker-builds/Dockerfile.cucumber} copies the script to the same relative place */
	private static final String IMPORT_SCRIPT = "../../misc/services/camel/de-metas-camel-externalsystems/de-metas-camel-scriptedadapter/javascript_connecttransport/ct2m_events.js";

	/** @return the request {@code {"events":[...]}} the import script makes of the CSV fixture; the carrier writes ISO-8859-1 */
	static ObjectNode toEventsRequest(@NonNull final String fileName)
	{
		final String csv = new String(readFixture("CSV/" + fileName), StandardCharsets.ISO_8859_1);
		try
		{
			final JsonNode request = JsonObjectMapperHolder.sharedJsonObjectMapper().readTree(runImportScript(csv));
			return (ObjectNode)request;
		}
		catch (final IOException ex)
		{
			throw new AdempiereException("The import script returned no JSON for " + fileName, ex);
		}
	}

	static byte[] readPdf(@NonNull final String fileName)
	{
		return readFixture("PDF/" + fileName);
	}

	private static String runImportScript(final String csv)
	{
		final Path script = Paths.get(IMPORT_SCRIPT);
		final ScriptEngine engine = new ScriptEngineManager().getEngineByName("javascript");
		try
		{
			engine.eval(new String(Files.readAllBytes(script), StandardCharsets.UTF_8));
			return (String)((Invocable)engine).invokeFunction("transform", csv);
		}
		catch (final IOException | ScriptException | NoSuchMethodException ex)
		{
			throw new AdempiereException("Failed running the import script " + script.toAbsolutePath(), ex);
		}
	}

	private static byte[] readFixture(final String path)
	{
		try (final InputStream in = CTFeedbackFile.class.getResourceAsStream(FIXTURE_DIR + path))
		{
			if (in == null)
			{
				throw new AdempiereException("No feedback fixture " + FIXTURE_DIR + path);
			}
			return ByteStreams.toByteArray(in);
		}
		catch (final IOException ex)
		{
			throw new AdempiereException("Failed reading the feedback fixture " + path, ex);
		}
	}
}
