package de.metas.connecttransport.result;

import com.fasterxml.jackson.core.JsonProcessingException;
import de.metas.JsonObjectMapperHolder;
import de.metas.connecttransport.rest.JsonCTEvent;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;

/** The event as the JSON text kept in {@code CT_PendingResult.EventPayload}. */
final class CTEventJson
{
	private CTEventJson()
	{
	}

	@NonNull
	static String toJson(@NonNull final JsonCTEvent event)
	{
		try
		{
			return JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(event);
		}
		catch (final JsonProcessingException ex)
		{
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}

	@NonNull
	static JsonCTEvent fromJson(@NonNull final String json)
	{
		try
		{
			return JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(json, JsonCTEvent.class);
		}
		catch (final JsonProcessingException ex)
		{
			throw AdempiereException.wrapIfNeeded(ex);
		}
	}
}
