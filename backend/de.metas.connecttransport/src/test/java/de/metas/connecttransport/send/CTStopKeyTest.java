package de.metas.connecttransport.send;

import com.fasterxml.jackson.core.JsonProcessingException;
import de.metas.JsonObjectMapperHolder;
import de.metas.bpartner.BPartnerLocationId;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CTStopKeyTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private static final BPartnerLocationId LOCATION_ID = BPartnerLocationId.ofRepoId(1000001, 1012345);

	@Test
	void of_buildsTheKey()
	{
		assertThat(CTStopKey.of(RUN_DATE, CTTourType.NIGHT, LOCATION_ID, CTDirection.DELIVERY, "0-55500").getAsString())
				.isEqualTo("20261123-N-1012345-D-0-55500");
	}

	@Test
	void of_refusesAKeyOverTheMaximumLength()
	{
		assertThatThrownBy(() -> CTStopKey.of(RUN_DATE, CTTourType.NIGHT, LOCATION_ID, CTDirection.DELIVERY, "123456789012345678901234567890"))
				.hasMessageContaining("longer than " + CTStopKey.MAX_LENGTH);
	}

	@Test
	void ofString_roundTrips()
	{
		final CTStopKey key = CTStopKey.of(RUN_DATE, CTTourType.NIGHT, LOCATION_ID, CTDirection.PICKUP, "0-55500");

		assertThat(CTStopKey.ofString(key.getAsString())).isEqualTo(key);
	}

	@Test
	void json_roundTrips() throws JsonProcessingException
	{
		final CTStopKey key = CTStopKey.of(RUN_DATE, CTTourType.NIGHT, LOCATION_ID, CTDirection.DELIVERY, "0-55500");

		final String json = JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(key);

		assertThat(json).isEqualTo("\"" + key.getAsString() + "\"");
		assertThat(JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(json, CTStopKey.class)).isEqualTo(key);
	}
}
