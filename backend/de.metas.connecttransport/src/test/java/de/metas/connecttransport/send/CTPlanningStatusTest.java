package de.metas.connecttransport.send;

import de.metas.util.lang.ReferenceListAwareEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CTPlanningStatusTest
{
	@Test
	public void codesRoundTrip()
	{
		assertThat(Arrays.stream(CTPlanningStatus.values()).map(ReferenceListAwareEnum::getCode)).containsExactly("O", "P", "D", "F");
		for (final CTPlanningStatus status : CTPlanningStatus.values())
		{
			assertThat(CTPlanningStatus.ofCode(status.getCode())).isEqualTo(status);
			assertThat(CTPlanningStatus.ofNullableCode(status.getCode())).isEqualTo(status);
		}
		assertThat(CTPlanningStatus.ofNullableCode(null)).isNull();
	}

	@Test
	public void thereIsNoCancelledStatus()
	{
		assertThatThrownBy(() -> CTPlanningStatus.ofCode("C")).hasMessageContaining("C");
	}

	@Test
	public void isDelivered()
	{
		assertThat(CTPlanningStatus.DELIVERED.isDelivered()).isTrue();
		assertThat(CTPlanningStatus.PLANNED.isDelivered()).isFalse();

		assertThat(CTPlanningStatus.isDeliveredCode("D")).isTrue();
		assertThat(CTPlanningStatus.isDeliveredCode("P")).isFalse();
		assertThat(CTPlanningStatus.isDeliveredCode(null)).isFalse();
	}
}
