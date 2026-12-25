package de.metas.connecttransport.send;

import com.fasterxml.jackson.core.JsonProcessingException;
import de.metas.JsonObjectMapperHolder;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.connecttransport.send.json.JsonCTStop;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CTStopKeyTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);
	private static final BPartnerLocationId LOCATION_ID = BPartnerLocationId.ofRepoId(1000001, 1012345);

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

	/** The wire format the export script reads: {@code stopKey} is a plain string. */
	@Test
	void jsonStop_stopKeyIsAPlainString() throws JsonProcessingException
	{
		final String json = "{\"stopKey\":\"20261123-N-1012345-D-0-55500\",\"runDate\":\"2026-11-23\",\"deliveryDate\":\"2026-11-24\",\"tourType\":\"N\","
				+ "\"direction\":\"D\",\"weightKg\":1,\"space\":1,\"customerNo\":\"C1\",\"customerName\":\"Customer\"}";

		final JsonCTStop stop = JsonObjectMapperHolder.sharedJsonObjectMapper().readValue(json, JsonCTStop.class);

		assertThat(JsonObjectMapperHolder.sharedJsonObjectMapper().writeValueAsString(stop))
				.contains("\"stopKey\":\"20261123-N-1012345-D-0-55500\"");
	}

	/** parse */
	@Nested
	class Parse
	{
		@Test
		void ownKey()
		{
			final CTStopKey.Parts parts = CTStopKey.parse("20261201-N-1000101-D-0-12345").orElseThrow(AssertionError::new);

			assertThat(parts.getRunDate()).isEqualTo(LocalDate.of(2026, 12, 1));
			assertThat(parts.getTourType()).isEqualTo(CTTourType.NIGHT);
			assertThat(parts.getBpartnerLocationRepoId()).isEqualTo(1000101);
			assertThat(parts.getDirection()).isEqualTo(CTDirection.DELIVERY);
		}

		@Test
		void isCaseInsensitive()
		{
			final CTStopKey.Parts parts = CTStopKey.parse("20261201-t-7-p-abc").orElseThrow(AssertionError::new);

			assertThat(parts.getTourType()).isEqualTo(CTTourType.DAY);
			assertThat(parts.getDirection()).isEqualTo(CTDirection.PICKUP);
		}

		@Test
		void foreignOrBrokenKey_isEmpty()
		{
			assertThat(CTStopKey.parse("351-70001-7700001")).isEmpty();
			assertThat(CTStopKey.parse("9100001-10000001")).isEmpty();
			assertThat(CTStopKey.parse("20269999-N-1-D-0")).as("not a date").isEmpty();
			assertThat(CTStopKey.parse(null)).isEmpty();
		}
	}

	/** of */
	@Nested
	class Of
	{
		@Test
		void buildsTheKey()
		{
			assertThat(CTStopKey.of(RUN_DATE, CTTourType.NIGHT, LOCATION_ID, CTDirection.DELIVERY, "0-55500").getAsString())
					.isEqualTo("20261123-N-1012345-D-0-55500");
		}

		@Test
		void refusesAKeyOverTheMaximumLength()
		{
			assertThatThrownBy(() -> CTStopKey.of(RUN_DATE, CTTourType.NIGHT, LOCATION_ID, CTDirection.DELIVERY, "123456789012345678901234567890"))
					.hasMessageContaining("longer than " + CTStopKey.MAX_LENGTH);
		}
	}
}
