package de.metas.connecttransport.send;

import de.metas.inout.ShipmentScheduleId;
import de.metas.inoutcandidate.model.I_M_ShipmentSchedule;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Shipper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

public class CTShipperShippingTypeFilterTest
{
	private CTShipperShippingTypeFilter filter;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		filter = new CTShipperShippingTypeFilter(CTMasterDataLoader.newInstanceForUnitTesting());
	}

	@Test
	public void retainCTShippingType_ofLoadedSchedules_keepsOnlyTheOnesOfACTShipper()
	{
		final I_M_Shipper ctShipper = shipper(true);
		final I_M_Shipper otherShipper = shipper(false);
		final I_M_ShipmentSchedule ofCT = schedule(ctShipper);
		final I_M_ShipmentSchedule ofCT2 = schedule(ctShipper);
		final I_M_ShipmentSchedule ofOther = schedule(otherShipper);
		final I_M_ShipmentSchedule withoutShipper = schedule(null);

		assertThat(filter.retainCTShippingType(Arrays.asList(ofCT, ofOther, withoutShipper, ofCT2)))
				.containsExactlyInAnyOrder(id(ofCT), id(ofCT2));
	}

	@Test
	public void isCTShippingType_byId_sameDecisionAsTheBulkForm()
	{
		final I_M_ShipmentSchedule ofCT = schedule(shipper(true));
		final I_M_ShipmentSchedule ofOther = schedule(shipper(false));
		final I_M_ShipmentSchedule withoutShipper = schedule(null);

		assertThat(filter.isCTShippingType(id(ofCT))).isTrue();
		assertThat(filter.isCTShippingType(id(ofOther))).isFalse();
		assertThat(filter.isCTShippingType(id(withoutShipper))).isFalse();
	}

	private static ShipmentScheduleId id(final I_M_ShipmentSchedule schedule)
	{
		return ShipmentScheduleId.ofRepoId(schedule.getM_ShipmentSchedule_ID());
	}

	private static I_M_Shipper shipper(final boolean ctEnabled)
	{
		final I_M_Shipper shipper = newInstance(I_M_Shipper.class);
		shipper.setName("Shipper");
		shipper.setShipperGateway(ctEnabled ? CTShipperGateway.ID.toJson() : null);
		saveRecord(shipper);
		return shipper;
	}

	private static I_M_ShipmentSchedule schedule(final I_M_Shipper shipper)
	{
		final I_M_ShipmentSchedule schedule = newInstance(I_M_ShipmentSchedule.class);
		if (shipper != null)
		{
			schedule.setM_Shipper_ID(shipper.getM_Shipper_ID());
		}
		saveRecord(schedule);
		return schedule;
	}
}
