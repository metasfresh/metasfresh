package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.tourplanning.api.ITourInstanceBL;
import de.metas.tourplanning.model.I_M_DeliveryDay;
import de.metas.tourplanning.model.I_M_DeliveryDay_Alloc;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.validator.M_Tour_Instance;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.refresh;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Characterisation test: a Connect-Transport {@code M_Tour_Instance} is never picked up by the core
 * delivery-day assignment, and processing it never touches a delivery day. Nothing here is changed by the
 * Connect-Transport module; this pins the core behaviour the design relies on.
 */
public class CTTourInstanceIsolationTest
{
	/** the delivery date of the night run of Monday 2026-11-23 */
	private static final Timestamp DELIVERY_DATE = TimeUtil.asTimestamp(LocalDate.of(2026, 11, 24));

	private I_M_Tour ctTour;
	private I_M_Tour otherTour;
	private I_M_Tour_Instance ctTourInstance;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();

		ctTour = newTour("CT night tour");
		ctTour.setTourType("N");
		saveRecord(ctTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, ctTour);
		otherTour = newTour("Other tour");

		// shaped like CTTourInstanceRepository#getOrCreateByRun: keyed by the run's delivery date, no shipper transportation
		ctTourInstance = newInstance(I_M_Tour_Instance.class);
		ctTourInstance.setM_Tour_ID(ctTour.getM_Tour_ID());
		ctTourInstance.setDeliveryDate(DELIVERY_DATE);
		saveRecord(ctTourInstance);
	}

	@Test
	public void deliveryDayOfAnotherTourOnTheSameDate_isNotAssignedToTheCTTourInstance()
	{
		final I_M_DeliveryDay deliveryDay = newDeliveryDayWithAllocation(otherTour);

		Services.get(ITourInstanceBL.class).updateTourInstanceAssigment(deliveryDay);
		saveRecord(deliveryDay);

		assertThat(deliveryDay.getM_Tour_Instance_ID())
				.as("the delivery day gets its own tour instance, never the CT one")
				.isNotEqualTo(ctTourInstance.getM_Tour_Instance_ID());
		assertThat(deliveryDay.getM_Tour_Instance().getM_Tour_ID()).isEqualTo(otherTour.getM_Tour_ID());
	}

	@Test
	public void processingTheCTTourInstance_changesNoDeliveryDay()
	{
		final I_M_DeliveryDay deliveryDay = newDeliveryDayWithAllocation(otherTour);
		Services.get(ITourInstanceBL.class).updateTourInstanceAssigment(deliveryDay);
		saveRecord(deliveryDay);

		ctTourInstance.setProcessed(true);
		saveRecord(ctTourInstance);
		new M_Tour_Instance().updateDeliveryDays(ctTourInstance);

		refresh(deliveryDay);
		assertThat(deliveryDay.isProcessed()).isFalse();
		assertThat(deliveryDay.getM_Tour_Instance_ID()).isNotEqualTo(ctTourInstance.getM_Tour_Instance_ID());
	}

	private static I_M_Tour newTour(final String name)
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName(name);
		saveRecord(tour);
		return tour;
	}

	private I_M_DeliveryDay newDeliveryDayWithAllocation(final I_M_Tour tour)
	{
		final I_M_DeliveryDay deliveryDay = newInstance(I_M_DeliveryDay.class);
		deliveryDay.setM_Tour_ID(tour.getM_Tour_ID());
		deliveryDay.setDeliveryDate(DELIVERY_DATE);
		deliveryDay.setProcessed(false);
		saveRecord(deliveryDay);

		// without an allocation the core logic would not assign any tour instance at all (vacuous test)
		final I_M_DeliveryDay_Alloc alloc = newInstance(I_M_DeliveryDay_Alloc.class);
		alloc.setM_DeliveryDay_ID(deliveryDay.getM_DeliveryDay_ID());
		saveRecord(alloc);
		return deliveryDay;
	}
}
