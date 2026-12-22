package de.metas.connecttransport.send;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.util.Check;
import lombok.NonNull;
import lombok.Value;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Stop key {@code <run yyyymmdd>-<N|T>-<C_BPartner_Location_ID>-<D|P>-<CarrierPlaceId>}, e.g. {@code 20261123-N-1012345-D-0-55500}.
 * <p>
 * The parts are bounded (8 + 1 + 1 + 1 + 10 + 1 + 1 + 1 + 20 = 44 characters, at most {@link #MAX_LENGTH}), so a longer key is a programming
 * error: it is refused, never truncated.
 */
@Value
public class CTStopKey
{
	public static final int MAX_LENGTH = 48;
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

	@NonNull String asString;

	private CTStopKey(@NonNull final String asString)
	{
		Check.assumeNotEmpty(asString, "asString may not be empty");
		Check.assume(asString.length() <= MAX_LENGTH, "CT stop key longer than " + MAX_LENGTH + " characters: " + asString);
		this.asString = asString;
	}

	@NonNull
	public static CTStopKey of(
			@NonNull final LocalDate runDate,
			@NonNull final CTTourType tourType,
			@NonNull final BPartnerLocationId bpartnerLocationId,
			@NonNull final CTDirection direction,
			@NonNull final String ctPlaceId)
	{
		Check.assumeNotEmpty(ctPlaceId, "ctPlaceId may not be empty");
		final String key = runDate.format(DATE_FORMAT)
				+ "-" + tourType.getCode()
				+ "-" + bpartnerLocationId.getRepoId()
				+ "-" + direction.getCode()
				+ "-" + ctPlaceId;
		return new CTStopKey(key);
	}

	@NonNull
	@JsonCreator
	public static CTStopKey ofString(@NonNull final String asString)
	{
		return new CTStopKey(asString);
	}

	@NonNull
	@JsonValue
	public String getAsString()
	{
		return asString;
	}
}
