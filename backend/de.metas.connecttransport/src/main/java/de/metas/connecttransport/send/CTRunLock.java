package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSet;
import com.google.common.collect.ImmutableSortedSet;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.I_M_ReturnPickup;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_M_Delivery_Planning;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The lock of a Connect-Transport run (its tour instance row, held until the end of the transaction): every writer of the run's plannings,
 * schedules and return pickups takes it before reading them, so the writers of one run are serialised. Several runs are locked in ascending id order.
 * <p>
 * Lock order: {@code M_Tour} before {@code M_Tour_Instance}. Never lock {@code M_Tour} while holding a run lock
 * ({@link CTTourInstanceRepository#getOrCreateByRun} locks the run tour before the run is locked).
 * <p>
 * Callers that lock several runs must run under {@link org.adempiere.ad.trx.api.DeadlockRetryPolicy}: the ascending order holds only within
 * one read, so two such callers can still deadlock.
 */
@Component
@RequiredArgsConstructor
public class CTRunLock
{
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;
	@NonNull private final CTDeliveryPlanningRepository planningRepository;

	/** Locks the run of the given tour instance and refreshes the record (it may have been changed by the transaction that held the lock). */
	public void lock(@NonNull final I_M_Tour_Instance tourInstance)
	{
		lockById(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()));
		tourInstanceRepository.refresh(tourInstance);
	}

	/** Blocks until a concurrent holder of the lock has committed; held until the end of the current transaction. */
	public void lockById(@NonNull final TourInstanceId tourInstanceId)
	{
		tourInstanceRepository.lockForNoKeyUpdate(tourInstanceId);
	}

	/** Locks the run the given send belongs to; see {@link #lockById}. */
	public void lockRunOf(@NonNull final I_CT_Send send)
	{
		lockById(TourInstanceId.ofRepoId(send.getM_Tour_Instance_ID()));
	}

	/**
	 * Reads, locks the runs of the read plannings and reads again until no unlocked run is concerned: the caller decides on state no send of those runs can change.
	 *
	 * @param reader      reads the state the caller decides on; called at least twice if anything is locked
	 * @param planningsOf the plannings of that state whose runs are to be locked
	 */
	public <T> T readUnderRunLocks(
			@NonNull final Supplier<T> reader,
			@NonNull final Function<T, ? extends Collection<I_M_Delivery_Planning>> planningsOf)
	{
		return readUnderRunLocksOfRuns(reader, state -> runsOfPlannings(planningsOf.apply(state)));
	}

	/**
	 * Reads, locks the given runs of the read state and reads again until no unlocked run is concerned: the caller decides on state no send of
	 * those runs can change. The runs of a read are locked in ascending tour instance id order.
	 *
	 * @param reader reads the state the caller decides on; called at least twice if anything is locked
	 * @param runsOf the runs of that state that are to be locked, e.g. those of its return pickups ({@link CTRun#ofReturnPickupOrNull})
	 */
	public <T> T readUnderRunLocksOfRuns(
			@NonNull final Supplier<T> reader,
			@NonNull final Function<T, ? extends Collection<CTRun>> runsOf)
	{
		final Set<TourInstanceId> lockedTourInstanceIds = new HashSet<>();
		while (true)
		{
			final T state = reader.get();

			final ImmutableSortedSet<TourInstanceId> toLock = getTourInstanceIds(runsOf.apply(state))
					.stream()
					.filter(tourInstanceId -> !lockedTourInstanceIds.contains(tourInstanceId))
					.collect(ImmutableSortedSet.toImmutableSortedSet(Comparator.comparingInt(TourInstanceId::getRepoId)));
			if (toLock.isEmpty())
			{
				return state;
			}

			toLock.forEach(this::lockById);
			lockedTourInstanceIds.addAll(toLock);
		}
	}

	/** @return the return pickup the reader reads, read under the lock of its run (if it is keyed to one): see {@link #readUnderRunLocksOfRuns} */
	public I_M_ReturnPickup readPickupUnderRunLock(@NonNull final Supplier<I_M_ReturnPickup> reader)
	{
		return readUnderRunLocksOfRuns(reader, pickup -> {
			final CTRun run = CTRun.ofReturnPickupOrNull(pickup);
			return run != null ? ImmutableSet.of(run) : ImmutableSet.of();
		});
	}

	/** @return the return pickups the reader reads, read under the lock of their run (the run they are keyed to): see {@link #readUnderRunLocksOfRuns} */
	public List<I_M_ReturnPickup> readPickupsUnderRunLocks(@NonNull final Supplier<List<I_M_ReturnPickup>> reader)
	{
		return readUnderRunLocksOfRuns(reader, pickups -> pickups.stream()
				.map(CTRun::ofReturnPickupOrNull)
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet()));
	}

	/** @return the plannings of the stop ({@link CTDeliveryPlanningRepository#getByStopKey}), read under the lock of their run: see {@link #readUnderRunLocks} */
	public List<I_M_Delivery_Planning> readStopPlanningsUnderRunLocks(@NonNull final LocalDate runDate, @NonNull final String stopKey)
	{
		return readUnderRunLocks(() -> planningRepository.getByStopKey(runDate, stopKey), Function.identity());
	}

	private static ImmutableSet<CTRun> runsOfPlannings(final Collection<I_M_Delivery_Planning> plannings)
	{
		return plannings.stream()
				.map(CTRun::ofPlanningOrNull)
				.filter(Objects::nonNull)
				.collect(ImmutableSet.toImmutableSet());
	}

	private Set<TourInstanceId> getTourInstanceIds(final Collection<CTRun> runs)
	{
		if (runs.isEmpty())
		{
			return ImmutableSet.of();
		}
		return tourInstanceRepository.getByRuns(ImmutableSet.copyOf(runs))
				.stream()
				.map(tourInstance -> TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID()))
				.collect(ImmutableSet.toImmutableSet());
	}
}
