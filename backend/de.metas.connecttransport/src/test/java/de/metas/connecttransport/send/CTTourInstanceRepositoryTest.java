package de.metas.connecttransport.send;

import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.TourId;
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
	public void getOrCreateByRun_withoutConfiguredRunTour_isRefused()
	{
		newTour(); // an ordinary tour of the type is not a run tour

		assertThatThrownBy(() -> repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTTourInstanceRepository.MSG_NoTourForTourType.toAD_Message());
	}

	@Test
	public void getOrCreateByRun_inactiveRunTour_isRefused()
	{
		final I_M_Tour runTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		runTour.setIsActive(false);
		saveRecord(runTour);

		assertThatThrownBy(() -> repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTTourInstanceRepository.MSG_NoTourForTourType.toAD_Message());
	}

	@Test
	public void getOrCreateByRun_createsTheInstanceOnce()
	{
		final I_M_Tour tour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);

		final I_M_Tour_Instance created = repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT);

		assertThat(created.getM_Tour_ID()).isEqualTo(tour.getM_Tour_ID());
		assertThat(TimeUtil.asLocalDate(created.getDeliveryDate())).isEqualTo(RUN_DATE);
		assertThat(repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT).getM_Tour_Instance_ID()).isEqualTo(created.getM_Tour_Instance_ID());
	}

	/**
	 * An ordinary tour of the same tour type (lower {@code M_Tour_ID}, with an instance of the run date) is not the run tour: the run uses
	 * the tour named in the run-tour system configuration.
	 */
	@Test
	public void runTourFromSysconfig_ignoresOrdinaryToursOfTheSameType()
	{
		final I_M_Tour ordinaryTour = newTour();
		final I_M_Tour runTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		newTourInstance(ordinaryTour);

		final I_M_Tour_Instance result = repository.getOrCreateByRun(RUN_DATE, CTTourType.NIGHT);

		assertThat(result.getM_Tour_ID()).isEqualTo(runTour.getM_Tour_ID());
	}

	/** The instance of an ordinary tour of the same type and date is no part of the run: not listed, not "without final send". */
	@Test
	public void ordinaryTourInstanceOfTheSameTypeAndDate_isNotPartOfTheRun()
	{
		final I_M_Tour ordinaryTour = newTour();
		final I_M_Tour runTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		newTourInstance(ordinaryTour);
		final I_M_Tour_Instance runInstance = newTourInstance(runTour);
		runInstance.setCT_FinalSentAt(TimeUtil.asTimestamp(RUN_DATE));
		saveRecord(runInstance);

		assertThat(repository.getByRun(RUN_DATE, CTTourType.NIGHT)).extracting(I_M_Tour_Instance::getM_Tour_Instance_ID)
				.containsExactly(runInstance.getM_Tour_Instance_ID());
		assertThat(repository.isFinallySent(RUN_DATE, CTTourType.NIGHT)).isTrue();
		assertThat(repository.hasInstanceWithoutFinalSend(RUN_DATE, CTTourType.NIGHT)).isFalse();
	}

	@Test
	public void withoutConfiguredRunTour_theRunHasNoInstances()
	{
		newTourInstance(newTour());

		assertThat(repository.getByRun(RUN_DATE, CTTourType.NIGHT)).isEmpty();
		assertThat(repository.hasInstanceWithoutFinalSend(RUN_DATE, CTTourType.NIGHT)).isFalse();
	}

	@Test
	public void getRunTourType_onlyForTheConfiguredRunTours()
	{
		final I_M_Tour ordinaryTour = newTour();
		final I_M_Tour nightRunTour = newTour();
		final I_M_Tour dayRunTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, nightRunTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, dayRunTour);

		assertThat(repository.getRunTourType(TourId.ofRepoId(ordinaryTour.getM_Tour_ID()))).isEmpty();
		assertThat(repository.getRunTourType(TourId.ofRepoId(nightRunTour.getM_Tour_ID()))).contains(CTTourType.NIGHT);
		assertThat(repository.getRunTourType(TourId.ofRepoId(dayRunTour.getM_Tour_ID()))).contains(CTTourType.DAY);
	}

	private static I_M_Tour newTour()
	{
		final I_M_Tour tour = newInstance(I_M_Tour.class);
		tour.setName("Night tour");
		tour.setTourType(CTTourType.NIGHT.getCode()); // every tour has the type: only the run-tour configuration makes a tour the run tour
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
