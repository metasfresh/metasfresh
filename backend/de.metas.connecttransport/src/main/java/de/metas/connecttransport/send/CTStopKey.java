package de.metas.connecttransport.send;

import de.metas.util.Check;
import lombok.NonNull;
import org.adempiere.exceptions.AdempiereException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Stop key {@code <run yyyymmdd>-<N|T>-<C_BPartner_Location_ID>-<D|P>-<CT_PlaceId>}, e.g. {@code 20261123-N-1012345-D-0-88486}.
 */
public final class CTStopKey
{
	public static final int MAX_LENGTH = 48;
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

	private CTStopKey() {}

	/** @throws AdempiereException if the key is longer than {@link #MAX_LENGTH}; the key is never truncated */
	public static String of(
			@NonNull final LocalDate runDate,
			@NonNull final CTTourType tourType,
			final int bpartnerLocationId,
			@NonNull final CTDirection direction,
			@NonNull final String ctPlaceId)
	{
		Check.assumeNotEmpty(ctPlaceId, "ctPlaceId is not empty");
		final String key = runDate.format(DATE_FORMAT)
				+ "-" + tourType.getCode()
				+ "-" + bpartnerLocationId
				+ "-" + direction.getCode()
				+ "-" + ctPlaceId;
		if (key.length() > MAX_LENGTH)
		{
			throw new AdempiereException("CT stop key longer than " + MAX_LENGTH + " characters: " + key).setParameter("length", key.length());
		}
		return key;
	}
}
