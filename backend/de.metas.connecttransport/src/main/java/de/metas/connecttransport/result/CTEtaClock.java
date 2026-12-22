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

/**
 * Gives the {@code HH:mm} times of the stops of a {@code tour_assigned} file (without a date) their date. The rows of a tour are in the order of their
 * {@code NR}, the first one on the run date; a time earlier than the one before it (the tour crossed midnight) is on the next day. Every row of the tour
 * advances the clock, also the depot rows and the other leg of a stop, as they are part of the drive.
 * <p>
 * One instance per file: the rows of a tour must be {@link #resolve resolved} in file order.
 */
final class CTEtaClock
{
	private final Map<String, LocalDate> runDateByTourRef = new HashMap<>();
	private final Map<String, LocalDateTime> lastByTourRef = new HashMap<>();

	/** The run date of a tour is the one of the first stop key of ours in the file; depot rows have no date in their key. */
	CTEtaClock(@NonNull final List<JsonCTEvent> events)
	{
		for (final JsonCTEvent event : events)
		{
			final String tourRef = StringUtils.trimBlankToNull(event.getTourRef());
			if (tourRef == null || !CTEventApplierImpl.EVENT_TYPE_TOUR_ASSIGNED.equals(StringUtils.trimBlankToNull(event.getEventType())))
			{
				continue;
			}
			CTStopKey.parse(StringUtils.trimBlankToNull(event.getOrderKey()))
					.ifPresent(parts -> runDateByTourRef.putIfAbsent(tourRef, parts.getRunDate()));
		}
	}

	/** @return the date and time of the row's time; {@code null} if there is no time, it is not {@code HH:mm}, or the tour has no stop of ours in the file */
	@Nullable
	LocalDateTime resolve(@Nullable final String tourRef, @Nullable final String time)
	{
		final String timeText = StringUtils.trimBlankToNull(time);
		final LocalDate runDate = tourRef != null ? runDateByTourRef.get(tourRef) : null;
		if (timeText == null || runDate == null)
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

		final LocalDateTime previous = lastByTourRef.getOrDefault(tourRef, runDate.atStartOfDay());
		LocalDateTime result = LocalDateTime.of(previous.toLocalDate(), localTime);
		if (result.isBefore(previous))
		{
			result = result.plusDays(1);
		}
		lastByTourRef.put(tourRef, result);
		return result;
	}
}
