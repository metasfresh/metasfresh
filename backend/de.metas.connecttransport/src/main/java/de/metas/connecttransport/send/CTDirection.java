package de.metas.connecttransport.send;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;

/** Direction of a Connect-Transport stop: goods are delivered to the address or picked up from it. */
@RequiredArgsConstructor
public enum CTDirection
{
	DELIVERY("D"),
	PICKUP("P");

	@Getter
	@NonNull private final String code;
}
