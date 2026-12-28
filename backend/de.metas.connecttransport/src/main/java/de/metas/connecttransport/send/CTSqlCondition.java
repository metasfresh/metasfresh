package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import lombok.NonNull;
import lombok.Value;

/** An SQL condition with its {@code ?} parameters, in the order they appear in the condition */
@Value(staticConstructor = "of")
public class CTSqlCondition
{
	@NonNull String sql;
	@NonNull ImmutableList<Object> params;
}
