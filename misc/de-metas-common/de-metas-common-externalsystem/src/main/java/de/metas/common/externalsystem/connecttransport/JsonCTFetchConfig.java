package de.metas.common.externalsystem.connecttransport;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Value;

import javax.annotation.Nullable;

@Value
public class JsonCTFetchConfig
{
	/** ISO-8601 UTC instant before which nothing is fetched; null = not configured, so nothing is fetched at all. */
	@Nullable @JsonInclude(JsonInclude.Include.ALWAYS) String fetchFrom;

	@JsonCreator
	public JsonCTFetchConfig(@JsonProperty("fetchFrom") @Nullable final String fetchFrom)
	{
		this.fetchFrom = fetchFrom;
	}
}
