package de.metas.connecttransport.rest;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.Value;

import java.util.List;

/** The output of {@code ct2m_events.js}: {@code {"events":[...]}} */
@Value
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonCTEventsRequest
{
	@NonNull List<JsonCTEvent> events;

	@JsonCreator
	public JsonCTEventsRequest(@JsonProperty("events") @NonNull final List<JsonCTEvent> events)
	{
		this.events = events;
	}
}
