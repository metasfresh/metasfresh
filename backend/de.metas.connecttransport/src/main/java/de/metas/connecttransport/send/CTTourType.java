package de.metas.connecttransport.send;

import lombok.Getter;

/** Tour type of a run, as stored in {@code CT_TourType}: Nachttour ({@code N}) or Tagtour ({@code T}). */
public enum CTTourType
{
	NIGHT("N"),
	DAY("T");

	@Getter
	private final String code;

	CTTourType(final String code)
	{
		this.code = code;
	}
}
