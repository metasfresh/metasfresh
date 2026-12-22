package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerLocationId;
import de.metas.util.Check;
import lombok.NonNull;
import lombok.Value;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stop key {@code <run yyyymmdd>-<N|T>-<C_BPartner_Location_ID>-<D|P>-<CarrierPlaceId>}, e.g. {@code 20261123-N-1012345-D-0-55500}.
 */
@UtilityClass
public class CTStopKey
{
	public static final int MAX_LENGTH = 48;
	/** The shape of a key {@link #of} builds (a key metasfresh sent); the planning it belongs to is not looked at. */
	private static final Pattern OWN_FORMAT = Pattern.compile("^\\d{8}-[NT]-\\d+-[DP]-.+$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PARTS = Pattern.compile("^(\\d{8})-([NT])-(\\d+)-([DP])-.+$", Pattern.CASE_INSENSITIVE);
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

	/** @throws AdempiereException if the key is longer than {@link #MAX_LENGTH}; the key is never truncated */
	public static String of(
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
		if (key.length() > MAX_LENGTH)
		{
			throw new AdempiereException("CT stop key longer than " + MAX_LENGTH + " characters: " + key).setParameter("length", key.length());
		}
		return key;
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
