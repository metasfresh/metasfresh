package de.metas.connecttransport.result;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The result code table of spec 1.9 ("Result Codes"). */
public class CTResultCodeTest
{
	@Test
	public void ofCodeOrNull()
	{
		assertThat(CTResultCode.ofCodeOrNull(29999)).isSameAs(CTResultCode.DELIVERY_FINISHED_DROP_OFF_PERMIT);
		assertThat(CTResultCode.ofCodeOrNull(1098)).isSameAs(CTResultCode.TOUR_CANCELLED);
		assertThat(CTResultCode.ofCodeOrNull(-1)).isNull();
		assertThat(CTResultCode.ofCodeOrNull(405)).as("405 is a package result, not a stop result code").isNull();
	}

	private static List<Integer> codes(final CTResultCode.Kind kind, final CTResultCode.Outcome outcome)
	{
		return Arrays.stream(CTResultCode.values())
				.filter(code -> code.getKind() == kind && code.getOutcome() == outcome)
				.map(CTResultCode::getCode)
				.collect(Collectors.toList());
	}

	/** the result code table of spec 1.9 */
	@Nested
	class TableOfSpec19
	{
		@Test
		public void greenStops()
		{
			assertThat(codes(CTResultCode.Kind.PICKUP, CTResultCode.Outcome.FINISHED)).containsExactlyInAnyOrder(100, 110, 120);
			assertThat(codes(CTResultCode.Kind.DELIVERY, CTResultCode.Outcome.FINISHED)).containsExactlyInAnyOrder(202, 210, 220, 29998, 29999);
		}

		@Test
		public void redStops()
		{
			assertThat(codes(CTResultCode.Kind.PICKUP, CTResultCode.Outcome.CANCELLED)).containsExactlyInAnyOrder(1110, 1120, 1198);
			assertThat(codes(CTResultCode.Kind.DELIVERY, CTResultCode.Outcome.CANCELLED)).containsExactlyInAnyOrder(1210, 1220, 11980);
		}

		@Test
		public void tours()
		{
			assertThat(codes(CTResultCode.Kind.TOUR, CTResultCode.Outcome.FINISHED)).containsExactly(3099);
			assertThat(codes(CTResultCode.Kind.TOUR, CTResultCode.Outcome.CANCELLED)).containsExactly(1098);
			assertThat(codes(CTResultCode.Kind.TOUR, CTResultCode.Outcome.PLANNED)).containsExactly(3050);
			assertThat(CTResultCode.values()).hasSize(17);
		}
	}
}
