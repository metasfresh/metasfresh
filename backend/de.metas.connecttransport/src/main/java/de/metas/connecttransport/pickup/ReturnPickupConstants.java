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
	/** "Goods received" on a pickup that is neither picked up nor finally sent with its delivery date passed */
	public static final AdMessageKey MSG_ReturnPickupNotReceivable = AdMessageKey.of("de.metas.connecttransport.ReturnPickupNotReceivable");
	/** "Goods received" without a quality-return warehouse */
	public static final AdMessageKey MSG_ReturnPickupNoReturnWarehouse = AdMessageKey.of("de.metas.connecttransport.ReturnPickupNoReturnWarehouse");
	/** "Cancel" of a finally sent pickup whose delivery date has not passed */
	public static final AdMessageKey MSG_ReturnPickupFinallySent = AdMessageKey.of("de.metas.connecttransport.ReturnPickupFinallySent");
	/** "Cancel" of a picked-up, received or cancelled pickup, or of one whose status changed meanwhile */
	public static final AdMessageKey MSG_ReturnPickupNotCancellable = AdMessageKey.of("de.metas.connecttransport.ReturnPickupNotCancellable");
}
