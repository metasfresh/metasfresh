package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_M_ReturnPickup;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.assertj.core.api.Assertions.assertThat;

class CTRunTest
{
	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	void ofReturnPickupOrNull_keyedAndUnkeyed()
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		assertThat(CTRun.ofReturnPickupOrNull(pickup)).isNull();

		pickup.setCT_RunDate(TimeUtil.asTimestamp(LocalDate.of(2026, 12, 28)));
		pickup.setCT_TourType(CTTourType.NIGHT.getCode());
		assertThat(CTRun.ofReturnPickupOrNull(pickup)).as("no delivery date yet").isNull();

		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(LocalDate.of(2026, 12, 29)));
		assertThat(CTRun.ofReturnPickupOrNull(pickup))
				.isEqualTo(CTRun.of(LocalDate.of(2026, 12, 28), CTTourType.NIGHT, LocalDate.of(2026, 12, 29)));
	}
}
