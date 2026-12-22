package de.metas.connecttransport.send;

import com.google.common.collect.ImmutableList;
import de.metas.calendar.CalendarId;
import de.metas.calendar.CalendarNonBusinessDays;
import de.metas.calendar.ICalendarDAO;
import de.metas.common.util.time.SystemTime;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.TranslatableStrings;
import de.metas.organization.IOrgDAO;
import de.metas.organization.OrgId;
import de.metas.shipping.ShipperId;
import de.metas.util.Services;
import lombok.Builder;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.compiere.model.I_M_Shipper;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.springframework.stereotype.Component;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Decides which Connect-Transport send is due at a given time: whether a slot of a run is due.
 * <p>
 * Slots of a run day, configured on {@code M_Shipper} ({@code OrderTransmissionStartTime}, {@code OrderCutOffTime}, read as time of day) and
 * in the system configuration ({@link #SYSCONFIG_FinalSendDelayMinutes}, {@link #SYSCONFIG_FinalSendRetryMinutes},
 * {@link #SYSCONFIG_FinalSendDeadlineMinutes}). A shipper without {@code OrderCutOffTime} is not scheduled: nothing is due for it.
 * <ul>
 * <li>hourly slots every hour from the send start time, strictly before the cut-off time; a slot is due from its start until the next slot starts
 * (or the cut-off is reached). It is due only if there is no non-final {@code CT_Send} of the same run date, tour type and slot start, in any status
 * (a failed hourly send is not retried, the next hourly slot carries the full snapshot), and only while the run has no final send in status S or P
 * and no {@code M_Tour_Instance.CT_FinalSentAt} (an early "send final now" ends the run's sends).</li>
 * <li>final slot at cut-off + final send delay. It is due only if the run has no final send in status S or P and its tour instance (on the
 * run's delivery date, see {@link #getRun}) has no {@code M_Tour_Instance.CT_FinalSentAt}. After a failed (E) final send, a retry slot is due every
 * final send retry minutes until cut-off + final send deadline minutes (inclusive).</li>
 * </ul>
 * Night tour (N) and day tour (T) run in the same slots, one {@link CTDueSend} per tour type. Nothing is due on Saturday, Sunday or a
 * {@code C_NonBusinessDay}. The run date is the local date in the <b>org time zone</b>.
 * <p>
 * Non-business days: all active {@code C_NonBusinessDay} records of all calendars are applied (a shipper has no calendar assigned).
 */
@Component
@RequiredArgsConstructor
public class CTRunCalendar
{
	public static final AdMessageKey MSG_ShipperColumnNotSet = AdMessageKey.of("de.metas.connecttransport.ShipperColumnNotSet");
	public static final String SYSCONFIG_FinalSendDelayMinutes = "de.metas.connecttransport.FinalSendDelayMinutes";
	public static final String SYSCONFIG_FinalSendRetryMinutes = "de.metas.connecttransport.FinalSendRetryMinutes";
	public static final String SYSCONFIG_FinalSendDeadlineMinutes = "de.metas.connecttransport.FinalSendDeadlineMinutes";
	private static final int DEFAULT_FinalSendDelayMinutes = 10;
	private static final int DEFAULT_FinalSendRetryMinutes = 5;
	private static final int DEFAULT_FinalSendDeadlineMinutes = 60;

	private final IOrgDAO orgDAO = Services.get(IOrgDAO.class);
	private final ICalendarDAO calendarDAO = Services.get(ICalendarDAO.class);
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	@NonNull private final CTFinalSends finalSends;
	@NonNull private final CTSendRepository sendRepository;
	@NonNull private final CTMasterDataLoader masterDataLoader;

	/** @return the first due send (night tour before day tour); use {@link #getDueSends(Instant, ShipperId)} to get one per tour type */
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

		final Slots slots = getSlots(shipper, runDate, zone).orElse(null);
		if (slots == null)
		{
			return Optional.empty(); // shipper not scheduled
		}
		// the run is resolved (a CT_Send query) only inside a slot window: the scheduler asks every few minutes
		if (now.isBefore(slots.getStart()))
		{
			return Optional.empty();
		}
		else if (now.isBefore(slots.getCutOff()))
		{
			final long hoursSinceStart = Duration.between(slots.getStart(), now).toHours();
			final Instant slotStart = slots.getStart().plus(Duration.ofHours(hoursSinceStart));
			final CTRun run = getRun(runDate, tourType, nonBusinessDays);
			return finalSends.exists(run) || sendRepository.hasSend(runDate, tourType, slotStart, false)
					? Optional.empty()
					: Optional.of(newDueSend(run, false, slotStart));
		}
		else if (now.isBefore(slots.getFinalStart()) || now.isAfter(slots.getFinalDeadline()))
		{
			return Optional.empty();
		}
		else
		{
			final CTRun run = getRun(runDate, tourType, nonBusinessDays);
			if (finalSends.exists(run))
			{
				return Optional.empty();
			}

			final Instant slotStart = slots.getFinalStart().plus(slots.getRetryInterval().multipliedBy(
					slots.getRetryInterval().isZero() ? 0 : Duration.between(slots.getFinalStart(), now).getSeconds() / slots.getRetryInterval().getSeconds()));
			return sendRepository.hasSend(runDate, tourType, slotStart, true)
					? Optional.empty()
					: Optional.of(newDueSend(run, true, slotStart));
		}
	}

	/** @return {@code false} if the shipper has no {@code OrderCutOffTime}: nothing is ever due for it */
	public boolean isScheduled(@NonNull final ShipperId shipperId)
	{
		return loadShipper(shipperId).getOrderCutOffTime() != null;
	}

	/** @return the run date of {@code now}: the local date in the shipper's org time zone */
	public LocalDate getRunDate(@NonNull final Instant now, @NonNull final ShipperId shipperId)
	{
		return now.atZone(getOrgZone(loadShipper(shipperId))).toLocalDate();
	}

	/**
	 * @return {@code true} if {@code now} is after cut-off + final send deadline minutes of the run date, i.e. no final-send retry will happen any
	 * more; {@code false} for a shipper that is not scheduled (no {@code OrderCutOffTime})
	 */
	public boolean isFinalSendDeadlinePassed(
			@NonNull final ShipperId shipperId,
			@NonNull final LocalDate runDate,
			@NonNull final Instant now)
	{
		final I_M_Shipper shipper = loadShipper(shipperId);
		return getSlots(shipper, runDate, getOrgZone(shipper))
				.map(slots -> now.isAfter(slots.getFinalDeadline()))
				.orElse(false);
	}

	/**
	 * @return {@code true} if the run's delivery date is before {@link #getToday(Instant) today}. The same day bound as the nightly re-entry:
	 * from that day on, the run's open orders are re-entered for the next runs.
	 */
	public boolean isDeliveryOver(@NonNull final CTRun run, @NonNull final Instant now)
	{
		return run.getDeliveryDate().isBefore(getToday(now));
	}

	/**
	 * @return the run with the delivery date its first send froze ({@link CTSendRepository#getRunIfSent}); for a run not sent yet, the
	 * delivery date {@link #getDeliveryDate computed} from today's calendar. A non-business day added after the run's first send so changes
	 * neither the run's delivery date nor its tour instance.
	 */
	public CTRun getRun(@NonNull final LocalDate runDate, @NonNull final CTTourType tourType)
	{
		return getRun(runDate, tourType, getNonBusinessDays());
	}

	private CTRun getRun(final LocalDate runDate, final CTTourType tourType, final Predicate<LocalDate> nonBusinessDays)
	{
		return sendRepository.getRunIfSent(runDate, tourType)
				.orElseGet(() -> CTRun.of(runDate, tourType, getDeliveryDate(runDate, tourType, nonBusinessDays)));
	}

	/**
	 * @return the local date of {@code now} in the org time zone of the Connect-Transport shipper (the first active one with
	 * {@link CTShipperGateway}; the system time zone if there is none)
	 */
	public LocalDate getToday(@NonNull final Instant now)
	{
		final I_M_Shipper ctShipper = masterDataLoader.getFirstCTShipper().orElse(null);
		final ZoneId zone = ctShipper != null ? getOrgZone(ctShipper) : SystemTime.zoneId();
		return now.atZone(zone).toLocalDate();
	}

	/** Night tour: the next calendar day after the run date (the night run delivers the next morning). Day tour: the next working day after the run date (not Saturday/Sunday, not a {@code C_NonBusinessDay}). */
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
		final Set<CalendarId> calendarIds = masterDataLoader.getCalendarIdsWithNonBusinessDays();

		// a day is a non-business day if any calendar says so
		final List<CalendarNonBusinessDays> perCalendar = calendarIds.stream()
				.map(calendarDAO::getCalendarNonBusinessDays)
				.collect(Collectors.toList());
		return date -> perCalendar.stream().anyMatch(c -> c.isNonBusinessDay(date));
	}

	private I_M_Shipper loadShipper(final ShipperId shipperId)
	{
		return masterDataLoader.getShipperOutOfTrx(shipperId);
	}

	/** @return empty if the shipper has no {@code OrderCutOffTime}: it is not scheduled */
	private Optional<Slots> getSlots(final I_M_Shipper shipper, final LocalDate runDate, final ZoneId zone)
	{
		final Timestamp cutOffTime = shipper.getOrderCutOffTime();
		if (cutOffTime == null)
		{
			return Optional.empty();
		}

		final ClientId clientId = ClientId.ofRepoId(shipper.getAD_Client_ID());
		final OrgId orgId = OrgId.ofRepoIdOrAny(shipper.getAD_Org_ID());
		final Instant cutOff = toInstant(runDate, cutOffTime.toLocalDateTime().toLocalTime(), zone);
		return Optional.of(Slots.builder()
				.start(toInstant(runDate, timeOfDay(shipper.getOrderTransmissionStartTime(), I_M_Shipper.COLUMNNAME_OrderTransmissionStartTime), zone))
				.cutOff(cutOff)
				.finalStart(cutOff.plus(Duration.ofMinutes(getMinutes(SYSCONFIG_FinalSendDelayMinutes, DEFAULT_FinalSendDelayMinutes, clientId, orgId))))
				.retryInterval(Duration.ofMinutes(Math.max(getMinutes(SYSCONFIG_FinalSendRetryMinutes, DEFAULT_FinalSendRetryMinutes, clientId, orgId), 0)))
				.finalDeadline(cutOff.plus(Duration.ofMinutes(getMinutes(SYSCONFIG_FinalSendDeadlineMinutes, DEFAULT_FinalSendDeadlineMinutes, clientId, orgId))))
				.build());
	}

	private int getMinutes(final String sysConfigName, final int defaultValue, final ClientId clientId, final OrgId orgId)
	{
		return sysConfigBL.getIntValue(sysConfigName, defaultValue, clientId.getRepoId(), orgId.getRepoId());
	}

	private static LocalTime timeOfDay(final Timestamp timestamp, final String columnName)
	{
		if (timestamp == null)
		{
			throw new AdempiereException(MSG_ShipperColumnNotSet, TranslatableStrings.adElementOrMessage(columnName));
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

	private static CTDueSend newDueSend(final CTRun run, final boolean isFinal, final Instant slotStart)
	{
		return CTDueSend.builder()
				.runDate(run.getRunDate())
				.deliveryDate(run.getDeliveryDate())
				.tourType(run.getTourType())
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
