package de.metas.connecttransport.rest;

import de.metas.connecttransport.notify.CTNotifier;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** Reads sysconfig {@value #SYSCONFIG_FetchFrom}: the instant before which the feedback poller fetches nothing. */
@Component
@Slf4j
@RequiredArgsConstructor
public class CTFetchConfig
{
	public static final String SYSCONFIG_FetchFrom = "de.metas.connecttransport.FetchFrom";

	@NonNull private final CTNotifier notifier;
	private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	/** @return empty when unset or not an ISO-8601 instant / offset date-time: the safe reading is "never", not "now" */
	@NonNull
	public Optional<Instant> getFetchFrom()
	{
		final String value = sysConfigBL.getValue(SYSCONFIG_FetchFrom);
		if (value == null || value.trim().isEmpty())
		{
			return Optional.empty();
		}
		try
		{
			return Optional.of(OffsetDateTime.parse(value.trim()).toInstant());
		}
		catch (final DateTimeParseException e)
		{
			// switches the feed off: tell the users (the notifier throttles a repeated notice, the poller asks at every poll)
			notifier.notifyFetchFailed("Connect-Transport fetch-from", null,
					"System configuration " + SYSCONFIG_FetchFrom + " is not an ISO-8601 date-time with offset (e.g. 2027-01-18T15:40:00+01:00), so nothing is fetched");
			return Optional.empty();
		}
	}
}
