package de.metas.connecttransport.result;

import de.metas.util.StringUtils;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import javax.annotation.Nullable;

/** The event types of spec 1.9 that metasfresh applies; {@code lastmileinfo} and any other type are not applied. */
@RequiredArgsConstructor
public enum CTEventType
{
	ORDER_FINISHED("order_finished"),
	ORDER_CANCELLED("order_cancelled"),
	TOUR_CANCELLED("tour_cancelled"),
	TOUR_ASSIGNED("tour_assigned"),
	TOUR_FINISHED("tour_finished");

	@Getter
	@NonNull private final String code;

	/** @return the type of the {@code EVENT_TYPE} value (blanks around it ignored), {@code null} for a type that is not applied */
	@Nullable
	public static CTEventType ofCodeOrNull(@Nullable final String code)
	{
		final String trimmed = StringUtils.trimBlankToNull(code);
		for (final CTEventType type : values())
		{
			if (type.code.equals(trimmed))
			{
				return type;
			}
		}
		return null;
	}

	/** A cancel of the stop or of its whole tour: the stop failed and re-enters. */
	public boolean isCancel()
	{
		return this == ORDER_CANCELLED || this == TOUR_CANCELLED;
	}

	/** Only the row of the customer side counts: the other leg (the pickup at the depot of a delivery) is neither the result nor the position of the stop. */
	public boolean isCustomerSideOnly()
	{
		return this == ORDER_FINISHED || this == TOUR_ASSIGNED || this == TOUR_FINISHED;
	}
}
