package de.metas.common.externalsystem.connecttransport;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.NonNull;
import lombok.Value;

@Value
public class JsonCTFileVerdictResponse
{
	/** {@code OWN} or {@code FOREIGN} */
	@NonNull String verdict;

	@JsonCreator
	public JsonCTFileVerdictResponse(@JsonProperty("verdict") @NonNull final String verdict)
	{
		this.verdict = verdict;
	}
}
