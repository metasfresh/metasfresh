package de.metas.connecttransport.pickup;

import de.metas.connecttransport.model.X_M_ReturnPickup;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ReturnPickupStatusTest
{
	@Test
	void ofCode_allListValues()
	{
		assertThat(Arrays.stream(ReturnPickupStatus.values()).map(ReturnPickupStatus::getCode))
				.containsExactly(
						X_M_ReturnPickup.RETURNPICKUPSTATUS_Open,
						X_M_ReturnPickup.RETURNPICKUPSTATUS_Sent,
						X_M_ReturnPickup.RETURNPICKUPSTATUS_PickedUp,
						X_M_ReturnPickup.RETURNPICKUPSTATUS_Received,
						X_M_ReturnPickup.RETURNPICKUPSTATUS_Cancelled);
		for (final ReturnPickupStatus status : ReturnPickupStatus.values())
		{
			assertThat(ReturnPickupStatus.ofCode(status.getCode())).isEqualTo(status);
		}

		assertThat(ReturnPickupStatus.ofCode("O")).isEqualTo(ReturnPickupStatus.OPEN);
		assertThat(ReturnPickupStatus.ofCode("S")).isEqualTo(ReturnPickupStatus.SENT);
		assertThat(ReturnPickupStatus.ofCode("P")).isEqualTo(ReturnPickupStatus.PICKED_UP);
		assertThat(ReturnPickupStatus.ofCode("R")).isEqualTo(ReturnPickupStatus.RECEIVED);
		assertThat(ReturnPickupStatus.ofCode("X")).isEqualTo(ReturnPickupStatus.CANCELLED);

		// received and cancelled are final (decision 1)
		assertThat(Arrays.stream(ReturnPickupStatus.values()).filter(ReturnPickupStatus::isFinal))
				.containsExactly(ReturnPickupStatus.RECEIVED, ReturnPickupStatus.CANCELLED);
	}
}
