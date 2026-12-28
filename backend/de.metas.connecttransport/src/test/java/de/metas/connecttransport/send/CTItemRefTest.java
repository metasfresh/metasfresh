package de.metas.connecttransport.send;

import de.metas.connecttransport.pickup.ReturnPickupId;
import de.metas.inout.ShipmentScheduleId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CTItemRefTest
{
	@Test
	void exactlyOneSet()
	{
		final CTItemRef schedule = CTItemRef.ofSchedule(ShipmentScheduleId.ofRepoId(10));
		assertThat(schedule.isPickup()).isFalse();
		assertThat(schedule.getShipmentScheduleIdNotNull()).isEqualTo(ShipmentScheduleId.ofRepoId(10));
		assertThat(schedule.getShipmentScheduleIdOrNull()).isEqualTo(ShipmentScheduleId.ofRepoId(10));
		assertThat(schedule.getReturnPickupIdOrNull()).isNull();
		assertThatThrownBy(schedule::getReturnPickupIdNotNull).isInstanceOf(RuntimeException.class);

		final CTItemRef pickup = CTItemRef.ofPickup(ReturnPickupId.ofRepoId(20));
		assertThat(pickup.isPickup()).isTrue();
		assertThat(pickup.getReturnPickupIdNotNull()).isEqualTo(ReturnPickupId.ofRepoId(20));
		assertThat(pickup.getShipmentScheduleIdOrNull()).isNull();
		assertThatThrownBy(pickup::getShipmentScheduleIdNotNull).isInstanceOf(RuntimeException.class);

		assertThat(schedule).isEqualTo(CTItemRef.ofSchedule(ShipmentScheduleId.ofRepoId(10)));
		assertThat(CTItemRef.ofSchedule(ShipmentScheduleId.ofRepoId(20))).isNotEqualTo(CTItemRef.ofPickup(ReturnPickupId.ofRepoId(20)));
	}
}
