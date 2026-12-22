package de.metas.connecttransport.send;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

public class CTStopKeyTest
{
	@Test
	public void parse_ownKey()
	{
		final CTStopKey.Parts parts = CTStopKey.parse("20261201-N-1000101-D-0-12345").orElseThrow(AssertionError::new);

		assertThat(parts.getRunDate()).isEqualTo(LocalDate.of(2026, 12, 1));
		assertThat(parts.getTourType()).isEqualTo(CTTourType.NIGHT);
		assertThat(parts.getBpartnerLocationRepoId()).isEqualTo(1000101);
		assertThat(parts.getDirection()).isEqualTo(CTDirection.DELIVERY);
	}

	@Test
	public void parse_isCaseInsensitive()
	{
		final CTStopKey.Parts parts = CTStopKey.parse("20261201-t-7-p-abc").orElseThrow(AssertionError::new);

		assertThat(parts.getTourType()).isEqualTo(CTTourType.DAY);
		assertThat(parts.getDirection()).isEqualTo(CTDirection.PICKUP);
	}

	@Test
	public void parse_foreignOrBrokenKey_isEmpty()
	{
		assertThat(CTStopKey.parse("351-70001-7700001")).isEmpty();
		assertThat(CTStopKey.parse("9100001-10000001")).isEmpty();
		assertThat(CTStopKey.parse("20269999-N-1-D-0")).as("not a date").isEmpty();
		assertThat(CTStopKey.parse(null)).isEmpty();
	}
}
