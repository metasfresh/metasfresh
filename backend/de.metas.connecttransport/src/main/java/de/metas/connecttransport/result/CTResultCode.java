package de.metas.connecttransport.result;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

import javax.annotation.Nullable;

/**
 * The result codes of spec 1.9 ("Result Codes", {@code ORDER_RESULT_CODE}), as the table lists them. Not a reference list: the codes are Connect-Transport's
 * and are stored as the number ({@code M_Delivery_Planning.CT_ResultCode}). {@code -1} ("no result") and the package results {@code ITEM_RC} (300, 305, 400, 405)
 * are not stop result codes.
 */
@RequiredArgsConstructor
public enum CTResultCode
{
	TOUR_FINISHED(3099, Kind.TOUR, Outcome.FINISHED, "Abschluss OK"),
	TOUR_CANCELLED(1098, Kind.TOUR, Outcome.CANCELLED, "Abbruch: Problem melden"),
	TOUR_PLANNED(3050, Kind.TOUR, Outcome.PLANNED, "Disponiert"),

	PICKUP_CANCELLED_PROBLEM(1198, Kind.PICKUP, Outcome.CANCELLED, "Abbruch (roter Stopp): Problem melden"),
	PICKUP_CANCELLED_GEOPOINT_WRONG(1110, Kind.PICKUP, Outcome.CANCELLED, "Abbruch (roter Stopp): Geopunkt falsch"),
	PICKUP_CANCELLED_NOTE(1120, Kind.PICKUP, Outcome.CANCELLED, "Abbruch (roter Stopp): Notiz"),
	PICKUP_FINISHED_OK(100, Kind.PICKUP, Outcome.FINISHED, "Abschluss (grüner Stopp): OK"),
	PICKUP_FINISHED_GEOPOINT_WRONG(110, Kind.PICKUP, Outcome.FINISHED, "Abschluss (grüner Stopp): Geopunkt falsch"),
	PICKUP_FINISHED_NOTE(120, Kind.PICKUP, Outcome.FINISHED, "Abschluss (grüner Stopp): Notiz"),

	DELIVERY_CANCELLED_PROBLEM(11980, Kind.DELIVERY, Outcome.CANCELLED, "Abbruch (roter Stopp): Problem melden"),
	DELIVERY_CANCELLED_GEOPOINT_WRONG(1210, Kind.DELIVERY, Outcome.CANCELLED, "Abbruch (roter Stopp): Geopunkt falsch"),
	DELIVERY_CANCELLED_NOTE(1220, Kind.DELIVERY, Outcome.CANCELLED, "Abbruch (roter Stopp): Notiz"),
	DELIVERY_FINISHED_OK_SIGNED(202, Kind.DELIVERY, Outcome.FINISHED, "Abschluss (grüner Stopp): OK mit Unterschrift"),
	DELIVERY_FINISHED_GEOPOINT_WRONG(210, Kind.DELIVERY, Outcome.FINISHED, "Abschluss (grüner Stopp): Geopunkt falsch"),
	DELIVERY_FINISHED_NOTE(220, Kind.DELIVERY, Outcome.FINISHED, "Abschluss (grüner Stopp): Notiz"),
	DELIVERY_FINISHED_DROP_OFF_PERMIT_GEOPOINT_WRONG(29998, Kind.DELIVERY, Outcome.FINISHED, "Abschluss (grüner Stopp): Abstellgenehmigung, Geopunkt falsch"),
	DELIVERY_FINISHED_DROP_OFF_PERMIT(29999, Kind.DELIVERY, Outcome.FINISHED, "Abschluss (grüner Stopp): Abstellgenehmigung");

	/** What the code is about: the tour, a pickup stop or a delivery stop (column "Kategorie"). */
	public enum Kind
	{
		TOUR, PICKUP, DELIVERY
	}

	/** {@link #FINISHED} = "Abschluss" (green stop), {@link #CANCELLED} = "Abbruch" (red stop / aborted tour), {@link #PLANNED} = "Disponiert". */
	public enum Outcome
	{
		PLANNED, FINISHED, CANCELLED
	}

	@Getter private final int code;
	@Getter @NonNull private final Kind kind;
	@Getter @NonNull private final Outcome outcome;
	/** the text of the column "Detail" of the table, verbatim */
	@Getter @NonNull private final String detail;

	/** @return the code of the table, or {@code null} if the number is not in it */
	@Nullable
	public static CTResultCode ofCodeOrNull(final int code)
	{
		for (final CTResultCode resultCode : values())
		{
			if (resultCode.code == code)
			{
				return resultCode;
			}
		}
		return null;
	}

	public boolean isStopCode()
	{
		return kind != Kind.TOUR;
	}
}
