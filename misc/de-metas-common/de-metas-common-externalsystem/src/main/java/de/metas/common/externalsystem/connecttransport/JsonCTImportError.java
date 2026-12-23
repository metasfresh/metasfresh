package de.metas.common.externalsystem.connecttransport;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;

/** A feedback file that could not be imported (script error or unreadable file). */
@Value
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonCTImportError
{
	@NonNull String endpointName;
	/** The poller's key of the file that could not be fetched or imported; {@code null} if the poll as a whole failed. */
	@Nullable String fileName;
	@NonNull String errorText;

	@JsonCreator
	public JsonCTImportError(
			@JsonProperty("endpointName") @NonNull final String endpointName,
			@JsonProperty("fileName") @Nullable final String fileName,
			@JsonProperty("errorText") @NonNull final String errorText)
	{
		this.endpointName = endpointName;
		this.fileName = fileName;
		this.errorText = errorText;
	}
}
