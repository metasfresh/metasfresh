package de.metas.tourplanning.api.impl;

import de.metas.organization.OrgId;
import de.metas.tourplanning.api.ITourDAO;
import de.metas.tourplanning.api.ITourInstanceDAO;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

public class TourDAOCreateTest
{
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void createTour_savesTheTourWithNameAndOrg()
	{
		final TourId tourId = Services.get(ITourDAO.class).createTour("Tour 1", OrgId.ofRepoId(1000000));

		final I_M_Tour tour = InterfaceWrapperHelper.load(tourId, I_M_Tour.class);
		assertThat(tour.getName()).isEqualTo("Tour 1");
		assertThat(tour.getAD_Org_ID()).isEqualTo(1000000);
		assertThat(tour.isActive()).isTrue();
	}

	@Test
	public void createTourInstance_savesTheInstanceOfTheTourOnTheDeliveryDate()
	{
		final TourId tourId = Services.get(ITourDAO.class).createTour("Tour 2", OrgId.ofRepoId(1000000));

		final TourInstanceId tourInstanceId = Services.get(ITourInstanceDAO.class).createTourInstance(tourId, LocalDate.parse("2026-12-28"), OrgId.ofRepoId(1000000));

		final I_M_Tour_Instance tourInstance = InterfaceWrapperHelper.load(tourInstanceId, I_M_Tour_Instance.class);
		assertThat(tourInstance.getM_Tour_ID()).isEqualTo(tourId.getRepoId());
		assertThat(TimeUtil.asLocalDate(tourInstance.getDeliveryDate())).isEqualTo(LocalDate.parse("2026-12-28"));
		assertThat(tourInstance.getAD_Org_ID()).isEqualTo(1000000);
	}
}
