package de.metas.cucumber.stepdefs.connecttransport;

import de.metas.cucumber.stepdefs.C_BPartner_Location_StepDefData;
import de.metas.cucumber.stepdefs.DataTableUtil;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.adempiere.exceptions.AdempiereException;

import java.util.Optional;

/**
 * The expected Connect-Transport stop key of a feature file: {@code <run date>-<tour type>-<location>-<direction>-<depot>}, e.g.
 * {@code 20261123-N-location-D-0-55500}, where {@code location} is the identifier of a {@code C_BPartner_Location}; the key carries
 * its {@code C_BPartner_Location_ID}.
 */
@UtilityClass
public class CTStopKeyExpectation
{
	/**
	 * @return the stop key with the location identifier replaced by its id; empty for the {@code null} token
	 */
	public static Optional<String> resolve(@NonNull final String expected, @NonNull final C_BPartner_Location_StepDefData locationTable)
	{
		final String key = DataTableUtil.nullToken2Null(expected);
		if (key == null)
		{
			return Optional.empty();
		}

		final String[] parts = key.split("-", 4);
		if (parts.length != 4)
		{
			throw new AdempiereException("Expected stop key <run date>-<tour type>-<location>-<direction>-<depot> but got " + key);
		}
		final int locationId = locationTable.get(parts[2]).getC_BPartner_Location_ID();
		return Optional.of(parts[0] + "-" + parts[1] + "-" + locationId + "-" + parts[3]);
	}
}
