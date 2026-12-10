package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableSortedSet;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import de.metas.util.StringUtils;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.adempiere.ad.dao.ForUpdate;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_M_Delivery_Planning;
import org.compiere.util.TimeUtil;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The lock of a Connect-Transport run: its tour instance row, {@code SELECT … FOR NO KEY UPDATE}, held until the end of the current
 * transaction. Every writer of the run's plannings and their schedules takes it <b>before</b> it reads or writes them: the sends, the success
 * and error handling of a send, the back-office release and every re-entry. So they run one after the other per run, and each one reads
 * the state the previous one committed.
 * <p>
 * Lock order: a send / its success or error locks exactly one run. A writer that needs several runs locks them in ascending
 * {@code M_Tour_Instance_ID} order ({@link #readUnderRunLocks}); if a run is only discovered after the first locks were taken (a planning
 * moved to another run meanwhile), that run is locked afterwards, and a deadlock between two such writers is resolved by the database
 * aborting one of them.
 */
@Component
@RequiredArgsConstructor
public class CTRunLock
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);

	@NonNull private final CTTourInstanceRepository tourInstanceRepository;

	/** Locks the run of the given tour instance and refreshes the record (it may have been changed by the transaction that held the lock). */
	public void lock(@NonNull final I_M_Tour_Instance tourInstance)
	{
		lockById(tourInstance.getM_Tour_Instance_ID());
		InterfaceWrapperHelper.refresh(tourInstance);
	}

	/** Blocks until a concurrent holder of the lock has committed; held until the end of the current transaction. */
	public void lockById(final int tourInstanceId)
	{
		queryBL.createQueryBuilder(I_M_Tour_Instance.class)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_Instance_ID, tourInstanceId)
				.create()
				.setForUpdate(ForUpdate.FOR_NO_KEY_UPDATE)
				.firstOnly(I_M_Tour_Instance.class);
	}

	/**
	 * Reads, locks the runs the read plannings are keyed for ({@code CT_RunDate} + {@code CT_TourType}), and reads again, until the read
	 * concerns no run that is not locked yet. The returned state was read after every lock it depends on was taken, so the caller decides on
	 * committed data that no send of those runs can change before the caller's transaction ends.
	 * A planning without run date or tour type concerns no run.
	 *
	 * @param reader      reads the state the caller decides on; called at least twice if anything is locked
	 * @param planningsOf the plannings of that state whose runs are to be locked
	 */
	public <T> T readUnderRunLocks(
			@NonNull final Supplier<T> reader,
			@NonNull final Function<T, ? extends Collection<I_M_Delivery_Planning>> planningsOf)
	{
		final Set<Integer> lockedTourInstanceIds = new HashSet<>();
		while (true)
		{
			final T state = reader.get();

			final ImmutableSortedSet<Integer> toLock = getTourInstanceIds(planningsOf.apply(state))
					.stream()
					.filter(tourInstanceId -> !lockedTourInstanceIds.contains(tourInstanceId))
					.collect(ImmutableSortedSet.toImmutableSortedSet(Integer::compare));
			if (toLock.isEmpty())
			{
				return state;
			}

			toLock.forEach(this::lockById);
			lockedTourInstanceIds.addAll(toLock);
		}
	}

	private Set<Integer> getTourInstanceIds(final Collection<I_M_Delivery_Planning> plannings)
	{
		final Set<Integer> result = new HashSet<>();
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
					.forEach(tourInstance -> result.add(tourInstance.getM_Tour_Instance_ID()));
		}
		return result;
	}
}
