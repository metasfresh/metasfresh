package de.metas.handlingunits.qrcodes.service;

import de.metas.handlingunits.HuId;
import de.metas.handlingunits.qrcodes.model.HUQRCode;
import lombok.NonNull;
import lombok.Value;

/**
 * A destroyed HU and the QR code of its most recent assignment, which may be inactive.
 */
@Value(staticConstructor = "of")
public class DestroyedHUQRCode
{
	@NonNull HuId huId;
	@NonNull HUQRCode qrCode;
}
