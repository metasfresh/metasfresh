package de.metas.connecttransport.send;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import de.metas.bpartner.BPartnerLocationId;
import de.metas.util.Check;
import lombok.NonNull;
import lombok.Value;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
	/** The shape of a key {@link #of} builds (a key metasfresh sent); the planning it belongs to is not looked at. */
	private static final Pattern OWN_FORMAT = Pattern.compile("^\\d{8}-[NT]-\\d+-[DP]-.+$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PARTS = Pattern.compile("^(\\d{8})-([NT])-(\\d+)-([DP])-.+$", Pattern.CASE_INSENSITIVE);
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

	/** @return the parts of a key metasfresh sent; empty if {@code key} is not of that format or its date is not a date. Case-insensitive. */
	@NonNull
	public static Optional<Parts> parse(@Nullable final String key)
	{
		if (key == null)
		{
			return Optional.empty();
		}
		final Matcher matcher = PARTS.matcher(key);
		if (!matcher.matches())
		{
			return Optional.empty();
		}
		try
		{
			return Optional.of(new Parts(
					LocalDate.parse(matcher.group(1), DATE_FORMAT),
					CTTourType.ofCode(matcher.group(2).toUpperCase()),
					Integer.parseInt(matcher.group(3)),
					CTDirection.ofCode(matcher.group(4))));
		}
		catch (final DateTimeParseException | NumberFormatException ex)
		{
			return Optional.empty();
		}
	}

	@Value
	public static class Parts
	{
		@NonNull LocalDate runDate;
		@NonNull CTTourType tourType;
		int bpartnerLocationRepoId;
		@NonNull CTDirection direction;
	}

	/** @return true if the key (without its {@code A_} / {@code Z_} side prefix) has the format of the keys metasfresh sends */
	public static boolean isOwnFormat(@Nullable final String key)
	{
		return key != null && OWN_FORMAT.matcher(key).matches();
	}
}
