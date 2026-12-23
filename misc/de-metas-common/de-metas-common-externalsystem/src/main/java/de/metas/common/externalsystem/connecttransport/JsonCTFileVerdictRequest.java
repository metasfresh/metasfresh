package de.metas.common.externalsystem.connecttransport;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;

/** A file of the carrier's feedback folders; {@code content} is base64 in JSON. The content may be foreign: never log or store it. */
@Value
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonCTFileVerdictRequest
{
	@NonNull String folder;
	@NonNull String name;
	@NonNull @ToString.Exclude byte[] content;

	@JsonCreator
	public JsonCTFileVerdictRequest(
			@JsonProperty("folder") @NonNull final String folder,
			@JsonProperty("name") @NonNull final String name,
			@JsonProperty("content") @NonNull final byte[] content)
	{
		this.folder = folder;
		this.name = name;
		this.content = content;
	}
}
