package de.metas.connecttransport.result;

import de.metas.connecttransport.rest.JsonCTEvent;
import de.metas.connecttransport.send.CTStopKey;
import de.metas.util.StringUtils;
import lombok.NonNull;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

/**
 * Gives the {@code HH:mm} times of the stops of a {@code tour_assigned} file (without a date) their date. The rows of a tour are in the order of their
 * {@code NR}, the first one on the run date; a time earlier than the one before it (the tour crossed midnight) is on the next day. Every row of the tour
 * advances the clock, also the depot rows and the other leg of a stop, as they are part of the drive.
 * <p>
 * The first row is on the day the tour departs ({@code CTDueSend#getTourDay}): the run date of a night tour, the delivery date of a day tour (after a Friday run:
 * the Monday). In a tour mixing both types the first stop key of ours decides.
 * <p>
 * One instance per file: the rows of a tour must be {@link #resolve resolved} in file order.
 */
final class CTEtaClock
{
	private final Map<String, LocalDate> tourDayByTourRef = new HashMap<>();
	private final Map<String, LocalDateTime> lastByTourRef = new HashMap<>();

	/**
	 * @param tourDayOf the day the tour of a stop key departs; asked for the first stop key of ours of each tour in the file
	 */
	CTEtaClock(@NonNull final List<JsonCTEvent> events, @NonNull final BiFunction<String, CTStopKey.Parts, LocalDate> tourDayOf)
	{
		for (final JsonCTEvent event : events)
		{
			final String tourRef = StringUtils.trimBlankToNull(event.getTourRef());
			if (tourRef == null || !CTEventApplierImpl.EVENT_TYPE_TOUR_ASSIGNED.equals(StringUtils.trimBlankToNull(event.getEventType())))
			{
				continue;
			}
			final String stopKey = StringUtils.trimBlankToNull(event.getOrderKey());
			CTStopKey.parse(stopKey)
					.ifPresent(parts -> tourDayByTourRef.computeIfAbsent(tourRef, ignored -> tourDayOf.apply(stopKey, parts)));
		}
	}

	/** @return the date and time of the row's time; {@code null} if there is no time, it is not {@code HH:mm}, or the tour has no stop of ours in the file */
	@Nullable
	LocalDateTime resolve(@Nullable final String tourRef, @Nullable final String time)
	{
		final String timeText = StringUtils.trimBlankToNull(time);
		final LocalDate tourDay = tourRef != null ? tourDayByTourRef.get(tourRef) : null;
		if (timeText == null || tourDay == null)
		{
			return null;
		}

		final LocalTime localTime;
		try
		{
			localTime = LocalTime.parse(timeText);
		}
		catch (final DateTimeParseException ex)
		{
			return null;
		}

		final LocalDateTime previous = lastByTourRef.getOrDefault(tourRef, tourDay.atStartOfDay());
		LocalDateTime result = LocalDateTime.of(previous.toLocalDate(), localTime);
		if (result.isBefore(previous))
		{
			result = result.plusDays(1);
		}
		lastByTourRef.put(tourRef, result);
		return result;
	}
}
