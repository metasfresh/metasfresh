package de.metas.connecttransport.rest;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.Value;

/** A feedback file that could not be imported (script error or unreadable file). */
@Value
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonCTImportError
{
	@NonNull String endpointName;
	@NonNull String fileName;
	@NonNull String errorText;

	@JsonCreator
	public JsonCTImportError(
			@JsonProperty("endpointName") @NonNull final String endpointName,
			@JsonProperty("fileName") @NonNull final String fileName,
			@JsonProperty("errorText") @NonNull final String errorText)
	{
		this.endpointName = endpointName;
		this.fileName = fileName;
		this.errorText = errorText;
	}
}
