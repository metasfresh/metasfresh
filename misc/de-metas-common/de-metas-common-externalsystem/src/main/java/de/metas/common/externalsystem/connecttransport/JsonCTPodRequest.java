package de.metas.common.externalsystem.connecttransport;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;

/** A proof-of-delivery PDF; {@code content} is base64 in JSON. */
@Value
@JsonIgnoreProperties(ignoreUnknown = true)
public class JsonCTPodRequest
{
	@NonNull String fileName;
	@NonNull @ToString.Exclude byte[] content;

	@JsonCreator
	public JsonCTPodRequest(
			@JsonProperty("fileName") @NonNull final String fileName,
			@JsonProperty("content") @NonNull final byte[] content)
	{
		this.fileName = fileName;
		this.content = content;
	}
}
