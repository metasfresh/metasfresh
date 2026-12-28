package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.adempiere.model.InterfaceWrapperHelper.newInstance;
import static org.adempiere.model.InterfaceWrapperHelper.saveRecord;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;

class CTRunLockTest
{
	private static final LocalDate RUN_DATE = LocalDate.of(2026, 12, 28);

	private CTTourInstanceRepository tourInstanceRepository;
	private CTRunLock runLock;

	@BeforeEach
	void beforeEach()
	{
		AdempiereTestHelper.get().init();
		tourInstanceRepository = Mockito.mock(CTTourInstanceRepository.class);
		runLock = new CTRunLock(tourInstanceRepository, new CTDeliveryPlanningRepository());
	}

	@Test
	void runsOfPickups_lockedInAscendingOrder()
	{
		final CTRun night = CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1));
		final CTRun day = CTRun.of(RUN_DATE, CTTourType.DAY, RUN_DATE);
		Mockito.when(tourInstanceRepository.getByRuns(anyCollection())).thenReturn(ImmutableList.of(tourInstance(30), tourInstance(10)));

		final List<I_M_ReturnPickup> pickups = ImmutableList.of(pickupOf(night), pickupOf(day), newInstance(I_M_ReturnPickup.class) /* not keyed */);
		final AtomicInteger reads = new AtomicInteger();
		final List<I_M_ReturnPickup> result = runLock.readUnderRunLocksOfRuns(
				() -> {
					reads.incrementAndGet();
					return pickups;
				},
				state -> state.stream().map(CTRun::ofReturnPickupOrNull).filter(java.util.Objects::nonNull).collect(ImmutableList.toImmutableList()));

		assertThat(result).isSameAs(pickups);
		assertThat(reads).as("read again after locking").hasValue(2);
		final InOrder inOrder = Mockito.inOrder(tourInstanceRepository);
		inOrder.verify(tourInstanceRepository).lockForNoKeyUpdate(TourInstanceId.ofRepoId(10));
		inOrder.verify(tourInstanceRepository).lockForNoKeyUpdate(TourInstanceId.ofRepoId(30));
		Mockito.verify(tourInstanceRepository, Mockito.times(2)).lockForNoKeyUpdate(any());
		Mockito.verify(tourInstanceRepository, Mockito.times(2)).getByRuns(ImmutableList.of(night, day).stream().collect(com.google.common.collect.ImmutableSet.toImmutableSet()));
	}

	@Test
	void planningMethodUnchanged()
	{
		final I_M_Delivery_Planning planning = newInstance(I_M_Delivery_Planning.class);
		planning.setCT_RunDate(TimeUtil.asTimestamp(RUN_DATE));
		planning.setCT_TourType(CTTourType.NIGHT.getCode());
		planning.setCT_DeliveryDate(TimeUtil.asTimestamp(RUN_DATE.plusDays(1)));
		saveRecord(planning);
		Mockito.when(tourInstanceRepository.getByRuns(anyCollection())).thenReturn(ImmutableList.of(tourInstance(20)));

		final AtomicInteger reads = new AtomicInteger();
		final List<I_M_Delivery_Planning> result = runLock.readUnderRunLocks(
				() -> {
					reads.incrementAndGet();
					return ImmutableList.of(planning);
				},
				Function.identity());

		assertThat(result).containsExactly(planning);
		assertThat(reads).hasValue(2);
		Mockito.verify(tourInstanceRepository).lockForNoKeyUpdate(TourInstanceId.ofRepoId(20));
		Mockito.verify(tourInstanceRepository, Mockito.times(2))
				.getByRuns(com.google.common.collect.ImmutableSet.of(CTRun.of(RUN_DATE, CTTourType.NIGHT, RUN_DATE.plusDays(1))));
	}

	private static I_M_ReturnPickup pickupOf(final CTRun run)
	{
		final I_M_ReturnPickup pickup = newInstance(I_M_ReturnPickup.class);
		pickup.setCT_RunDate(TimeUtil.asTimestamp(run.getRunDate()));
		pickup.setCT_TourType(run.getTourType().getCode());
		pickup.setCT_DeliveryDate(TimeUtil.asTimestamp(run.getDeliveryDate()));
		return pickup;
	}

	private static I_M_Tour_Instance tourInstance(final int id)
	{
		final I_M_Tour_Instance tourInstance = newInstance(I_M_Tour_Instance.class);
		tourInstance.setM_Tour_Instance_ID(id);
		return tourInstance;
	}
}
