package de.metas.connecttransport.pickup;

import de.metas.i18n.AdMessageKey;
import lombok.experimental.UtilityClass;

/** Messages of the return pickups ({@code M_ReturnPickup}). */
@UtilityClass
public class ReturnPickupConstants
{
	/** an entry field was changed while the stored status of the pickup is not open */
	public static final AdMessageKey MSG_ReturnPickupNotEditable = AdMessageKey.of("de.metas.connecttransport.ReturnPickupNotEditable");
	/** the pickup is not open or was sent before */
	public static final AdMessageKey MSG_ReturnPickupNotDeletable = AdMessageKey.of("de.metas.connecttransport.ReturnPickupNotDeletable");
	public static final AdMessageKey MSG_ReturnPickupQtyNotPositive = AdMessageKey.of("de.metas.connecttransport.ReturnPickupQtyNotPositive");
	public static final AdMessageKey MSG_ReturnPickupLocationOfOtherPartner = AdMessageKey.of("de.metas.connecttransport.ReturnPickupLocationOfOtherPartner");
}
