package de.metas.connecttransport.send;

import de.metas.util.StringUtils;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import javax.annotation.Nullable;

/** Direction of a Connect-Transport stop: goods are delivered to the address or picked up from it. */
@RequiredArgsConstructor
public enum CTDirection
{
	DELIVERY("D", "Z"),
	PICKUP("P", "A");

	@Getter
	@NonNull private final String code;
	/** The side of a stop's row ({@code A} = pickup address, {@code Z} = delivery address) that is the customer for this direction */
	@NonNull private final String customerSide;

	/** @param side {@code A} or {@code Z}, any case; {@code null} or blank: a row without side, which is the customer's */
	public boolean isCustomerSide(@Nullable final String side)
	{
		final String trimmed = StringUtils.trimBlankToNull(side);
		return trimmed == null || customerSide.equalsIgnoreCase(trimmed);
	}

	/** @param code {@code D} or {@code P}, any case */
	public static CTDirection ofCode(@NonNull final String code)
	{
		for (final CTDirection direction : values())
		{
			if (direction.code.equalsIgnoreCase(code))
			{
				return direction;
			}
		}
		throw new IllegalArgumentException("Unknown direction code: " + code);
	}
}
