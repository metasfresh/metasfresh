package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSortedSet;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.tourplanning.model.TourInstanceId;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The lock of a Connect-Transport run (its tour instance row, held until the end of the transaction): every writer of the run's plannings
 * and schedules takes it before reading them, so the writers of one run are serialised. Several runs are locked in ascending id order.
 */
@Component
@RequiredArgsConstructor
public class CTRunLock
{
	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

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
		final Set<TourInstanceId> lockedTourInstanceIds = new HashSet<>();
		while (true)
		{
			final T state = reader.get();

			final ImmutableSortedSet<TourInstanceId> toLock = getTourInstanceIds(planningsOf.apply(state))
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

	private Set<TourInstanceId> getTourInstanceIds(final Collection<I_M_Delivery_Planning> plannings)
	{
		final Set<TourInstanceId> result = new HashSet<>();
		final Set<String> seenRuns = new HashSet<>();
		for (final I_M_Delivery_Planning planning : plannings)
		{
			final LocalDate runDate = TimeUtil.asLocalDate(planning.getCT_RunDate());
			final String tourTypeCode = StringUtils.trimBlankToNull(planning.getCT_TourType());
			if (runDate == null || tourTypeCode == null || !seenRuns.add(runDate + "/" + tourTypeCode))
			{
				continue;
			}

			tourInstanceRepository.getByRun(runDate, CTTourType.ofCode(tourTypeCode))
					.forEach(tourInstance -> result.add(TourInstanceId.ofRepoId(tourInstance.getM_Tour_Instance_ID())));
		}
		return result;
	}
}
