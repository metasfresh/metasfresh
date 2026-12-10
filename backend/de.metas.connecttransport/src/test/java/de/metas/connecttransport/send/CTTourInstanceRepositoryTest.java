package de.metas.connecttransport.send;

import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CTTourInstanceRepositoryTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23);

	private CTTourInstanceRepository repository;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		repository = new CTTourInstanceRepository();
	}

	@Test
	public void getOrCreateByRun_withoutATourOfTheTourType_isRefused()
	{
		assertThatThrownBy(() -> repository.getOrCreateByRun(RUN_DATE, CTTourType.DAY))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTTourInstanceRepository.MSG_NoTourForTourType.toAD_Message());
	}

	@Test
	public void getOrCreateByRun_createsTheInstanceOnce()
	{
		final I_M_Tour tour = newTour();

		final I_M_Tour_Instance created = repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT);

		assertThat(created.getM_Tour_ID()).isEqualTo(tour.getM_Tour_ID());
		assertThat(TimeUtil.asLocalDate(created.getDeliveryDate())).isEqualTo(RUN_DATE);
		assertThat(repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT).getM_Tour_Instance_ID()).isEqualTo(created.getM_Tour_Instance_ID());
	}

	/**
	 * Two active tours with the same tour type (a misconfiguration): the run uses the first tour (lowest {@code M_Tour_ID}) and its instance,
	 * even if the other tour's instance of the run date is older.
	 */
	@Test
	public void twoToursOfTheTourType_theFirstTourAndItsInstanceAreUsed()
	{
		final I_M_Tour firstTour = newTour();
		final I_M_Tour secondTour = newTour();
		newTourInstance(secondTour);
		final I_M_Tour_Instance instanceOfFirstTour = newTourInstance(firstTour);

		assertThat(repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT).getM_Tour_Instance_ID()).isEqualTo(instanceOfFirstTour.getM_Tour_Instance_ID());
	}

	@Test
	public void twoToursOfTheTourType_onlyTheSecondHasAnInstance_oneIsCreatedForTheFirstTour()
	{
		final I_M_Tour firstTour = newTour();
		final I_M_Tour secondTour = newTour();
		final I_M_Tour_Instance instanceOfSecondTour = newTourInstance(secondTour);

		final I_M_Tour_Instance result = repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT);

		assertThat(result.getM_Tour_ID()).isEqualTo(firstTour.getM_Tour_ID());
		assertThat(result.getM_Tour_Instance_ID()).isNotEqualTo(instanceOfSecondTour.getM_Tour_Instance_ID());
	}

	private static I_M_Tour newTour()
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName("Night tour");
		tour.setCT_TourType(CTTourType.NIGHT.getCode());
		saveRecord(tour);
		return tour;
	}

	private static I_M_Tour_Instance newTourInstance(final I_M_Tour tour)
	{
		final I_M_Tour_Instance tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(tour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(RUN_DATE));
		saveRecord(tourInstance);
		return tourInstance;
	}
}
