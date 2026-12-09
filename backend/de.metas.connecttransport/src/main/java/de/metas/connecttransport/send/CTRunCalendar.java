package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.calendar.CalendarId;
import de.metas.calendar.CalendarNonBusinessDays;
import de.metas.calendar.ICalendarDAO;
import de.metas.connecttransport.model.I_CT_Send;
import de.metas.connecttransport.model.X_CT_Send;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.shipping.ShipperId;
import de.metas.tourplanning.model.I_M_Tour;
import de.metas.tourplanning.model.I_M_Tour_Instance;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.model.I_C_NonBusinessDay;
import org.compiere.model.I_M_Shipper;
import org.compiere.util.TimeUtil;
import org.adempiere.ad.dao.IQueryBL;
import org.compiere.model.IQuery;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Decides which Connect-Transport send is due <b>now</b> (the scheduler calls this every 5 minutes; this class decides whether a slot is due).
 * <p>
 * Slots of a run day, configured on {@code M_Shipper} ({@code CT_SendStartTime}, {@code CT_CutOffTime}, {@code CT_FinalSendDelayMin},
 * {@code CT_FinalSendRetryMin}, {@code CT_FinalSendDeadlineMin}; the time columns are read as time of day):
 * <ul>
 * <li>hourly slots every hour from the send start time, strictly before the cut-off time; a slot is due from its start until the next slot starts
 * (or the cut-off is reached). It is due only if there is no non-final {@code CT_Send} of the same run date, tour type and slot start, in any status
 * (a failed hourly send is not retried, the next hourly slot carries the full snapshot), and only while the run has no final send in status S or P
 * and no {@code M_Tour_Instance.CT_FinalSentAt} (an early "send final now" ends the run's sends).</li>
 * <li>final slot at cut-off + final send delay. It is due only if the run has no final send in status S or P and the tour type has no
 * {@code M_Tour_Instance.CT_FinalSentAt} for the run date. After a failed (E) final send, a retry slot is due every
 * {@code CT_FinalSendRetryMin} until cut-off + {@code CT_FinalSendDeadlineMin} (inclusive).</li>
 * </ul>
 * Nachttour (N) and Tagtour (T) run in the same slots, one {@link CTDueSend} per tour type. Nothing is due on Saturday, Sunday or a
 * {@code C_NonBusinessDay}. The run date is the local date in the <b>org time zone</b>.
 * <p>
 * Non-business days: all active {@code C_NonBusinessDay} records of all calendars are applied (a shipper has no calendar assigned).
 */
@Component
public class CTRunCalendar
{
	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	private final ICalendarDAO calendarDAO = Services.get(ICalendarDAO.class);

	/** @return the first due send (Nachttour before Tagtour); use {@link #getDueSends(Instant, ShipperId)} to get one per tour type */
	public Optional<CTDueSend> getDueSend(@NonNull final Instant now, @NonNull final ShipperId shipperId)
	{
		return getDueSends(now, shipperId).stream().findFirst();
	}

	/** @return one due send per tour type that has a slot due now */
	public ImmutableList<CTDueSend> getDueSends(@NonNull final Instant now, @NonNull final ShipperId shipperId)
	{
		final I_M_Shipper shipper = loadShipper(shipperId);
		final ZoneId zone = getOrgZone(shipper);
		final Predicate<LocalDate> nonBusinessDays = getNonBusinessDays();

		final ImmutableList.Builder<CTDueSend> result = ImmutableList.builder();
		for (final CTTourType tourType : CTTourType.values())
		{
			getDueSend(now, shipper, zone, nonBusinessDays, tourType).ifPresent(result::add);
		}
		return result.build();
	}

	public Optional<CTDueSend> getDueSend(@NonNull final Instant now, @NonNull final ShipperId shipperId, @NonNull final CTTourType tourType)
	{
		final I_M_Shipper shipper = loadShipper(shipperId);
		return getDueSend(now, shipper, getOrgZone(shipper), getNonBusinessDays(), tourType);
	}

	private Optional<CTDueSend> getDueSend(
			final Instant now,
			final I_M_Shipper shipper,
			final ZoneId zone,
			final Predicate<LocalDate> nonBusinessDays,
			final CTTourType tourType)
	{
		final LocalDate runDate = now.atZone(zone).toLocalDate();
		if (!isSendDay(runDate, nonBusinessDays))
		{
			return Optional.empty();
		}

		final Slots slots = getSlots(shipper, runDate, zone);
		final LocalDate deliveryDate = getDeliveryDate(runDate, tourType, nonBusinessDays);

		if (now.isBefore(slots.getStart()))
		{
			return Optional.empty();
		}
		else if (now.isBefore(slots.getCutOff()))
		{
			final long hoursSinceStart = Duration.between(slots.getStart(), now).toHours();
			final Instant slotStart = slots.getStart().plus(Duration.ofHours(hoursSinceStart));
			// "send final now" before the cut-off ends the run's sends: nothing hourly after a final send (AC1)
			return isFinalSent(runDate, tourType) || hasSend(runDate, tourType, slotStart, false)
					? Optional.empty()
					: Optional.of(newDueSend(runDate, deliveryDate, tourType, false, slotStart));
		}
		else if (now.isBefore(slots.getFinalStart()) || now.isAfter(slots.getFinalDeadline()))
		{
			return Optional.empty();
		}
		else
		{
			if (isFinalSent(runDate, tourType))
			{
				return Optional.empty();
			}

			final Instant slotStart = slots.getFinalStart().plus(slots.getRetryInterval().multipliedBy(
					slots.getRetryInterval().isZero() ? 0 : Duration.between(slots.getFinalStart(), now).getSeconds() / slots.getRetryInterval().getSeconds()));
			return hasSend(runDate, tourType, slotStart, true)
					? Optional.empty()
					: Optional.of(newDueSend(runDate, deliveryDate, tourType, true, slotStart));
		}
	}

	/** @return the run date of {@code now}: the local date in the shipper's org time zone */
	public LocalDate getRunDate(@NonNull final Instant now, @NonNull final ShipperId shipperId)
	{
		return now.atZone(getOrgZone(loadShipper(shipperId))).toLocalDate();
	}

	/** @return {@code true} if {@code now} is after cut-off + {@code CT_FinalSendDeadlineMin} of the run date, i.e. no final-send retry will happen any more */
	public boolean isFinalSendDeadlinePassed(
			@NonNull final ShipperId shipperId,
			@NonNull final LocalDate runDate,
			@NonNull final Instant now)
	{
		final I_M_Shipper shipper = loadShipper(shipperId);
		return now.isAfter(getSlots(shipper, runDate, getOrgZone(shipper)).getFinalDeadline());
	}

	/** Nachttour: the next calendar day after the run date (the night run delivers the next morning). Tagtour: the next working day after the run date (not Saturday/Sunday, not a {@code C_NonBusinessDay}). */
	public LocalDate getDeliveryDate(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return getDeliveryDate(runDate, tourType, getNonBusinessDays());
	}

	private static LocalDate getDeliveryDate(final LocalDate runDate, final CTTourType tourType, final Predicate<LocalDate> nonBusinessDays)
	{
		if (tourType.isNight())
		{
			return runDate.plusDays(1);
		}

		LocalDate date = runDate.plusDays(1);
		while (!isSendDay(date, nonBusinessDays))
		{
			date = date.plusDays(1);
		}
		return date;
	}

	private static boolean isSendDay(final LocalDate date, final Predicate<LocalDate> nonBusinessDays)
	{
		final DayOfWeek dayOfWeek = date.getDayOfWeek();
		return dayOfWeek != DayOfWeek.SATURDAY
				&& dayOfWeek != DayOfWeek.SUNDAY
				&& !nonBusinessDays.test(date);
	}

	private Predicate<LocalDate> getNonBusinessDays()
	{
		final Set<Integer> calendarIds = queryBL.createQueryBuilderOutOfTrx(I_C_NonBusinessDay.class)
				.addOnlyActiveRecordsFilter()
				.create()
				.listDistinct(I_C_NonBusinessDay.COLUMNNAME_C_Calendar_ID, Integer.class)
				.stream()
				.collect(Collectors.toSet());

		// a day is a non-business day if any calendar says so
		final List<CalendarNonBusinessDays> perCalendar = calendarIds.stream()
				.map(id -> calendarDAO.getCalendarNonBusinessDays(CalendarId.ofRepoId(id)))
				.collect(Collectors.toList());
		return date -> perCalendar.stream().anyMatch(c -> c.isNonBusinessDay(date));
	}

	private boolean hasSend(final LocalDate runDate, final CTTourType tourType, final Instant slotStart, final boolean isFinal)
	{
		return queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_SlotStart, Timestamp.from(slotStart))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, isFinal)
				.create()
				.anyMatch();
	}

	private boolean isFinalSent(final LocalDate runDate, final CTTourType tourType)
	{
		final boolean finalSendExists = queryBL.createQueryBuilderOutOfTrx(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_RunDate, TimeUtil.asTimestamp(runDate))
				.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_TourType, tourType)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_IsCT_Final, true)
				.addInArrayFilter(I_CT_Send.COLUMNNAME_CT_SendStatus, X_CT_Send.CT_SENDSTATUS_S, X_CT_Send.CT_SENDSTATUS_P)
				.create()
				.anyMatch();
		if (finalSendExists)
		{
			return true;
		}

		final IQuery<I_M_Tour> toursOfType = queryBL.createQueryBuilderOutOfTrx(I_M_Tour.class)
				.addEqualsFilter(I_M_Tour.COLUMNNAME_CT_TourType, tourType)
				.create();
		return queryBL.createQueryBuilderOutOfTrx(I_M_Tour_Instance.class)
				.addEqualsFilter(I_M_Tour_Instance.COLUMNNAME_DeliveryDate, TimeUtil.asTimestamp(runDate)) // keyed by the run date (D21)
				.addNotNull(I_M_Tour_Instance.COLUMNNAME_CT_FinalSentAt)
				.addInSubQueryFilter(I_M_Tour_Instance.COLUMNNAME_M_Tour_ID, I_M_Tour.COLUMNNAME_M_Tour_ID, toursOfType)
				.create()
				.anyMatch();
	}

	private static I_M_Shipper loadShipper(final ShipperId shipperId)
	{
		return InterfaceWrapperHelper.loadOutOfTrx(shipperId, I_M_Shipper.class);
	}

	private static Slots getSlots(final I_M_Shipper shipper, final LocalDate runDate, final ZoneId zone)
	{
		final Instant cutOff = toInstant(runDate, timeOfDay(shipper.getCT_CutOffTime(), "CT_CutOffTime"), zone);
		return Slots.builder()
				.start(toInstant(runDate, timeOfDay(shipper.getCT_SendStartTime(), "CT_SendStartTime"), zone))
				.cutOff(cutOff)
				.finalStart(cutOff.plus(Duration.ofMinutes(shipper.getCT_FinalSendDelayMin())))
				.retryInterval(Duration.ofMinutes(Math.max(shipper.getCT_FinalSendRetryMin(), 0)))
				.finalDeadline(cutOff.plus(Duration.ofMinutes(shipper.getCT_FinalSendDeadlineMin())))
				.build();
	}

	private static LocalTime timeOfDay(final Timestamp timestamp, final String columnName)
	{
		if (timestamp == null)
		{
			throw new AdempiereException("M_Shipper." + columnName + " must be set for Connect-Transport sends");
		}
		return timestamp.toLocalDateTime().toLocalTime();
	}

	private static Instant toInstant(final LocalDate date, final LocalTime time, final ZoneId zone)
	{
		return LocalDateTime.of(date, time).atZone(zone).toInstant();
	}

	/** The time zone of the shipper's own org; the thread-local {@code Env} org is not reliable in a scheduler thread. */
	private ZoneId getOrgZone(final I_M_Shipper shipper)
	{
		return orgDAO.getTimeZone(OrgId.ofRepoIdOrAny(shipper.getAD_Org_ID()));
	}

	private static CTDueSend newDueSend(final LocalDate runDate, final LocalDate deliveryDate, final CTTourType tourType, final boolean isFinal, final Instant slotStart)
	{
		return CTDueSend.builder()
				.runDate(runDate)
				.deliveryDate(deliveryDate)
				.tourType(tourType)
				.isFinal(isFinal)
				.slotStart(slotStart)
				.build();
	}

	@Value
	@Builder
	private static class Slots
	{
		@NonNull Instant start;
		@NonNull Instant cutOff;
		@NonNull Instant finalStart;
		/** zero = no retries, only the first final slot */
		@NonNull Duration retryInterval;
		@NonNull Instant finalDeadline;
	}
}
