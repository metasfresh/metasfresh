package de.metas.connecttransport.rest;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder;
import lombok.Builder;
import lombok.Value;

import javax.annotation.Nullable;

/**
 * One feedback event of Connect-Transport, as the import script {@code ct2m_events.js} writes it. All strings are as in the file
 * ({@code ""} = empty); {@code eventTimestamp} and {@code stopPosition} are null when the file value was not numeric.
 */
@Value
@Builder(toBuilder = true)
@JsonDeserialize(builder = JsonCTEvent.JsonCTEventBuilder.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonCTEvent
{
	String eventType;
	@Nullable Long eventTimestamp;
	String eventFnc;
	/** {@code ORDER_KEY} without the {@code A_}/{@code Z_} prefix */
	String orderKey;
	/** {@code A} (pickup) or {@code Z} (delivery) */
	String side;
	@Nullable Integer stopPosition;
	String tourRef;
	String driverName;
	String driverEMail;
	String tourStart;
	String etaArrived;
	String etaDone;
	String resultCode;
	String resultText;
	String pdfFileName;
	String resultSignee;

	@JsonPOJOBuilder(withPrefix = "")
	@JsonIgnoreProperties(ignoreUnknown = true)
	public static class JsonCTEventBuilder
	{
	}
}
