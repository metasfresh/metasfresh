package de.metas.connecttransport.send;

import de.metas.util.lang.ReferenceListAwareEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

public class CTSendStatusTest
{
	@Test
	public void codesRoundTrip()
	{
		assertThat(Arrays.stream(CTSendStatus.values()).map(ReferenceListAwareEnum::getCode)).containsExactly("P", "S", "E", "U", "R");
		for (final CTSendStatus status : CTSendStatus.values())
		{
			assertThat(CTSendStatus.ofCode(status.getCode())).isEqualTo(status);
		}
	}

	@Test
	public void isPending()
	{
		assertThat(CTSendStatus.PENDING.isPending()).isTrue();
		assertThat(CTSendStatus.SENT.isPending()).isFalse();
		assertThat(CTSendStatus.RESULT_UNKNOWN.isPending()).isFalse();
	}

	@Test
	public void isResultUnknown()
	{
		assertThat(CTSendStatus.RESULT_UNKNOWN.isResultUnknown()).isTrue();
		assertThat(CTSendStatus.REJECTED.isResultUnknown()).isFalse();
	}
}
