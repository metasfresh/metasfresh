package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.CTRunTourTestHelper;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.TourId;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.time.LocalDate;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class CTTourInstanceRepositoryTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 11, 23); // a Monday
	/** the night run of {@link #RUN_DATE}: delivers the next day */
	private static final CTRun RUN = CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1));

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

		assertThatThrownBy(() -> repository.getOrCreateByRun(RUN))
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

		assertThatThrownBy(() -> repository.getOrCreateByRun(RUN))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining(CTTourInstanceRepository.MSG_NoTourForTourType.toAD_Message());
	}

	@Test
	public void getOrCreateByRun_createsTheInstanceOnce()
	{
		final I_M_Tour tour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, tour);

		final I_M_Tour_Instance created = repository.getOrCreateByRun(RUN);

		assertThat(created.getM_Tour_ID()).isEqualTo(tour.getM_Tour_ID());
		assertThat(TimeUtil.asLocalDate(created.getDeliveryDate())).isEqualTo(RUN.getDeliveryDate());
		assertThat(repository.getOrCreateByRun(RUN).getM_Tour_Instance_ID()).isEqualTo(created.getM_Tour_Instance_ID());
	}

	/** The run's tour instance carries the day the run delivers, not the run date: a night run of Monday stores Tuesday. */
	@Test
	public void getOrCreateByRun_storesTheDeliveryDate()
	{
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, newTour());

		final I_M_Tour_Instance created = repository.getOrCreateByRun(RUN);

		assertThat(TimeUtil.asLocalDate(created.getDeliveryDate())).isEqualTo(LocalDate.of(2026, 11, 24));
	}

	/**
	 * The day run of Friday 2026-11-27 delivers on Monday 2026-11-30: its instance is stored on Monday and found by the run. An instance of
	 * the run tour on the run date (Friday) is not the run's.
	 */
	@Test
	public void dayRunOfFriday_isFoundOnMonday()
	{
		final I_M_Tour dayRunTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, dayRunTour);
		final LocalDate friday = LocalDate.of(2026, 11, 27);
		final LocalDate monday = LocalDate.of(2026, 11, 30);
		final CTRun fridayDayRun = CTRun.of(friday, CTTourType.DAY, monday);
		final I_M_Tour_Instance onTheRunDate = newTourInstance(dayRunTour, friday);

		final I_M_Tour_Instance created = repository.getOrCreateByRun(fridayDayRun);

		assertThat(created.getM_Tour_Instance_ID()).isNotEqualTo(onTheRunDate.getM_Tour_Instance_ID());
		assertThat(TimeUtil.asLocalDate(created.getDeliveryDate())).isEqualTo(monday);
		assertThat(repository.getByRun(fridayDayRun)).extracting(I_M_Tour_Instance::getM_Tour_Instance_ID)
				.containsExactly(created.getM_Tour_Instance_ID());
		assertThat(repository.hasInstanceWithoutFinalSend(fridayDayRun)).isTrue();
	}

	/**
	 * Wednesday's day run was sent while Thursday was a non-business day, so it delivers on Friday; then Thursday became a working day again,
	 * and its day run delivers on Friday too. Friday's instance stays Wednesday's: it is not Thursday's, and Thursday's run cannot get one.
	 */
	@Test
	public void takenDeliveryDate_isNotThisRunsInstance()
	{
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, newTour());
		final LocalDate friday = LocalDate.of(2026, 11, 27);
		final CTRun wednesdayRun = CTRun.of(LocalDate.of(2026, 11, 25), CTTourType.DAY, friday);
		final CTRun thursdayRun = CTRun.of(LocalDate.of(2026, 11, 26), CTTourType.DAY, friday);
		final I_M_Tour_Instance wednesdayInstance = repository.getOrCreateByRun(wednesdayRun);
		newSend(wednesdayInstance, wednesdayRun);
		wednesdayInstance.setCT_FinalSentAt(TimeUtil.asTimestamp(wednesdayRun.getRunDate()));
		saveRecord(wednesdayInstance);
		assertThat(repository.isFinallySent(wednesdayRun)).isTrue();

		assertThat(repository.isFinallySent(thursdayRun)).isFalse();
		assertThat(repository.hasInstanceWithoutFinalSend(thursdayRun)).isFalse();
		assertThat(repository.getByRun(thursdayRun)).isEmpty();
		assertThatThrownBy(() -> repository.getOrCreateByRun(thursdayRun)).isInstanceOf(CTRunDeliveryDateTakenException.class);
	}

	/** The instances of several runs at once: each run's own ones, not those at another run's date or on another run's tour. */
	@Test
	public void getByRuns_areTheInstancesAtEachRunsKey()
	{
		final I_M_Tour nightRunTour = newTour();
		final I_M_Tour dayRunTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, nightRunTour);
		CTRunTourTestHelper.configureRunTour(CTTourType.DAY, dayRunTour);
		final LocalDate nextDate = RUN.getDeliveryDate().plusDays(1);
		final CTRun dayRun = CTRun.of(RUN.getDeliveryDate(), CTTourType.DAY, nextDate);
		final I_M_Tour_Instance nightInstance = newTourInstance(nightRunTour, RUN.getDeliveryDate());
		newSend(nightInstance, RUN);
		final I_M_Tour_Instance dayInstance = newTourInstance(dayRunTour, nextDate);
		newTourInstance(nightRunTour, nextDate); // the night tour on the day run's date
		newTourInstance(dayRunTour, RUN.getDeliveryDate()); // the day tour on the night run's date

		assertThat(repository.getByRuns(ImmutableList.of(RUN, dayRun))).extracting(I_M_Tour_Instance::getM_Tour_Instance_ID)
				.containsExactly(nightInstance.getM_Tour_Instance_ID(), dayInstance.getM_Tour_Instance_ID());
		assertThat(repository.getByRuns(ImmutableList.of())).isEmpty();
	}

	/**
	 * Two concurrent sends of a run are serialised by the row lock of the run tour, taken before both lookups. The in-memory DAO ignores
	 * {@code FOR UPDATE}: this pins the call order (lock before lookup); PostgreSQL provides the blocking.
	 */
	@Test
	public void getOrCreateByRun_locksTheRunTourBeforeLookup()
	{
		final I_M_Tour runTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		final CTTourInstanceRepository spy = Mockito.spy(repository);

		spy.getOrCreateByRun(RUN);

		final InOrder inOrder = Mockito.inOrder(spy);
		inOrder.verify(spy).lockRunTourForNoKeyUpdate(TourId.ofRepoId(runTour.getM_Tour_ID()));
		inOrder.verify(spy).findInstancesAtKeys(ImmutableList.of(RUN));
	}

	/** The run of a tour instance is the one of its earliest send; an instance without a send has none. */
	@Test
	public void getRunOfTourInstance_isTheRunOfTheEarliestSend()
	{
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, newTour());
		final I_M_Tour_Instance tourInstance = repository.getOrCreateByRun(RUN);
		final TourInstanceId tourInstanceId = TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID());
		assertThat(repository.getRunOfTourInstance(tourInstanceId)).isEmpty();

		newSend(tourInstance, RUN);
		newSend(tourInstance, CTRun.of(RUN_DATE.minusDays(7), CTTourType.NIGHT, RUN.getDeliveryDate())); // a later send, of another run

		assertThat(repository.getRunOfTourInstance(tourInstanceId)).contains(RUN);
	}

	/**
	 * An ordinary tour of the same tour type (lower {@code M_Tour_ID}, with an instance of the delivery date) is not the run tour: the run uses
	 * the tour named in the run-tour system configuration.
	 */
	@Test
	public void runTourFromSysconfig_ignoresOrdinaryToursOfTheSameType()
	{
		final I_M_Tour ordinaryTour = newTour();
		final I_M_Tour runTour = newTour();
		CTRunTourTestHelper.configureRunTour(CTTourType.NIGHT, runTour);
		newTourInstance(ordinaryTour);

		final I_M_Tour_Instance result = repository.getOrCreateByRun(RUN);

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

		assertThat(repository.getByRun(RUN)).extracting(I_M_Tour_Instance::getM_Tour_Instance_ID)
				.containsExactly(runInstance.getM_Tour_Instance_ID());
		assertThat(repository.isFinallySent(RUN)).isTrue();
		assertThat(repository.hasInstanceWithoutFinalSend(RUN)).isFalse();
	}

	@Test
	public void withoutConfiguredRunTour_theRunHasNoInstances()
	{
		newTourInstance(newTour());

		assertThat(repository.getByRun(RUN)).isEmpty();
		assertThat(repository.hasInstanceWithoutFinalSend(RUN)).isFalse();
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
		return newTourInstance(tour, RUN.getDeliveryDate());
	}

	private static I_M_Tour_Instance newTourInstance(final I_M_Tour tour, final LocalDate deliveryDate)
	{
		final I_M_Tour_Instance tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_ID(tour.getM_Tour_ID());
		tourInstance.setDeliveryDate(TimeUtil.asTimestamp(deliveryDate));
		saveRecord(tourInstance);
		return tourInstance;
	}

	private static void newSend(final I_M_Tour_Instance tourInstance, final CTRun run)
	{
		final I_CT_Send send = newInstance(I_CT_Send.class);
		send.setM_Tour_Instance_ID(tourInstance.getM_Tour_Instance_ID());
		send.setCT_RunDate(TimeUtil.asTimestamp(run.getRunDate()));
		send.setCT_TourType(run.getTourType().getCode());
		send.setDeliveryDate(TimeUtil.asTimestamp(run.getDeliveryDate()));
		saveRecord(send);
	}
}
