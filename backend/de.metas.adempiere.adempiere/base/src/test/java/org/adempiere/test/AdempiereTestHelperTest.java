package org.adempiere.test;

import com.google.common.collect.ImmutableList;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.util.agg.key.IAggregationKeyRegistry;
import org.adempiere.util.agg.key.IAggregationKeyValueHandler;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AdempiereTestHelperTest
{
	private static final String REGISTRATION_KEY = AdempiereTestHelperTest.class.getName();

	@Test
	void init_resetsAggregationKeyRegistry()
	{
		AdempiereTestHelper.get().init();
		final IAggregationKeyRegistry registryBefore = Services.get(IAggregationKeyRegistry.class);
		registryBefore.registerAggregationKeyValueHandler(REGISTRATION_KEY, new ConstantValueHandler());
		registryBefore.registerDependsOnColumnnames(REGISTRATION_KEY, "SomeColumn");
		assertThat(registryBefore.getValuesForModel(REGISTRATION_KEY, new Object())).containsExactly("value");

		AdempiereTestHelper.get().init();

		final IAggregationKeyRegistry registryAfter = Services.get(IAggregationKeyRegistry.class);
		assertThat(registryAfter.getValuesForModel(REGISTRATION_KEY, new Object())).isEmpty();
		assertThat(registryAfter.getDependsOnColumnNames(REGISTRATION_KEY)).isNull();
	}

	private static class ConstantValueHandler implements IAggregationKeyValueHandler<Object>
	{
		@Override
		public List<Object> getValues(@NonNull final Object model)
		{
			return ImmutableList.of("value");
		}
	}
}
