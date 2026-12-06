package de.metas.connecttransport.send;

import lombok.Getter;

/** Direction of a Connect-Transport stop: goods are delivered to the address or picked up from it. */
public enum CTDirection
{
	DELIVERY("D"),
	PICKUP("P");

	@Getter
	private final String code;

	CTDirection(final String code)
	{
		this.code = code;
	}
}
