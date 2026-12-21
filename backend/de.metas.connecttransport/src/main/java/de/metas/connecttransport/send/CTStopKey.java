package de.metas.connecttransport.send;

import de.metas.bpartner.BPartnerLocationId;
import de.metas.util.Check;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Stop key {@code <run yyyymmdd>-<N|T>-<C_BPartner_Location_ID>-<D|P>-<CarrierPlaceId>}, e.g. {@code 20261123-N-1012345-D-0-55500}.
 */
@UtilityClass
public class CTStopKey
{
	public static final int MAX_LENGTH = 48;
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
}
