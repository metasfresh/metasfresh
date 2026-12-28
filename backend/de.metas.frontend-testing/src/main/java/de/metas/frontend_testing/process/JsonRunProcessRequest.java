package de.metas.frontend_testing.process;

import com.google.common.collect.ImmutableMap;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Runs an {@code AD_Process} as the back office would on one record of a window, e.g. a back-office action a mobile picking test depends on.
 */
@Value
@Builder
@Jacksonized
public class JsonRunProcessRequest
{
	/** {@code AD_Process.Value} */
	@NonNull String processValue;

	/** the table of the record the process runs on, e.g. {@code C_Order} */
	@NonNull String tableName;

	/** the record the process runs on */
	int recordId;

	/** process parameters by {@code AD_Process_Para.ColumnName}; string values */
	@Nullable Map<String, String> params;

	@NonNull
	public Map<String, String> getParamsNotNull() {return params != null ? params : ImmutableMap.of();}
}
